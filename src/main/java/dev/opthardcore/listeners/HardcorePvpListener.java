package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.entity.LivingEntity;
import org.bukkit.projectiles.ProjectileSource;

/**
 * Per-player hardcore PvP toggle. Cancels damage when EITHER the attacker
 * or victim is a hardcore player whose pvp-enabled flag is false.
 *
 * Coverage parallels MelocetPvP CombatListener: melee, projectile,
 * TNTPrimed, AreaEffectCloud, and splash potions.
 *
 * This runs ONLY in addition to MelocetPvP - if MelocetPvP is set to
 * ALWAYS_OFF in this world, both listeners agree. If MelocetPvP is on,
 * we still cancel damage when the hardcore toggle is off for the
 * involved hardcore player.
 */
public class HardcorePvpListener implements Listener {

    private final HardcorePlugin plugin;

    public HardcorePvpListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = resolveAttacker(e);
        if (attacker == null || attacker.equals(victim)) return;

        if (shouldBlock(victim, attacker)) {
            e.setCancelled(true);
            attacker.sendActionBar(Component.text(
                    "⚠ That player has hardcore PvP off", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        ProjectileSource src = e.getEntity().getShooter();
        if (!(src instanceof Player shooter)) return;

        for (LivingEntity hit : e.getAffectedEntities()) {
            if (!(hit instanceof Player victim)) continue;
            if (victim.equals(shooter)) continue;
            if (shouldBlock(victim, shooter)) {
                e.setIntensity(victim, 0);
            }
        }
    }

    private boolean shouldBlock(Player victim, Player attacker) {
        boolean victimHc = plugin.hardcoreManager().isHardcore(victim);
        boolean attackerHc = plugin.hardcoreManager().isHardcore(attacker);
        if (!victimHc && !attackerHc) return false;
        if (victimHc && !plugin.tierEnforcement().canPvp(victim.getUniqueId())) return true;
        if (attackerHc && !plugin.tierEnforcement().canPvp(attacker.getUniqueId())) return true;
        return false;
    }

    private Player resolveAttacker(EntityDamageByEntityEvent e) {
        var dmg = e.getDamager();
        if (dmg instanceof Player p) return p;
        if (dmg instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (dmg instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        if (dmg instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) return p;
        return null;
    }
}
