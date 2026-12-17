package net.tfminecraft.musicalinstruments.studio;

import net.tfminecraft.musicalinstruments.util.Texts;
import net.kyori.adventure.text.Component;
import net.tfminecraft.musicalinstruments.InstrumentPlugin;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** A bounded project library, horizontal track editor and inventory settings. */
public final class StudioMenu implements Listener {
    private enum Screen { LIBRARY, EDITOR, SETTINGS }
    private final InstrumentPlugin plugin;
    private final StudioService studio;
    private final StudioIcons icons;
    private final StudioDialogs dialogs;
    private final BukkitTask refresher;

    public StudioMenu(InstrumentPlugin plugin, StudioService studio) {
        this(plugin, studio, new StudioIcons(), null);
    }

    StudioMenu(InstrumentPlugin plugin, StudioService studio, StudioIcons icons, StudioDialogs dialogs) {
        this.plugin = plugin;
        this.studio = studio;
        this.icons = icons;
        this.dialogs = dialogs == null ? new StudioDialogs(plugin, studio, this::openProject, this::open) : dialogs;
        refresher = plugin.getServer().getScheduler().runTaskTimer(plugin, this::refresh, 10L, 10L);
    }

    public void open(Player player, Block station) throws IOException { open(player, station, Screen.LIBRARY, 0); }
    public void openProject(Player player, Block station) throws IOException { open(player, station, Screen.EDITOR, 0); }

    private void open(Player player, Block station, Screen screen, int page) throws IOException {
        studio.station().require(player, station);
        StudioIdentity.Token token = studio.token(player);
        UUID projectId = screen == Screen.LIBRARY ? null : studio.requireProject(player).song().id();
        Holder holder = new Holder(token, station == null ? null : station.getLocation(), screen, page, projectId);
        holder.inventory = plugin.getServer().createInventory(holder, screen == Screen.SETTINGS ? 27 : 54,
                Texts.menuTitle(screen == Screen.LIBRARY ? "menu.title.library" : screen == Screen.SETTINGS
                        ? "menu.title.settings" : "menu.title.editor"));
        render(player, holder);
        player.openInventory(holder.inventory);
    }

    private void render(Player player, Holder holder) throws IOException {
        Inventory inventory = holder.inventory;
        int size = holder.screen == Screen.SETTINGS ? 27 : 54;
        ItemStack background = pane(holder.screen != Screen.SETTINGS ? Material.LIGHT_GRAY_STAINED_GLASS_PANE
                : Material.BROWN_STAINED_GLASS_PANE);
        ItemStack frame = pane(holder.screen != Screen.SETTINGS ? Material.BROWN_STAINED_GLASS_PANE
                : Material.LIGHT_GRAY_STAINED_GLASS_PANE);
        for (int index = 0; index < size; index++) inventory.setItem(index, index < 9 || index >= size - 9 ? frame : background);
        holder.choices.clear();
        if (holder.screen == Screen.LIBRARY) { renderLibrary(player, holder); return; }
        inventory.setItem(8, icons.item(Material.BARRIER, Texts.button("close"), List.of()));
        Project project = studio.requireProject(player);
        if (!project.song().id().equals(holder.projectId)) throw Refusal.error("project.changed-active");
        StudioService.Activity activity = studio.activity(player);
        Component status = activity.recording()
                ? Texts.part("menu.status.recording", "track", activity.track(), "time", time(activity.seconds() * 20))
                : Texts.part(activity.previewing() ? "menu.status.listening" : "menu.status.ready");
        show(holder, 0, Material.ARROW, holder.screen == Screen.SETTINGS ? "menu.to-recording" : "menu.to-projects");
        show(holder, 4, Material.MUSIC_DISC_5, "menu.song", "title", project.song().title(),
                "author", project.song().author(), "status", status, "tracks", project.song().tracks().size(),
                "time", time(project.song().lengthTicks()));
        if (holder.screen == Screen.EDITOR) renderTracks(player, holder, project, activity);
        else renderSettings(holder, project);
        holder.project = project;
        holder.activity = activity;
    }

    private void renderLibrary(Player player, Holder holder) throws IOException {
        List<ProjectSummary> projects = studio.listProjects(player);
        show(holder, 4, Material.BOOKSHELF, "menu.library.info", "count", projects.size(), "max", StudioService.MAX_PROJECTS);
        for (int index = 0; index < Math.min(projects.size(), StudioService.MAX_PROJECTS); index++) {
            ProjectSummary project = projects.get(index);
            int slot = 9 + index;
            holder.choices.put(slot, project.id());
            show(holder, slot, Material.MUSIC_DISC_13, "menu.library.song", "title", project.title(),
                    "tracks", project.tracks(), "time", time(project.lengthTicks()),
                    "take", project.pendingSlot() == 0 ? Texts.part("menu.library.no-take")
                            : Texts.part("menu.library.take", "track", project.pendingSlot()));
        }
        if (projects.isEmpty()) show(holder, 22, Material.WRITABLE_BOOK, "menu.library.empty");
        boolean full = projects.size() >= StudioService.MAX_PROJECTS;
        show(holder, 49, full ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK,
                full ? "menu.library.full" : "menu.library.create", "max", StudioService.MAX_PROJECTS);
    }

    private int trackCount(Project project) {
        int saved = project.song().tracks().stream().mapToInt(Track::slot).max().orElse(0);
        return Math.max(studio.settings().tracks(), Math.max(saved, project.pending() == null ? 0 : project.pending().slot()));
    }

    private void renderTracks(Player player, Holder holder, Project project, StudioService.Activity activity) {
        holder.pages = (trackCount(project) + 3) / 4;
        holder.page = Math.clamp(holder.page, 0, holder.pages - 1);
        for (int row = 0; row < 4; row++) {
            int slot = holder.page * 4 + row + 1;
            if (slot > trackCount(project)) break;
            int base = 9 + row * 9;
            Track saved = project.song().track(slot);
            boolean pending = project.pending() != null && project.pending().slot() == slot;
            boolean recording = activity.track() == slot;
            Material material = recording ? Material.RED_CONCRETE : pending ? Material.YELLOW_CONCRETE
                    : saved == null ? Material.GRAY_CONCRETE : Material.LIME_CONCRETE;
            Component state = Texts.part(recording ? "menu.track.state-recording" : pending ? "menu.track.state-take"
                    : saved == null ? "menu.track.state-empty" : "menu.track.state-saved");
            if (saved == null) show(holder, base + 1, material, "menu.track.record-empty", "track", slot, "state", state);
            else show(holder, base + 1, material, "menu.track.record", "track", slot, "state", state,
                    "time", time(saved.lengthTicks()), "notes", saved.notes().size(),
                    "instruments", String.join(", ", saved.notes().stream().map(Note::instrument).distinct().toList()));
            float gain = saved == null ? 1 : saved.gain();
            show(holder, base + 2, Material.COMPARATOR, saved == null ? "menu.track.volume-empty" : "menu.track.volume",
                    "track", slot, "percent", Math.round(gain * 100));
            boolean muted = saved != null && saved.muted();
            show(holder, base + 3, muted ? Material.RED_DYE : Material.LIME_DYE,
                    muted ? "menu.track.muted" : "menu.track.audible", "track", slot);
            show(holder, base + 4, Material.JUKEBOX, "menu.track.listen", "track", slot);
            show(holder, base + 5, Material.NOTE_BLOCK, pending ? "menu.track.listen-take" : "menu.track.listen-no-take", "track", slot);
            show(holder, base + 6, Material.EMERALD, pending ? "menu.track.keep-take" : "menu.track.keep-no-take", "track", slot);
            show(holder, base + 7, Material.FLINT, pending ? "menu.track.discard-take" : "menu.track.discard-no-take", "track", slot);
        }
        if (holder.page > 0) show(holder, 45, Material.ARROW, "menu.previous-tracks");
        show(holder, 49, Material.WRITABLE_BOOK, "menu.guide");
        show(holder, 47, Material.JUKEBOX, "menu.listen-song");
        show(holder, 48, Material.REDSTONE_BLOCK, "menu.stop");
        show(holder, 50, Material.MUSIC_DISC_13, "menu.publish");
        show(holder, 51, Material.NETHER_STAR, "menu.settings");
        if (holder.page + 1 < holder.pages) show(holder, 53, Material.ARROW, "menu.more-tracks");
    }

    private void renderSettings(Holder holder, Project project) {
        show(holder, 11, Material.NAME_TAG, "menu.song-title", "title", project.song().title());
        show(holder, 13, Material.CLOCK, "menu.tempo", "bpm", project.bpm());
        show(holder, 15, Material.BELL, project.metronome() ? "menu.metronome-on" : "menu.metronome-off");
        show(holder, 18, Material.LAVA_BUCKET, "menu.clear");
    }

    /** Puts an icon in the menu: the first line of the text is its name, the rest its lore. */
    private void show(Holder holder, int slot, Material material, String key, Object... values) {
        List<Component> lines = Texts.lines(key, values);
        holder.inventory.setItem(slot, icons.item(material, lines.getFirst(), lines.subList(1, lines.size())));
    }

    private String time(int ticks) { return String.format(Locale.ROOT, "%02d:%02d", ticks / 1200, ticks / 20 % 60); }
    private ItemStack pane(Material material) { return icons.item(material, Component.text(" "), List.of()); }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) return;
        // Normal inventory clicks let the player pick up and put down the physical disc.
        if (event.getRawSlot() >= holder.inventory.getSize()
                && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !studio.current(holder.token, player)
                || event.getRawSlot() < 0 || event.getRawSlot() >= holder.inventory.getSize()
                || !(event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT
                || event.getClick() == ClickType.SHIFT_LEFT || event.getClick() == ClickType.SHIFT_RIGHT)) return;
        int raw = event.getRawSlot();
        ClickType click = event.getClick();
        if (holder.screen == Screen.EDITOR && raw == 50) {
            if (click == ClickType.LEFT || click == ClickType.RIGHT) deposit(player, holder, event.getCursor());
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || !studio.current(holder.token, player) || player.getOpenInventory().getTopInventory() != holder.inventory) return;
            try {
                Block station = studio.station().require(player, holder.station);
                if (raw == 8 && holder.screen != Screen.LIBRARY) { player.closeInventory(); return; }
                if (holder.screen == Screen.LIBRARY) {
                    if (holder.choices.containsKey(raw)) {
                        if (click.isRightClick()) { dialogs.delete(player, holder.station, holder.choices.get(raw)); return; }
                        studio.selectProject(player, holder.choices.get(raw));
                        openProject(player, station);
                    } else if (raw == 49) dialogs.create(player, holder.station);
                    return;
                }
                Project project = studio.requireProject(player);
                if (!project.song().id().equals(holder.projectId)) throw Refusal.error("project.changed-active");
                if (raw == 0) { open(player, station, holder.screen == Screen.SETTINGS ? Screen.EDITOR : Screen.LIBRARY, 0); return; }
                if (raw == 4) { open(player, station, Screen.SETTINGS, 0); return; }
                if (holder.screen == Screen.EDITOR) {
                    if (raw >= 9 && raw < 45) {
                        int track = holder.page * 4 + (raw - 9) / 9 + 1;
                        if (track > trackCount(project)) return;
                        int control = (raw - 9) % 9;
                        Track saved = project.song().track(track);
                        switch (control) {
                            case 1 -> { studio.record(player, track); player.closeInventory(); return; }
                            case 2, 3 -> {
                                if (saved == null) throw Refusal.error("recording.no-track");
                                float gain = control == 3 ? saved.gain() : click.isShiftClick() ? 1
                                        : Math.clamp(saved.gain() + (click.isRightClick() ? -0.25f : 0.25f), 0, 2);
                                studio.edit(player, new Project(project.song().replace(saved.mix(gain, control == 3 ? !saved.muted() : saved.muted())),
                                        project.pending(), project.bpm(), project.metronome()));
                            }
                            case 4 -> studio.previewTrack(player, track);
                            case 5, 6, 7 -> {
                                if (project.pending() == null || project.pending().slot() != track) throw Refusal.error("recording.no-take-here");
                                if (control == 5) studio.preview(player, true);
                                else studio.edit(player, control == 6 ? project.accept() : project.discard());
                            }
                            default -> { return; }
                        }
                    } else switch (raw) {
                        case 45 -> { if (holder.page > 0) open(player, station, Screen.EDITOR, holder.page - 1); return; }
                        case 49 -> { Texts.info(player, "menu.guide-chat"); return; }
                        case 47 -> studio.preview(player, false);
                        case 48 -> studio.stop(player);
                        case 51 -> { open(player, station, Screen.SETTINGS, 0); return; }
                        case 53 -> { if (holder.page + 1 < holder.pages) open(player, station, Screen.EDITOR, holder.page + 1); return; }
                        default -> { return; }
                    }
                } else switch (raw) {
                    case 11 -> { dialogs.rename(player, holder.station); return; }
                    case 13 -> studio.edit(player, new Project(project.song(), project.pending(),
                            Math.clamp(project.bpm() + (click.isRightClick() ? -1 : 1) * (click.isShiftClick() ? 1 : 5), 40, 240), project.metronome()));
                    case 15 -> studio.edit(player, new Project(project.song(), project.pending(), project.bpm(), !project.metronome()));
                    case 18 -> { dialogs.reset(player, holder.station); return; }
                    default -> { return; }
                }
                render(player, holder);
            } catch (IllegalArgumentException ex) { Refusal.tell(player, ex, true); }
            catch (IOException ex) { studio.failure(player, ex); }
        });
    }

    private void deposit(Player player, Holder holder, ItemStack cursor) {
        if (cursor == null || cursor.getAmount() < 1 || cursor.getType() == Material.AIR) {
            Texts.info(player, "disc.pick-up");
            return;
        }
        ItemStack original = cursor.clone();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || !studio.current(holder.token, player) || player.getOpenInventory().getTopInventory() != holder.inventory
                    || !original.equals(player.getItemOnCursor())) return;
            try {
                studio.station().require(player, holder.station);
                Project project = studio.requireProject(player);
                if (!project.song().id().equals(holder.projectId)) throw Refusal.error("project.changed-active");
                if (!studio.discs().musicDisc(original) || original.getAmount() != 1) {
                    throw Refusal.error("disc.place-one");
                }
                if (studio.discs().recorded(original) && (!original.equals(holder.overwriteDisc)
                        || !project.equals(holder.overwriteProject) || System.nanoTime() > holder.overwriteDeadline)) {
                    holder.overwriteDisc = original;
                    holder.overwriteProject = project;
                    holder.overwriteDeadline = System.nanoTime() + java.time.Duration.ofSeconds(10).toNanos();
                    Texts.warning(player, "disc.confirm-overwrite");
                    return;
                }
                player.setItemOnCursor(studio.publishOnDisc(player, original));
                holder.overwriteDisc = null;
                holder.overwriteProject = null;
            } catch (IllegalArgumentException ex) { Refusal.tell(player, ex, true); }
            catch (IOException ex) { studio.failure(player, ex); }
        });
    }

    private void refresh() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!(open(player) instanceof Holder holder)) continue;
            try {
                if (!studio.current(holder.token, player)) { player.closeInventory(); continue; }
                studio.station().require(player, holder.station);
                if (holder.screen == Screen.LIBRARY) continue;
                Project project = studio.requireProject(player);
                if (!project.song().id().equals(holder.projectId)) { open(player, studio.station().require(player, holder.station)); continue; }
                if (project != holder.project || !studio.activity(player).equals(holder.activity)) render(player, holder);
            } catch (IllegalArgumentException ex) { player.closeInventory(); }
            catch (IOException ex) { player.closeInventory(); studio.failure(player, ex); }
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) return;
        if (event.getRawSlots().stream().noneMatch(slot -> slot < holder.inventory.getSize())) return;
        event.setCancelled(true);
        if (holder.screen == Screen.EDITOR && event.getRawSlots().equals(java.util.Set.of(50))
                && event.getWhoClicked() instanceof Player player && studio.current(holder.token, player)) {
            deposit(player, holder, event.getOldCursor());
        }
    }

    public void end(Player player) {
        if (open(player) instanceof Holder) player.closeInventory();
    }

    public void close() {
        refresher.cancel();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (open(player) instanceof Holder) player.closeInventory();
        }
    }

    // The holder of the player's open container; MockBukkit reports no top inventory when none is open.
    private static InventoryHolder open(Player player) {
        return player.getOpenInventory().getTopInventory() instanceof Inventory top ? top.getHolder(false) : null;
    }

    private static final class Holder implements InventoryHolder {
        private final StudioIdentity.Token token;
        private final Location station;
        private final Screen screen;
        private final UUID projectId;
        private final Map<Integer, UUID> choices = new HashMap<>();
        private int page;
        private int pages;
        private Inventory inventory;
        private Project project;
        private StudioService.Activity activity;
        private ItemStack overwriteDisc;
        private Project overwriteProject;
        private long overwriteDeadline;
        private Holder(StudioIdentity.Token token, Location station, Screen screen, int page, UUID projectId) {
            this.token = token; this.station = station; this.screen = screen; this.page = page; this.projectId = projectId;
        }
        @Override public Inventory getInventory() { return inventory; }
    }
}
