package dev.opthardcore.backup;

import org.bukkit.entity.Player;

import java.io.File;
import java.util.UUID;

/**
 * One handler per integration point (vanilla inventory, Vault economy,
 * MelocetClaims, MelocetChest, ...). Each handler:
 *
 *   - reports whether the dependent plugin / system is available
 *   - extracts a snapshot of the player's state into a backup directory
 *   - wipes the player's state in the live system
 *   - restores from a backup directory (used by /hardcoreadmin restore)
 *
 * Handlers must be tolerant: if anything fails (plugin missing, IO error)
 * they should log and continue. A single broken integration must not block
 * the death flow.
 */
public interface BackupHandler {

    /** Short ID used in log lines and backup filenames. */
    String id();

    /** True if the dependent plugin/system is available right now. */
    boolean isAvailable();

    /**
     * Snapshot the player's state into the backup directory. Files written
     * inside {@code backupDir} are entirely up to the handler.
     */
    void backup(UUID playerId, Player onlinePlayerOrNull, File backupDir);

    /**
     * Wipe the player's state. This is the destructive step that follows a
     * successful backup.
     */
    void wipe(UUID playerId, Player onlinePlayerOrNull);

    /**
     * Restore the player's state from a previously written backup directory.
     * Should be idempotent / safe to call on a clean state.
     */
    void restore(UUID playerId, Player onlinePlayerOrNull, File backupDir);
}
