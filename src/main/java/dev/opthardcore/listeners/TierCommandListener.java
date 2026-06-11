package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Set;
import java.util.UUID;

/**
 * Cancels commands that the player's hardcore tier disables:
 *   - /chest (and aliases) when chest-slots == 0
 *   - /pets, /horse, /camel, /skh (and aliases) when pets-disabled
 *
 * Slot limit > 0 (e.g. HARD tier's 2-slot chest) is enforced inside the
 * inventory by {@link TierInventoryListener}, not here.
 */
public class TierCommandListener implements Listener {

    private static final Set<String> CHEST_CMDS =
            Set.of("/chest", "/pchest", "/vault", "/pv");
    private static final Set<String> PET_CMDS =
            Set.of("/pets", "/horse", "/camel", "/skeletonhorse", "/skellyhorse", "/skh");

    private final HardcorePlugin plugin;

    public TierCommandListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();

        if (!plugin.hardcoreManager().isHardcore(p)) return;

        String cmd = e.getMessage().toLowerCase().split(" ", 2)[0];

        if (CHEST_CMDS.contains(cmd) && plugin.tierEnforcement().isChestDisabled(id)) {
            e.setCancelled(true);
            Messages.sendError(p, "Your hardcore tier doesn't allow /chest.");
            return;
        }

        if (PET_CMDS.contains(cmd) && plugin.tierEnforcement().arePetsDisabled(id)) {
            e.setCancelled(true);
            Messages.sendError(p, "Your hardcore tier doesn't allow pets.");
        }
    }
}
