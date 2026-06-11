package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.logging.Logger;

/** MelocetEarn stats live in plugins/MelocetEarn/stats.yml under players.&lt;uuid&gt;. */
public class EarnHandler extends YamlSectionHandler {

    private final Logger log;

    public EarnHandler(Logger log) {
        super("MelocetEarn", "stats.yml", "players", log);
        this.log = log;
    }

    @Override
    public String id() { return "earn"; }

    @Override
    public void wipe(UUID playerId, Player p) {
        super.wipe(playerId, p);
        CacheInvalidator.removeFromManagerMap(log, "MelocetEarn",
                "statsManager", "stats", playerId);
    }

    @Override
    public void restore(UUID playerId, Player p, java.io.File backupDir) {
        super.restore(playerId, p, backupDir);
        // StatsManager.get() does computeIfAbsent(id, PlayerStats::new) -
        // creates an EMPTY stats record on miss instead of loading from yml.
        // So we trigger a full reload after writing the yml back.
        CacheInvalidator.triggerReload(log, "MelocetEarn", "statsManager");
    }
}
