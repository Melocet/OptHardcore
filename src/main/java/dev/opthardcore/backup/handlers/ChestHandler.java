package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.UUID;
import java.util.logging.Logger;

/** MelocetChest stores per-player data at plugins/MelocetChest/playerdata/&lt;uuid&gt;.yml. */
public class ChestHandler extends YamlPerPlayerFileHandler {
    private final Logger log;

    public ChestHandler(Logger log) {
        super("MelocetChest", "playerdata", log);
        this.log = log;
    }

    @Override
    public String id() { return "chest"; }

    @Override
    public void wipe(UUID playerId, Player p) {
        super.wipe(playerId, p);
        CacheInvalidator.removeFromManagerMap(log, "MelocetChest",
                "getChestManager", "dataCache", playerId);
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        super.restore(playerId, p, backupDir);
        // ChestManager.getData() is lazy: invalidating dataCache makes it
        // re-read the player's yml on next access.
        CacheInvalidator.removeFromManagerMap(log, "MelocetChest",
                "getChestManager", "dataCache", playerId);
    }
}
