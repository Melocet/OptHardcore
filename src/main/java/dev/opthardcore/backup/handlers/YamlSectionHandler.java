package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Common base for handlers that operate on a single YAML file inside another
 * plugin's data folder, where the player's data lives under a section keyed
 * by their UUID.
 *
 *   plugins/&lt;Plugin&gt;/&lt;file&gt;.yml:
 *     &lt;keyPrefix&gt;.&lt;uuid&gt;.*
 *
 * Subclasses provide the plugin name, the file name, and the YAML key prefix.
 *
 * IMPORTANT: this manipulates the YAML file directly. The dependent plugin's
 * in-memory cache will NOT be invalidated until it reloads / reads the file
 * again. For hardcore-death wiping that's usually fine (the player is
 * respawning and their state is shut down) but be aware for live edits.
 */
public abstract class YamlSectionHandler implements BackupHandler {

    private final String pluginName;
    private final String fileName;
    private final String keyPrefix;
    private final Logger log;

    protected YamlSectionHandler(String pluginName, String fileName, String keyPrefix, Logger log) {
        this.pluginName = pluginName;
        this.fileName = fileName;
        this.keyPrefix = keyPrefix;
        this.log = log;
    }

    @Override
    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled(pluginName);
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        File src = sourceFile();
        if (src == null || !src.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(src);
        String path = keyPrefix + "." + playerId.toString();
        ConfigurationSection sec = cfg.getConfigurationSection(path);
        if (sec == null) return;

        YamlConfiguration out = new YamlConfiguration();
        out.set(path, sec);
        try {
            out.save(new File(backupDir, id() + ".yml"));
        } catch (IOException e) {
            log.warning("[backup:" + id() + "] save failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        File src = sourceFile();
        if (src == null || !src.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(src);
        String path = keyPrefix + "." + playerId.toString();
        if (cfg.contains(path)) {
            cfg.set(path, null);
            try {
                cfg.save(src);
            } catch (IOException e) {
                log.warning("[wipe:" + id() + "] save failed: " + e.getMessage());
            }
        }
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        File saved = new File(backupDir, id() + ".yml");
        if (!saved.exists()) return;
        File dst = sourceFile();
        if (dst == null) return;
        YamlConfiguration savedCfg = YamlConfiguration.loadConfiguration(saved);
        YamlConfiguration dstCfg = YamlConfiguration.loadConfiguration(dst);
        String path = keyPrefix + "." + playerId.toString();
        ConfigurationSection sec = savedCfg.getConfigurationSection(path);
        if (sec == null) return;
        dstCfg.set(path, sec);
        try {
            dstCfg.save(dst);
        } catch (IOException e) {
            log.warning("[restore:" + id() + "] save failed: " + e.getMessage());
        }
    }

    private File sourceFile() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(pluginName);
        if (plugin == null) return null;
        return new File(plugin.getDataFolder(), fileName);
    }
}
