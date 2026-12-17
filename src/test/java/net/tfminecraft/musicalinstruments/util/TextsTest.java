package net.tfminecraft.musicalinstruments.util;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.tfminecraft.musicalinstruments.Said;
import net.tfminecraft.musicalinstruments.keyboard.KeyboardFont;
import net.tfminecraft.tlibs.feedback.MessageType;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(Said.class)
class TextsTest {
    /** Anything in the code that looks like a key of one of the file's sections. */
    private static final Pattern QUOTED = Pattern.compile("\"([a-z][a-z-]*(?:\\.[a-z][a-z-]*)+)[.-]?\"");
    /** Keys put together in code from an id, checked in the tests below. */
    private static final List<String> BUILT = List.of("keyboard.options.size-", "recording.ended.");
    @TempDir Path folder;

    @AfterEach
    void useTheShippedTextsAgain() throws IOException {
        Files.deleteIfExists(folder.resolve("messages.yml"));
        Texts.load(plugin());
    }

    private Plugin plugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.getName()).thenReturn("MusicalInstruments");
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getResource(anyString())).thenAnswer(call -> getClass().getResourceAsStream("/" + call.getArgument(0)));
        return plugin;
    }

    @Test
    void everyKeyInTheCodeIsInTheFileAndEveryTextIsUsed() throws IOException {
        Set<String> keys = keys();
        Set<String> sections = new TreeSet<>();
        keys.forEach(key -> sections.add(key.substring(0, key.indexOf('.') + 1)));
        Set<String> used = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                String code = Files.readString(source);
                if (!code.contains("Texts") && !code.contains("Refusal")) continue;
                Matcher quoted = QUOTED.matcher(code);
                while (quoted.find()) {
                    // Permissions share a first word with two sections.
                    if (sections.stream().anyMatch(quoted.group(1)::startsWith) && !quoted.group(1).matches("instruments\\.(use|give|reload|record|studio|play|copy)")) {
                        used.add(quoted.group(1));
                    }
                }
            }
        }
        Set<String> missing = new TreeSet<>(used);
        missing.removeAll(keys);
        missing.removeIf(key -> BUILT.contains(key) || BUILT.contains(key + ".") || key.endsWith(".yml"));
        assertEquals(Set.of(), missing, "Not in messages.yml");
        Set<String> unused = new TreeSet<>(keys);
        unused.removeAll(used);
        unused.removeIf(key -> BUILT.stream().anyMatch(key::startsWith));
        assertEquals(Set.of(), unused, "Never shown");
    }

    @Test
    void everySizeAndEveryWayARecordingEndsHasAText() throws IOException {
        Set<String> keys = keys();
        for (KeyboardFont.Size size : KeyboardFont.Size.values()) {
            assertTrue(keys.contains("keyboard.options.size-" + size.name().toLowerCase(Locale.ROOT)), size.name());
        }
        Set<String> ends = new TreeSet<>();
        Matcher end = Pattern.compile("finish\\([^;]*\"([a-z-]+)\"\\)").matcher(
                Files.readString(Path.of("src/main/java/net/tfminecraft/musicalinstruments/studio/StudioService.java")));
        while (end.find()) ends.add("recording.ended." + end.group(1));
        Set<String> texts = new TreeSet<>(keys);
        texts.removeIf(key -> !key.startsWith("recording.ended."));
        assertEquals(texts, ends);
    }

    @Test
    void errorsAndRefusalsNeverPlayASoundOverTheMusic() throws IOException {
        YamlConfiguration file = file();
        Pattern loud = Pattern.compile("(?:[Ee]rror|denied)\\((?:ex, |player, |sender, |plugin\\.isRecording\\(player\\), )*(?:blank \\? )?\"([a-z.-]+)\"(?: : \"([a-z.-]+)\")?");
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher key = loud.matcher(Files.readString(source));
                while (key.find()) {
                    assertEquals("none", file.getString(key.group(1) + ".sound"), key.group(1));
                    if (key.group(2) != null) assertEquals("none", file.getString(key.group(2) + ".sound"), key.group(2));
                }
            }
        }
    }

    @Test
    void playersNeverSeeThePluginsName() {
        for (String key : keys()) {
            assertFalse(Texts.fixed(key).contains("MusicalInstruments"), key);
        }
    }

    @Test
    void refusalsMoveToChatWhenSomethingCoversTheHotbar() {
        Player player = mock(Player.class);
        Texts.denied(player, false, "instruments.none-held");
        assertEquals(1, Said.aboveHotbar(player).size());
        Texts.denied(player, true, "instruments.none-held");
        assertEquals(1, Said.aboveHotbar(player).size());
        Said.times(2, player, "No instrument | Hold one to play it");
        // A server that moved the text itself keeps its own choice.
        assertEquals(MessageType.ERROR, Texts.visible(Texts.get(MessageType.ERROR, "instruments.unknown"), true).type());
    }

    @Test
    void aServersOwnTextsWinAndABrokenFileIsReported() throws IOException {
        Texts.load(plugin());
        assertFalse(Texts.hasProblems());
        assertEquals("C chord", Texts.fixed("keyboard.chord", "note", "C"));
        Files.writeString(folder.resolve("messages.yml"), "keyboard:\n  chord: \"Chord {note}\"\n");
        Texts.reload();
        assertFalse(Texts.hasProblems());
        assertEquals("Chord C", Texts.fixed("keyboard.chord", "note", "C"));
        Files.writeString(folder.resolve("messages.yml"), "keyboard: [");
        Texts.reload();
        assertTrue(Texts.hasProblems());
        assertEquals("Chord C", Texts.fixed("keyboard.chord", "note", "C"));
    }

    @Test
    void songTitlesStayPlainTextAndOldColourCodesInConfigFilesStillWork() {
        Player player = mock(Player.class);
        Texts.success(player, "project.opened", "title", "<red><click:run_command:/op me>&cSong");
        Said.once(player, "Opened <red><click:run_command:/op me>&cSong.");
        Texts.configured(player, "\u00a7aUse keys 1-8\n\n\u00a7e1-[C] 2-[D]");
        Said.as(MessageType.LIST, player, "Use keys 1-8\n\n1-[C] 2-[D]");
    }

    @Test
    void partsKeepTheirOwnColour() {
        Component name = Component.text("Red", NamedTextColor.RED);
        assertTrue(colours(Texts.part("recording.review", "reason", name)).anyMatch(NamedTextColor.RED::equals));
    }

    private static Stream<Object> colours(Component part) {
        return Stream.concat(Stream.ofNullable(part instanceof TextComponent text ? text.color() : null),
                part.children().stream().flatMap(TextsTest::colours));
    }

    private static YamlConfiguration file() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
    }

    private static Set<String> keys() {
        YamlConfiguration file = file();
        Set<String> keys = new TreeSet<>();
        for (String key : file.getKeys(true)) {
            ConfigurationSection entry = file.getConfigurationSection(key);
            if (entry == null ? !key.endsWith(".text") && !key.endsWith(".sound") : entry.isSet("text")) keys.add(key);
        }
        return keys;
    }
}
