package net.tfminecraft.musicalinstruments;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import net.tfminecraft.tlibs.feedback.Channel;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.SentMessages;
import static org.junit.jupiter.api.Assertions.*;

/** What players and the console were told in this test, as plain text. It also fails a test that left a placeholder empty. */
public final class Said implements BeforeEachCallback, AfterEachCallback {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[a-z_]+}");
    private static final Map<CommandSender, Integer> READ = new IdentityHashMap<>();
    private static SentMessages sent;

    @Override
    public void beforeEach(ExtensionContext context) {
        READ.clear();
        sent = SentMessages.record();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        List<SentMessages.Sent> all = sent.all();
        sent.close();
        for (SentMessages.Sent one : all) {
            assertFalse(PLACEHOLDER.matcher(one.message().plain()).find(), one.toString());
        }
    }

    public static List<String> all(CommandSender to) {
        return sent.all().stream().filter(one -> one.to() == to).map(one -> one.message().plain()).toList();
    }

    /** Only the texts above the hotbar. */
    public static List<String> aboveHotbar(CommandSender to) {
        return sent.all().stream().filter(one -> one.to() == to && one.message().channels().contains(Channel.ACTION_BAR))
                .map(one -> one.message().plain()).toList();
    }

    public static void once(CommandSender to, String fragment) {
        times(1, to, fragment);
    }

    public static void times(int times, CommandSender to, String fragment) {
        List<String> all = all(to);
        assertEquals(times, all.stream().filter(text -> text.contains(fragment)).count(), () -> '"' + fragment + "\" in " + all);
    }

    /** Exactly this text, with this type. */
    public static void as(MessageType type, CommandSender to, String text) {
        sent.assertSent(to, type, text);
    }

    /** The oldest text this player was told and no earlier call returned, or null. */
    public static String next(CommandSender to) {
        List<String> all = all(to);
        int index = READ.getOrDefault(to, 0);
        if (index >= all.size()) return null;
        READ.put(to, index + 1);
        return all.get(index);
    }
}
