package dev.opthardcore;

import dev.opthardcore.data.DataStore;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Public facade for hardcore opt-in / opt-out / status. All listeners,
 * commands and GUIs go through here so persistence and visual updates
 * happen in one place.
 *
 * Visual updates are NOT yet wired in Phase 1 (no name tags / setHardcore
 * packet) - those land in Phase 4. Phase 1 only covers persistence.
 */
public class HardcoreManager {

    private final HardcorePlugin plugin;
    private final DataStore store;

    public HardcoreManager(HardcorePlugin plugin, DataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public DataStore store() { return store; }

    public boolean isHardcore(UUID id) {
        HardcoreData d = store.get(id);
        return d != null && d.isActive();
    }

    public boolean isHardcore(Player p) {
        return isHardcore(p.getUniqueId());
    }

    public HardcoreData get(UUID id) {
        return store.get(id);
    }

    /**
     * Returns 0 if the player can sign up right now, otherwise the number of
     * milliseconds left on their post-death cooldown.
     */
    public long cooldownRemainingMillis(UUID id) {
        HardcoreData d = store.get(id);
        if (d == null) return 0;
        long until = d.cooldownUntilMillis();
        if (until == 0) return 0;
        long left = until - System.currentTimeMillis();
        return left > 0 ? left : 0;
    }

    /**
     * Activate hardcore for the player using a tier preset. The player must
     * not already be hardcore and must not be in cooldown - those checks are
     * the caller's responsibility (the GUI gates them).
     */
    public void activate(Player p, HardcoreTier tier, boolean pvpEnabled) {
        HardcoreData d = store.getOrCreate(p.getUniqueId());
        d.setTier(tier);
        d.setEnteredAtMillis(System.currentTimeMillis());
        d.setPvpEnabled(pvpEnabled);
        // Custom-mod set is preserved if tier == CUSTOM, cleared otherwise.
        if (tier != HardcoreTier.CUSTOM) {
            d.customModifiers().clear();
        }
        store.saveAsync();
        triggerExport();
    }

    /** Toggle PvP setting on a hardcore player. No-op if not hardcore. */
    public boolean togglePvp(Player p, boolean enable) {
        HardcoreData d = store.get(p.getUniqueId());
        if (d == null || !d.isActive()) return false;
        d.setPvpEnabled(enable);
        store.saveAsync();
        triggerExport();
        return true;
    }

    /**
     * Wipe hardcore status from the player (they died). Keeps the record so
     * cooldown enforcement works; tier is nulled.
     */
    public void deactivateAfterDeath(UUID id) {
        HardcoreData d = store.get(id);
        if (d == null) return;
        long cooldownHours = plugin.getConfig().getLong("re-entry-cooldown-hours", 24);
        d.setTier(null);
        d.customModifiers().clear();
        d.setEnteredAtMillis(0);
        d.setCooldownUntilMillis(System.currentTimeMillis() + cooldownHours * 3600_000L);
        store.saveAsync();
        triggerExport();
    }

    private void triggerExport() {
        if (plugin.statsExporter() != null) plugin.statsExporter().exportNow();
    }

    /**
     * Refresh display name, player list name, and hardcore-hearts client
     * flag. Call after every state mutation (opt-in, pvp toggle, death).
     */
    public void refreshVisuals(Player p) {
        boolean hc = isHardcore(p);
        if (plugin.nameTagService() != null) plugin.nameTagService().apply(p);
        if (plugin.clientVisuals() != null) {
            plugin.clientVisuals().apply(p, hc);
        }
        if (plugin.luckPerms() != null) {
            plugin.luckPerms().refresh(p.getUniqueId());
        }
        if (plugin.resourcePackService() != null) {
            if (hc) plugin.resourcePackService().apply(p);
            else plugin.resourcePackService().remove(p);
        }
        if (plugin.tierEffects() != null) {
            if (hc) plugin.tierEffects().applyMaxHp(p);
            else plugin.tierEffects().clearMaxHp(p);
        }
        if (plugin.difficultySpoofer() != null && plugin.difficultySpoofer().isReady()) {
            if (hc) plugin.difficultySpoofer().sendHardLocked(p);
            else plugin.difficultySpoofer().sendRealWorld(p);
        }
    }
}
