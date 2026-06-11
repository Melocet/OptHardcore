package dev.opthardcore.util;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Append-only ledger of every hardcore death. Used by:
 *   - The website JSON exporter (memorial section)
 *   - /hardcoreadmin top (alongside the live "alive" leaderboard)
 *
 * Stored at plugins/MelocetHardcore/memorial.yml.
 */
public class MemorialService {

    public record Entry(String uuid, String name, long diedAt, String tier,
                        int survivedDays, String world, int x, int z) {}

    private final HardcorePlugin plugin;
    private final File file;

    public MemorialService(HardcorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "memorial.yml");
    }

    public void record(Player p, HardcoreTier tier, int survivedDays) {
        YamlConfiguration cfg = file.exists()
                ? YamlConfiguration.loadConfiguration(file)
                : new YamlConfiguration();
        long ts = System.currentTimeMillis();
        String key = "deaths." + ts + "_" + p.getUniqueId();
        cfg.set(key + ".uuid", p.getUniqueId().toString());
        cfg.set(key + ".name", p.getName());
        cfg.set(key + ".died-at", ts);
        cfg.set(key + ".tier", tier == null ? "UNKNOWN" : tier.name());
        cfg.set(key + ".survived-days", survivedDays);
        if (p.getLocation() != null && p.getLocation().getWorld() != null) {
            cfg.set(key + ".location.world", p.getLocation().getWorld().getName());
            cfg.set(key + ".location.x", p.getLocation().getBlockX());
            cfg.set(key + ".location.z", p.getLocation().getBlockZ());
        }
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            cfg.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save memorial.yml: " + ex.getMessage());
        }
    }

    /**
     * Record a non-death removal (inactivity, manual disqualification). No
     * online Player required; location is omitted.
     */
    public void recordAbandoned(UUID uuid, String name, HardcoreTier tier,
                                int survivedDays, String reason) {
        YamlConfiguration cfg = file.exists()
                ? YamlConfiguration.loadConfiguration(file)
                : new YamlConfiguration();
        long ts = System.currentTimeMillis();
        String key = "deaths." + ts + "_" + uuid;
        cfg.set(key + ".uuid", uuid.toString());
        cfg.set(key + ".name", name == null ? uuid.toString() : name);
        cfg.set(key + ".died-at", ts);
        cfg.set(key + ".tier", tier == null ? "UNKNOWN" : tier.name());
        cfg.set(key + ".survived-days", survivedDays);
        cfg.set(key + ".abandoned", true);
        if (reason != null && !reason.isEmpty()) cfg.set(key + ".reason", reason);
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            cfg.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save memorial.yml: " + ex.getMessage());
        }
    }

    /** Most recent death for one player, or null if they've never died. */
    public Entry lastDeathOf(UUID playerId) {
        if (!file.exists()) return null;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = cfg.getConfigurationSection("deaths");
        if (root == null) return null;
        String idStr = playerId.toString();
        Entry latest = null;
        for (String key : root.getKeys(false)) {
            String base = "deaths." + key + ".";
            if (!idStr.equals(cfg.getString(base + "uuid", ""))) continue;
            long diedAt = cfg.getLong(base + "died-at");
            if (latest != null && diedAt <= latest.diedAt()) continue;
            latest = new Entry(
                    idStr,
                    cfg.getString(base + "name", ""),
                    diedAt,
                    cfg.getString(base + "tier", "UNKNOWN"),
                    cfg.getInt(base + "survived-days"),
                    cfg.getString(base + "location.world", ""),
                    cfg.getInt(base + "location.x"),
                    cfg.getInt(base + "location.z")
            );
        }
        return latest;
    }

    /** All deaths sorted newest-first, capped at {@code limit}. */
    public List<Entry> recent(int limit) {
        List<Entry> out = new ArrayList<>();
        if (!file.exists()) return out;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = cfg.getConfigurationSection("deaths");
        if (root == null) return out;
        for (String key : root.getKeys(false)) {
            String base = "deaths." + key + ".";
            out.add(new Entry(
                    cfg.getString(base + "uuid", ""),
                    cfg.getString(base + "name", ""),
                    cfg.getLong(base + "died-at"),
                    cfg.getString(base + "tier", "UNKNOWN"),
                    cfg.getInt(base + "survived-days"),
                    cfg.getString(base + "location.world", ""),
                    cfg.getInt(base + "location.x"),
                    cfg.getInt(base + "location.z")
            ));
        }
        out.sort(Comparator.comparingLong(Entry::diedAt).reversed());
        if (out.size() > limit) return out.subList(0, limit);
        return out;
    }
}
