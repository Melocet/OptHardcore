package dev.opthardcore.backup;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Reflection-based cache invalidator for the soft-depend plugins. Each
 * handler edits the on-disk YAML AND removes the player's record from
 * the dependent plugin's in-memory map; otherwise the plugin's next
 * scheduled save overwrites our edit and the wipe silently rolls back.
 *
 * Every method is best-effort: missing plugin / changed internals just
 * log a warning and return - the YAML edit still stands and a server
 * restart will apply it.
 */
public final class CacheInvalidator {

    private CacheInvalidator() {}

    /**
     * Remove a single entry from a {@code Map<UUID, ?>} field on the
     * plugin's manager. The field name matches the source code (private
     * map name), so this is fragile to refactors of the dependent plugin.
     */
    public static void removeFromManagerMap(Logger log, String pluginName,
                                              String managerGetter,
                                              String mapField,
                                              UUID playerId) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        if (p == null) return;
        try {
            Object manager = p.getClass().getMethod(managerGetter).invoke(p);
            Field f = manager.getClass().getDeclaredField(mapField);
            f.setAccessible(true);
            Object raw = f.get(manager);
            if (raw instanceof Map<?, ?> map) {
                ((Map<?, ?>) map).remove(playerId);
            }
        } catch (NoSuchMethodException | NoSuchFieldException ex) {
            log.fine("[cache:" + pluginName + "] internals changed (" + ex.getMessage() + ")");
        } catch (Exception ex) {
            log.warning("[cache:" + pluginName + "] reflective remove failed: " + ex.getMessage());
        }
    }

    /**
     * Remove every entry from a {@code Map<?, ?>} that matches a predicate.
     * Used by {@link dev.opthardcore.backup.handlers.ClaimsHandler}
     * because the claims map is keyed by claim UUID, not player UUID -
     * we must scan values and filter by {@code owner}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void removeFromManagerMapWhere(Logger log, String pluginName,
                                                   String managerGetter,
                                                   String mapField,
                                                   Predicate<Object> valueMatcher) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        if (p == null) return;
        try {
            Object manager = p.getClass().getMethod(managerGetter).invoke(p);
            Field f = manager.getClass().getDeclaredField(mapField);
            f.setAccessible(true);
            Object raw = f.get(manager);
            if (raw instanceof Map map) {
                map.values().removeIf((Predicate) valueMatcher);
            }
        } catch (NoSuchMethodException | NoSuchFieldException ex) {
            log.fine("[cache:" + pluginName + "] internals changed (" + ex.getMessage() + ")");
        } catch (Exception ex) {
            log.warning("[cache:" + pluginName + "] reflective filter failed: " + ex.getMessage());
        }
    }

    /**
     * Call {@code load()} on the dependent plugin's manager, forcing it to
     * re-read its YAML state. Used by restore handlers when the manager
     * doesn't lazy-load (e.g. ClaimManager, ShopManager, StatsManager) - in
     * those cases just invalidating a cached entry leaves the cache empty
     * until plugin restart.
     */
    public static void triggerReload(Logger log, String pluginName, String managerGetter) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        if (p == null) return;
        try {
            Object manager = p.getClass().getMethod(managerGetter).invoke(p);
            Method load = findMethod(manager.getClass(), "load");
            if (load != null) {
                load.invoke(manager);
                log.fine("[cache:" + pluginName + "] reload via " + managerGetter + "().load()");
            } else {
                log.fine("[cache:" + pluginName + "] no load() on " + manager.getClass().getSimpleName());
            }
        } catch (Exception ex) {
            log.warning("[cache:" + pluginName + "] reload failed: " + ex.getMessage());
        }
    }

    /**
     * Trigger any {@code saveAsync()} method on the manager so the in-memory
     * post-eviction state is flushed to disk. Optional - the plugin's own
     * timer will eventually save anyway.
     */
    public static void triggerSaveAsync(Logger log, String pluginName, String managerGetter) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        if (p == null) return;
        try {
            Object manager = p.getClass().getMethod(managerGetter).invoke(p);
            Method save = findMethod(manager.getClass(), "saveAsync");
            if (save != null) save.invoke(manager);
        } catch (Exception ex) {
            log.fine("[cache:" + pluginName + "] no saveAsync to trigger");
        }
    }

    private static Method findMethod(Class<?> cls, String name) {
        for (Method m : cls.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 0) return m;
        }
        return null;
    }
}
