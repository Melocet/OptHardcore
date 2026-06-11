package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Vault economy: snapshot the balance, then on wipe pull all money down to
 * zero and re-deposit the configured post-wipe starting amount.
 */
public class EconomyHandler implements BackupHandler {

    private final Logger log;
    private final double postWipeBalance;
    private Economy econ;

    public EconomyHandler(Logger log, double postWipeBalance) {
        this.log = log;
        this.postWipeBalance = postWipeBalance;
    }

    @Override
    public String id() { return "economy"; }

    @Override
    public boolean isAvailable() {
        if (econ != null) return true;
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp =
                Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        if (!isAvailable()) return;
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        double balance = econ.getBalance(off);
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("balance", balance);
        try {
            cfg.save(new File(backupDir, id() + ".yml"));
        } catch (IOException e) {
            log.warning("[backup:economy] save failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        if (!isAvailable()) return;
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        double bal = econ.getBalance(off);
        if (bal > 0) econ.withdrawPlayer(off, bal);
        if (postWipeBalance > 0) econ.depositPlayer(off, postWipeBalance);
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        if (!isAvailable()) return;
        File f = new File(backupDir, id() + ".yml");
        if (!f.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        double saved = cfg.getDouble("balance");
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        double current = econ.getBalance(off);
        if (current > saved) econ.withdrawPlayer(off, current - saved);
        else if (current < saved) econ.depositPlayer(off, saved - current);
    }
}
