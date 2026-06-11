package dev.opthardcore.util;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Single place where the server-wide hardcore-death broadcast is rendered.
 * Format and toggle live in config.yml.
 */
public class BroadcastService {

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private final HardcorePlugin plugin;

    public BroadcastService(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    public void announceDeath(Player p, int survivedDays) {
        if (!plugin.getConfig().getBoolean("death-broadcast.enabled", true)) return;

        String fmt = plugin.getConfig().getString("death-broadcast.format",
                "&c☠ &lHARDCORE %player%&c has fallen at %x%, %z% &7(survived %days% days)");

        int x = 0, z = 0;
        if (p.getLocation() != null) {
            x = p.getLocation().getBlockX();
            z = p.getLocation().getBlockZ();
        }
        String rendered = fmt
                .replace("%player%", p.getName())
                .replace("%x%", Integer.toString(x))
                .replace("%z%", Integer.toString(z))
                .replace("%days%", Integer.toString(survivedDays));

        Component msg = LEGACY.deserialize(rendered);
        Bukkit.getServer().broadcast(msg);
    }
}
