package dev.opthardcore.data;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists {@link HardcoreData} for all players in hardcore_players.yml.
 *
 * Save policy: every mutation through {@link dev.opthardcore.HardcoreManager}
 * triggers {@link #saveAsync()} so a server crash doesn't lose opt-in state.
 */
public class DataStore {

    private final HardcorePlugin plugin;
    private final File file;
    private final Map<UUID, HardcoreData> players = new ConcurrentHashMap<>();

    public DataStore(HardcorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "hardcore_players.yml");
    }

    public HardcoreData get(UUID id) {
        return players.get(id);
    }

    public HardcoreData getOrCreate(UUID id) {
        return players.computeIfAbsent(id, HardcoreData::new);
    }

    public Map<UUID, HardcoreData> all() {
        return players;
    }

    public void remove(UUID id) {
        players.remove(id);
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = cfg.getConfigurationSection("players");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                HardcoreData d = new HardcoreData(id);
                String base = "players." + key + ".";
                d.setTier(HardcoreTier.fromString(cfg.getString(base + "tier")));
                d.setEnteredAtMillis(cfg.getLong(base + "entered-at", 0));
                d.setPvpEnabled(cfg.getBoolean(base + "pvp-enabled", true));
                d.setCooldownUntilMillis(cfg.getLong(base + "cooldown-until", 0));
                for (String m : cfg.getStringList(base + "custom-modifiers")) {
                    try {
                        d.customModifiers().add(HardcoreData.Modifier.valueOf(m));
                    } catch (IllegalArgumentException ignored) {}
                }
                players.put(id, d);
            } catch (IllegalArgumentException ignored) {}
        }
        plugin.getLogger().info("Loaded " + players.size() + " hardcore record(s).");
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, HardcoreData> e : players.entrySet()) {
            HardcoreData d = e.getValue();
            String base = "players." + e.getKey() + ".";
            cfg.set(base + "tier", d.tier() == null ? null : d.tier().name());
            cfg.set(base + "entered-at", d.enteredAtMillis());
            cfg.set(base + "pvp-enabled", d.pvpEnabled());
            cfg.set(base + "cooldown-until", d.cooldownUntilMillis());
            if (!d.customModifiers().isEmpty()) {
                cfg.set(base + "custom-modifiers",
                        d.customModifiers().stream().map(Enum::name).toList());
            }
        }
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            cfg.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save hardcore_players.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::save);
    }
}
