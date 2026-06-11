package dev.opthardcore.listeners;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * Hard tier limits /chest to 2 usable slots. We enforce this from the
 * outside (without modifying MelocetChest) by:
 *
 *   - On open: if the inventory holder is MelocetChest's marker class,
 *     overwrite slots beyond the limit with a "locked" glass pane.
 *   - On click: if the player tries to interact with a locked slot,
 *     cancel the click.
 *
 * The locked panes are visual + click-blocked. The underlying chest data
 * is untouched (saved-to-yaml content includes whatever was in those
 * slots before, so if the player is later upgraded to full chest the
 * items are still there).
 */
public class TierInventoryListener implements Listener {

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private static final String CHEST_HOLDER_FQN = "net.melocet.chest.ChestManager$ChestHolder";

    private final HardcorePlugin plugin;

    public TierInventoryListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!plugin.hardcoreManager().isHardcore(p)) return;

        InventoryHolder holder = e.getInventory().getHolder();
        if (holder == null) return;
        if (!holder.getClass().getName().equals(CHEST_HOLDER_FQN)) return;

        int limit = plugin.tierEnforcement().chestSlotsLimit(p.getUniqueId());
        if (limit < 0) return; // unlimited

        Inventory inv = e.getInventory();
        ItemStack lock = lockedPane();
        for (int slot = limit; slot < inv.getSize(); slot++) {
            inv.setItem(slot, lock);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!plugin.hardcoreManager().isHardcore(p)) return;

        InventoryHolder holder = e.getInventory().getHolder();
        if (holder == null) return;
        if (!holder.getClass().getName().equals(CHEST_HOLDER_FQN)) return;
        if (e.getClickedInventory() == null
                || e.getClickedInventory() != e.getView().getTopInventory()) return;

        int limit = plugin.tierEnforcement().chestSlotsLimit(p.getUniqueId());
        if (limit < 0) return; // unlimited

        if (e.getRawSlot() >= limit) {
            e.setCancelled(true);
        }
    }

    private static ItemStack lockedPane() {
        ItemStack s = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        ItemMeta m = s.getItemMeta();
        if (m != null) {
            m.displayName(LEGACY.deserialize("&c&l✕ Locked")
                    .decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(
                    LEGACY.deserialize("&7This slot is locked by your")
                            .decoration(TextDecoration.ITALIC, false),
                    LEGACY.deserialize("&7hardcore tier.")
                            .decoration(TextDecoration.ITALIC, false)));
            s.setItemMeta(m);
        }
        return s;
    }
}
