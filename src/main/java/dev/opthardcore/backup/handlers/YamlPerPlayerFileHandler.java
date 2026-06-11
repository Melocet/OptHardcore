package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Base for handlers where each player has their own file in a subdirectory:
 *
 *   plugins/&lt;Plugin&gt;/&lt;subdir&gt;/&lt;uuid&gt;.yml
 *
 * Backup = copy file. Wipe = delete file. Restore = copy back.
 */
public abstract class YamlPerPlayerFileHandler implements BackupHandler {

    private final String pluginName;
    private final String subdir;
    private final Logger log;

    protected YamlPerPlayerFileHandler(String pluginName, String subdir, Logger log) {
        this.pluginName = pluginName;
        this.subdir = subdir;
        this.log = log;
    }

    @Override
    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled(pluginName);
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        File src = playerFile(playerId);
        if (src == null || !src.exists()) return;
        File dst = new File(backupDir, id() + ".yml");
        try {
            Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warning("[backup:" + id() + "] copy failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        File src = playerFile(playerId);
        if (src != null && src.exists()) {
            if (!src.delete()) {
                log.warning("[wipe:" + id() + "] could not delete " + src);
            }
        }
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        File saved = new File(backupDir, id() + ".yml");
        if (!saved.exists()) return;
        File dst = playerFile(playerId);
        if (dst == null) return;
        try {
            Files.createDirectories(dst.getParentFile().toPath());
            Files.copy(saved.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warning("[restore:" + id() + "] copy failed: " + e.getMessage());
        }
    }

    private File playerFile(UUID playerId) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(pluginName);
        if (plugin == null) return null;
        return new File(plugin.getDataFolder(), subdir + "/" + playerId.toString() + ".yml");
    }
}
