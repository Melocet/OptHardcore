package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 2 alt: custom modifier picker. Click any modifier slot to toggle
 * it. Clicking Done opens ConfirmGui with the selected set.
 *
 * NPC markup is mutually exclusive (you pick +20 OR +120, not both); the
 * click handler enforces that.
 */
public final class CustomGui {

    public static final int SIZE = 36;
    public static final int SLOT_PVP_TOGGLE = 27;
    public static final int SLOT_BACK       = 31;
    public static final int SLOT_DONE       = 35;

    /** Slot -> modifier mapping. The slots not in this map are decoration. */
    public static final Map<Integer, HardcoreData.Modifier> SLOTS = buildSlotMap();

    private static Map<Integer, HardcoreData.Modifier> buildSlotMap() {
        java.util.HashMap<Integer, HardcoreData.Modifier> m = new java.util.HashMap<>();
        m.put(10, HardcoreData.Modifier.NPC_MARKUP_20);
        m.put(11, HardcoreData.Modifier.NPC_MARKUP_120);
        m.put(13, HardcoreData.Modifier.CHEST_2_SLOT);
        m.put(14, HardcoreData.Modifier.CHEST_DISABLED);
        m.put(16, HardcoreData.Modifier.PETS_DISABLED);
        return m;
    }

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private CustomGui() {}

    public static void open(HardcorePlugin plugin, Player p, HardcoreGuiHolder.CustomHolder existing) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            java.util.EnumSet<dev.opthardcore.data.HardcoreData.Modifier> mods =
                    existing != null ? java.util.EnumSet.copyOf(existing.selected)
                                     : java.util.EnumSet.noneOf(dev.opthardcore.data.HardcoreData.Modifier.class);
            // Defensive copy: EnumSet.copyOf throws on empty collections in some versions.
            if (existing != null && existing.selected.isEmpty()) {
                mods = java.util.EnumSet.noneOf(dev.opthardcore.data.HardcoreData.Modifier.class);
            }
            boolean pvp = existing != null ? existing.pvpEnabled
                                          : plugin.getConfig().getBoolean("pvp-default", true);
            BedrockHardcoreForm.openCustom(plugin, p, mods, pvp);
            return;
        }
        HardcoreGuiHolder.CustomHolder holder = (existing != null) ? existing : new HardcoreGuiHolder.CustomHolder();
        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&e&l⚙ Custom Hardcore Modifiers")
                        .decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        // Border
        ItemStack pane = pane(Material.GRAY_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, pane);

        // Each modifier slot - render based on selection
        for (Map.Entry<Integer, HardcoreData.Modifier> e : SLOTS.entrySet()) {
            inv.setItem(e.getKey(), modifierItem(e.getValue(), holder.selected.contains(e.getValue())));
        }

        // PvP toggle
        inv.setItem(SLOT_PVP_TOGGLE, pvpItem(holder.pvpEnabled));

        // Back + Done
        inv.setItem(SLOT_BACK, makeItem(Material.ARROW, "&7◀ Back",
                List.of("&8Return to difficulty picker")));
        inv.setItem(SLOT_DONE, makeItem(Material.LIME_STAINED_GLASS_PANE,
                "&a&l✓ Continue ▶",
                List.of("&7Confirm your custom selection")));

        p.openInventory(inv);
    }

    private static ItemStack modifierItem(HardcoreData.Modifier mod, boolean selected) {
        Material mat;
        String name;
        List<String> lore = new ArrayList<>();
        switch (mod) {
            case NPC_MARKUP_20 -> {
                mat = Material.IRON_INGOT;
                name = "&6NPC Markup &c+20%";
                lore.add("&7Pay 20% extra at admin shops");
            }
            case NPC_MARKUP_120 -> {
                mat = Material.GOLD_INGOT;
                name = "&4&lNPC Markup &c+120%";
                lore.add("&7Pay &c2.2× &7more at admin shops");
                lore.add("&8(mutually exclusive with +20%)");
            }
            case CHEST_2_SLOT -> {
                mat = Material.CHEST;
                name = "&6/chest &climited to 2 slots";
                lore.add("&7Personal chest stays usable but tiny");
            }
            case CHEST_DISABLED -> {
                mat = Material.BARRIER;
                name = "&4&l/chest &cdisabled";
                lore.add("&7No personal chest at all");
                lore.add("&8(mutually exclusive with 2-slot)");
            }
            case PETS_DISABLED -> {
                mat = Material.SADDLE;
                name = "&6/pets &cdisabled";
                lore.add("&7No pet shop, no summons");
            }
            default -> {
                mat = Material.PAPER;
                name = "&7Unknown modifier";
            }
        }
        lore.add("");
        if (selected) {
            lore.add("&a&l✓ ENABLED &7(click to disable)");
            mat = mapToConcrete(mat);  // no swap, but visually marker via enchant/glint maybe
        } else {
            lore.add("&7Click to enable");
        }
        ItemStack s = makeItem(mat, name, lore);
        if (selected) {
            // Add a faux enchantment glint
            ItemMeta meta = s.getItemMeta();
            if (meta != null) {
                meta.setEnchantmentGlintOverride(true);
                s.setItemMeta(meta);
            }
        }
        return s;
    }

    private static Material mapToConcrete(Material in) { return in; }

    private static ItemStack pvpItem(boolean enabled) {
        if (enabled) {
            return makeItem(Material.DIAMOND_SWORD, "&c&lPvP: &a&lON",
                    List.of("&7Other players can fight you.",
                            "&7Click to toggle &c&lOFF"));
        } else {
            return makeItem(Material.WOODEN_SWORD, "&c&lPvP: &7&lOFF",
                    List.of("&7You're invulnerable to other players.",
                            "&7Click to toggle &a&lON"));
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
