package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * MelocetClaims keeps every claim flat under "claims" in claims.yml,
 * keyed by claim UUID. Two relationships matter for hardcore wipe:
 *   - owner == playerId: delete the entire claim entry
 *   - trusted contains playerId: just remove the player from the trusted list
 */
public class ClaimsHandler implements BackupHandler {

    private final Logger log;

    public ClaimsHandler(Logger log) {
        this.log = log;
    }

    @Override
    public String id() { return "claims"; }

    @Override
    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("MelocetClaims");
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        File src = sourceFile();
        if (src == null || !src.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(src);
        ConfigurationSection root = cfg.getConfigurationSection("claims");
        if (root == null) return;

        YamlConfiguration out = new YamlConfiguration();
        String idStr = playerId.toString();
        for (String claimId : root.getKeys(false)) {
            String path = "claims." + claimId;
            String owner = cfg.getString(path + ".owner", "");
            List<String> trusted = cfg.getStringList(path + ".trusted");
            boolean ownsIt = owner.equalsIgnoreCase(idStr);
            boolean isTrusted = trusted.contains(idStr);
            if (!ownsIt && !isTrusted) continue;

            // Snapshot the claim entry so admin can fully restore on undo.
            out.set(path + ".owner", owner);
            out.set(path + ".region", cfg.getString(path + ".region"));
            out.set(path + ".createdAt", cfg.getLong(path + ".createdAt"));
            out.set(path + ".expiresAt", cfg.getLong(path + ".expiresAt"));
            out.set(path + ".trusted", trusted);
            out.set(path + ".__hc_role", ownsIt ? "owner" : "trusted");
        }
        try {
            out.save(new File(backupDir, id() + ".yml"));
        } catch (IOException e) {
            log.warning("[backup:claims] save failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        File src = sourceFile();
        if (src == null || !src.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(src);
        ConfigurationSection root = cfg.getConfigurationSection("claims");
        if (root == null) return;

        String idStr = playerId.toString();
        boolean dirty = false;
        List<String> wipedRegions = new ArrayList<>(); // collect for chat msg
        for (String claimId : new ArrayList<>(root.getKeys(false))) {
            String path = "claims." + claimId;
            String owner = cfg.getString(path + ".owner", "");
            if (owner.equalsIgnoreCase(idStr)) {
                String regionStr = cfg.getString(path + ".region", "");
                if (!regionStr.isEmpty()) wipedRegions.add(regionStr);
                cfg.set(path, null);
                dirty = true;
                continue;
            }
            List<String> trusted = cfg.getStringList(path + ".trusted");
            if (trusted.removeIf(t -> t.equalsIgnoreCase(idStr))) {
                cfg.set(path + ".trusted", trusted);
                dirty = true;
            }
        }
        if (dirty) saveQuiet(cfg, src);

        // Tell the player exactly which claim plots were taken from them, with
        // the same wording MelocetClaims uses when a claim naturally expires.
        if (p != null && !wipedRegions.isEmpty()) {
            for (String regionStr : wipedRegions) {
                sendClaimWipedMessage(p, regionStr);
            }
        }

        // Invalidate MelocetClaims' in-memory cache so its next save doesn't
        // overwrite our YAML edit. The claims map is keyed by claim UUID, so
        // we filter values by the .owner() accessor.
        CacheInvalidator.removeFromManagerMapWhere(log, "MelocetClaims",
                "claims", "claims",
                claim -> {
                    try {
                        Object owner = claim.getClass().getMethod("owner").invoke(claim);
                        return playerId.equals(owner);
                    } catch (Exception ignored) {
                        return false;
                    }
                });
        // Also drop the player's UUID from any trusted lists in remaining claims.
        CacheInvalidator.removeFromManagerMapWhere(log, "MelocetClaims",
                "claims", "claims",
                claim -> {
                    try {
                        Object trusted = claim.getClass().getMethod("trusted").invoke(claim);
                        if (trusted instanceof java.util.Set<?> s) {
                            s.remove(playerId);
                        }
                    } catch (Exception ignored) {}
                    return false; // never remove the claim itself in this pass
                });
        CacheInvalidator.triggerSaveAsync(log, "MelocetClaims", "claims");
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        File saved = new File(backupDir, id() + ".yml");
        if (!saved.exists()) return;
        File dst = sourceFile();
        if (dst == null) return;
        YamlConfiguration in = YamlConfiguration.loadConfiguration(saved);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(dst);

        ConfigurationSection root = in.getConfigurationSection("claims");
        if (root == null) return;
        for (String claimId : root.getKeys(false)) {
            String path = "claims." + claimId;
            cfg.set(path + ".owner", in.getString(path + ".owner"));
            cfg.set(path + ".region", in.getString(path + ".region"));
            cfg.set(path + ".createdAt", in.getLong(path + ".createdAt"));
            cfg.set(path + ".expiresAt", in.getLong(path + ".expiresAt"));
            cfg.set(path + ".trusted", in.getStringList(path + ".trusted"));
            // Don't carry the __hc_role marker into live data.
        }
        saveQuiet(cfg, dst);

        // ClaimManager.claims is keyed by claim UUID, not player UUID, so
        // we can't surgically inject the restored entries. Full reload from
        // YAML it is.
        CacheInvalidator.triggerReload(log, "MelocetClaims", "claims");
    }

    /**
     * Region string is "world,minX,minZ,maxX,maxZ" (same format MelocetClaims
     * writes). Broadcasts a SERVER-WIDE message so other players know the
     * land is up for grabs - same shape as MelocetClaims' natural expiry
     * message, just with the "[Hardcore]" tag and the player's name.
     */
    private void sendClaimWipedMessage(Player p, String regionStr) {
        String[] parts = regionStr.split(",");
        if (parts.length != 5) return;
        String world;
        int minX, minZ, maxX, maxZ;
        try {
            world = parts[0];
            minX = Integer.parseInt(parts[1].trim());
            minZ = Integer.parseInt(parts[2].trim());
            maxX = Integer.parseInt(parts[3].trim());
            maxZ = Integer.parseInt(parts[4].trim());
        } catch (NumberFormatException ex) {
            return;
        }
        int centerX = (minX + maxX) / 2;
        int centerZ = (minZ + maxZ) / 2;
        String mm = "<red>[Hardcore]</red> <gray><white>" + p.getName()
                + "</white>'s claim in <white>" + world
                + "</white> at <white>(" + centerX + ", " + centerZ + ")</white> was wiped."
                + " <i>Bounds: (" + minX + ", " + minZ + ") to (" + maxX + ", " + maxZ + ")</i></gray>";
        try {
            org.bukkit.Bukkit.getServer().broadcast(
                    net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(mm));
        } catch (Throwable ignored) {
            org.bukkit.Bukkit.getServer().broadcastMessage("[Hardcore] " + p.getName()
                    + "'s claim in " + world + " at (" + centerX + ", " + centerZ + ") was wiped.");
        }
    }

    private void saveQuiet(YamlConfiguration cfg, File dst) {
        try {
            cfg.save(dst);
        } catch (IOException e) {
            log.warning("[" + id() + "] save failed: " + e.getMessage());
        }
    }

    private static File sourceFile() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("MelocetClaims");
        if (plugin == null) return null;
        return new File(plugin.getDataFolder(), "claims.yml");
    }
}
