package dev.opthardcore.gui;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import dev.opthardcore.data.HardcoreTier;
import dev.opthardcore.util.MemorialService;
import dev.opthardcore.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.EnumSet;

/**
 * Bedrock-native hardcore sign-up using Cumulus forms.
 *
 * Flow:
 *   openIntro      — intro form summarising hardcore + difficulty buttons
 *   openDifficulty — same as intro but skips the lore (for direct callers)
 *   openConfirm    — ModalForm: Confirm / Cancel, then activates the tier
 *
 * CUSTOM tier is intentionally not implemented as a form. Bedrock players
 * who pick CUSTOM get routed to the chest CustomGui — the modifier toggle
 * matrix doesn't translate cleanly into a single form and CUSTOM is rare.
 */
public final class BedrockHardcoreForm {

    private BedrockHardcoreForm() {}

    public static boolean isBedrock(Player p) {
        try {
            if (Bukkit.getPluginManager().getPlugin("floodgate") == null) return false;
            return FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openIntro(HardcorePlugin plugin, Player p) {
        String content = "§c⚠ Hardcore mode is permanent until death.\n"
                + "§7\n"
                + "§7• §fDeath wipes your inventory, money, /chest, /home, claims, pets, shops.\n"
                + "§7• §fPersonal /spawn is preserved.\n"
                + "§7• §fRe-entry cooldown: §c"
                + plugin.getConfig().getLong("re-entry-cooldown-hours", 24) + "h§f after a wipe.\n"
                + "§7\n"
                + "§ePick a difficulty:";

        SimpleForm form = SimpleForm.builder()
                .title("§4☠ Enter Hardcore ☠")
                .content(content)
                .button("§6⚔ HARD\n§7+20% trade cost, 2-slot /chest, no pets",
                        FormImage.of(FormImage.Type.PATH, "textures/items/iron_ingot"))
                .button("§4☠ INSANE\n§7+120% trade cost, no /chest, no pets",
                        FormImage.of(FormImage.Type.PATH, "textures/items/netherite_scrap"))
                .button("§e⚙ CUSTOM\n§7Pick your own modifiers (advanced)",
                        FormImage.of(FormImage.Type.PATH, "textures/items/comparator"))
                .validResultHandler(result -> {
                    int idx = result.clickedButtonId();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        switch (idx) {
                            case 0 -> openConfirm(plugin, p, HardcoreTier.HARD, true,
                                    EnumSet.noneOf(HardcoreData.Modifier.class));
                            case 1 -> openConfirm(plugin, p, HardcoreTier.INSANE, true,
                                    EnumSet.noneOf(HardcoreData.Modifier.class));
                            case 2 -> openCustom(plugin, p,
                                    EnumSet.noneOf(HardcoreData.Modifier.class),
                                    plugin.getConfig().getBoolean("pvp-default", true));
                            default -> {} // closed
                        }
                    });
                })
                .build();

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form);
    }

    public static void openDifficulty(HardcorePlugin plugin, Player p) {
        // Same surface as the intro — re-uses the form so the player
        // always sees the warnings before choosing.
        openIntro(plugin, p);
    }

    private static void openConfirm(HardcorePlugin plugin, Player p, HardcoreTier tier,
                                    boolean pvpEnabled, EnumSet<HardcoreData.Modifier> mods) {
        String tierName = switch (tier) {
            case HARD -> "§6HARD";
            case INSANE -> "§4INSANE";
            case CUSTOM -> "§eCUSTOM";
        };

        StringBuilder summary = new StringBuilder();
        summary.append("§7You are about to enter §f").append(tierName).append("§7.\n§7\n");
        if (tier == HardcoreTier.CUSTOM) {
            if (mods.isEmpty()) {
                summary.append("§7Modifiers: §8(none)\n");
            } else {
                summary.append("§7Modifiers:\n");
                for (HardcoreData.Modifier m : mods) {
                    summary.append("§c• §7").append(prettyMod(m)).append("\n");
                }
            }
            summary.append("§7PvP: ").append(pvpEnabled ? "§aON" : "§7OFF")
                   .append(" §8(/hardcore pvp to toggle later)\n");
        }
        summary.append("§7\n§c§lThere is no opt-out.\n");
        summary.append("§7Death wipes everything except your personal /spawn.\n");

        ModalForm form = ModalForm.builder()
                .title("§4☠ FINAL CONFIRMATION ☠")
                .content(summary.toString())
                .button1("§c☠ Enter Hardcore")
                .button2("§7Cancel")
                .validResultHandler(result -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (result.clickedButtonId() != 0) {
                        openIntro(plugin, p);
                        return;
                    }
                    long cd = plugin.hardcoreManager().cooldownRemainingMillis(p.getUniqueId());
                    if (cd > 0) {
                        Messages.sendError(p, "You can't enter hardcore yet (cooldown: "
                                + Math.max(1, cd / 1000 / 60) + " minutes left).");
                        return;
                    }
                    activate(plugin, p, tier, pvpEnabled, mods);
                }))
                .build();

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form);
    }

    private static void activate(HardcorePlugin plugin, Player p, HardcoreTier tier,
                                  boolean pvpEnabled, EnumSet<HardcoreData.Modifier> mods) {
        plugin.hardcoreManager().activate(p, tier, pvpEnabled);
        HardcoreData d = plugin.hardcoreManager().get(p.getUniqueId());
        if (d != null && tier == HardcoreTier.CUSTOM && mods != null) {
            d.customModifiers().clear();
            d.customModifiers().addAll(mods);
            plugin.hardcoreManager().store().saveAsync();
        }
        plugin.hardcoreManager().refreshVisuals(p);
        p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.4f, 0.6f);
        Messages.sendSuccess(p, "❤ You are now in HARDCORE mode. Stay sharp.");
        Messages.sendInfo(p, "&7Tip: &eleave the server and reconnect&7 to load hardcore hearts &c❤&7 and the locked difficulty.");
    }

    /* ─────────────────────────  CUSTOM (toggle picker)  ───────────────────────── */

    public static void openCustom(HardcorePlugin plugin, Player p,
                                   EnumSet<HardcoreData.Modifier> selected,
                                   boolean pvpEnabled) {
        // Toggle order — must match indices read in the result handler.
        boolean tNpc20  = selected.contains(HardcoreData.Modifier.NPC_MARKUP_20);
        boolean tNpc120 = selected.contains(HardcoreData.Modifier.NPC_MARKUP_120);
        boolean tChest2 = selected.contains(HardcoreData.Modifier.CHEST_2_SLOT);
        boolean tChestX = selected.contains(HardcoreData.Modifier.CHEST_DISABLED);
        boolean tPetsX  = selected.contains(HardcoreData.Modifier.PETS_DISABLED);

        CustomForm form = CustomForm.builder()
                .title("§e⚙ Custom Hardcore")
                .label("§7Pick the modifiers you want. Death still wipes everything.")
                .toggle("§6NPC Markup +20% §7(pay 20% extra at admin shops)", tNpc20)
                .toggle("§4NPC Markup +120% §7(2.2× cost — overrides +20%)", tNpc120)
                .toggle("§6/chest §climited to 2 slots", tChest2)
                .toggle("§4/chest §cdisabled §7(overrides 2-slot)", tChestX)
                .toggle("§6/pets §cdisabled", tPetsX)
                .toggle("§ePvP enabled (toggle later with /hardcore pvp)", pvpEnabled)
                .validResultHandler(result -> Bukkit.getScheduler().runTask(plugin, () -> {
                    EnumSet<HardcoreData.Modifier> mods = EnumSet.noneOf(HardcoreData.Modifier.class);
                    boolean npc20  = result.asToggle(1);
                    boolean npc120 = result.asToggle(2);
                    boolean chest2 = result.asToggle(3);
                    boolean chestX = result.asToggle(4);
                    boolean petsX  = result.asToggle(5);
                    boolean pvp    = result.asToggle(6);
                    // Apply mutual-exclusion (mirrors chest GUI: higher tier wins)
                    if (npc120) mods.add(HardcoreData.Modifier.NPC_MARKUP_120);
                    else if (npc20) mods.add(HardcoreData.Modifier.NPC_MARKUP_20);
                    if (chestX) mods.add(HardcoreData.Modifier.CHEST_DISABLED);
                    else if (chest2) mods.add(HardcoreData.Modifier.CHEST_2_SLOT);
                    if (petsX) mods.add(HardcoreData.Modifier.PETS_DISABLED);
                    openConfirm(plugin, p, HardcoreTier.CUSTOM, pvp, mods);
                }))
                .closedResultHandler(() -> Bukkit.getScheduler().runTask(plugin,
                        () -> openIntro(plugin, p)))
                .build();

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form);
    }

    private static String prettyMod(HardcoreData.Modifier m) {
        return switch (m) {
            case NPC_MARKUP_20  -> "NPC trades +20%";
            case NPC_MARKUP_120 -> "NPC trades +120%";
            case CHEST_2_SLOT   -> "/chest limited to 2 slots";
            case CHEST_DISABLED -> "/chest disabled";
            case PETS_DISABLED  -> "/pets disabled";
        };
    }

    /* ─────────────────────────  STATUS (already in hardcore)  ───────────────────────── */

    public static void openStatus(HardcorePlugin plugin, Player p, HardcoreData d) {
        StringBuilder sb = new StringBuilder();
        String tierLabel = switch (d.tier()) {
            case HARD -> "§6⚔ HARD";
            case INSANE -> "§4☠ INSANE";
            case CUSTOM -> "§e⚙ CUSTOM";
        };
        sb.append("§7Tier: §f").append(tierLabel).append("\n");
        sb.append("§7Days survived: §a").append(d.survivedDays()).append("\n");
        if (d.tier() == HardcoreTier.CUSTOM) {
            sb.append("§7PvP: ").append(d.pvpEnabled() ? "§aON" : "§7OFF").append("\n");
            if (!d.customModifiers().isEmpty()) {
                sb.append("§7Modifiers:\n");
                for (HardcoreData.Modifier m : d.customModifiers()) {
                    sb.append("§c• §7").append(prettyMod(m)).append("\n");
                }
            }
        } else {
            sb.append("§7PvP: §aON §7(locked)\n");
        }

        SimpleForm.Builder b = SimpleForm.builder()
                .title("§4❤ Hardcore Status")
                .content(sb.toString());

        boolean canToggle = d.tier() == HardcoreTier.CUSTOM;
        if (canToggle) {
            b.button(d.pvpEnabled() ? "§7Disable PvP" : "§aEnable PvP");
        }
        b.button("§7Close");

        b.validResultHandler(result -> {
            int idx = result.clickedButtonId();
            if (canToggle && idx == 0) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    plugin.hardcoreManager().togglePvp(p, !d.pvpEnabled());
                    HardcoreData refreshed = plugin.hardcoreManager().get(p.getUniqueId());
                    if (refreshed != null) openStatus(plugin, p, refreshed);
                });
            }
            // Close = no-op
        });

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), b.build());
    }

    /* ─────────────────────────  COOLDOWN  ───────────────────────── */

    public static void openCooldown(HardcorePlugin plugin, Player p,
                                     long cooldownRemainingMs, MemorialService.Entry lastDeath) {
        long sec = Math.max(0, cooldownRemainingMs / 1000);
        long hours = sec / 3600;
        long minutes = (sec / 60) % 60;
        long seconds = sec % 60;
        String left = hours > 0 ? hours + "h " + minutes + "m"
                : minutes > 0 ? minutes + "m " + seconds + "s"
                : seconds + "s";
        long cdHours = plugin.getConfig().getLong("re-entry-cooldown-hours", 24);

        StringBuilder sb = new StringBuilder();
        sb.append("§c⏳ Cooldown left: §f").append(left).append("\n");
        sb.append("§7Total cooldown after a hardcore death is §c").append(cdHours).append("h§7.\n");
        sb.append("§7\n");
        if (lastDeath != null) {
            sb.append("§7Last run:\n");
            sb.append("§7• Tier: §c").append(lastDeath.tier()).append("\n");
            sb.append("§7• Survived: §a").append(lastDeath.survivedDays())
              .append(" day").append(lastDeath.survivedDays() == 1 ? "" : "s").append("\n");
            if (lastDeath.world() != null && !lastDeath.world().isEmpty()) {
                sb.append("§7• Fell in: §c").append(lastDeath.world()).append("\n");
            }
        }
        sb.append("§7\n§7Reopen /hardcore when the timer hits zero.");

        SimpleForm form = SimpleForm.builder()
                .title("§c⏳ Hardcore Cooldown")
                .content(sb.toString())
                .button("§7Close")
                .build();

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form);
    }

    /* ─────────────────────────  DEATH SUMMARY  ───────────────────────── */

    public static void openDeathSummary(HardcorePlugin plugin, Player p,
                                         HardcoreTier diedTier, int survivedDays) {
        String tierLabel = switch (diedTier) {
            case HARD -> "§6⚔ HARD";
            case INSANE -> "§4☠ INSANE";
            case CUSTOM -> "§e⚙ CUSTOM";
        };
        long cdHours = plugin.getConfig().getLong("re-entry-cooldown-hours", 24);

        String content = "§4☠ You died in hardcore mode.\n§7\n"
                + "§7Tier: §f" + tierLabel + "\n"
                + "§7Survived: §a" + survivedDays + " day" + (survivedDays == 1 ? "" : "s") + "\n"
                + "§7\n"
                + "§7The wipe hit:\n"
                + "§c• §7Inventory + ender chest\n"
                + "§c• §7Money, /chest, /home\n"
                + "§c• §7Claims, pets, shops, Earn stats\n"
                + "§7\n"
                + "§7Re-entry cooldown: §c" + cdHours + "h§7";

        SimpleForm form = SimpleForm.builder()
                .title("§4☠ Hardcore Death")
                .content(content)
                .button("§7Close")
                .build();

        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form);
    }
}
