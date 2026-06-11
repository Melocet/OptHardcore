package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.util.Messages;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Blocks teleport-like commands in dimensions where the user shouldn't be
 * able to bail out instantly (nether, end). Hardcore-style design choice:
 * if you went in, you walk back out.
 *
 * Configurable in config.yml under {@code world-restrictions}:
 * <pre>
 * world-restrictions:
 *   worlds: [world_nether, world_the_end]
 *   blocked-commands: [spawn, warp, tpa, home, sethome]
 *   bypass-permission: hardcore.world-restrictions.bypass
 * </pre>
 */
public final class WorldCommandBlocker implements Listener {

    private final HardcorePlugin plugin;
    private Set<String> blockedWorlds;
    private Set<String> blockedCommands;
    private String bypassPermission;

    public WorldCommandBlocker(HardcorePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        List<String> worlds = plugin.getConfig().getStringList("world-restrictions.worlds");
        if (worlds == null || worlds.isEmpty()) {
            worlds = List.of("world_nether", "world_the_end");
        }
        List<String> cmds = plugin.getConfig().getStringList("world-restrictions.blocked-commands");
        if (cmds == null || cmds.isEmpty()) {
            cmds = List.of("spawn", "warp", "tpa", "tpaccept", "tpdeny", "tpahere", "home", "sethome");
        }
        Set<String> wset = new HashSet<>();
        for (String w : worlds) wset.add(w.toLowerCase(Locale.ROOT));
        this.blockedWorlds = wset;

        Set<String> cset = new HashSet<>();
        for (String c : cmds) cset.add(c.toLowerCase(Locale.ROOT));
        this.blockedCommands = cset;

        this.bypassPermission = plugin.getConfig().getString(
                "world-restrictions.bypass-permission",
                "hardcore.world-restrictions.bypass");
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        org.bukkit.entity.Player p = e.getPlayer();
        if (bypassPermission != null && !bypassPermission.isEmpty()
                && p.hasPermission(bypassPermission)) return;

        String worldName = p.getWorld().getName().toLowerCase(Locale.ROOT);
        if (!blockedWorlds.contains(worldName)) return;

        String raw = e.getMessage();
        if (raw.length() < 2 || raw.charAt(0) != '/') return;
        // Strip the leading '/' and any args, lowercase, strip plugin prefix.
        String body = raw.substring(1);
        int space = body.indexOf(' ');
        String head = (space > 0 ? body.substring(0, space) : body)
                .toLowerCase(Locale.ROOT);
        int colon = head.indexOf(':');
        if (colon > 0) head = head.substring(colon + 1);

        if (!blockedCommands.contains(head)) return;

        e.setCancelled(true);
        Messages.sendError(p, "You can't use /" + head + " here. Walk back out.");
    }
}
