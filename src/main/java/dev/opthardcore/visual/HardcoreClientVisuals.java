package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.logging.Level;

/**
 * Toggles the client-side hardcore-rendering flag for a player. When set,
 * the client renders hardcore-style hearts and the F3 / Esc menus say
 * "Difficulty: Hardcore" instead of the world's actual difficulty.
 *
 * Implementation is reflective so the plugin still loads on Paper builds
 * that don't expose the {@code setHardcore} method. If the method isn't
 * found, this service is a no-op and logs a one-time warning.
 *
 * Note: {@code setHardcore} sends a respawn packet to the client. There
 * is no teleport - the player stays in place - but UI elements that key
 * off hardcore mode update immediately.
 */
public class HardcoreClientVisuals {

    private final HardcorePlugin plugin;
    private Method setHardcoreMethod;
    private boolean lookedUp = false;
    private boolean warned = false;

    public HardcoreClientVisuals(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    /** Find Player#setHardcore lazily; cache the lookup. */
    private boolean ensureLookup() {
        if (lookedUp) return setHardcoreMethod != null;
        lookedUp = true;
        try {
            setHardcoreMethod = Player.class.getMethod("setHardcore", boolean.class);
            plugin.getLogger().info("Player#setHardcore is available - hardcore hearts + F3 will work.");
            return true;
        } catch (NoSuchMethodException e) {
            plugin.getLogger().warning("Player#setHardcore not found in this Paper build. "
                    + "Hardcore hearts and F3 indicator will NOT change. "
                    + "Chat/TAB tag still works. Upgrade Paper to enable hearts.");
            return false;
        }
    }

    /**
     * Send the hardcore flag to the player's client. Idempotent and
     * tolerant of failure (logs once, then silently no-ops).
     */
    public void apply(Player p, boolean hardcore) {
        if (!ensureLookup()) return;
        try {
            setHardcoreMethod.invoke(p, hardcore);
        } catch (ReflectiveOperationException ex) {
            if (!warned) {
                plugin.getLogger().log(Level.WARNING,
                        "Player#setHardcore reflective call failed: " + ex.getMessage(), ex);
                warned = true;
            }
        }
    }
}
