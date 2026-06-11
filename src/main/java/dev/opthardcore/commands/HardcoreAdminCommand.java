package dev.opthardcore.commands;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.util.MemorialService;
import dev.opthardcore.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Admin commands:
 *   /hardcoreadmin restore <player> [backup-name]   - restore latest or specific backup
 *   /hardcoreadmin top                              - leaderboard (alive + memorial top)
 *   /hardcoreadmin listbackups <player>             - list a player's snapshots
 *   /hardcoreadmin export                           - force-rewrite stats.json
 *   /hardcoreadmin reload                           - reload config
 */
public class HardcoreAdminCommand implements CommandExecutor, TabCompleter {

    private final HardcorePlugin plugin;

    public HardcoreAdminCommand(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "restore"     -> handleRestore(sender, args);
            case "top"         -> handleTop(sender);
            case "listbackups", "lb" -> handleListBackups(sender, args);
            case "export"      -> handleExport(sender);
            case "reload"      -> handleReload(sender);
            case "resetcooldown", "rc" -> handleResetCooldown(sender, args);
            case "wipeall"     -> handleWipeAll(sender, args);
            case "checkinactive", "ci" -> handleCheckInactive(sender);
            case "disqualify", "dq" -> handleDisqualify(sender, args);
            default            -> sendHelp(sender);
        }
        return true;
    }

    /* ------------------------ restore ------------------------ */

    private void handleRestore(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Messages.sendError(sender, "Usage: /hardcoreadmin restore <player> [backup-name]");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getUniqueId() == null) {
            Messages.sendError(sender, "Unknown player: " + args[1]);
            return;
        }

        List<File> backups = plugin.backupService().listBackups(target.getUniqueId());
        if (backups.isEmpty()) {
            Messages.sendError(sender, "No backups for " + args[1] + ".");
            return;
        }

        File pick;
        if (args.length >= 3) {
            String name = args[2];
            pick = backups.stream().filter(f -> f.getName().equals(name)).findFirst().orElse(null);
            if (pick == null) {
                Messages.sendError(sender, "Backup " + name + " not found. Use /hardcoreadmin listbackups " + args[1]);
                return;
            }
        } else {
            pick = backups.get(0); // newest
        }

        plugin.backupService().restore(target.getUniqueId(), pick);
        Messages.sendSuccess(sender, "Restored " + args[1] + " from snapshot " + pick.getName());
        plugin.statsExporter().exportNow();
    }

    /* ------------------------ top ------------------------ */

    private void handleTop(CommandSender sender) {
        // Active hardcore, longest-survived first
        List<HardcoreData> alive = new ArrayList<>();
        for (Map.Entry<UUID, HardcoreData> e : plugin.dataStore().all().entrySet()) {
            if (e.getValue().isActive()) alive.add(e.getValue());
        }
        alive.sort(Comparator.comparingInt(HardcoreData::survivedDays).reversed());

        Messages.sendPlain(sender, "&8&m─── &c&lHARDCORE ALIVE LEADERBOARD &8&m───");
        if (alive.isEmpty()) {
            Messages.sendPlain(sender, "&7  No active hardcore players.");
        } else {
            for (int i = 0; i < Math.min(10, alive.size()); i++) {
                HardcoreData d = alive.get(i);
                String name = nameOf(d.player());
                String tier = d.tier() == null ? "?" : d.tier().name();
                Messages.sendPlain(sender, "&7  " + (i + 1) + ". &c" + name
                        + " &7(" + tier + ") &f" + d.survivedDays() + "d alive");
            }
        }

        // Memorial
        List<MemorialService.Entry> memorial = plugin.memorialService().recent(10);
        Messages.sendPlain(sender, "&8&m─── &4&l☠ MEMORIAL ☠ &8&m───");
        if (memorial.isEmpty()) {
            Messages.sendPlain(sender, "&7  Nobody has fallen yet.");
        } else {
            for (int i = 0; i < memorial.size(); i++) {
                MemorialService.Entry m = memorial.get(i);
                Messages.sendPlain(sender, "&7  " + (i + 1) + ". &c" + m.name()
                        + " &7(" + m.tier() + ") &f" + m.survivedDays() + "d at " + m.x() + "," + m.z());
            }
        }
    }

    /* ------------------------ listbackups ------------------------ */

    private void handleListBackups(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Messages.sendError(sender, "Usage: /hardcoreadmin listbackups <player>");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getUniqueId() == null) {
            Messages.sendError(sender, "Unknown player: " + args[1]);
            return;
        }
        List<File> backups = plugin.backupService().listBackups(target.getUniqueId());
        if (backups.isEmpty()) {
            Messages.sendInfo(sender, "No backups for " + args[1] + ".");
            return;
        }
        Messages.sendPlain(sender, "&8&m─── &eBackups: " + args[1] + " &8&m───");
        for (int i = 0; i < backups.size(); i++) {
            File b = backups.get(i);
            String tag = (i == 0) ? " &a(latest)" : "";
            Messages.sendPlain(sender, "&7  " + b.getName() + tag);
        }
    }

    /* ------------------------ reset cooldown ------------------------ */

    private void handleResetCooldown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Messages.sendError(sender, "Usage: /hardcoreadmin resetcooldown <player>");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getUniqueId() == null) {
            Messages.sendError(sender, "Unknown player: " + args[1]);
            return;
        }
        HardcoreData d = plugin.dataStore().get(target.getUniqueId());
        if (d == null) {
            Messages.sendInfo(sender, args[1] + " has no hardcore record - nothing to reset.");
            return;
        }
        long was = d.cooldownUntilMillis();
        if (was == 0 || was <= System.currentTimeMillis()) {
            Messages.sendInfo(sender, args[1] + " is not on cooldown.");
            return;
        }
        d.setCooldownUntilMillis(0);
        plugin.dataStore().saveAsync();
        Messages.sendSuccess(sender, "Cleared hardcore cooldown for " + args[1]
                + " (was " + ((was - System.currentTimeMillis()) / 1000 / 60) + "m left).");
        plugin.statsExporter().exportNow();
    }

    /* ------------------------ export / reload ------------------------ */

    private void handleExport(CommandSender sender) {
        plugin.statsExporter().exportNow();
        Messages.sendSuccess(sender, "stats.json export queued.");
    }

    /* ------------------------ wipe all ------------------------ */

    private void handleWipeAll(CommandSender sender, String[] args) {
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            Messages.sendError(sender, "&c&lDESTRUCTIVE: clears active hardcore + memorial + stats.json.");
            Messages.sendError(sender, "Backup zip is taken first. Type &f/hardcoreadmin wipeall confirm&c to proceed.");
            return;
        }

        java.io.File dataDir = plugin.getDataFolder();
        long ts = System.currentTimeMillis();
        java.io.File backupDir = new java.io.File(dataDir, "wipe-backups/wipe-" + ts);
        backupDir.mkdirs();

        int copied = 0;
        for (String name : new String[]{"hardcore_players.yml", "memorial.yml", "stats.json"}) {
            java.io.File src = new java.io.File(dataDir, name);
            if (!src.exists()) continue;
            try {
                java.nio.file.Files.copy(src.toPath(),
                        new java.io.File(backupDir, name).toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                copied++;
            } catch (java.io.IOException ex) {
                Messages.sendError(sender, "Backup of " + name + " failed: " + ex.getMessage());
                return;
            }
        }

        // In-memory wipe of active records, then sync to disk
        plugin.dataStore().all().clear();
        plugin.dataStore().save();

        // Memorial: just delete the file (no in-memory cache to clear)
        java.io.File memFile = new java.io.File(dataDir, "memorial.yml");
        if (memFile.exists()) memFile.delete();

        // Re-export stats so the now-empty state propagates to the website
        plugin.statsExporter().exportNow();

        // Drop hardcore tags + max-hp from anyone currently online
        for (org.bukkit.entity.Player p : Bukkit.getOnlinePlayers()) {
            plugin.hardcoreManager().refreshVisuals(p);
        }

        Messages.sendSuccess(sender, "&aWipe complete. " + copied + " files backed up to &f"
                + backupDir.getName() + "&a.");
    }

    private void handleDisqualify(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Messages.sendError(sender, "Usage: /hardcoreadmin disqualify <player> [reason...]");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getUniqueId() == null) {
            Messages.sendError(sender, "Unknown player: " + args[1]);
            return;
        }
        HardcoreData d = plugin.dataStore().get(target.getUniqueId());
        if (d == null || !d.isActive()) {
            Messages.sendError(sender, args[1] + " is not currently in hardcore mode.");
            return;
        }
        String reason = args.length >= 3
                ? String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length))
                : "rule violation";

        var tier = d.tier();
        int survived = d.survivedDays();
        String name = target.getName() != null ? target.getName() : target.getUniqueId().toString();

        plugin.memorialService().recordAbandoned(
                target.getUniqueId(), name, tier, survived,
                "disqualified: " + reason
        );
        d.setTier(null);
        d.customModifiers().clear();
        d.setEnteredAtMillis(0);
        plugin.dataStore().saveAsync();
        plugin.statsExporter().exportNow();

        if (plugin.banService() != null) {
            plugin.banService().banForDisqualify(target.getUniqueId(), name, reason);
        }

        Messages.sendSuccess(sender, "&aDisqualified &f" + name
                + "&a — moved to memorial (" + reason + "). Ban backend: &f"
                + (plugin.banService() == null ? "n/a" : plugin.banService().activeBackendName()));
    }

    private void handleCheckInactive(CommandSender sender) {
        var svc = plugin.inactivityService();
        if (svc == null || !svc.enabled()) {
            Messages.sendError(sender, "Inactivity sweep is disabled (inactivity-days: 0).");
            return;
        }
        int n = svc.sweep();
        Messages.sendSuccess(sender, "Inactivity sweep done. &f" + n
                + " &aplayer(s) abandoned &7(threshold " + svc.thresholdDays() + "d).");
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadConfig();
        int refreshed = 0;
        for (Map.Entry<UUID, HardcoreData> e : plugin.dataStore().all().entrySet()) {
            if (e.getValue().isActive()) {
                plugin.luckPerms().refresh(e.getKey());
                refreshed++;
            }
        }
        plugin.nameTagService().applyAll();
        Messages.sendSuccess(sender, "config.yml reloaded &7(" + refreshed + " hardcore prefixes refreshed).");
    }

    /* ------------------------ help / utils ------------------------ */

    private void sendHelp(CommandSender sender) {
        Messages.sendPlain(sender, "&8&m─── &cHardcore Admin &8&m───");
        Messages.sendPlain(sender, "&7  /hardcoreadmin restore <player> [backup]");
        Messages.sendPlain(sender, "&7  /hardcoreadmin resetcooldown <player>");
        Messages.sendPlain(sender, "&7  /hardcoreadmin top");
        Messages.sendPlain(sender, "&7  /hardcoreadmin listbackups <player>");
        Messages.sendPlain(sender, "&7  /hardcoreadmin export");
        Messages.sendPlain(sender, "&7  /hardcoreadmin reload");
        Messages.sendPlain(sender, "&7  /hardcoreadmin checkinactive &7(force inactivity sweep)");
        Messages.sendPlain(sender, "&7  /hardcoreadmin disqualify <player> [reason]");
        Messages.sendPlain(sender, "&7  /hardcoreadmin wipeall confirm &c(destructive)");
    }

    private static String nameOf(UUID id) {
        @SuppressWarnings("deprecation")
        OfflinePlayer o = Bukkit.getOfflinePlayer(id);
        String n = o.getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("restore", "resetcooldown", "top", "listbackups", "export", "reload", "checkinactive", "disqualify", "wipeall");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("wipeall")) {
            return List.of("confirm");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("restore")
                || args[0].equalsIgnoreCase("listbackups")
                || args[0].equalsIgnoreCase("lb")
                || args[0].equalsIgnoreCase("resetcooldown")
                || args[0].equalsIgnoreCase("rc")
                || args[0].equalsIgnoreCase("disqualify")
                || args[0].equalsIgnoreCase("dq"))) {
            // Suggest hardcore players (alive + memorial)
            List<String> names = new ArrayList<>();
            for (UUID id : plugin.dataStore().all().keySet()) {
                String n = nameOf(id);
                names.add(n);
            }
            return names;
        }
        return List.of();
    }
}
