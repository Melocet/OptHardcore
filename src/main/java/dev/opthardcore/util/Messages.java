package dev.opthardcore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

public final class Messages {
    private Messages() {}

    public static final String PREFIX = "&c&l❤ &cHardcore &8» &r";

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    public static Component info(String msg)    { return LEGACY.deserialize(PREFIX + "&7" + msg); }
    public static Component success(String msg) { return LEGACY.deserialize(PREFIX + "&a" + msg); }
    public static Component warn(String msg)    { return LEGACY.deserialize(PREFIX + "&6" + msg); }
    public static Component error(String msg)   { return LEGACY.deserialize(PREFIX + "&c" + msg); }
    public static Component plain(String msg)   { return LEGACY.deserialize(msg); }

    public static void sendInfo(CommandSender to, String msg)    { to.sendMessage(info(msg)); }
    public static void sendSuccess(CommandSender to, String msg) { to.sendMessage(success(msg)); }
    public static void sendWarn(CommandSender to, String msg)    { to.sendMessage(warn(msg)); }
    public static void sendError(CommandSender to, String msg)   { to.sendMessage(error(msg)); }
    public static void sendPlain(CommandSender to, String msg)   { to.sendMessage(plain(msg)); }
}
