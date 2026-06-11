package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.logging.Logger;

/** MelocetShops keeps all listings in plugins/MelocetShops/shops.yml under shops.&lt;uuid&gt;. */
public class ShopsHandler extends YamlSectionHandler {

    private final Logger log;

    public ShopsHandler(Logger log) {
        super("MelocetShops", "shops.yml", "shops", log);
        this.log = log;
    }

    @Override
    public String id() { return "shops"; }

    @Override
    public void wipe(UUID playerId, Player p) {
        super.wipe(playerId, p);
        // Remove the player's Shop entry from the in-memory shops map so
        // ShopManager's next saveAsync() doesn't re-write the listings.
        CacheInvalidator.removeFromManagerMap(log, "MelocetShops",
                "shops", "shops", playerId);
    }

    @Override
    public void restore(UUID playerId, Player p, java.io.File backupDir) {
        super.restore(playerId, p, backupDir);
        // ShopManager.getOrCreate uses computeIfAbsent with `Shop::new`, so
        // invalidating doesn't pull from yml - we have to call load() to
        // refill the entire shops map from disk.
        CacheInvalidator.triggerReload(log, "MelocetShops", "shops");
    }
}
