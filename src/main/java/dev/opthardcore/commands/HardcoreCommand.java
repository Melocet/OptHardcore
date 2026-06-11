package dev.opthardcore.commands;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import dev.opthardcore.gui.CooldownGui;
import dev.opthardcore.gui.InfoGui;
import dev.opthardcore.gui.StatusGui;
import dev.opthardcore.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /hardcore                     - Open status panel if active, sign-up flow otherwise
 * /hardcore pvp <on|off>        - Toggle hardcore PvP for self
 *
 * The sign-up flow itself lives entirely in the GUI; this command only
 * enforces "are you on cooldown?" before opening the first info page.
 */
public class HardcoreCommand implements CommandExecutor {

    private final HardcorePlugin plugin;

    public HardcoreCommand(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use /hardcore.");
            return true;
        }

        // PvP toggle
        if (args.length >= 1 && args[0].equalsIgnoreCase("pvp")) {
            HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
            if (d == null || !d.isActive()) {
                Messages.sendError(p, "You're not in hardcore mode.");
                return true;
            }
            if (d.tier() != HardcoreTier.CUSTOM) {
                Messages.sendError(p, "PvP is locked &cON&c for your tier (HARD/INSANE). Only CUSTOM tier can toggle.");
                return true;
            }
            if (args.length < 2) {
                Messages.sendInfo(p, "PvP is currently " + (d.pvpEnabled() ? "&aON" : "&7OFF") + "&7. Use /hardcore pvp <on|off>");
                return true;
            }
            boolean on = args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("true");
            plugin.hardcoreManager().togglePvp(p, on);
            Messages.sendSuccess(p, "PvP for you is now " + (on ? "&aON" : "&7OFF") + "&a.");
            return true;
        }

        // Default: status if hardcore, sign-up GUI otherwise
        HardcoreData existing = plugin.hardcoreManager().get(p.getUniqueId());
        if (existing != null && existing.isActive()) {
            StatusGui.open(plugin, p, existing);
            return true;
        }

        // Cooldown check before opening sign-up
        long cd = plugin.hardcoreManager().cooldownRemainingMillis(p.getUniqueId());
        if (cd > 0) {
            CooldownGui.open(plugin, p, cd,
                    plugin.memorialService().lastDeathOf(p.getUniqueId()));
            return true;
        }

        InfoGui.open(plugin, p, 0);
        return true;
    }
}
