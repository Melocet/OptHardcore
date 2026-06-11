package dev.opthardcore.data;

/**
 * Three tiers a player can pick when entering hardcore. Each tier carries
 * a fixed bundle of penalties. Custom is special: penalties are stored on
 * the player's HardcoreData (custom-modifier set) instead of on the tier.
 */
public enum HardcoreTier {
    HARD,
    INSANE,
    CUSTOM;

    public static HardcoreTier fromString(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
