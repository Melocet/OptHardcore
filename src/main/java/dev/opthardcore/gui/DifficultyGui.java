package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Phase 2: tier picker. Three preset tiles + Custom tile + Back.
 */
public final class DifficultyGui {

    public static final int SIZE = 45;
    public static final int SLOT_HARD   = 20;
    public static final int SLOT_INSANE = 22;
    public static final int SLOT_CUSTOM = 24;
    public static final int SLOT_BACK   = 36;

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private DifficultyGui() {}

    public static void open(HardcorePlugin plugin, Player p) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            BedrockHardcoreForm.openDifficulty(plugin, p);
            return;
        }
        HardcoreGuiHolder.DifficultyHolder holder = new HardcoreGuiHolder.DifficultyHolder();
        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&c&l⚙ &fPick Your &c&lDifficulty &c&l⚙")
                        .decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        ItemStack black = pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack red   = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, black);
        // Red corners + accents
        for (int c : new int[]{0, 8, 36, 44}) inv.setItem(c, red);
        for (int a : new int[]{4, 40}) inv.setItem(a, red);
        // Title-row banner spacers (subtle)
        for (int t : new int[]{19, 21, 23, 25}) inv.setItem(t, pane(Material.GRAY_STAINED_GLASS_PANE));

        // HARD
        inv.setItem(SLOT_HARD, glow(makeItem(Material.IRON_INGOT, "&6&l⚔ HARD",
                List.of(
                        "",
                        "&7A serious challenge.",
                        "",
                        "&8Penalties:",
                        "&8• &cNPC trades cost &c+20%",
                        "&8• &c/chest limited to &f2 slots",
                        "&8• &cNo pets",
                        "",
                        "&7PvP: &a&lON &7(locked)",
                        "&7Death wipes everything.",
                        "",
                        "&aClick to choose &6&lHARD"
                ))));

        // INSANE
        inv.setItem(SLOT_INSANE, glow(makeItem(Material.NETHERITE_SCRAP, "&4&l☠ INSANE ☠",
                List.of(
                        "",
                        "&7Built to break you.",
                        "",
                        "&8Penalties:",
                        "&8• &4NPC trades cost &4+120%",
                        "&8• &4&lNo /chest",
                        "&8• &4No pets",
                        "",
                        "&7PvP: &a&lON &7(locked)",
                        "&7Death wipes everything.",
                        "",
                        "&aClick to choose &4&lINSANE"
                ))));

        // CUSTOM
        inv.setItem(SLOT_CUSTOM, makeItem(Material.COMPARATOR, "&e&l⚙ CUSTOM",
                List.of(
                        "",
                        "&7Mix-and-match modifiers.",
                        "&7Choose exactly which penalties",
                        "&7you want to suffer.",
                        "",
                        "&7PvP: &7toggleable",
                        "",
                        "&aClick to customize"
                )));

        // BACK
        inv.setItem(SLOT_BACK, makeItem(Material.ARROW, "&7◀ Back",
                List.of("&8Return to the info pages")));

        p.openInventory(inv);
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

    private static ItemStack glow(ItemStack s) {
        ItemMeta m = s.getItemMeta();
        if (m != null) {
            m.addEnchant(Enchantment.UNBREAKING, 1, true);
            m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            s.setItemMeta(m);
        }
        return s;
    }
}
