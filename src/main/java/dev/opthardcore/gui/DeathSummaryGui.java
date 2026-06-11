package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreTier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto-opened on respawn after a hardcore death. Tells the player exactly
 * what happened: tier, survival days, what was wiped, starter pouch amount,
 * re-entry cooldown.
 */
public final class DeathSummaryGui {

    public static final int SIZE = 45;
    public static final int SLOT_HEAD     = 4;
    public static final int SLOT_TIER     = 11;
    public static final int SLOT_WIPED    = 13;
    public static final int SLOT_STARTER  = 15;
    public static final int SLOT_COOLDOWN = 22;
    public static final int SLOT_CLOSE    = 31;

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private DeathSummaryGui() {}

    public static void open(HardcorePlugin plugin, Player p, HardcoreTier diedTier, int survivedDays) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            BedrockHardcoreForm.openDeathSummary(plugin, p, diedTier, survivedDays);
            return;
        }
        HardcoreGuiHolder.DeathSummaryHolder holder =
                new HardcoreGuiHolder.DeathSummaryHolder(diedTier, survivedDays);

        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&4&l☠ &c&lHARDCORE DEATH &4&l☠")
                        .decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        ItemStack black = pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack red   = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, black);
        for (int c : new int[]{0, 8, 36, 44}) inv.setItem(c, red);
        for (int a : new int[]{3, 5, 30, 32}) inv.setItem(a, red);

        inv.setItem(SLOT_HEAD,     headItem(p, survivedDays));
        inv.setItem(SLOT_TIER,     tierItem(diedTier));
        inv.setItem(SLOT_WIPED,    wipedItem(plugin));
        inv.setItem(SLOT_STARTER,  starterItem(plugin));
        inv.setItem(SLOT_COOLDOWN, cooldownItem(plugin));
        inv.setItem(SLOT_CLOSE,    closeItem());

        p.openInventory(inv);
    }

    private static ItemStack headItem(Player p, int survivedDays) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta m = head.getItemMeta();
        if (m instanceof SkullMeta sm) {
            sm.setOwningPlayer((OfflinePlayer) p);
            sm.displayName(LEGACY.deserialize("&4&l☠ " + p.getName() + " &4&l☠")
                    .decoration(TextDecoration.ITALIC, false));
            sm.lore(toComponents(List.of(
                    "&7Rest in peace.",
                    "",
                    "&7You survived &a" + survivedDays + " day" + (survivedDays == 1 ? "" : "s") + "&7.",
                    "&8The world will remember.")));
            head.setItemMeta(sm);
        }
        return head;
    }

    private static ItemStack tierItem(HardcoreTier diedTier) {
        Material mat;
        String name;
        switch (diedTier == null ? HardcoreTier.HARD : diedTier) {
            case INSANE -> { mat = Material.NETHERITE_SCRAP; name = "&4&l☠ INSANE TIER ☠"; }
            case CUSTOM -> { mat = Material.COMPARATOR;     name = "&e&l⚙ CUSTOM TIER"; }
            default     -> { mat = Material.IRON_INGOT;     name = "&6&l⚔ HARD TIER"; }
        }
        return glow(makeItem(mat, name, List.of(
                "",
                "&7The tier you bound yourself to.",
                "&7You knew the cost.")));
    }

    private static ItemStack wipedItem(HardcorePlugin plugin) {
        return makeItem(Material.SKELETON_SKULL, "&c&l✗ Wiped",
                List.of(
                        "",
                        "&8• &7Inventory + ender chest",
                        "&8• &7Money &7(reset)",
                        "&8• &7/chest contents",
                        "&8• &7Claims you owned",
                        "&8• &7Pets, shops, Earn stats",
                        "&8• &7Essentials &c/home&7s",
                        "",
                        "&7Personal /spawn is preserved.",
                        "&8Backup kept for &c/hardcoreadmin restore"));
    }

    private static ItemStack starterItem(HardcorePlugin plugin) {
        double starter = plugin.getConfig().getDouble("post-wipe-balance", 100.0);
        return glow(makeItem(Material.GOLD_INGOT, "&a&l✦ Starter pouch &7granted",
                List.of(
                        "",
                        "&7You begin again with",
                        "&a$" + (long) starter + " &7in your wallet.",
                        "",
                        "&7Hardcore tag is &cremoved&7.")));
    }

    private static ItemStack cooldownItem(HardcorePlugin plugin) {
        long cdHours = plugin.getConfig().getLong("re-entry-cooldown-hours", 24);
        return makeItem(Material.CLOCK, "&6&l⏳ Cooldown",
                List.of(
                        "",
                        "&7You can &c/hardcore &7again in",
                        "&c" + cdHours + " hour" + (cdHours == 1 ? "" : "s") + "&7.",
                        "",
                        "&8Run &7/hardcore&8 mid-cooldown to",
                        "&8see the timer + your last fall."));
    }

    private static ItemStack closeItem() {
        return makeItem(Material.RED_WOOL, "&c&l✓ Accept &7- close",
                List.of("&7You're back to vanilla.",
                        "&8Click anywhere to dismiss."));
    }

    /* helpers */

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
            if (!legacyLore.isEmpty()) m.lore(toComponents(legacyLore));
            s.setItemMeta(m);
        }
        return s;
    }

    private static List<Component> toComponents(List<String> legacy) {
        List<Component> out = new ArrayList<>();
        for (String l : legacy) {
            out.add(LEGACY.deserialize(l).decoration(TextDecoration.ITALIC, false));
        }
        return out;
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
