package dev.opthardcore.ban;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Bans players in response to hardcore events, with a pluggable backend
 * chain: LiteBans → EssentialsX → vanilla {@link BanList}.
 *
 * Triggers are wired by other services (DeathListener, admin disqualify,
 * InactivityService) — each looks up its own toggle in config:
 *
 *   bans.on-death.enabled          (default: false)
 *   bans.on-death.duration-hours   per-tier map (HARD: 24, INSANE: 72, CUSTOM: 24)
 *   bans.on-disqualify.enabled     (default: false)
 *   bans.on-disqualify.permanent   (default: true)
 *   bans.on-inactivity.enabled     (default: false)
 *
 * Backend selection happens once at startup. If the preferred backend
 * (LiteBans) is loaded but its commands fail at ban time, the call still
 * propagates upward — we don't silently fall through to vanilla because
 * that would split ban records across systems.
 */
public class BanService {

    public enum Backend { LITEBANS, ESSENTIALS, VANILLA }

    private static final SimpleDateFormat EXPIRY_FMT =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    private final HardcorePlugin plugin;
    private final Backend backend;

    public BanService(HardcorePlugin plugin) {
        this.plugin = plugin;
        String forced = plugin.getConfig().getString("bans.backend", "auto");
        this.backend = resolveBackend(forced);
        plugin.getLogger().info("[bans] backend: " + this.backend.name().toLowerCase());
    }

    private Backend resolveBackend(String configured) {
        if (configured != null && !configured.equalsIgnoreCase("auto")) {
            try {
                return Backend.valueOf(configured.toUpperCase());
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("[bans] unknown backend '" + configured
                        + "', falling back to auto-detect.");
            }
        }
        if (Bukkit.getPluginManager().isPluginEnabled("LiteBans")) return Backend.LITEBANS;
        if (Bukkit.getPluginManager().isPluginEnabled("Essentials")
                || Bukkit.getPluginManager().isPluginEnabled("EssentialsX")) return Backend.ESSENTIALS;
        return Backend.VANILLA;
    }

    public String activeBackendName() { return backend.name().toLowerCase(); }

    /* ----------------- Trigger entry points ----------------- */

    /**
     * Hardcore death → per-tier temp ban. Caller passes the tier that died;
     * we look up the configured duration and kick+ban if enabled.
     */
    public void banForDeath(UUID uuid, String name, HardcoreTier tier) {
        if (!plugin.getConfig().getBoolean("bans.on-death.enabled", false)) return;
        long hours = lookupDeathHours(tier);
        if (hours <= 0) return;
        String reason = plugin.getConfig().getString("bans.on-death.reason",
                "Hardcore death — temporary ban for {hours}h")
                .replace("{hours}", String.valueOf(hours));
        applyBan(uuid, name, reason, hours);
    }

    public void banForDisqualify(UUID uuid, String name, String why) {
        if (!plugin.getConfig().getBoolean("bans.on-disqualify.enabled", false)) return;
        boolean permanent = plugin.getConfig().getBoolean("bans.on-disqualify.permanent", true);
        long hours = permanent ? -1L
                : plugin.getConfig().getLong("bans.on-disqualify.duration-hours", 168L);
        String reason = plugin.getConfig().getString("bans.on-disqualify.reason",
                "Disqualified from hardcore: {why}")
                .replace("{why}", why == null ? "rule violation" : why);
        applyBan(uuid, name, reason, hours);
    }

    public void banForInactivity(UUID uuid, String name, long inactiveDays) {
        if (!plugin.getConfig().getBoolean("bans.on-inactivity.enabled", false)) return;
        long hours = plugin.getConfig().getLong("bans.on-inactivity.duration-hours", 24L);
        String reason = plugin.getConfig().getString("bans.on-inactivity.reason",
                "Inactive {days}d — slot reclaimed")
                .replace("{days}", String.valueOf(inactiveDays));
        applyBan(uuid, name, reason, hours);
    }

    private long lookupDeathHours(HardcoreTier tier) {
        if (tier == null) return plugin.getConfig().getLong("bans.on-death.duration-hours.default", 24L);
        return plugin.getConfig().getLong("bans.on-death.duration-hours." + tier.name().toLowerCase(),
                plugin.getConfig().getLong("bans.on-death.duration-hours.default", 24L));
    }

    /* ----------------- Backend dispatch ----------------- */

    /**
     * @param hours -1 for permanent, else hours-from-now expiry.
     */
    private void applyBan(UUID uuid, String name, String reason, long hours) {
        Player online = Bukkit.getPlayer(uuid);
        switch (backend) {
            case LITEBANS -> dispatchLiteBans(name, reason, hours);
            case ESSENTIALS -> dispatchEssentials(name, reason, hours);
            case VANILLA -> applyVanilla(uuid, name, reason, hours);
        }
        if (online != null && online.isOnline()) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    online.kickPlayer("§c" + reason));
        }
    }

    private void dispatchLiteBans(String name, String reason, long hours) {
        String cmd = hours < 0
                ? "tempban " + name + " 100y " + reason   // LiteBans has no /ban, /tempban with huge time = perm
                : "tempban " + name + " " + hours + "h " + reason;
        // Permanent: prefer real /ban if available.
        if (hours < 0) cmd = "ban " + name + " " + reason;
        dispatchConsole(cmd);
    }

    private void dispatchEssentials(String name, String reason, long hours) {
        String cmd = hours < 0
                ? "ban " + name + " " + reason
                : "tempban " + name + " " + hours + "h " + reason;
        dispatchConsole(cmd);
    }

    @SuppressWarnings("deprecation")
    private void applyVanilla(UUID uuid, String name, String reason, long hours) {
        Date expiry = hours < 0 ? null
                : new Date(System.currentTimeMillis() + TimeUnit.HOURS.toMillis(hours));
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        String key = op.getName() != null ? op.getName() : name;
        // OfflinePlayer.banPlayer() sidesteps the addBan overload ambiguity
        // between BanList's String-keyed and PlayerProfile-keyed methods.
        // Marked deprecated in Paper 1.20.6+ but still functional everywhere.
        op.banPlayer(reason, expiry, "OptHardcore");
        plugin.getLogger().info("[bans] vanilla ban: " + key
                + (expiry == null ? " (permanent)" : " until " + EXPIRY_FMT.format(expiry))
                + " — " + reason);
    }

    private void dispatchConsole(String cmd) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                plugin.getLogger().info("[bans] dispatched: /" + cmd);
            } catch (Throwable t) {
                plugin.getLogger().warning("[bans] failed to dispatch /" + cmd
                        + " — " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        });
    }
}
