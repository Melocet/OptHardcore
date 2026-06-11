package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
 * 3-page introductory screen shown when a player runs /hardcore for the
 * first time. Each "Next" button is disabled for the configured read
 * delay (default 10 seconds). After page 3 the difficulty picker opens.
 */
public final class InfoGui {

    public static final int SIZE = 36;
    public static final int SLOT_BACK = 27;
    public static final int SLOT_NEXT = 35;
    public static final int SLOT_TITLE = 4;
    private static final int[] CONTENT_SLOTS = {10, 11, 12, 13, 14, 15, 16,
                                                  19, 20, 21, 22, 23, 24, 25};

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private InfoGui() {}

    public static void open(HardcorePlugin plugin, Player p, int page) {
        if (BedrockHardcoreForm.isBedrock(p)) {
            BedrockHardcoreForm.openIntro(plugin, p);
            return;
        }
        if (page < 0) page = 0;
        if (page > 2) page = 2;

        HardcoreGuiHolder.InfoHolder holder = new HardcoreGuiHolder.InfoHolder(page);
        Inventory inv = Bukkit.createInventory(holder, SIZE, titleFor(page));
        holder.setInventory(inv);

        // Border
        ItemStack pane = pane(Material.RED_STAINED_GLASS_PANE);
        for (int s = 0; s < SIZE; s++) inv.setItem(s, pane);
        for (int slot : CONTENT_SLOTS) inv.setItem(slot, null);

        // Title icon (top center)
        inv.setItem(SLOT_TITLE, titleIconFor(page));

        // Body lines
        List<String> body = bodyFor(page);
        for (int i = 0; i < body.size() && i < CONTENT_SLOTS.length; i++) {
            inv.setItem(CONTENT_SLOTS[i], lineItem(body.get(i)));
        }

        // Back (only after page 0)
        if (page > 0) {
            inv.setItem(SLOT_BACK, navItem(Material.ARROW, "&7◀ Back",
                    "&8Click to read the previous page"));
        }

        // Next: disabled for read-delay seconds, then green
        inv.setItem(SLOT_NEXT, disabledNextItem(plugin));

        long delayTicks = Math.max(20L, plugin.getConfig().getLong("gui.read-delay-seconds", 10) * 20L);
        final int currentPage = page;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (p.getOpenInventory().getTopInventory().getHolder() != holder) return;
            inv.setItem(SLOT_NEXT, enabledNextItem(currentPage));
        }, delayTicks);

        p.openInventory(inv);
    }

    /* ------------------------ page content ------------------------ */

    private static Component titleFor(int page) {
        String t = switch (page) {
            case 0 -> "&c&l❤ HARDCORE MODE ❤";
            case 1 -> "&c&l☠ On Death You Lose";
            default -> "&c&l✓ What You Keep";
        };
        return LEGACY.deserialize(t).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack titleIconFor(int page) {
        Material m = switch (page) {
            case 0 -> Material.NETHER_STAR;
            case 1 -> Material.SKELETON_SKULL;
            default -> Material.WRITTEN_BOOK;
        };
        String name = switch (page) {
            case 0 -> "&c&l❤ HARDCORE MODE ❤";
            case 1 -> "&c&l☠ On Death You Lose";
            default -> "&a&l✓ What You Keep";
        };
        return makeItem(m, name, List.of(
                "&7Page " + (page + 1) + " of 3"
        ));
    }

    private static List<String> bodyFor(int page) {
        return switch (page) {
            case 0 -> List.of(
                    "&7A permanent, high-risk way to play.",
                    "&7Once enabled, &cONE death &7wipes",
                    "&7your progress and resets you to a",
                    "&7new player on the server.",
                    "",
                    "&7There is &4&lNO undo&7. There is &4&lNO disable&7.",
                    "",
                    "&7Read the next two pages carefully",
                    "&7before you decide.");
            case 1 -> List.of(
                    "&7Wiped completely:",
                    "&c  • &7All claims (and trust list)",
                    "&c  • &7All money",
                    "&c  • &7Personal &f/chest&7 contents",
                    "&c  • &7All pets you own",
                    "&c  • &7Daily and lifetime stats",
                    "&c  • &7Homes, nick, mail",
                    "&c  • &7Spawn point + reroll",
                    "&c  • &7Inventory (vanilla drop)");
            default -> List.of(
                    "&7You keep:",
                    "&a  • &7Vote progress + tokens",
                    "&a  • &7Advancements",
                    "&a  • &7VIP rank (until expiry)",
                    "&a  • &7Right to play as a regular",
                    "&7    player after death",
                    "",
                    "&7Re-entry cooldown: &c24 hours");
        };
    }

    /* ------------------------ items ------------------------ */

    private static ItemStack disabledNextItem(HardcorePlugin plugin) {
        long sec = plugin.getConfig().getLong("gui.read-delay-seconds", 10);
        return makeItem(Material.GRAY_STAINED_GLASS_PANE,
                "&7&lWait... read first",
                List.of("&8Available in " + sec + " seconds"));
    }

    private static ItemStack enabledNextItem(int page) {
        boolean lastPage = (page == 2);
        String name = lastPage ? "&a&l✓ I understand ▶" : "&a&lNext ▶";
        return makeItem(Material.LIME_STAINED_GLASS_PANE, name,
                List.of("&7Click to continue"));
    }

    private static ItemStack lineItem(String legacyText) {
        // Each line shown as a paper item with the line as its display name.
        // Empty lines render as a thin transparent placeholder.
        if (legacyText.isEmpty()) {
            return makeItem(Material.GLASS_PANE, " ", List.of());
        }
        return makeItem(Material.PAPER, legacyText, List.of());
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

    private static ItemStack navItem(Material mat, String name, String desc) {
        return makeItem(mat, name, List.of(desc));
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

    /** Helper mirroring the gray-vs-green check used by the click listener. */
    public static boolean isReadDelayElapsed(HardcorePlugin plugin, HardcoreGuiHolder.InfoHolder h) {
        long delayMs = plugin.getConfig().getLong("gui.read-delay-seconds", 10) * 1000L;
        return System.currentTimeMillis() - h.openedAtMillis() >= delayMs;
    }
}
