package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * Per-player hardcore-hearts trick using NMS reflection only (no ProtocolLib,
 * no compile-time NMS dep, no resource pack). Adapted from cerus/hardcore-hearts
 * but gated on HardcoreManager so non-hardcore players keep their normal hearts.
 *
 * Pipeline:
 *   1. PlayerLoginEvent fires (just after auth, just before JoinGame is sent).
 *   2. We swap the player's private final TextFilter on ServerPlayer with a
 *      java.lang.reflect.Proxy that delegates to the original.
 *   3. The server calls TextFilter.join() right before sending JoinGame. Our
 *      Proxy notices the no-arg call and installs a Netty outbound handler
 *      on the player's Connection channel.
 *   4. When the handler sees ClientboundLoginPacket and the player is hardcore,
 *      it rebuilds the record with hardcore=true and forwards that instead.
 *
 * Trade-offs (vs resource pack):
 *   - Hearts only update on login. Activating /hardcore mid-session requires
 *     a relog. Same for losing hearts after death.
 *   - NMS coupling: any Paper version that renames TextFilter/Connection/
 *     ClientboundLoginPacket components will need re-tuning. We log+skip on
 *     any reflection miss and never crash the join.
 *
 * Toggle via config: hearts-injection.enabled (default true).
 */
public class HardcoreHeartsInjector implements Listener {

    private static final String HANDLER_NAME = "melocet_hardcore_inject";

    private final HardcorePlugin plugin;
    private final boolean ready;

    private Class<?> textFilterClass;
    private Class<?> loginPacketClass;
    private Class<?> connectionClass;

    public HardcoreHeartsInjector(HardcorePlugin plugin) {
        this.plugin = plugin;

        boolean ok;
        try {
            this.textFilterClass = Class.forName("net.minecraft.server.network.TextFilter");
            this.loginPacketClass = Class.forName("net.minecraft.network.protocol.game.ClientboundLoginPacket");
            this.connectionClass = Class.forName("net.minecraft.network.Connection");
            if (!loginPacketClass.isRecord()) {
                throw new IllegalStateException("ClientboundLoginPacket is not a record on this Paper build");
            }
            ok = true;
        } catch (Throwable t) {
            plugin.getLogger().warning("[hearts] NMS classes not resolvable - hearts injection disabled: "
                    + t.getMessage());
            ok = false;
        }
        this.ready = ok;
    }

    public boolean isReady() { return ready; }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLogin(PlayerLoginEvent e) {
        if (!ready) return;
        if (!plugin.getConfig().getBoolean("hearts-injection.enabled", true)) return;

        try {
            Object handle = invokeGetHandle(e.getPlayer());
            if (handle == null) return;
            replaceTextFilter(e.getPlayer().getUniqueId(), handle);
        } catch (Throwable t) {
            plugin.getLogger().warning("[hearts] inject failed for " + e.getPlayer().getName()
                    + ": " + t.getMessage());
        }
    }

    private static Object invokeGetHandle(Player p) throws Exception {
        Method m = p.getClass().getDeclaredMethod("getHandle");
        m.setAccessible(true);
        return m.invoke(p);
    }

    private void replaceTextFilter(UUID uuid, Object serverPlayer) throws Exception {
        Field tfField = findFieldByType(serverPlayer.getClass(), textFilterClass);
        tfField.setAccessible(true);
        final Object original = tfField.get(serverPlayer);
        if (original == null) return;

        AtomicBoolean fired = new AtomicBoolean(false);
        Object spy = Proxy.newProxyInstance(
                textFilterClass.getClassLoader(),
                new Class[]{textFilterClass},
                (proxy, method, args) -> {
                    Object result;
                    try {
                        result = (args == null) ? method.invoke(original) : method.invoke(original, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause() != null ? ex.getCause() : ex;
                    }
                    // The "join" callback is the only no-arg, void-return method called
                    // before JoinGame is sent. Guard with CAS so we install once.
                    if (method.getParameterCount() == 0
                            && method.getReturnType() == void.class
                            && fired.compareAndSet(false, true)) {
                        try {
                            installPipelineHandler(uuid, serverPlayer);
                        } catch (Throwable t) {
                            plugin.getLogger().warning("[hearts] pipeline install failed: " + t.getMessage());
                        }
                    }
                    return result;
                });

        setFinalField(tfField, serverPlayer, spy);
    }

    private void installPipelineHandler(UUID uuid, Object serverPlayer) throws Exception {
        Object listener = findFieldValueByTypePredicate(serverPlayer,
                c -> c.getSimpleName().contains("PacketListener"));
        if (listener == null) {
            throw new IllegalStateException("no packet-listener field on ServerPlayer");
        }

        Object connection = findFieldValueByExactType(listener, connectionClass);
        if (connection == null) {
            throw new IllegalStateException("no Connection field on packet listener");
        }

        Field channelField = findFieldByType(connectionClass, Channel.class);
        channelField.setAccessible(true);
        Channel channel = (Channel) channelField.get(connection);
        if (channel == null) return;
        if (channel.pipeline().get(HANDLER_NAME) != null) return;

        channel.pipeline().addBefore("packet_handler", HANDLER_NAME, new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                Object out = msg;
                if (loginPacketClass.isInstance(msg) && plugin.hardcoreManager().isHardcore(uuid)) {
                    try {
                        out = clonePacketWithHardcore(msg);
                    } catch (Throwable t) {
                        plugin.getLogger().warning("[hearts] login patch failed: " + t.getMessage());
                        out = msg;
                    }
                }
                super.write(ctx, out, promise);
            }
        });
    }

    private Object clonePacketWithHardcore(Object login) throws Exception {
        RecordComponent[] comps = loginPacketClass.getRecordComponents();
        Object[] values = new Object[comps.length];
        Class<?>[] types = new Class[comps.length];
        boolean foundHardcore = false;
        for (int i = 0; i < comps.length; i++) {
            types[i] = comps[i].getType();
            Method acc = comps[i].getAccessor();
            acc.setAccessible(true);
            values[i] = acc.invoke(login);
            if ("hardcore".equals(comps[i].getName())) {
                values[i] = Boolean.TRUE;
                foundHardcore = true;
            }
        }
        if (!foundHardcore) {
            throw new IllegalStateException("ClientboundLoginPacket has no 'hardcore' record component on this build");
        }
        Constructor<?> ctor = loginPacketClass.getDeclaredConstructor(types);
        ctor.setAccessible(true);
        return ctor.newInstance(values);
    }

    private static Field findFieldByType(Class<?> in, Class<?> type) throws NoSuchFieldException {
        Class<?> cur = in;
        while (cur != null && cur != Object.class) {
            for (Field f : cur.getDeclaredFields()) {
                if (f.getType() == type) return f;
            }
            cur = cur.getSuperclass();
        }
        throw new NoSuchFieldException("no field of type " + type.getName() + " in " + in.getName());
    }

    private static Object findFieldValueByExactType(Object instance, Class<?> type) throws Exception {
        Class<?> cur = instance.getClass();
        while (cur != null && cur != Object.class) {
            for (Field f : cur.getDeclaredFields()) {
                if (f.getType() == type) {
                    f.setAccessible(true);
                    return f.get(instance);
                }
            }
            cur = cur.getSuperclass();
        }
        return null;
    }

    private static Object findFieldValueByTypePredicate(Object instance, Predicate<Class<?>> pred) throws Exception {
        Class<?> cur = instance.getClass();
        while (cur != null && cur != Object.class) {
            for (Field f : cur.getDeclaredFields()) {
                if (pred.test(f.getType())) {
                    f.setAccessible(true);
                    return f.get(instance);
                }
            }
            cur = cur.getSuperclass();
        }
        return null;
    }

    @SuppressWarnings({"removal", "deprecation"})
    private static void setFinalField(Field field, Object instance, Object value) throws Exception {
        field.setAccessible(true);
        try {
            Field modField = Field.class.getDeclaredField("modifiers");
            modField.setAccessible(true);
            modField.setInt(field, field.getModifiers() & ~Modifier.FINAL);
            field.set(instance, value);
        } catch (Throwable ignored) {
            Field unsafeF = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeF.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeF.get(null);
            long off = unsafe.objectFieldOffset(field);
            unsafe.putObject(instance, off, value);
        }
    }
}
