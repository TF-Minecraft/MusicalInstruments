package net.tfminecraft.musicalinstruments.commands;

import net.tfminecraft.musicalinstruments.util.Texts;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import net.tfminecraft.musicalinstruments.InstrumentPlugin;
import net.tfminecraft.tlibs.feedback.SharedText;
import net.tfminecraft.musicalinstruments.managers.InstrumentManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// ====================================
// Handles the /instruments command.
// Subcommands: keybinds, list, give, reload.
// ====================================
public class InstrumentCommand implements CommandExecutor, TabCompleter {

    private final InstrumentPlugin plugin;
    private final InstrumentManager manager;

    public InstrumentCommand(InstrumentPlugin plugin, InstrumentManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // Check if the correct subcommand was provided
        if (args.length == 0) {
            Texts.usage(sender, "instruments.usage");
            return true;
        }

        // Handle different subcommands
        switch (args[0].toLowerCase()) {
            case "play":
                if (requirePermission(sender, "instruments.use") && requirePlayer(sender)) {
                    handlePlay((Player) sender, args);
                }
                break;
            case "keybinds":
                if (requirePermission(sender, "instruments.use") && requirePlayer(sender)) {
                    handleKeybinds((Player) sender);
                }
                break;
            case "list":
                if (requirePermission(sender, "instruments.use")) {
                    handleList(sender);
                }
                break;
            case "give":
                if (requirePermission(sender, "instruments.give") && requirePlayer(sender)) {
                    handleGive((Player) sender, args);
                }
                break;
            case "reload":
                if (requirePermission(sender, "instruments.reload")) {
                    handleReload(sender);
                }
                break;
            default:
                Texts.usage(sender, "instruments.usage");
                break;
        }

        return true;
    }

    private boolean requirePermission(CommandSender sender, String permission) {
        if (!sender.hasPermission(permission)) {
            Texts.shared(sender, SharedText.NO_PERMISSION);
            return false;
        }

        return true;
    }

    private boolean requirePlayer(CommandSender sender) {
        if (!(sender instanceof Player)) {
            Texts.shared(sender, SharedText.PLAYERS_ONLY);
            return false;
        }

        return true;
    }

    // ====================================
    // Handles the /instruments keybinds command
    // ====================================
    private void handleKeybinds(Player player) {
        // Check what instrument is in the players off-hand
        String instrument = manager.getInstrument(player.getInventory().getItemInOffHand());

        // If no instrument is found, inform the player (if command is used without an instrument in hand)
        if (instrument == null) {
            Texts.denied(player, plugin.isRecording(player), "instruments.none-in-off-hand");
            return;
        }

        // Get the keybind message from config for this specific instrument
        String keybindMessage = manager.getKeybindMessage(instrument);
        if (keybindMessage != null) {
            Texts.configured(player, keybindMessage.trim());
        } else {
            Texts.info(player, "instruments.no-guide");
        }
    }

    // ====================================
    // Handles the /instruments list command
    // ====================================
    private void handleList(CommandSender sender) {
        var instruments = manager.getAllInstruments();

        if (instruments.isEmpty()) {
            Texts.error(sender, "instruments.none-loaded");
            return;
        }

        Texts.list(sender, "instruments.list", "count", instruments.size(), "instruments", String.join(", ", instruments));
    }

    // ====================================
    // Handles the /instruments play [instrument] command: opens the on-screen keyboard
    // ====================================
    private void handlePlay(Player player, String[] args) {
        if (plugin.getKeyboard() == null) {
            Texts.error(player, "keyboard.disabled");
            return;
        }
        String instrument = plugin.getKeyboard().heldInstrument(player);
        boolean free = false;
        // Staff can open any instrument by name without holding it.
        if (args.length >= 2 && player.hasPermission("instruments.give")) {
            instrument = manager.findInstrument(args[1]);
            free = true;
            if (instrument == null) {
                Texts.error(player, "instruments.unknown", "instrument", args[1]);
                return;
            }
        }
        if (instrument == null) {
            Texts.denied(player, plugin.isRecording(player), "instruments.none-held");
            return;
        }
        plugin.getKeyboard().open(player, instrument, free);
    }

    // ====================================
    // Handles the /instruments give <instrument> command
    // ====================================
    private void handleGive(Player player, String[] args) {
        if (args.length < 2) {
            Texts.usage(player, "instruments.give-usage");
            return;
        }

        // Config keys keep their case, and tab completion suggests them as written.
        String instrument = manager.findInstrument(args[1]);

        if (instrument == null) {
            Texts.error(player, "instruments.unknown", "instrument", args[1]);
            return;
        }

        // Drop whatever does not fit, like vanilla /give.
        for (ItemStack leftover : player.getInventory().addItem(manager.getInstrumentItem(instrument)).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        Texts.success(player, "instruments.given", "instrument", instrument);
    }

    // ====================================
    // Handles the /instruments reload command
    // ====================================
    private void handleReload(CommandSender sender) {
        plugin.reloadConfig();
        Texts.reload();
        manager.loadTemplates();
        Texts.staff(sender, "staff.reloaded", "count", manager.getAllInstruments().size());
        if (Texts.hasProblems()) {
            Texts.staff(sender, "staff.reload-problems");
        }
    }

    // ====================================
    // Provides tab completion for the command
    // When typing /instruments
    // ====================================
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {

        if (args.length == 1) {
            List<String> subcommands = new ArrayList<>();
            if (sender.hasPermission("instruments.use")) {
                if (sender instanceof Player) {
                    subcommands.add("play");
                    subcommands.add("keybinds");
                }
                subcommands.add("list");
            }
            if (sender instanceof Player && sender.hasPermission("instruments.give")) {
                subcommands.add("give");
            }
            if (sender.hasPermission("instruments.reload")) {
                subcommands.add("reload");
            }

            return filterPrefix(subcommands, args[0]);
        }

        if (sender instanceof Player && args.length == 2
                && (args[0].equalsIgnoreCase("give")
                    || args[0].equalsIgnoreCase("play") && sender.hasPermission("instruments.use"))
                && sender.hasPermission("instruments.give")) {
            return filterPrefix(new ArrayList<>(manager.getAllInstruments()), args[1]);
        }

        return Collections.emptyList();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        options.removeIf(option -> !option.toLowerCase().startsWith(lower));

        return options;
    }
}
