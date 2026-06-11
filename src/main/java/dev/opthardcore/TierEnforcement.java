package dev.opthardcore;

import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Pure query helper that translates a player's tier + custom modifiers into
 * concrete enforcement decisions: NPC markup percent, chest slot count,
 * pets allowed flag, etc.
 *
 * Listeners and external plugins (e.g. MelocetServerShop) consult this
 * class to decide whether to allow / modify an action.
 *
 * Returning sane defaults for non-hardcore players means callers don't
 * need to null-check; just always go through this helper.
 */
public class TierEnforcement {

    private final HardcorePlugin plugin;

    public TierEnforcement(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    /** Multiplier added to NPC buy prices (e.g. 0.20 = +20%). 0 if not hardcore. */
    public double npcBuyMarkupFraction(UUID playerId) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return 0.0;
        return switch (d.tier()) {
            case HARD -> plugin.getConfig().getInt("tiers.hard.npc-buy-markup-percent", 20) / 100.0;
            case INSANE -> plugin.getConfig().getInt("tiers.insane.npc-buy-markup-percent", 120) / 100.0;
            case CUSTOM -> {
                if (d.customModifiers().contains(HardcoreData.Modifier.NPC_MARKUP_120)) yield 1.20;
                if (d.customModifiers().contains(HardcoreData.Modifier.NPC_MARKUP_20)) yield 0.20;
                yield 0.0;
            }
        };
    }

    public double npcBuyMarkupFraction(Player p) { return npcBuyMarkupFraction(p.getUniqueId()); }

    /** Number of slots the personal /chest is limited to. -1 means unlimited (default). */
    public int chestSlotsLimit(UUID playerId) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return -1;
        return switch (d.tier()) {
            case HARD -> plugin.getConfig().getInt("tiers.hard.chest-slots", 2);
            case INSANE -> plugin.getConfig().getInt("tiers.insane.chest-slots", 0);
            case CUSTOM -> {
                if (d.customModifiers().contains(HardcoreData.Modifier.CHEST_DISABLED)) yield 0;
                if (d.customModifiers().contains(HardcoreData.Modifier.CHEST_2_SLOT)) yield 2;
                yield -1;
            }
        };
    }

    /** True if the personal /chest is disabled entirely for this player. */
    public boolean isChestDisabled(UUID playerId) {
        return chestSlotsLimit(playerId) == 0;
    }

    /** True if the player can't open the pet shop or summon pets. */
    public boolean arePetsDisabled(UUID playerId) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return false;
        return switch (d.tier()) {
            case HARD -> plugin.getConfig().getBoolean("tiers.hard.pets-disabled", true);
            case INSANE -> plugin.getConfig().getBoolean("tiers.insane.pets-disabled", true);
            case CUSTOM -> d.customModifiers().contains(HardcoreData.Modifier.PETS_DISABLED);
        };
    }

    /** True if the player can engage in PvP at the moment (their toggle is on). */
    public boolean canPvp(UUID playerId) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return true;
        return d.pvpEnabled();
    }

    /** Hunger drain multiplier (1.0 = vanilla). 1.0 if not hardcore. */
    public double hungerMult(UUID playerId) {
        return tierDouble(playerId, "hunger-mult", 1.0);
    }

    /** Mob-damage multiplier applied to incoming hits (1.0 = vanilla). */
    public double mobDamageMult(UUID playerId) {
        return tierDouble(playerId, "mob-damage-mult", 1.0);
    }

    /** True if natural regen (saturation healing) should be disabled. */
    public boolean noNaturalRegen(UUID playerId) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return false;
        return switch (d.tier()) {
            case HARD   -> plugin.getConfig().getBoolean("tiers.hard.no-natural-regen", false);
            case INSANE -> plugin.getConfig().getBoolean("tiers.insane.no-natural-regen", true);
            case CUSTOM -> false;
        };
    }

    /** Max HP for this player (default 20 = 10 hearts). */
    public double maxHp(UUID playerId) {
        return tierDouble(playerId, "max-hp", 20.0);
    }

    private double tierDouble(UUID playerId, String key, double fallback) {
        HardcoreData d = plugin.hardcoreManager().get(playerId);
        if (d == null || !d.isActive()) return fallback;
        return switch (d.tier()) {
            case HARD   -> plugin.getConfig().getDouble("tiers.hard." + key, fallback);
            case INSANE -> plugin.getConfig().getDouble("tiers.insane." + key, fallback);
            case CUSTOM -> fallback;
        };
    }
}
