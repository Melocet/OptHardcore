package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * MelocetSpawn splits player data across two YAML files:
 *   personal_spawns.yml: spawns.&lt;uuid&gt;, rerolls.&lt;uuid&gt;
 *   locations.yml:       last_locations.&lt;uuid&gt;
 *
 * This handler wraps both files and delegates to the same player UUID in each.
 */
public class SpawnHandler implements BackupHandler {

    private final Logger log;

    public SpawnHandler(Logger log) {
        this.log = log;
    }

    @Override
    public String id() { return "spawn"; }

    @Override
    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("MelocetSpawn");
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        File personalSrc = sourceFile("personal_spawns.yml");
        File locationsSrc = sourceFile("locations.yml");
        YamlConfiguration out = new YamlConfiguration();
        if (personalSrc != null && personalSrc.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(personalSrc);
            ConfigurationSection s = cfg.getConfigurationSection("spawns." + playerId);
            if (s != null) out.set("spawns." + playerId, s);
            if (cfg.contains("rerolls." + playerId)) {
                out.set("rerolls." + playerId, cfg.get("rerolls." + playerId));
            }
        }
        if (locationsSrc != null && locationsSrc.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(locationsSrc);
            ConfigurationSection s = cfg.getConfigurationSection("last_locations." + playerId);
            if (s != null) out.set("last_locations." + playerId, s);
        }
        try {
            out.save(new File(backupDir, id() + ".yml"));
        } catch (IOException e) {
            log.warning("[backup:spawn] save failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        // No-op on hardcore death: we deliberately keep the player's personal
        // spawn + last-location intact so DeathListener.onRespawn can drop
        // them back at /setspawn'd point instead of world spawn.
        // Snapshot is still taken in backup() above for /hardcoreadmin restore.
    }

    /**
     * Read MelocetSpawn's personal_spawns.yml directly to find the player's
     * /setspawn'd location. Returns null if no personal spawn is set or the
     * world is unloaded - DeathListener falls back to world spawn in that case.
     */
    public static Location getPersonalSpawn(UUID playerId) {
        File f = sourceFile("personal_spawns.yml");
        if (f == null || !f.exists()) return null;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection s = cfg.getConfigurationSection("spawns." + playerId);
        if (s == null) return null;
        String worldName = s.getString("world", "world");
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w,
                s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        File saved = new File(backupDir, id() + ".yml");
        if (!saved.exists()) return;
        YamlConfiguration in = YamlConfiguration.loadConfiguration(saved);

        File personalDst = sourceFile("personal_spawns.yml");
        File locationsDst = sourceFile("locations.yml");
        if (personalDst != null) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(personalDst);
            if (in.contains("spawns." + playerId))
                cfg.set("spawns." + playerId, in.getConfigurationSection("spawns." + playerId));
            if (in.contains("rerolls." + playerId))
                cfg.set("rerolls." + playerId, in.get("rerolls." + playerId));
            saveQuiet(cfg, personalDst);
        }
        if (locationsDst != null) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(locationsDst);
            if (in.contains("last_locations." + playerId))
                cfg.set("last_locations." + playerId, in.getConfigurationSection("last_locations." + playerId));
            saveQuiet(cfg, locationsDst);
        }

        // SpawnManager + LocationStore both have load() that reads their
        // yml files - call them so the just-restored entries hit memory.
        CacheInvalidator.triggerReload(log, "MelocetSpawn", "spawnManager");
        CacheInvalidator.triggerReload(log, "MelocetSpawn", "locationStore");
    }

    private void saveQuiet(YamlConfiguration cfg, File dst) {
        try {
            cfg.save(dst);
        } catch (IOException e) {
            log.warning("[" + id() + "] save failed: " + e.getMessage());
        }
    }

    private static File sourceFile(String fileName) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("MelocetSpawn");
        if (plugin == null) return null;
        return new File(plugin.getDataFolder(), fileName);
    }
}
