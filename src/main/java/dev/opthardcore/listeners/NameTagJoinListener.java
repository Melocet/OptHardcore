package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * displayName() and playerListName() reset per session, so re-apply on
 * every join. Slight delay (5 ticks) so other plugins (TAB, EssentialsX)
 * finish their join handlers first.
 */
public class NameTagJoinListener implements Listener {

    private final HardcorePlugin plugin;

    public NameTagJoinListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin,
                () -> plugin.hardcoreManager().refreshVisuals(e.getPlayer()), 5L);
    }
}
