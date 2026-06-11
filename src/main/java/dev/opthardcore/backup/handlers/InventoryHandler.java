package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Backs up the player's full inventory + ender chest at death time so the
 * data is recoverable even though vanilla scatters items on the ground.
 *
 * Wipe is a no-op here - vanilla already drops everything on death and
 * MelocetHardcore wants the standard death drop behavior. The on-respawn
 * inventory will be empty.
 */
public class InventoryHandler implements BackupHandler {

    private final Logger log;

    public InventoryHandler(Logger log) {
        this.log = log;
    }

    @Override
    public String id() { return "inventory"; }

    @Override
    public boolean isAvailable() { return true; }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        if (p == null) return;
        YamlConfiguration cfg = new YamlConfiguration();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            cfg.set("inventory." + i, inv.getItem(i));
        }
        ItemStack[] ender = p.getEnderChest().getContents();
        for (int i = 0; i < ender.length; i++) {
            cfg.set("ender." + i, ender[i]);
        }
        cfg.set("xp.level", p.getLevel());
        cfg.set("xp.exp", p.getExp());
        cfg.set("xp.total", p.getTotalExperience());
        cfg.set("health", p.getHealth());
        cfg.set("hunger", p.getFoodLevel());
        cfg.set("saturation", p.getSaturation());
        try {
            cfg.save(new File(backupDir, id() + ".yml"));
        } catch (IOException e) {
            log.warning("[backup:inventory] save failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        // Intentional no-op: vanilla death drop is the wipe.
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        if (p == null) return;
        File f = new File(backupDir, id() + ".yml");
        if (!f.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, cfg.getItemStack("inventory." + i));
        }
        ItemStack[] ender = p.getEnderChest().getContents();
        for (int i = 0; i < ender.length; i++) {
            ender[i] = cfg.getItemStack("ender." + i);
        }
        p.getEnderChest().setContents(ender);
        p.setLevel(cfg.getInt("xp.level"));
        p.setExp((float) cfg.getDouble("xp.exp"));
        p.setTotalExperience(cfg.getInt("xp.total"));
        // Health/hunger restored on demand if needed
    }
}
