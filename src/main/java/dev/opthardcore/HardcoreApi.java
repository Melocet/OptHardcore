package dev.opthardcore;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Public API for other plugins. Reflection-friendly: every method takes
 * primitives or {@code java.util.UUID} / {@code Player} so callers can
 * grab the API via {@code plugin.getClass().getMethod("hardcoreApi")}
 * without importing internal classes.
 *
 * Other Melocet plugins (e.g. MelocetServerShop) consult this for:
 *   - {@link #isHardcore(Player)}      gate UI / behaviors
 *   - {@link #npcBuyMarkupFraction}    apply NPC trade penalty
 *   - {@link #canPvp(UUID)}            check PvP toggle state
 */
public class HardcoreApi {

    private final HardcorePlugin plugin;

    HardcoreApi(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isHardcore(UUID playerId) {
        return plugin.hardcoreManager().isHardcore(playerId);
    }

    public boolean isHardcore(Player p) {
        return plugin.hardcoreManager().isHardcore(p);
    }

    /**
     * Multiplier (additive fraction) that should be added to NPC buy prices.
     * 0.0 means "no markup, charge normal price". 0.20 means "+20%".
     * Always 0.0 for non-hardcore players.
     */
    public double npcBuyMarkupFraction(UUID playerId) {
        return plugin.tierEnforcement().npcBuyMarkupFraction(playerId);
    }

    public double npcBuyMarkupFraction(Player p) {
        return npcBuyMarkupFraction(p.getUniqueId());
    }

    public boolean canPvp(UUID playerId) {
        return plugin.tierEnforcement().canPvp(playerId);
    }

    /** Number of slots a hardcore player's personal /chest is limited to.
     *  Returns -1 for unlimited (default), 0 for fully disabled. */
    public int chestSlotsLimit(UUID playerId) {
        return plugin.tierEnforcement().chestSlotsLimit(playerId);
    }

    public boolean arePetsDisabled(UUID playerId) {
        return plugin.tierEnforcement().arePetsDisabled(playerId);
    }
}
