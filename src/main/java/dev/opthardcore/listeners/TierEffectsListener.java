package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;

/**
 * Per-tier survival modifiers - hunger drain, mob damage, regen, max HP.
 * The numbers come from config (tiers.hard.* / tiers.insane.*); CUSTOM tier
 * doesn't get these effects (it picks specific modifiers via the GUI).
 *
 * Max-HP is applied/cleared via {@link #applyMaxHp(Player)} - call it on
 * opt-in, opt-out, and on join (so the attribute survives server restarts).
 */
public class TierEffectsListener implements Listener {

    private static final double VANILLA_MAX_HP = 20.0;

    private final HardcorePlugin plugin;

    public TierEffectsListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    /* -------- hunger -------- */

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        double mult = plugin.tierEnforcement().hungerMult(p.getUniqueId());
        if (mult == 1.0) return;
        e.setExhaustion((float) (e.getExhaustion() * mult));
    }

    /* -------- mob damage -------- */

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMobDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player target)) return;
        // Only multiply incoming damage from non-player entities (hostile mobs,
        // skeleton arrows, etc.) - PvP balance is handled separately.
        if (e.getDamager() instanceof Player) return;
        double mult = plugin.tierEnforcement().mobDamageMult(target.getUniqueId());
        if (mult == 1.0) return;
        e.setDamage(e.getDamage() * mult);
    }

    /* -------- natural regen -------- */

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRegen(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getRegainReason() != EntityRegainHealthEvent.RegainReason.SATIATED) return;
        if (plugin.tierEnforcement().noNaturalRegen(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    /* -------- max hp -------- */

    /** Apply or reset the player's max-HP based on their current tier. */
    public void applyMaxHp(Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        double target = plugin.tierEnforcement().maxHp(p.getUniqueId());
        if (Math.abs(attr.getBaseValue() - target) > 0.001) {
            attr.setBaseValue(target);
        }
        // Clamp current health if reduced max
        if (p.getHealth() > target) {
            p.setHealth(target);
        }
    }

    /** Reset max-HP to vanilla 20. Used when leaving hardcore. */
    public void clearMaxHp(Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        if (Math.abs(attr.getBaseValue() - VANILLA_MAX_HP) > 0.001) {
            attr.setBaseValue(VANILLA_MAX_HP);
        }
    }

    @SuppressWarnings("unused")
    private static double clampHealth(LivingEntity le, double max) {
        if (le.getHealth() > max) {
            le.setHealth(max);
            return max;
        }
        return le.getHealth();
    }
}
