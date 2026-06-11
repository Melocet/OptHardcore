package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.PrefixNode;
import org.bukkit.Bukkit;

import java.util.UUID;

/**
 * Adds / removes a high-priority LuckPerms prefix node on hardcore players.
 * Chat (EssentialsXChat reading {PREFIX}) and TAB plugin both honour
 * LuckPerms prefixes automatically, so this single integration covers
 * both surfaces with no per-plugin config changes.
 *
 * Identification of "our" prefix node is by priority: we use a deliberately
 * unusual value ({@link #PRIORITY}) so collisions with other plugins are
 * unlikely. On removal we drop any prefix nodes with that priority.
 *
 * Soft-depend: if LuckPerms isn't loaded, every method is a no-op and the
 * service logs a single warning at lookup time.
 */
public class LuckPermsIntegration {

    /** Distinctive priority used to find our own prefix node on removal. */
    public static final int PRIORITY = 9876;

    private final HardcorePlugin plugin;
    private LuckPerms api;
    private boolean lookedUp = false;

    public LuckPermsIntegration(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    private boolean ensureApi() {
        if (lookedUp) return api != null;
        lookedUp = true;
        if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            plugin.getLogger().warning("LuckPerms not found - hardcore chat/TAB prefix will not be applied. "
                    + "Install LuckPerms to enable.");
            return false;
        }
        try {
            api = LuckPermsProvider.get();
            plugin.getLogger().info("LuckPerms hooked - hardcore prefix will sync to chat + TAB.");
            return true;
        } catch (IllegalStateException ex) {
            plugin.getLogger().warning("LuckPerms is loaded but not yet ready: " + ex.getMessage());
            return false;
        }
    }

    /** Add or update the hardcore prefix node for this player. */
    public void applyPrefix(UUID playerId, HardcoreData data) {
        if (!ensureApi()) return;
        api.getUserManager().modifyUser(playerId, user -> {
            removeOurNodes(user);
            // No trailing space - LP's meta-formatting middle-spacer handles
            // separation between stacked prefixes (HC + VIP/etc.).
            String prefixText = plugin.nameTagService().renderPrefixLegacy(data);
            Node node = PrefixNode.builder(prefixText, PRIORITY).build();
            user.data().add(node);
        });
    }

    /** Remove our prefix node (called on death / opt-out). */
    public void removePrefix(UUID playerId) {
        if (!ensureApi()) return;
        api.getUserManager().modifyUser(playerId, this::removeOurNodes);
    }

    private void removeOurNodes(net.luckperms.api.model.user.User user) {
        user.data().clear(node -> node instanceof PrefixNode pn && pn.getPriority() == PRIORITY);
    }

    /** Apply or remove based on current state. Single entry-point for refresh. */
    public void refresh(UUID playerId) {
        HardcoreData d = plugin.dataStore().get(playerId);
        if (d != null && d.isActive()) applyPrefix(playerId, d);
        else removePrefix(playerId);
    }
}
