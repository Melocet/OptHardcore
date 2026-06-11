package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Shown when /hardcore is used by a player who is already hardcore.
 * Displays survival stats and offers a PvP toggle.
 */
public final class StatusGui {

    public static final int SIZE = 27;
    public static final int SLOT_INFO       = 4;
    public static final int SLOT_PVP_TOGGLE = 13;
    public static final int SLOT_CLOSE      = 22;

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private StatusGui() {}

    public static void open(HardcorePlugin plugin, Player p, HardcoreData d) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            BedrockHardcoreForm.openStatus(plugin, p, d);
            return;
        }
        HardcoreGuiHolder.StatusHolder holder = new HardcoreGuiHolder.StatusHolder();
        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&c&l❤ Hardcore Status").decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        ItemStack pane = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, pane);

        inv.setItem(SLOT_INFO, infoItem(d));
        if (d.tier() == HardcoreTier.CUSTOM) {
            inv.setItem(SLOT_PVP_TOGGLE, pvpItem(d.pvpEnabled()));
        } else {
            inv.setItem(SLOT_PVP_TOGGLE, makeItem(Material.IRON_BARS, "&c&lPvP: &a&lON &7(locked)",
                    List.of("&8PvP is forced ON in HARD/INSANE tiers.",
                            "&8Only CUSTOM lets you toggle.")));
        }
        inv.setItem(SLOT_CLOSE, makeItem(Material.BARRIER, "&7Close",
                List.of("&8Click to close this panel")));

        p.openInventory(inv);
    }

    private static ItemStack infoItem(HardcoreData d) {
        Material mat = d.tier() == HardcoreTier.INSANE ? Material.NETHERITE_SWORD :
                       d.tier() == HardcoreTier.HARD   ? Material.IRON_SWORD :
                                                          Material.COMPARATOR;
        String tierName = d.tier() == HardcoreTier.INSANE ? "&4&l☠ INSANE ☠" :
                           d.tier() == HardcoreTier.HARD   ? "&6&l🟠 HARD" :
                                                              "&e&lCustom";
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add("&7Tier: " + tierName);
        lore.add("&7Survived: &a" + d.survivedDays() + " day" + (d.survivedDays() == 1 ? "" : "s"));
        lore.add("&7PvP: " + (d.pvpEnabled() ? "&a&lON" : "&7&lOFF"));
        lore.add("");
        lore.add("&8Death wipes everything. 24h cooldown after.");
        return makeItem(mat, "&c&l❤ Hardcore Active", lore);
    }

    private static ItemStack pvpItem(boolean enabled) {
        if (enabled) {
            return makeItem(Material.DIAMOND_SWORD, "&c&lPvP: &a&lON",
                    List.of("&7Other players can fight you.",
                            "",
                            "&aClick to disable"));
        } else {
            return makeItem(Material.WOODEN_SWORD, "&c&lPvP: &7&lOFF",
                    List.of("&7You're safe from player attacks.",
                            "",
                            "&aClick to enable"));
        }
    }

    private static ItemStack pane(Material mat) {
        ItemStack s = new ItemStack(mat);
        ItemMeta m = s.getItemMeta();
        if (m != null) {
            m.displayName(Component.text(" "));
            s.setItemMeta(m);
        }
        return s;
    }

    private static ItemStack makeItem(Material mat, String legacyName, List<String> legacyLore) {
        ItemStack s = new ItemStack(mat);
        ItemMeta m = s.getItemMeta();
        if (m != null) {
            m.displayName(LEGACY.deserialize(legacyName).decoration(TextDecoration.ITALIC, false));
            if (!legacyLore.isEmpty()) {
                List<Component> lore = new ArrayList<>();
                for (String l : legacyLore) {
                    lore.add(LEGACY.deserialize(l).decoration(TextDecoration.ITALIC, false));
                }
                m.lore(lore);
            }
            s.setItemMeta(m);
        }
        return s;
    }
}
