package dev.opthardcore.backup.handlers;

import dev.opthardcore.backup.BackupHandler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Essentials user data lives at plugins/Essentials/userdata/&lt;uuid&gt;.yml.
 *
 * Backup: copy whole file.
 * Wipe:   delete every /sethome via Essentials API (reflection - no compile
 *         dep). Going through the API rather than just deleting userdata.yml
 *         is required because Essentials caches the User object in memory
 *         and rewrites the file on its next save, restoring all the homes
 *         we just blew away. The API path mutates the cached User and
 *         queues a save, so it sticks.
 *         File is also deleted as a belt-and-suspenders safety net in case
 *         the API isn't available (older / forked Essentials).
 * Restore: copy file back. Essentials picks it up on next user reference.
 */
public class EssentialsHandler implements BackupHandler {

    private final Logger log;

    public EssentialsHandler(Logger log) {
        this.log = log;
    }

    @Override
    public String id() { return "essentials"; }

    @Override
    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("Essentials");
    }

    @Override
    public void backup(UUID playerId, Player p, File backupDir) {
        File src = userdataFile(playerId);
        if (src == null || !src.exists()) return;
        File dst = new File(backupDir, id() + ".yml");
        try {
            Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warning("[backup:essentials] copy failed: " + e.getMessage());
        }
    }

    @Override
    public void wipe(UUID playerId, Player p) {
        boolean apiOk = wipeViaApi(playerId);
        if (!apiOk) {
            // Fallback: delete file. Online players may still write back from
            // cache, but for offline players this is sufficient.
            File src = userdataFile(playerId);
            if (src != null && src.exists()) {
                if (!src.delete()) {
                    log.warning("[wipe:essentials] file delete failed: " + src);
                }
            }
        }
    }

    /**
     * Reflective Essentials API call: drop every home via User.delHome(name).
     * Returns true if it ran cleanly (so the file delete fallback can be
     * skipped); false if the API isn't available.
     */
    private boolean wipeViaApi(UUID playerId) {
        Plugin ess = Bukkit.getPluginManager().getPlugin("Essentials");
        if (ess == null) return false;
        try {
            Method getUser = findGetUser(ess.getClass());
            if (getUser == null) return false;

            Object user = (getUser.getParameterTypes()[0] == UUID.class)
                    ? getUser.invoke(ess, playerId)
                    : getUser.invoke(ess, playerId.toString());
            if (user == null) return true; // no User cached - file delete is enough

            Method getHomes = user.getClass().getMethod("getHomes");
            Object raw = getHomes.invoke(user);
            if (!(raw instanceof List<?> list)) return false;

            Method delHome = user.getClass().getMethod("delHome", String.class);
            for (Object name : new ArrayList<>(list)) {
                if (name == null) continue;
                try { delHome.invoke(user, name.toString()); }
                catch (Throwable ex) {
                    log.fine("[wipe:essentials] delHome(" + name + ") failed: " + ex.getMessage());
                }
            }
            return true;
        } catch (Throwable t) {
            log.warning("[wipe:essentials] API path failed (" + t.getClass().getSimpleName()
                    + "): " + t.getMessage());
            return false;
        }
    }

    private static Method findGetUser(Class<?> essClass) {
        try { return essClass.getMethod("getUser", UUID.class); }
        catch (NoSuchMethodException ignored) {}
        try { return essClass.getMethod("getUser", String.class); }
        catch (NoSuchMethodException ignored) {}
        return null;
    }

    @Override
    public void restore(UUID playerId, Player p, File backupDir) {
        File saved = new File(backupDir, id() + ".yml");
        if (!saved.exists()) return;
        File dst = userdataFile(playerId);
        if (dst == null) return;
        try {
            Files.createDirectories(dst.getParentFile().toPath());
            Files.copy(saved.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warning("[restore:essentials] copy failed: " + e.getMessage());
        }
        // Essentials caches User objects in its UserMap. Without invalidation
        // the just-restored userdata.yml is shadowed by the in-memory cache
        // and any save (logout, scheduled flush) silently overwrites the
        // restored homes/balance/etc.
        invalidateUserCache(playerId);
    }

    private void invalidateUserCache(UUID playerId) {
        Plugin ess = Bukkit.getPluginManager().getPlugin("Essentials");
        if (ess == null) return;
        try {
            Method getUserMap = ess.getClass().getMethod("getUserMap");
            Object userMap = getUserMap.invoke(ess);
            // Try the most likely method names across EssentialsX versions.
            for (String name : new String[]{"invalidate", "removeUser", "removeUserFromCache", "invalidateCache"}) {
                try {
                    Method m = userMap.getClass().getMethod(name, UUID.class);
                    m.invoke(userMap, playerId);
                    return;
                } catch (NoSuchMethodException ignored) {}
                try {
                    Method m = userMap.getClass().getMethod(name, String.class);
                    m.invoke(userMap, playerId.toString());
                    return;
                } catch (NoSuchMethodException ignored) {}
            }
            log.fine("[cache:Essentials] no UUID/string-keyed invalidate on UserMap");
        } catch (Throwable ex) {
            log.warning("[cache:Essentials] cache invalidate failed: " + ex.getMessage());
        }
    }

    private static File userdataFile(UUID playerId) {
        var ess = Bukkit.getPluginManager().getPlugin("Essentials");
        if (ess == null) return null;
        return new File(ess.getDataFolder(), "userdata/" + playerId.toString() + ".yml");
    }
}
