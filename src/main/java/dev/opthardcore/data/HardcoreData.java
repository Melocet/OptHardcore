package dev.opthardcore.data;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Per-player record. Persists in hardcore_players.yml. Created on opt-in,
 * deleted (or marked dead-cooldown) on death.
 */
public class HardcoreData {

    /**
     * Custom-tier modifiers a player can mix-and-match. Each is independent
     * of tier; HARD/INSANE bake their own modifier sets in the wipe and
     * tier-enforcement services.
     */
    public enum Modifier {
        NPC_MARKUP_20,
        NPC_MARKUP_120,
        CHEST_2_SLOT,
        CHEST_DISABLED,
        PETS_DISABLED
    }

    private final UUID player;
    private HardcoreTier tier;
    private long enteredAtMillis;
    private boolean pvpEnabled;
    private final Set<Modifier> customModifiers = EnumSet.noneOf(Modifier.class);
    /** Re-entry block: if set, player cannot /hardcore enable until this timestamp. */
    private long cooldownUntilMillis;

    public HardcoreData(UUID player) {
        this.player = player;
    }

    public UUID player() { return player; }

    public HardcoreTier tier() { return tier; }
    public void setTier(HardcoreTier t) { this.tier = t; }

    public long enteredAtMillis() { return enteredAtMillis; }
    public void setEnteredAtMillis(long v) { this.enteredAtMillis = v; }

    public boolean pvpEnabled() { return pvpEnabled; }
    public void setPvpEnabled(boolean v) { this.pvpEnabled = v; }

    public Set<Modifier> customModifiers() { return customModifiers; }

    public long cooldownUntilMillis() { return cooldownUntilMillis; }
    public void setCooldownUntilMillis(long v) { this.cooldownUntilMillis = v; }

    /** True when tier != null and not in cooldown - i.e. the player IS hardcore right now. */
    public boolean isActive() {
        return tier != null;
    }

    /** Days survived (whole days), since entering hardcore. */
    public int survivedDays() {
        if (enteredAtMillis == 0) return 0;
        long now = System.currentTimeMillis();
        return (int) ((now - enteredAtMillis) / (24L * 3600_000L));
    }
}
