package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * PlaceholderAPI expansion. TAB plugin (and any chat formatter) can use:
 *
 *   %hardcore_status%       - "[HARDCORE]" colored prefix or empty if not HC
 *   %hardcore_tier%         - "HARD" / "INSANE" / "CUSTOM" / ""
 *   %hardcore_days%         - days survived (0 if not HC)
 *   %hardcore_pvp%          - "ON" / "OFF" / ""
 *   %hardcore_active%       - "true" / "false"
 */
public class HardcorePlaceholders extends PlaceholderExpansion {

    private final HardcorePlugin plugin;

    public HardcorePlaceholders(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override public @NotNull String getIdentifier() { return "hardcore"; }
    @Override public @NotNull String getAuthor()     { return "Melocet"; }
    @Override public @NotNull String getVersion()    { return plugin.getDescription().getVersion(); }
    @Override public boolean persist()               { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        HardcoreData d = plugin.hardcoreManager().get(player.getUniqueId());
        boolean active = d != null && d.isActive();

        return switch (params.toLowerCase()) {
            case "status" -> active ? plugin.nameTagService().renderPrefixLegacy(d) + " " : "";
            case "tier"   -> active ? d.tier().name() : "";
            case "days"   -> active ? Integer.toString(d.survivedDays()) : "0";
            case "pvp"    -> active ? (d.pvpEnabled() ? "ON" : "OFF") : "";
            case "active" -> Boolean.toString(active);
            default       -> null;
        };
    }
}
