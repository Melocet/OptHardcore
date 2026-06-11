package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import dev.opthardcore.util.Messages;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.EnumSet;

/**
 * Single click/drag handler for every hardcore GUI screen. Dispatches by
 * holder subtype and enforces the "wait" delays on Next/Enter clicks.
 */
public class HardcoreGuiListener implements Listener {

    private final HardcorePlugin plugin;

    public HardcoreGuiListener(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof HardcoreGuiHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onClick(InventoryClickEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (!(holder instanceof HardcoreGuiHolder)) return;

        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null
                || e.getClickedInventory() != e.getView().getTopInventory()) return;

        int slot = e.getRawSlot();

        if (holder instanceof HardcoreGuiHolder.InfoHolder ih) {
            handleInfoClick(p, ih, slot);
        } else if (holder instanceof HardcoreGuiHolder.DifficultyHolder) {
            handleDifficultyClick(p, slot);
        } else if (holder instanceof HardcoreGuiHolder.CustomHolder ch) {
            handleCustomClick(p, ch, slot);
        } else if (holder instanceof HardcoreGuiHolder.ConfirmHolder ch) {
            handleConfirmClick(p, ch, slot);
        } else if (holder instanceof HardcoreGuiHolder.StatusHolder) {
            handleStatusClick(p, slot);
        } else if (holder instanceof HardcoreGuiHolder.DeathSummaryHolder) {
            handleDeathSummaryClick(p, slot);
        } else if (holder instanceof HardcoreGuiHolder.CooldownHolder) {
            handleCooldownClick(p, slot);
        }
    }

    private void handleDeathSummaryClick(Player p, int slot) {
        if (slot == DeathSummaryGui.SLOT_CLOSE) {
            click(p);
            p.closeInventory();
        }
    }

    private void handleCooldownClick(Player p, int slot) {
        if (slot == CooldownGui.SLOT_CLOSE) {
            click(p);
            p.closeInventory();
        }
    }

    /* -------------------- INFO -------------------- */

    private void handleInfoClick(Player p, HardcoreGuiHolder.InfoHolder h, int slot) {
        if (slot == InfoGui.SLOT_BACK && h.page > 0) {
            click(p);
            InfoGui.open(plugin, p, h.page - 1);
            return;
        }
        if (slot == InfoGui.SLOT_NEXT) {
            if (!InfoGui.isReadDelayElapsed(plugin, h)) {
                deny(p);
                long left = (plugin.getConfig().getLong("gui.read-delay-seconds", 10) * 1000L)
                        - (System.currentTimeMillis() - h.openedAtMillis());
                p.sendActionBar(Messages.warn("Read first - " + Math.max(1, left / 1000) + "s left"));
                return;
            }
            click(p);
            if (h.page < 2) {
                InfoGui.open(plugin, p, h.page + 1);
            } else {
                DifficultyGui.open(plugin, p);
            }
        }
    }

    /* -------------------- DIFFICULTY -------------------- */

    private void handleDifficultyClick(Player p, int slot) {
        switch (slot) {
            case DifficultyGui.SLOT_HARD -> {
                click(p);
                ConfirmGui.open(plugin, p, HardcoreTier.HARD,
                        plugin.getConfig().getBoolean("pvp-default", true), null);
            }
            case DifficultyGui.SLOT_INSANE -> {
                click(p);
                ConfirmGui.open(plugin, p, HardcoreTier.INSANE,
                        plugin.getConfig().getBoolean("pvp-default", true), null);
            }
            case DifficultyGui.SLOT_CUSTOM -> {
                click(p);
                CustomGui.open(plugin, p, null);
            }
            case DifficultyGui.SLOT_BACK -> {
                click(p);
                InfoGui.open(plugin, p, 2);
            }
            default -> {}
        }
    }

    /* -------------------- CUSTOM -------------------- */

    private void handleCustomClick(Player p, HardcoreGuiHolder.CustomHolder h, int slot) {
        // Modifier toggle
        HardcoreData.Modifier mod = CustomGui.SLOTS.get(slot);
        if (mod != null) {
            click(p);
            // Mutual exclusion: NPC markup (20 vs 120), chest (2 vs disabled)
            if (mod == HardcoreData.Modifier.NPC_MARKUP_20) {
                h.selected.remove(HardcoreData.Modifier.NPC_MARKUP_120);
            } else if (mod == HardcoreData.Modifier.NPC_MARKUP_120) {
                h.selected.remove(HardcoreData.Modifier.NPC_MARKUP_20);
            } else if (mod == HardcoreData.Modifier.CHEST_2_SLOT) {
                h.selected.remove(HardcoreData.Modifier.CHEST_DISABLED);
            } else if (mod == HardcoreData.Modifier.CHEST_DISABLED) {
                h.selected.remove(HardcoreData.Modifier.CHEST_2_SLOT);
            }
            if (h.selected.contains(mod)) h.selected.remove(mod);
            else h.selected.add(mod);
            // Reopen with same holder to refresh icons
            CustomGui.open(plugin, p, h);
            return;
        }
        if (slot == CustomGui.SLOT_PVP_TOGGLE) {
            click(p);
            h.pvpEnabled = !h.pvpEnabled;
            CustomGui.open(plugin, p, h);
            return;
        }
        if (slot == CustomGui.SLOT_BACK) {
            click(p);
            DifficultyGui.open(plugin, p);
            return;
        }
        if (slot == CustomGui.SLOT_DONE) {
            click(p);
            EnumSet<HardcoreData.Modifier> snapshot = EnumSet.copyOf(
                    h.selected.isEmpty() ? EnumSet.noneOf(HardcoreData.Modifier.class) : h.selected);
            ConfirmGui.open(plugin, p, HardcoreTier.CUSTOM, h.pvpEnabled, snapshot);
        }
    }

    /* -------------------- CONFIRM -------------------- */

    private void handleConfirmClick(Player p, HardcoreGuiHolder.ConfirmHolder h, int slot) {
        if (slot == ConfirmGui.SLOT_CANCEL) {
            click(p);
            DifficultyGui.open(plugin, p);
            return;
        }
        if (slot == ConfirmGui.SLOT_ENTER) {
            if (!ConfirmGui.isConfirmDelayElapsed(plugin, h)) {
                deny(p);
                long left = (plugin.getConfig().getLong("gui.confirm-delay-seconds", 5) * 1000L)
                        - (System.currentTimeMillis() - h.openedAtMillis());
                p.sendActionBar(Messages.warn("Wait " + Math.max(1, left / 1000) + "s..."));
                return;
            }
            // Cooldown last-ditch check
            long cd = plugin.hardcoreManager().cooldownRemainingMillis(p.getUniqueId());
            if (cd > 0) {
                deny(p);
                Messages.sendError(p, "You can't enter hardcore yet (cooldown: "
                        + Math.max(1, cd / 1000 / 60) + " minutes left).");
                p.closeInventory();
                return;
            }

            // Activate
            plugin.hardcoreManager().activate(p, h.tier, h.pvpEnabled);
            HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
            if (d != null && h.tier == HardcoreTier.CUSTOM) {
                d.customModifiers().clear();
                d.customModifiers().addAll(h.customModifiers);
                plugin.hardcoreManager().store().saveAsync();
            }

            p.closeInventory();
            plugin.hardcoreManager().refreshVisuals(p);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.4f, 0.6f);
            Messages.sendSuccess(p, "❤ You are now in HARDCORE mode. Stay sharp.");
            Messages.sendInfo(p, "&7Tip: &eleave the server and reconnect&7 to load hardcore hearts &c❤&7 and the locked difficulty.");
        }
    }

    /* -------------------- STATUS -------------------- */

    private void handleStatusClick(Player p, int slot) {
        if (slot == StatusGui.SLOT_PVP_TOGGLE) {
            click(p);
            HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
            if (d == null) return;
            if (d.tier() != HardcoreTier.CUSTOM) {
                deny(p);
                Messages.sendError(p, "PvP is locked &cON&c in HARD/INSANE tiers.");
                return;
            }
            plugin.hardcoreManager().togglePvp(p, !d.pvpEnabled());
            StatusGui.open(plugin, p, d);
        } else if (slot == StatusGui.SLOT_CLOSE) {
            click(p);
            p.closeInventory();
        }
    }

    /* -------------------- sound helpers -------------------- */

    private void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);
    }

    private void deny(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.6f);
    }
}
