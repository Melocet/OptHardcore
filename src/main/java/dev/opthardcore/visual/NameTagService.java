package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Updates {@link Player#displayName()} and {@link Player#playerListName()}
 * for hardcore players so EssentialsXChat (and any other plugin reading the
 * display name) shows the HARDCORE tag automatically.
 *
 * Apply on:
 *   - Opt-in (HardcoreManager.activate)
 *   - Opt-out / death (HardcoreManager.deactivateAfterDeath)
 *   - PlayerJoinEvent (re-apply because displayName resets per session)
 *
 * For TAB plugin integration, see {@code HardcorePlaceholders} - TAB
 * configs use %hardcore_status% to inject the prefix wherever they like.
 */
public class NameTagService {

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private final HardcorePlugin plugin;

    public NameTagService(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    public void apply(Player p) {
        HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
        if (d == null || !d.isActive()) {
            // Reset to plain name if previously decorated.
            Component plain = Component.text(p.getName());
            p.displayName(plain);
            p.playerListName(plain);
            return;
        }
        Component prefix = renderPrefix(d);
        Component decorated = prefix.append(Component.text(" "))
                .append(Component.text(p.getName()));
        p.displayName(decorated);
        p.playerListName(decorated);
    }

    /** Render just the prefix (no player name) - used by the placeholder. */
    public Component renderPrefix(HardcoreData d) {
        String style = d.tier() == HardcoreTier.INSANE
                ? plugin.getConfig().getString("tiers.insane.badge-color", "&4&l")
                : plugin.getConfig().getString("tiers.hard.badge-color", "&c");
        String text = d.tier() == HardcoreTier.INSANE
                ? plugin.getConfig().getString("tiers.insane.badge-text", "☠ HARDCORE ☠")
                : plugin.getConfig().getString("tiers.hard.badge-text", "HARDCORE");
        String suffix = survivalSuffix(d.survivedDays());
        return LEGACY.deserialize("&8[" + style + text + suffix + "&8]");
    }

    /** Plain-text version (for placeholder fallback). */
    public String renderPrefixLegacy(HardcoreData d) {
        String style = d.tier() == HardcoreTier.INSANE
                ? plugin.getConfig().getString("tiers.insane.badge-color", "&4&l")
                : plugin.getConfig().getString("tiers.hard.badge-color", "&c");
        String text = d.tier() == HardcoreTier.INSANE
                ? plugin.getConfig().getString("tiers.insane.badge-text", "☠ HARDCORE ☠")
                : plugin.getConfig().getString("tiers.hard.badge-text", "HARDCORE");
        String suffix = survivalSuffix(d.survivedDays());
        return "&8[" + style + text + suffix + "&8]";
    }

    private String survivalSuffix(int days) {
        var list = plugin.getConfig().getMapList("badges");
        String best = "";
        int bestDays = -1;
        for (Object obj : list) {
            if (!(obj instanceof java.util.Map<?, ?> m)) continue;
            Object dObj = m.get("days");
            Object sObj = m.get("suffix");
            if (!(dObj instanceof Number n) || !(sObj instanceof String s)) continue;
            int threshold = n.intValue();
            if (days >= threshold && threshold > bestDays) {
                best = s;
                bestDays = threshold;
            }
        }
        return best;
    }

    /** Re-apply for every online player (called on plugin enable / config reload). */
    public void applyAll() {
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }
}
