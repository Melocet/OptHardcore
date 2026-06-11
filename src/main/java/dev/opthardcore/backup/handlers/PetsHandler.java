package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.CacheInvalidator;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.logging.Logger;

/**
 * MelocetPets per-player data lives at plugins/MelocetPets/playerdata/&lt;uuid&gt;.yml.
 * Wipe also despawns any tagged pet entities found in nearby loaded chunks;
 * MelocetPets' own ChunkLoadEvent sweeper handles ones in unloaded chunks
 * the next time they're visited.
 */
public class PetsHandler extends YamlPerPlayerFileHandler {

    private final Logger log;

    public PetsHandler(Logger log) {
        super("MelocetPets", "playerdata", log);
        this.log = log;
    }

    @Override
    public String id() { return "pets"; }

    @Override
    public void wipe(UUID playerId, Player p) {
        super.wipe(playerId, p);

        // Despawn any tagged pet entities currently nearby.
        if (p != null) {
            Plugin pets = Bukkit.getPluginManager().getPlugin("MelocetPets");
            if (pets != null) {
                NamespacedKey ownerKey = new NamespacedKey(pets, "pet_owner");
                for (Entity nearby : p.getNearbyEntities(64, 64, 64)) {
                    String owner = nearby.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
                    if (owner != null && owner.equalsIgnoreCase(playerId.toString())) {
                        nearby.remove();
                    }
                }
            }
        }

        // Drop the player from MelocetPets' in-memory dataCache so its next
        // save doesn't restore stale ownership state.
        CacheInvalidator.removeFromManagerMap(log, "MelocetPets",
                "getPetManager", "dataCache", playerId);
    }

    @Override
    public void restore(UUID playerId, Player p, java.io.File backupDir) {
        super.restore(playerId, p, backupDir);
        // PetManager.getData() lazy-loads on cache miss, so dropping the
        // entry causes the next access to read the restored yml.
        CacheInvalidator.removeFromManagerMap(log, "MelocetPets",
                "getPetManager", "dataCache", playerId);
    }
}
