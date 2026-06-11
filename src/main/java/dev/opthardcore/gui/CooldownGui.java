package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.util.MemorialService;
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

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Opened by /hardcore when the player is still in the post-death cooldown.
 * Combines a death summary (tier, days survived, location, when) with the
 * remaining cooldown timer so players see exactly what happened and how
 * long until they can re-enter hardcore.
 */
public final class CooldownGui {

    public static final int SIZE = 36;
    public static final int SLOT_HEAD     = 4;
    public static final int SLOT_TIER     = 11;
    public static final int SLOT_TIMER    = 13;
    public static final int SLOT_SURVIVED = 15;
    public static final int SLOT_LOCATION = 22;
    public static final int SLOT_CLOSE    = 31;

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());

    private CooldownGui() {}

    public static void open(HardcorePlugin plugin, Player p,
                            long cooldownRemainingMs, MemorialService.Entry lastDeath) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            BedrockHardcoreForm.openCooldown(plugin, p, cooldownRemainingMs, lastDeath);
            return;
        }
        HardcoreGuiHolder.CooldownHolder holder = new HardcoreGuiHolder.CooldownHolder();

        Inventory inv = Bukkit.createInventory(holder, SIZE,
                LEGACY.deserialize("&4&l☠ &c&lHARDCORE COOLDOWN &4&l☠")
                        .decoration(TextDecoration.ITALIC, false));
        holder.setInventory(inv);

        // Decorative frame: black filler + red corners + crimson accents
        ItemStack black = pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack red   = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, black);
        // Corners
        for (int c : new int[]{0, 8, 27, 35}) inv.setItem(c, red);
        // Accents around the head
        for (int a : new int[]{3, 5}) inv.setItem(a, red);
        // Accents around the closer
        for (int a : new int[]{30, 32}) inv.setItem(a, red);

        inv.setItem(SLOT_HEAD,     headItem(p, lastDeath));
        inv.setItem(SLOT_TIER,     tierItem(lastDeath));
        inv.setItem(SLOT_TIMER,    timerItem(plugin, cooldownRemainingMs));
        inv.setItem(SLOT_SURVIVED, survivedItem(lastDeath));
        inv.setItem(SLOT_LOCATION, locationItem(lastDeath));
        inv.setItem(SLOT_CLOSE,    closeItem());

        p.openInventory(inv);
    }

    private static ItemStack headItem(Player p, MemorialService.Entry e) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta m = head.getItemMeta();
        if (m instanceof SkullMeta sm) {
            sm.setOwningPlayer((OfflinePlayer) p);
            sm.displayName(LEGACY.deserialize("&4&l☠ " + p.getName() + " &4&l☠")
                    .decoration(TextDecoration.ITALIC, false));
            List<String> lore = new ArrayList<>();
            lore.add("&7Your most recent fall.");
            lore.add("");
            if (e != null) {
                lore.add("&8Died &7" + FMT.format(Instant.ofEpochMilli(e.diedAt())));
            }
            lore.add("&7Rest in peace.");
            sm.lore(toComponents(lore));
            head.setItemMeta(sm);
        }
        return head;
    }

    private static ItemStack tierItem(MemorialService.Entry e) {
        String tier = e == null ? "UNKNOWN" : e.tier();
        Material mat;
        String name;
        switch (tier.toUpperCase()) {
            case "INSANE" -> { mat = Material.NETHERITE_SCRAP; name = "&4&l☠ INSANE TIER ☠"; }
            case "HARD"   -> { mat = Material.IRON_INGOT;     name = "&6&l⚔ HARD TIER"; }
            case "CUSTOM" -> { mat = Material.COMPARATOR;     name = "&e&l⚙ CUSTOM TIER"; }
            default       -> { mat = Material.BARRIER;        name = "&7Unknown tier"; }
        }
        return glow(makeItem(mat, name, List.of(
                "",
                "&7You chose this tier &cknowing the cost&7.",
                "",
                "&8The wipe hit:",
                "&8• &7Inventory + ender chest",
                "&8• &7Money (reset to starter)",
                "&8• &7Personal /chest, claims, pets,",
                "&8• &7shops, /home, Earn stats"
        )));
    }

    private static ItemStack timerItem(HardcorePlugin plugin, long cooldownRemainingMs) {
        long sec = Math.max(0, cooldownRemainingMs / 1000);
        long hours = sec / 3600;
        long minutes = (sec / 60) % 60;
        long seconds = sec % 60;
        long cdHours = plugin.getConfig().getLong("re-entry-cooldown-hours", 24);

        String left;
        if (hours > 0)        left = hours   + "h " + minutes + "m";
        else if (minutes > 0) left = minutes + "m " + seconds + "s";
        else                  left = seconds + "s";

        return glow(makeItem(Material.CLOCK, "&c&l⏳ &fCooldown left: &c" + left,
                List.of(
                        "",
                        "&7Total cooldown after a hardcore",
                        "&7death is &c" + cdHours + " hours&7.",
                        "",
                        "&7You can &c/hardcore &7again when",
                        "&7this timer hits zero.",
                        "",
                        "&8(Refresh by reopening: &7/hardcore&8)"
                )));
    }

    private static ItemStack survivedItem(MemorialService.Entry e) {
        int days = e == null ? 0 : e.survivedDays();
        Material mat = days >= 30 ? Material.GOLDEN_APPLE
                     : days >= 7  ? Material.BREAD
                     : Material.WHEAT_SEEDS;
        return makeItem(mat, "&a&l✦ &7Survived: &a" + days + " day" + (days == 1 ? "" : "s"),
                List.of(
                        "",
                        "&7Days the world endured before",
                        "&7you fell.",
                        "",
                        days >= 30 ? "&6&l Legendary run." :
                        days >=  7 ? "&e Solid run."      :
                                     "&8 Try harder next time."
                ));
    }

    private static ItemStack locationItem(MemorialService.Entry e) {
        if (e == null || e.world() == null || e.world().isEmpty()) {
            return makeItem(Material.MAP, "&7Where you fell",
                    List.of("&8(no location recorded)"));
        }
        return makeItem(Material.FILLED_MAP, "&c&l✗ Where you fell",
                List.of(
                        "",
                        "&7World: &f" + e.world(),
                        "&7X: &f" + e.x() + " &8| &7Z: &f" + e.z(),
                        "",
                        "&8Your stuff is gone, but the spot",
                        "&8is forever marked in the memorial."
                ));
    }

    private static ItemStack closeItem() {
        return makeItem(Material.RED_WOOL, "&c&l✕ Close",
                List.of("&7Click to dismiss this panel."));
    }

    /* ---------- helpers ---------- */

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

    /** Add a hidden enchantment so the item glows. */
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
