package net.tfminecraft.musicalinstruments.commands;

import net.tfminecraft.musicalinstruments.Said;
import org.junit.jupiter.api.extension.ExtendWith;
import net.tfminecraft.musicalinstruments.InstrumentPlugin;
import net.tfminecraft.musicalinstruments.keyboard.KeyboardService;
import net.tfminecraft.musicalinstruments.managers.InstrumentManager;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(Said.class)
class InstrumentCommandTest {
    private static final String USAGE = "Usage: /instruments <play|keybinds|list|give|reload>";
    private static final String NO_PERMISSION = "You don't have permission to do that.";
    private static final String PLAYERS_ONLY = "Only players can use this command.";

    private InstrumentPlugin plugin;
    private InstrumentManager manager;
    private InstrumentCommand handler;
    private Command command;
    private PlayerMock player;
    private PlayerMock operator;
    private ConsoleCommandSenderMock console;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        plugin = mock(InstrumentPlugin.class);
        manager = mock(InstrumentManager.class);
        handler = new InstrumentCommand(plugin, manager);
        command = mock(Command.class);
        player = server.addPlayer();
        operator = server.addPlayer();
        operator.setOp(true);
        console = (ConsoleCommandSenderMock) server.getConsoleSender();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static String plain(net.kyori.adventure.text.Component text) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text);
    }

    private void run(CommandSender sender, String... args) {
        assertTrue(handler.onCommand(sender, command, "instruments", args));
    }

    private List<String> complete(CommandSender sender, String... args) {
        return handler.onTabComplete(sender, command, "instruments", args);
    }

    private void loadInstruments(String... instruments) {
        Set<String> loaded = new LinkedHashSet<>(List.of(instruments));
        when(manager.getAllInstruments()).thenReturn(loaded);
    }

    @Test
    void showsUsageWithoutAKnownSubcommand() {
        run(operator);
        assertEquals(USAGE, Said.next(operator));
        run(operator, "tune");
        assertEquals(USAGE, Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void everySubcommandChecksPermission() {
        for (String subcommand : List.of("play", "keybinds", "list", "give", "reload")) {
            run(player, subcommand);
            assertEquals(NO_PERMISSION, plain(player.nextComponentMessage()));
        }
        assertNull(player.nextMessage());
        verifyNoInteractions(plugin, manager);
    }

    @Test
    void playerOnlySubcommandsRejectTheConsole() {
        run(console, "keybinds");
        assertEquals(PLAYERS_ONLY, plain(console.nextComponentMessage()));
        run(console, "give", "lute");
        assertEquals(PLAYERS_ONLY, plain(console.nextComponentMessage()));
        assertNull(Said.next(console));
        verifyNoInteractions(manager);
    }

    @Test
    void keybindsRequireAnOffHandInstrument() {
        run(operator, "keybinds");
        assertEquals("No instrument | Hold one in your off-hand", Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void keybindsSendEachConfiguredLine() {
        ItemStack lute = new ItemStack(Material.PAPER);
        operator.getInventory().setItemInOffHand(lute);
        when(manager.getInstrument(lute)).thenReturn("lute");
        when(manager.getKeybindMessage("lute")).thenReturn("§aUse keys 1-8\n§e1-[C] 2-[D]\n\n");

        run(operator, "KEYBINDS");

        assertEquals("Use keys 1-8\n1-[C] 2-[D]", Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void keybindsFallBackWhenNoMessageIsConfigured() {
        when(manager.getInstrument(any())).thenReturn("lute");

        run(operator, "keybinds");

        assertEquals("This instrument has no key guide.", Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void listsLoadedInstruments() {
        loadInstruments();
        run(console, "list");
        assertEquals("No instruments are loaded.", Said.next(console));

        loadInstruments("lute", "flute");
        run(console, "list");
        assertEquals("Loaded instruments (2)\nlute, flute", Said.next(console));
        assertNull(Said.next(console));
    }

    @Test
    void giveRequiresAnInstrumentName() {
        run(operator, "give");
        assertEquals("Usage: /instruments give <instrument>", Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void giveRejectsUnknownInstruments() {
        run(operator, "give", "Harp");
        assertEquals("There is no instrument called Harp.", Said.next(operator));
        assertNull(Said.next(operator));
        verify(manager, never()).getInstrumentItem(any());
    }

    @Test
    void giveAddsTheInstrumentToTheInventory() {
        ItemStack lyre = new ItemStack(Material.PAPER);
        when(manager.findInstrument("lyre")).thenReturn("Lyre");
        when(manager.getInstrumentItem("Lyre")).thenReturn(lyre);

        run(operator, "give", "lyre");

        assertTrue(operator.getInventory().containsAtLeast(lyre, 1));
        assertTrue(operator.getWorld().getEntitiesByClass(Item.class).isEmpty());
        assertEquals("You received Lyre.", Said.next(operator));
        assertNull(Said.next(operator));
    }

    @Test
    void giveDropsTheInstrumentWhenTheInventoryIsFull() {
        ItemStack lute = new ItemStack(Material.PAPER);
        when(manager.findInstrument("lute")).thenReturn("lute");
        when(manager.getInstrumentItem("lute")).thenReturn(lute);
        // MockBukkit also fills armour and off-hand slots when adding items.
        for (int slot = 0; slot < operator.getInventory().getSize(); slot++) {
            operator.getInventory().setItem(slot, new ItemStack(Material.DIRT, 64));
        }

        run(operator, "give", "lute");

        Item dropped = operator.getWorld().getEntitiesByClass(Item.class).iterator().next();
        assertTrue(dropped.getItemStack().isSimilar(lute));
        assertEquals("You received lute.", Said.next(operator));
    }

    @Test
    void reloadReloadsConfigAndTemplates() {
        loadInstruments("lute");

        run(console, "reload");

        var order = inOrder(plugin, manager);
        order.verify(plugin).reloadConfig();
        order.verify(manager).loadTemplates();
        assertEquals("Config reloaded. 1 instrument(s) loaded.", Said.next(console));
        assertNull(Said.next(console));
    }

    @Test
    void completesPermittedSubcommands() {
        assertEquals(List.of(), complete(player, ""));
        assertEquals(List.of("play", "keybinds", "list", "give", "reload"), complete(operator, ""));
        assertEquals(List.of("reload"), complete(operator, "R"));
        assertEquals(List.of(), complete(operator, "x"));
    }

    @Test
    void completesInstrumentNamesForGive() {
        // Suggestions keep the config's case; give accepts them through findInstrument.
        loadInstruments("lute", "flute", "Lyre");

        assertEquals(List.of("lute", "Lyre"), complete(operator, "GIVE", "l"));
        assertEquals(List.of(), complete(player, "give", ""));
        assertEquals(List.of(), complete(operator, "list", ""));
        assertEquals(List.of(), complete(operator, "give", "lute", ""));
    }

    @Test
    void playOpensTheKeyboardForTheHeldInstrument() {
        run(operator, "play");
        assertEquals("The instrument keyboard is disabled.", Said.next(operator));

        KeyboardService keyboard = mock(KeyboardService.class);
        when(plugin.getKeyboard()).thenReturn(keyboard);
        run(operator, "play");
        assertEquals("No instrument | Hold one to play it", Said.next(operator));

        when(keyboard.heldInstrument(operator)).thenReturn("lute");
        run(operator, "play");
        verify(keyboard).open(operator, "lute", false);
        assertNull(Said.next(operator));
    }

    @Test
    void staffCanPlayAnyInstrumentByName() {
        KeyboardService keyboard = mock(KeyboardService.class);
        when(plugin.getKeyboard()).thenReturn(keyboard);
        when(manager.findInstrument("Harp")).thenReturn("celtic_harp");

        run(operator, "play", "Harp");
        verify(keyboard).open(operator, "celtic_harp", true);
        run(operator, "play", "kazoo");
        assertEquals("There is no instrument called kazoo.", Said.next(operator));

        // Without the give permission the name is ignored and the held instrument is used.
        player.addAttachment(MockBukkit.createMockPlugin(), "instruments.use", true);
        when(keyboard.heldInstrument(player)).thenReturn("lute");
        run(player, "play", "Harp");
        verify(keyboard).open(player, "lute", false);
    }

    @Test
    void playIsForPlayersOnly() {
        run(console, "play");
        assertEquals(PLAYERS_ONLY, plain(console.nextComponentMessage()));
    }

    @Test
    void completesInstrumentNamesForPlay() {
        loadInstruments("lute", "celtic_harp");
        assertEquals(List.of("celtic_harp"), complete(operator, "play", "c"));
        assertEquals(List.of(), complete(player, "play", ""));
    }
    @Test void consoleAndUseDeniedPlayersOnlySeeUsableInstrumentCommands() {
        loadInstruments("lute");
        assertEquals(List.of("list", "reload"), complete(console, ""));
        assertEquals(List.of(), complete(console, "play", ""));
        assertEquals(List.of(), complete(console, "give", ""));
        player.addAttachment(MockBukkit.createMockPlugin(), "instruments.give", true);
        player.addAttachment(MockBukkit.createMockPlugin(), "instruments.use", false);
        assertFalse(complete(player, "").contains("play"));
        assertEquals(List.of(), complete(player, "play", "L"));
        assertEquals(List.of("lute"), complete(player, "give", "L"));
    }

}
