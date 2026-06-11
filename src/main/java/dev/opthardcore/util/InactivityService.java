package dev.opthardcore.util;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Auto-abandons hardcore mode for players who haven't logged in for N days.
 *
 * Sweep is run async on a scheduled interval and once on plugin enable
 * (delayed so other systems finish loading). Affected players are recorded
 * to the memorial as ABANDONED (not killed) — same leaderboard slot,
 * different reason. Cooldown is intentionally NOT applied: an abandoner
 * who comes back can re-sign-up immediately, since they didn't die.
 *
 * Only the OfflinePlayer.getLastPlayed() timestamp is consulted — no extra
 * persistence required. Online players are always skipped.
 */
public class InactivityService {

    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final HardcorePlugin plugin;
    private final long thresholdDays;

    public InactivityService(HardcorePlugin plugin) {
        this.plugin = plugin;
        this.thresholdDays = Math.max(0L, plugin.getConfig().getLong("inactivity-days", 7L));
    }

    public long thresholdDays() { return thresholdDays; }

    public boolean enabled() { return thresholdDays > 0; }

    /**
     * Scan all active hardcore records and abandon any whose owner's
     * last-played timestamp is older than the threshold. Must run on the
     * main thread because we touch Bukkit data and trigger stats export.
     *
     * @return number of players abandoned.
     */
    @SuppressWarnings("deprecation")
    public int sweep() {
        if (!enabled()) return 0;
        long thresholdMs = thresholdDays * 24L * 3600_000L;
        long now = System.currentTimeMillis();
        long cutoff = now - thresholdMs;

        List<UUID> candidates = new ArrayList<>();
        for (Map.Entry<UUID, HardcoreData> e : plugin.dataStore().all().entrySet()) {
            if (e.getValue().isActive()) candidates.add(e.getKey());
        }

        int abandoned = 0;
        for (UUID id : candidates) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            if (op.isOnline()) continue;
            long lastPlayed = op.getLastPlayed();
            // getLastPlayed() returns 0 if Bukkit has no playerdata for them
            // (fresh UUID, or playerdata was wiped). Skip rather than punish.
            if (lastPlayed == 0L) continue;
            if (lastPlayed >= cutoff) continue;

            HardcoreData d = plugin.dataStore().get(id);
            if (d == null || !d.isActive()) continue;

            HardcoreTier tier = d.tier();
            int survived = d.survivedDays();
            String name = op.getName() != null ? op.getName() : id.toString();
            long inactiveMs = now - lastPlayed;
            long inactiveDays = inactiveMs / (24L * 3600_000L);

            plugin.memorialService().recordAbandoned(
                    id, name, tier, survived,
                    "inactive " + inactiveDays + "d (threshold " + thresholdDays + "d)"
            );

            // Custom deactivation: clear hardcore state but do NOT apply the
            // death cooldown — they abandoned, not died.
            d.setTier(null);
            d.customModifiers().clear();
            d.setEnteredAtMillis(0);
            // cooldown-until intentionally left at 0

            abandoned++;
            plugin.getLogger().info("[inactivity] abandoned " + name
                    + " (tier=" + tier + ", survived=" + survived + "d, last-seen="
                    + ISO.format(Instant.ofEpochMilli(lastPlayed)) + ")");

            // Optional ban on inactivity (off by default). For servers running
            // short seasons where slot-squatters need actual lockout.
            if (plugin.banService() != null) {
                plugin.banService().banForInactivity(id, name, inactiveDays);
            }
        }

        if (abandoned > 0) {
            plugin.dataStore().saveAsync();
            if (plugin.statsExporter() != null) plugin.statsExporter().exportNow();
        }
        return abandoned;
    }
}
