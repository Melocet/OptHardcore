package dev.opthardcore.gui;

import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * Marker holders for every hardcore GUI screen. The click listener checks
 * which subclass is open to dispatch the action.
 *
 * Each holder also stores the time it was opened so the listener can
 * reject "Next" clicks that fire before the configured read delay.
 */
public abstract class HardcoreGuiHolder implements InventoryHolder {
    private final long openedAtMillis = System.currentTimeMillis();
    private Inventory inv;

    public long openedAtMillis() { return openedAtMillis; }
    public void setInventory(Inventory inv) { this.inv = inv; }

    @Override
    public @NotNull Inventory getInventory() { return inv; }

    public static class InfoHolder extends HardcoreGuiHolder {
        public final int page; // 0, 1, 2
        public InfoHolder(int page) { this.page = page; }
    }

    public static class DifficultyHolder extends HardcoreGuiHolder {}

    public static class CustomHolder extends HardcoreGuiHolder {
        public boolean pvpEnabled = true;
        public final java.util.EnumSet<HardcoreData.Modifier> selected =
                java.util.EnumSet.noneOf(HardcoreData.Modifier.class);
    }

    public static class ConfirmHolder extends HardcoreGuiHolder {
        public final HardcoreTier tier;
        public final boolean pvpEnabled;
        public final java.util.EnumSet<HardcoreData.Modifier> customModifiers;

        public ConfirmHolder(HardcoreTier tier, boolean pvpEnabled,
                             java.util.EnumSet<HardcoreData.Modifier> customModifiers) {
            this.tier = tier;
            this.pvpEnabled = pvpEnabled;
            this.customModifiers = customModifiers;
        }
    }

    public static class StatusHolder extends HardcoreGuiHolder {}

    public static class DeathSummaryHolder extends HardcoreGuiHolder {
        public final HardcoreTier diedTier;
        public final int survivedDays;
        public DeathSummaryHolder(HardcoreTier diedTier, int survivedDays) {
            this.diedTier = diedTier;
            this.survivedDays = survivedDays;
        }
    }

    public static class CooldownHolder extends HardcoreGuiHolder {}
}
