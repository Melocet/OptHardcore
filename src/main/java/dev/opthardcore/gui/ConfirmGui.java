package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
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
import java.util.EnumSet;
import java.util.List;

/**
 * Phase 3: final confirmation. Lists active penalties as items and shows
 * a big red ENTER button that's disabled for {@code gui.confirm-delay-seconds}.
 *
 * Cancel returns to DifficultyGui or CustomGui depending on tier.
 */
public final class ConfirmGui {

    public static final int SIZE = 45;
    public static final int SLOT_SUMMARY = 13;
    public static final int SLOT_ENTER   = 31;
    public static final int SLOT_CANCEL  = 36;
    public static final int SLOT_PENALTY_PREVIEW = 22;

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private ConfirmGui() {}

    public static void open(HardcorePlugin plugin, Player p,
                             HardcoreTier tier, boolean pvpEnabled,
                             EnumSet<HardcoreData.Modifier> customMods) {

        HardcoreGuiHolder.ConfirmHolder holder =
                new HardcoreGuiHolder.ConfirmHolder(tier, pvpEnabled,
                        customMods != null ? customMods : EnumSet.noneOf(HardcoreData.Modifier.class));

        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&4&l☠ &c&lFINAL CONFIRMATION &4&l☠")
                        .decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        ItemStack black = pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack red   = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, black);
        // Red corners
        for (int c : new int[]{0, 8, 36, 44}) inv.setItem(c, red);
        // Top + bottom strip accents
        for (int a : new int[]{4, 40}) inv.setItem(a, red);
        // Center vertical highlights
        for (int v : new int[]{12, 14, 30, 32}) inv.setItem(v, pane(Material.GRAY_STAINED_GLASS_PANE));

        // Center summary at slot 13
        inv.setItem(SLOT_SUMMARY, summaryItem(tier, pvpEnabled, customMods));

        // Penalty preview between summary and enter
        inv.setItem(SLOT_PENALTY_PREVIEW, glow(makeItem(Material.SKELETON_SKULL,
                "&4&l☠ Death = full wipe ☠",
                List.of(
                        "",
                        "&8Inventory, ender chest",
                        "&8• Money &7(reset to starter)",
                        "&8• Personal /chest, /home",
                        "&8• Claims, pets, shops",
                        "&8• Earn stats",
                        "",
                        "&7Personal /spawn is preserved.",
                        "",
                        "&7Re-entry cooldown: &c"
                                + plugin.getConfig().getLong("re-entry-cooldown-hours", 24) + "h"
                ))));

        // Cancel
        inv.setItem(SLOT_CANCEL, makeItem(Material.ARROW, "&7◀ Cancel",
                List.of("&8Back to the difficulty picker.")));

        // Enter button - disabled for confirm-delay-seconds, then red
        inv.setItem(SLOT_ENTER, disabledEnterItem(plugin));

        long delayTicks = Math.max(20L, plugin.getConfig().getLong("gui.confirm-delay-seconds", 5) * 20L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (p.getOpenInventory().getTopInventory().getHolder() != holder) return;
            inv.setItem(SLOT_ENTER, glow(enabledEnterItem()));
        }, delayTicks);

        p.openInventory(inv);
    }

    private static ItemStack summaryItem(HardcoreTier tier, boolean pvpEnabled,
                                          EnumSet<HardcoreData.Modifier> mods) {
        Material mat = switch (tier) {
            case HARD -> Material.IRON_INGOT;
            case INSANE -> Material.NETHERITE_SCRAP;
            default -> Material.COMPARATOR;
        };
        String name = switch (tier) {
            case HARD -> "&6&l⚔ HARD selected";
            case INSANE -> "&4&l☠ INSANE selected ☠";
            default -> "&e&l⚙ Custom selected";
        };

        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add("&7Penalties:");
        for (String line : describeModifiers(tier, mods)) lore.add("&c  • &7" + line);
        lore.add("");
        if (tier == HardcoreTier.CUSTOM) {
            lore.add("&7PvP: " + (pvpEnabled ? "&a&lON" : "&7&lOFF") + " &7(toggle later with /hardcore pvp)");
        } else {
            lore.add("&7PvP: &a&lON &7(locked for this tier)");
        }
        lore.add("");
        lore.add("&c&lThere is no opt-out.");
        return glow(makeItem(mat, name, lore));
    }

    private static List<String> describeModifiers(HardcoreTier tier, EnumSet<HardcoreData.Modifier> mods) {
        List<String> out = new ArrayList<>();
        switch (tier) {
            case HARD -> {
                out.add("NPC trades cost +20%");
                out.add("/chest limited to 2 slots");
                out.add("No pets");
            }
            case INSANE -> {
                out.add("NPC trades cost +120%");
                out.add("/chest disabled");
                out.add("No pets");
            }
            case CUSTOM -> {
                if (mods == null || mods.isEmpty()) {
                    out.add("No modifiers (you'll only suffer the death wipe)");
                } else {
                    if (mods.contains(HardcoreData.Modifier.NPC_MARKUP_120)) out.add("NPC trades +120%");
                    else if (mods.contains(HardcoreData.Modifier.NPC_MARKUP_20)) out.add("NPC trades +20%");
                    if (mods.contains(HardcoreData.Modifier.CHEST_DISABLED)) out.add("/chest disabled");
                    else if (mods.contains(HardcoreData.Modifier.CHEST_2_SLOT)) out.add("/chest limited to 2 slots");
                    if (mods.contains(HardcoreData.Modifier.PETS_DISABLED)) out.add("No pets");
                }
            }
        }
        return out;
    }

    private static ItemStack disabledEnterItem(HardcorePlugin plugin) {
        long sec = plugin.getConfig().getLong("gui.confirm-delay-seconds", 5);
        return makeItem(Material.GRAY_STAINED_GLASS_PANE, "&7&l⏳ Wait " + sec + "s...",
                List.of("&8Final confirmation arming.", "&8Read the consequences first."));
    }

    private static ItemStack enabledEnterItem() {
        return makeItem(Material.RED_WOOL, "&c&l☠ ENTER HARDCORE ☠",
                List.of(
                        "",
                        "&c&lLast chance.",
                        "&7No undo. No safety net.",
                        "",
                        "&aClick to begin"
                ));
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

    public static boolean isConfirmDelayElapsed(HardcorePlugin plugin, HardcoreGuiHolder.ConfirmHolder h) {
        long delayMs = plugin.getConfig().getLong("gui.confirm-delay-seconds", 5) * 1000L;
        return System.currentTimeMillis() - h.openedAtMillis() >= delayMs;
    }
}
