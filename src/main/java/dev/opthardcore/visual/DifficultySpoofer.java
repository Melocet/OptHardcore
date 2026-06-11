package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import org.bukkit.Difficulty;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Sends a per-player {@code ClientboundChangeDifficultyPacket} so the F3 +
 * Options screen shows "Difficulty: Hardcore" instead of the actual world
 * difficulty (Normal/Hard/etc.) for hardcore players. Combined with the
 * already-spoofed {@code isHardcore} flag the client renders the proper
 * vanilla-hardcore label + lock icon.
 *
 * Server-side gameplay difficulty is untouched - this is a pure client-side
 * UI lie. NMS reflection only, no compile-time dep.
 */
public class DifficultySpoofer {

    private final HardcorePlugin plugin;
    private final boolean ready;

    private Class<?> nmsDifficultyClass;
    private Class<?> packetClass;
    private Constructor<?> packetCtor;
    private Object hardEnum;

    public DifficultySpoofer(HardcorePlugin plugin) {
        this.plugin = plugin;
        boolean ok = false;
        try {
            nmsDifficultyClass = Class.forName("net.minecraft.world.Difficulty");
            packetClass = Class.forName("net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket");
            packetCtor = packetClass.getDeclaredConstructor(nmsDifficultyClass, boolean.class);
            packetCtor.setAccessible(true);
            hardEnum = lookupNmsDifficulty(Difficulty.HARD);
            ok = (hardEnum != null);
        } catch (Throwable t) {
            plugin.getLogger().warning("[difficulty] NMS resolve failed - spoof disabled: "
                    + t.getMessage());
        }
        this.ready = ok;
    }

    public boolean isReady() { return ready; }

    /** Pretend the world is HARDCORE (hard + locked) for this client. */
    public void sendHardLocked(Player p) {
        if (!ready) return;
        sendDifficulty(p, hardEnum, true);
    }

    /** Restore the real world difficulty for this client. */
    public void sendRealWorld(Player p) {
        if (!ready) return;
        Object real = lookupNmsDifficulty(p.getWorld().getDifficulty());
        if (real == null) return;
        // Bukkit's World API doesn't expose the difficulty-locked flag, but
        // since the lock only matters when isHardcore (which we just cleared)
        // and we never artificially lock vanilla worlds, false is correct here.
        sendDifficulty(p, real, false);
    }

    private void sendDifficulty(Player p, Object nmsDiff, boolean locked) {
        try {
            Object packet = packetCtor.newInstance(nmsDiff, locked);
            Object handle = invokeGetHandle(p);
            Object listener = findPacketListener(handle);
            if (listener == null) return;
            sendPacket(listener, packet);
        } catch (Throwable t) {
            plugin.getLogger().warning("[difficulty] send failed for " + p.getName()
                    + ": " + t.getMessage());
        }
    }

    private Object lookupNmsDifficulty(Difficulty bukkitDiff) {
        if (nmsDifficultyClass == null) return null;
        try {
            Method byId = nmsDifficultyClass.getMethod("byId", int.class);
            return byId.invoke(null, bukkitDiff.getValue());
        } catch (NoSuchMethodException ex) {
            // Try enum lookup by name
            try {
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object e = Enum.valueOf((Class) nmsDifficultyClass, bukkitDiff.name());
                return e;
            } catch (Throwable ignored) { return null; }
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object invokeGetHandle(Player p) throws Exception {
        Method m = p.getClass().getDeclaredMethod("getHandle");
        m.setAccessible(true);
        return m.invoke(p);
    }

    private static Object findPacketListener(Object serverPlayer) throws Exception {
        Class<?> cur = serverPlayer.getClass();
        while (cur != null && cur != Object.class) {
            for (Field f : cur.getDeclaredFields()) {
                if (f.getType().getSimpleName().contains("PacketListener")) {
                    f.setAccessible(true);
                    return f.get(serverPlayer);
                }
            }
            cur = cur.getSuperclass();
        }
        return null;
    }

    private static void sendPacket(Object listener, Object packet) throws Exception {
        // Try send(Packet) - the Mojang-mapped name
        for (Method m : listener.getClass().getMethods()) {
            if (!m.getName().equals("send") || m.getParameterCount() != 1) continue;
            if (m.getParameterTypes()[0].isAssignableFrom(packet.getClass())) {
                m.invoke(listener, packet);
                return;
            }
        }
        throw new NoSuchMethodException("no send(Packet) on " + listener.getClass().getName());
    }
}
