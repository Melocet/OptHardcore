package dev.opthardcore.backup;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates the backup → wipe sequence on death and the backup → restore
 * sequence on admin command. Drives every {@link BackupHandler} in order.
 *
 * Backup layout:
 *   plugins/MelocetHardcore/backups/<uuid>/<timestamp>/
 *     manifest.yml     - metadata (player name, time, location, tier)
 *     <handler-id>.*   - data files written by each handler
 */
public class BackupService {

    private static final String BACKUPS_DIR = "backups";

    private final HardcorePlugin plugin;
    private final List<BackupHandler> handlers;

    public BackupService(HardcorePlugin plugin, List<BackupHandler> handlers) {
        this.plugin = plugin;
        this.handlers = handlers;
    }

    /** All snapshots for the player, newest first. */
    public List<File> listBackups(UUID playerId) {
        File dir = playerDir(playerId);
        if (!dir.isDirectory()) return List.of();
        File[] entries = dir.listFiles(File::isDirectory);
        if (entries == null) return List.of();
        return Arrays.stream(entries)
                .sorted(Comparator.comparingLong(File::lastModified).reversed())
                .toList();
    }

    /**
     * Take a snapshot of every handler's state for the player and write it
     * to a fresh timestamped directory. Returns the directory written.
     * Returns null if no handlers ran successfully (all unavailable).
     */
    public File takeSnapshot(Player p, String reason) {
        UUID id = p.getUniqueId();
        File dir = freshSnapshotDir(id);
        if (!dir.mkdirs()) {
            plugin.getLogger().severe("Could not create backup dir: " + dir);
            return null;
        }

        writeManifest(p, dir, reason);

        int ok = 0;
        for (BackupHandler h : handlers) {
            if (!h.isAvailable()) {
                plugin.getLogger().info("[backup:" + h.id() + "] skipped (unavailable)");
                continue;
            }
            try {
                h.backup(id, p, dir);
                ok++;
            } catch (Exception ex) {
                plugin.getLogger().warning("[backup:" + h.id() + "] failed: " + ex.getMessage());
            }
        }

        plugin.getLogger().info("[hardcore-backup] " + p.getName() + " -> "
                + dir.getName() + " (" + ok + "/" + handlers.size() + " handlers)");

        pruneOldBackups(id);
        return dir;
    }

    /**
     * Wipe the player's state by calling every handler's wipe method.
     * This is destructive and irreversible without a prior backup.
     */
    public void wipe(Player p) {
        UUID id = p.getUniqueId();
        for (BackupHandler h : handlers) {
            if (!h.isAvailable()) continue;
            try {
                h.wipe(id, p);
            } catch (Exception ex) {
                plugin.getLogger().warning("[wipe:" + h.id() + "] failed: " + ex.getMessage());
            }
        }
    }

    /** Restore the player's state from a backup directory. Used by admins. */
    public void restore(UUID playerId, File backupDir) {
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        Player online = off.getPlayer();
        for (BackupHandler h : handlers) {
            if (!h.isAvailable()) continue;
            try {
                h.restore(playerId, online, backupDir);
            } catch (Exception ex) {
                plugin.getLogger().warning("[restore:" + h.id() + "] failed: " + ex.getMessage());
            }
        }
        plugin.getLogger().info("[hardcore-restore] " + playerId
                + " from " + backupDir.getName());
    }

    /* ---------------------------- helpers ---------------------------- */

    private void writeManifest(Player p, File dir, String reason) {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("player.uuid", p.getUniqueId().toString());
        cfg.set("player.name", p.getName());
        cfg.set("timestamp.millis", System.currentTimeMillis());
        cfg.set("timestamp.iso", java.time.Instant.now().toString());
        if (p.getLocation() != null && p.getLocation().getWorld() != null) {
            cfg.set("location.world", p.getLocation().getWorld().getName());
            cfg.set("location.x", p.getLocation().getBlockX());
            cfg.set("location.y", p.getLocation().getBlockY());
            cfg.set("location.z", p.getLocation().getBlockZ());
        }
        cfg.set("reason", reason);
        try {
            cfg.save(new File(dir, "manifest.yml"));
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not write manifest: " + ex.getMessage());
        }
    }

    private File playerDir(UUID id) {
        return new File(plugin.getDataFolder(), BACKUPS_DIR + "/" + id.toString());
    }

    private File freshSnapshotDir(UUID id) {
        long ts = System.currentTimeMillis();
        return new File(playerDir(id), Long.toString(ts));
    }

    private void pruneOldBackups(UUID id) {
        int keep = Math.max(1, plugin.getConfig().getInt("backup.keep-per-player", 5));
        List<File> existing = listBackups(id);
        if (existing.size() <= keep) return;
        for (int i = keep; i < existing.size(); i++) {
            deleteRecursive(existing.get(i));
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        f.delete();
    }
}
