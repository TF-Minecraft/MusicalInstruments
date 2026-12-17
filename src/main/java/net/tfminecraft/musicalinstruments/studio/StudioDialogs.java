package net.tfminecraft.musicalinstruments.studio;

import net.tfminecraft.musicalinstruments.util.Texts;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import net.tfminecraft.musicalinstruments.InstrumentPlugin;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native title input and confirmations without routing private input through roleplay chat. */
public final class StudioDialogs {
    @FunctionalInterface
    interface Reopen { void open(Player player, Block station) throws IOException; }
    @FunctionalInterface
    private interface Response { void apply(Player player, DialogResponseView view) throws IOException; }

    private final InstrumentPlugin plugin;
    private final StudioService studio;
    private final Reopen reopen;
    private final Reopen library;

    StudioDialogs(InstrumentPlugin plugin, StudioService studio, Reopen reopen) {
        this(plugin, studio, reopen, reopen);
    }

    StudioDialogs(InstrumentPlugin plugin, StudioService studio, Reopen reopen, Reopen library) {
        this.plugin = plugin;
        this.studio = studio;
        this.reopen = reopen;
        this.library = library;
    }

    public void create(Player player, Location station) throws IOException {
        studio.requireIdle(player);
        StudioIdentity.Token token = studio.token(player);
        studio.requireProjectSpace(player);
        AtomicBoolean used = new AtomicBoolean();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Texts.part("dialog.create.title"))
                        .body(List.of(DialogBody.plainMessage(Texts.part("dialog.create.body"))))
                        .inputs(List.of(DialogInput.text("title", Texts.part("dialog.song-title"))
                                .initial("Untitled").maxLength(64).width(300).build()))
                        .canCloseWithEscape(true).build())
                .type(DialogType.confirmation(
                        ActionButton.create(Texts.part("dialog.create.accept"), null, 150,
                                action(player, token, station, used, (target, view) -> {
                                    String title = view.getText("title");
                                    if (title == null) throw Refusal.error("project.no-title");
                                    studio.create(target, title.strip(), false);
                                })),
                        ActionButton.create(Texts.button("back"), null, 150,
                                action(player, token, station, used, (target, view) -> {}, library)))));
        player.closeInventory();
        player.showDialog(dialog);
    }

    public void rename(Player player, Location station) throws IOException {
        studio.requireIdle(player);
        StudioIdentity.Token token = studio.token(player);
        Project project = studio.requireProject(player);
        AtomicBoolean used = new AtomicBoolean();
        UUID id = project.song().id();
        var accept = action(player, token, station, used, (target, view) -> {
            String title = view.getText("title");
            if (title == null) throw Refusal.error("project.no-title");
            Project current = studio.requireProject(target);
            applySettings(target, id, title, current.bpm(), current.metronome());
        });
        var cancel = action(player, token, station, used, (target, view) -> {});
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Texts.part("dialog.rename.title"))
                        .inputs(List.of(DialogInput.text("title", Texts.part("dialog.song-title"))
                                .initial(project.song().title()).maxLength(64).width(300).build()))
                        .canCloseWithEscape(true).build())
                .type(DialogType.confirmation(
                        ActionButton.create(Texts.part("dialog.rename.accept"), null, 150, accept),
                        ActionButton.create(Texts.button("back"), null, 150, cancel))));
        player.closeInventory();
        player.showDialog(dialog);
    }

    public void reset(Player player, Location station) throws IOException {
        studio.requireIdle(player);
        StudioIdentity.Token token = studio.token(player);
        Project project = studio.requireProject(player);
        AtomicBoolean used = new AtomicBoolean();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Texts.part("dialog.clear.title"))
                        .body(List.of(DialogBody.plainMessage(Texts.part(
                                "dialog.clear.body", "title", project.song().title())))).canCloseWithEscape(true).build())
                .type(DialogType.confirmation(
                        ActionButton.create(Texts.part("dialog.clear.accept"), null, 150,
                                action(player, token, station, used, (target, view) -> {
                                    if (!studio.requireProject(target).equals(project)) {
                                        throw Refusal.error("project.changed-clear");
                                    }
                                    studio.create(target, "Untitled", true);
                                })),
                        ActionButton.create(Texts.part("dialog.clear.cancel"), null, 150,
                                action(player, token, station, used, (target, view) -> {})))));
        player.closeInventory();
        player.showDialog(dialog);
    }

    public void delete(Player player, Location station, UUID id) throws IOException {
        studio.requireIdle(player);
        StudioIdentity.Token token = studio.token(player);
        Project project = studio.project(player, id);
        AtomicBoolean used = new AtomicBoolean();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Texts.part("dialog.delete.title"))
                        .body(List.of(DialogBody.plainMessage(Texts.part(
                                "dialog.delete.body", "title", project.song().title()))))
                        .canCloseWithEscape(true).build())
                .type(DialogType.confirmation(
                        ActionButton.create(Texts.part("dialog.delete.accept"), null, 150,
                                action(player, token, station, used, (target, view) -> studio.deleteProject(target, project), library)),
                        ActionButton.create(Texts.part("dialog.delete.cancel"), null, 150,
                                action(player, token, station, used, (target, view) -> {}, library)))));
        player.closeInventory();
        player.showDialog(dialog);
    }

    void applySettings(Player player, UUID projectId, String title, int bpm, boolean metronome) throws IOException {
        Project project = studio.requireProject(player);
        Song song = project.song();
        if (!song.id().equals(projectId)) {
            throw Refusal.error("project.changed-settings");
        }
        studio.edit(player, new Project(new Song(song.id(), song.owner(), song.author(), title.strip(), song.tracks()),
                project.pending(), bpm, metronome));
    }

    private DialogAction action(Player owner, StudioIdentity.Token token, Location station, AtomicBoolean used, Response response) {
        return action(owner, token, station, used, response, reopen);
    }

    // The token only binds the click to this session; each response checks ownership again before changing anything.
    private DialogAction action(Player owner, StudioIdentity.Token token, Location station, AtomicBoolean used, Response response, Reopen destination) {
        UUID ownerId = owner.getUniqueId();
        return DialogAction.customClick((view, audience) -> {
            if (!(audience instanceof Player target) || !target.getUniqueId().equals(ownerId)
                    || !used.compareAndSet(false, true) || !plugin.isEnabled()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!target.isOnline() || !studio.current(token, target)) return;
                try {
                    Block block = studio.station().require(target, station);
                    response.apply(target, view);
                    destination.open(target, block);
                } catch (IllegalArgumentException ex) {
                    Refusal.tell(target, ex, studio.recording(target));
                } catch (IOException ex) {
                    studio.failure(target, ex);
                }
            });
        }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build());
    }
}
