package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import dev.opthardcore.gui.DeathSummaryGui;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hardcore death flow:
 *   1. PlayerDeathEvent (HIGHEST). We snapshot everything via BackupService.
 *   2. We schedule wipe + deactivate for the next tick (so vanilla drops settle).
 *   3. We force-respawn the player after ~1.5s so they don't sit on the
 *      hardcore death screen (which has no respawn button when our hearts
 *      injection is active).
 *   4. PlayerRespawnEvent: we relocate respawn to the world spawn and open
 *      the DeathSummaryGui that explains exactly what happened.
 *
 * Hook handover between PlayerDeathEvent and PlayerRespawnEvent uses a
 * pending-deaths map so the respawn handler knows the surviving days/tier
 * after the player record has already been wiped.
 */
public class DeathListener implements Listener {

    public record PendingDeath(int survivedDays, HardcoreTier tier) {}
    private static final Map<UUID, PendingDeath> PENDING = new ConcurrentHashMap<>();

    private final HardcorePlugin plugin;

    public DeathListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
        if (d == null || !d.isActive()) return;

        int survived = d.survivedDays();
        HardcoreTier diedTier = d.tier();

        plugin.backupService().takeSnapshot(p, "death");
        plugin.memorialService().record(p, diedTier, survived);

        PENDING.put(p.getUniqueId(), new PendingDeath(survived, diedTier));

        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.backupService().wipe(p);
            plugin.hardcoreManager().deactivateAfterDeath(p.getUniqueId());
            plugin.broadcastService().announceDeath(p, survived);
            plugin.hardcoreManager().refreshVisuals(p);
            plugin.statsExporter().exportNow();
            // Optional post-death ban — gated by bans.on-death.enabled.
            // Tier passes through so the backend can pick a per-tier duration.
            if (plugin.banService() != null) {
                plugin.banService().banForDeath(p.getUniqueId(), p.getName(), diedTier);
            }
        });

        // Force-respawn after ~1.5s: with hearts injection, the death screen
        // has no respawn button, so we have to push them off it ourselves.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.isDead()) {
                try {
                    p.spigot().respawn();
                } catch (Throwable t) {
                    plugin.getLogger().warning("[death] forced respawn failed for "
                            + p.getName() + ": " + t.getMessage());
                }
            }
        }, 30L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        PendingDeath pd = PENDING.remove(e.getPlayer().getUniqueId());
        if (pd == null) return;

        // Do NOT override the respawn location. MelocetSpawn (bed→personal)
        // and MelocetDeathManager (bedless fallback) already handle this
        // correctly. Our only job is to open the death summary GUI 10 ticks
        // after respawn, regardless of where the other plugins land them.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player p = e.getPlayer();
            if (!p.isOnline()) return;
            DeathSummaryGui.open(plugin, p, pd.tier(), pd.survivedDays());
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        PENDING.remove(e.getPlayer().getUniqueId());
    }

}
