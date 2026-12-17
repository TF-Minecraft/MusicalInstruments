package net.tfminecraft.musicalinstruments.util;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Channel;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SharedText;

/**
 * The plugin's wording, from {@code messages.yml}. Until {@link #load} it is the copy in the jar.
 *
 * <p>Placeholders are passed as name and value in turn. A {@link Component} value keeps its colours, anything else,
 * such as a song title, is inserted as plain text.
 */
public final class Texts {
    private static volatile PluginMessages messages = PluginMessages.bundled(Texts.class);
    /** Plain words of screens that are redrawn many times a second. */
    private static final Map<String, String> FIXED = new ConcurrentHashMap<>();

    private Texts() {
    }

    public static void load(Plugin plugin) {
        messages = PluginMessages.load(plugin);
        FIXED.clear();
    }

    /** Reads the file again, keeping the old texts if it is broken. */
    public static void reload() {
        messages.reload();
        FIXED.clear();
    }

    /** Whether the server's file is broken or holds texts that cannot be used; the log lists them. */
    public static boolean hasProblems() {
        return !messages.problems().isEmpty();
    }

    public static Message get(MessageType type, String key, Object... values) {
        return messages.get(key, type, args(values));
    }

    public static void info(CommandSender to, String key, Object... values) {
        get(MessageType.INFO, key, values).send(to);
    }

    public static void success(CommandSender to, String key, Object... values) {
        get(MessageType.SUCCESS, key, values).send(to);
    }

    /** Refused or failed, with something to read: chat. */
    public static void error(CommandSender to, String key, Object... values) {
        get(MessageType.ERROR, key, values).send(to);
    }

    public static void warning(CommandSender to, String key, Object... values) {
        get(MessageType.WARNING, key, values).send(to);
    }

    /** A simple refusal above the hotbar, or in chat when a menu or the recording display covers that. */
    public static void denied(CommandSender to, boolean barTaken, String key, Object... values) {
        visible(get(MessageType.DENIED, key, values), barTaken).send(to);
    }

    /** What happens right now, above the hotbar. */
    public static void progress(CommandSender to, String key, Object... values) {
        get(MessageType.PROGRESS, key, values).send(to);
    }

    /** A line of a longer answer to a command. */
    public static void list(CommandSender to, String key, Object... values) {
        get(MessageType.LIST, key, values).send(to);
    }

    public static void usage(CommandSender to, String key, Object... values) {
        get(MessageType.USAGE, key, values).send(to);
    }

    /** Staff only; the message names the plugin. */
    public static void staff(CommandSender to, String key, Object... values) {
        get(MessageType.STAFF, key, values).send(to);
    }

    /** Wording every plugin shares, without the sound it plays for errors: this plugin is for music. */
    public static void shared(CommandSender to, SharedText text) {
        to.sendMessage(messages.shared(text).component()); // style-ok: the shared text without its sound
    }

    /** Wording from another config file, which may use the same tags as messages.yml or old colour codes. */
    public static void configured(CommandSender to, String text) {
        messages.text(text, MessageType.LIST).send(to);
    }

    /** A message moved to chat if it would be above the hotbar while something covers that. */
    public static Message visible(Message message, boolean barTaken) {
        return barTaken && message.channels().contains(Channel.ACTION_BAR) ? message.on(Channel.CHAT) : message;
    }

    /** A part of another text, or a text on a dialog. */
    public static Component part(String key, Object... values) {
        return get(MessageType.INFO, key, values).component();
    }

    /** Only the characters, kept until the next reload. */
    public static String fixed(String key, Object... values) {
        return FIXED.computeIfAbsent(key + List.of(values), id -> get(MessageType.INFO, key, values).plain());
    }

    /** A menu title, in the colours for a light background. */
    public static Component menuTitle(String key) {
        return get(MessageType.INFO, key).onLightBackground().component();
    }

    /** Lines for an item in a menu: its name, then its lore. */
    public static List<Component> lines(String key, Object... values) {
        return get(MessageType.INFO, key, values).itemLines();
    }

    /** A button word every plugin shares, such as back or close. */
    public static Component button(String id) {
        return messages.button(id).component();
    }

    private static Arg[] args(Object... values) {
        Arg[] args = new Arg[values.length / 2];
        for (int i = 0; i < args.length; i++) {
            String name = (String) values[2 * i];
            Object value = values[2 * i + 1];
            args[i] = value instanceof Component part ? Arg.component(name, part) : Arg.text(name, value);
        }
        return args;
    }
}
