package net.tfminecraft.musicalinstruments.studio;

import net.tfminecraft.musicalinstruments.util.Texts;
import net.tfminecraft.tlibs.feedback.SharedText;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class StudioCommand implements CommandExecutor, TabCompleter {
    private static final List<String> EDIT = List.of("new", "title", "studio", "projects", "open", "status", "record", "stop", "keep",
            "discard", "preview", "volume", "mute", "remove", "bpm", "metronome", "blank", "publish", "reset", "help");
    private final StudioService studio;
    private final StudioMenu menu;

    public StudioCommand(StudioService studio, StudioMenu menu) {
        this.studio = studio;
        this.menu = menu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Texts.shared(sender, SharedText.PLAYERS_ONLY);
            return true;
        }
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (!player.hasPermission(action.equals("copy") ? "instruments.copy" : "instruments.record")) {
            Texts.shared(player, SharedText.NO_PERMISSION);
            return true;
        }
        try {
            if (action.equals("studio") && !player.hasPermission("instruments.studio")) {
                throw Refusal.error("music.studio-is-staff");
            }
            switch (action) {
                case "new" -> {
                    need(args, 2, "new <title>");
                    studio.create(player, title(args), false);
                    Texts.success(player, "project.created");
                }
                case "title" -> {
                    need(args, 2, "title <title>");
                    Project project = studio.requireProject(player);
                    Song song = project.song();
                    studio.edit(player, new Project(new Song(song.id(), song.owner(), song.author(), title(args), song.tracks()),
                            project.pending(), project.bpm(), project.metronome()));
                    Texts.success(player, "project.renamed");
                }
                case "studio" -> menu.open(player, null);
                case "projects" -> {
                    var projects = studio.listProjects(player);
                    if (projects.isEmpty()) Texts.info(player, "music.no-projects");
                    for (ProjectSummary project : projects) Texts.list(player, "music.project", "title", project.title(), "id", project.id());
                }
                case "open" -> {
                    need(args, 2, "open <project-id>");
                    UUID id;
                    try { id = UUID.fromString(args[1]); }
                    catch (IllegalArgumentException ex) { throw Refusal.error("music.use-project-id"); }
                    studio.selectProject(player, id);
                    Texts.success(player, "project.opened", "title", studio.requireProject(player).song().title());
                }
                case "record" -> {
                    need(args, 2, "record <track>");
                    studio.record(player, integer(args[1]));
                }
                case "stop" -> studio.stop(player);
                case "keep" -> {
                    studio.edit(player, studio.requireProject(player).accept());
                    Texts.success(player, "recording.kept");
                }
                case "discard" -> {
                    studio.edit(player, studio.requireProject(player).discard());
                    Texts.success(player, "recording.discarded");
                }
                case "preview" -> {
                    if (args.length > 1 && !args[1].equalsIgnoreCase("take")) {
                        throw Refusal.usage("preview [take]");
                    }
                    studio.preview(player, args.length > 1);
                }
                case "volume", "mute", "remove" -> {
                    need(args, action.equals("volume") ? 3 : 2,
                            action + " <track>" + (action.equals("volume") ? " <0-2>" : ""));
                    Project project = studio.requireProject(player);
                    int slot = integer(args[1]);
                    Track track = project.song().track(slot);
                    if (track == null) {
                        throw Refusal.error("recording.no-saved-take");
                    }
                    Song song = switch (action) {
                        case "volume" -> project.song().replace(track.mix(gain(args[2]), track.muted()));
                        case "mute" -> project.song().replace(track.mix(track.gain(), !track.muted()));
                        default -> project.song().remove(slot);
                    };
                    studio.edit(player, new Project(song, project.pending(), project.bpm(), project.metronome()));
                    Texts.success(player, "project.track-changed", "track", slot);
                }
                case "bpm" -> {
                    need(args, 2, "bpm <40-240>");
                    Project project = studio.requireProject(player);
                    studio.edit(player, new Project(project.song(), project.pending(), integer(args[1]), project.metronome()));
                    Texts.success(player, "project.tempo-changed");
                }
                case "metronome" -> {
                    need(args, 2, "metronome <on|off>");
                    if (!args[1].equalsIgnoreCase("on") && !args[1].equalsIgnoreCase("off")) {
                        throw Refusal.usage("metronome <on|off>");
                    }
                    Project project = studio.requireProject(player);
                    boolean on = args[1].equalsIgnoreCase("on");
                    studio.edit(player, new Project(project.song(), project.pending(), project.bpm(), on));
                    Texts.success(player, on ? "project.metronome-enabled" : "project.metronome-disabled");
                }
                case "blank" -> studio.makeBlank(player);
                case "publish" -> studio.publish(player);
                case "copy" -> studio.copy(player);
                case "reset" -> {
                    need(args, 2, "reset confirm");
                    if (!args[1].equalsIgnoreCase("confirm")) {
                        throw Refusal.error("music.reset-confirm");
                    }
                    studio.create(player, "Untitled", true);
                    Texts.success(player, "project.cleared");
                }
                case "status" -> status(player);
                default -> help(player);
            }
        } catch (IllegalArgumentException ex) {
            Refusal.tell(player, ex, studio.recording(player));
        } catch (IOException ex) {
            studio.failure(player, ex);
        }
        return true;
    }

    private void status(Player player) throws IOException {
        Project project = studio.requireProject(player);
        Texts.list(player, "music.status.song", "title", project.song().title(),
                "seconds", project.song().lengthTicks() / 20.0, "bpm", project.bpm());
        for (Track track : project.song().tracks()) {
            Texts.list(player, track.muted() ? "music.status.track-muted" : "music.status.track",
                    "track", track.slot(), "notes", track.notes().size(), "volume", track.gain());
        }
        if (project.pending() != null) {
            Texts.list(player, "music.status.take", "track", project.pending().slot());
        }
    }

    private void help(Player player) {
        Texts.list(player, "music.help.projects");
        if (player.hasPermission("instruments.studio")) Texts.list(player, "music.help.staff");
        Texts.list(player, "music.help.recording");
    }

    private void need(String[] args, int count, String usage) {
        if (args.length < count) {
            throw Refusal.usage(usage);
        }
    }

    private String title(String[] args) {
        return String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
    }

    private int integer(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw Refusal.error("music.whole-number");
        }
    }

    private float gain(String value) {
        try {
            float gain = Float.parseFloat(value);
            if (Float.isFinite(gain) && gain >= 0 && gain <= 2) {
                return gain;
            }
        } catch (NumberFormatException ignored) {
            // The error below also handles NaN and infinity.
        }
        throw Refusal.error("music.volume-range");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        List<String> options = List.of();
        if (args.length == 1) {
            var actions = new java.util.ArrayList<String>();
            if (sender.hasPermission("instruments.record")) {
                actions.addAll(EDIT);
                if (!sender.hasPermission("instruments.studio")) actions.remove("studio");
            }
            if (sender.hasPermission("instruments.copy")) {
                actions.add("copy");
            }
            options = actions;
        } else if (args.length == 2 && sender.hasPermission("instruments.record")) {
            options = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "record" -> java.util.stream.IntStream.rangeClosed(1, studio.settings().tracks())
                        .mapToObj(Integer::toString).toList();
                case "open" -> studio.completionProjectIds(player);
                case "volume", "mute", "remove" -> studio.completionTracks(player);
                case "preview" -> List.of("take");
                case "metronome" -> List.of("on", "off");
                case "reset" -> List.of("confirm");
                default -> List.of();
            };
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(prefix)).toList();
    }
}
