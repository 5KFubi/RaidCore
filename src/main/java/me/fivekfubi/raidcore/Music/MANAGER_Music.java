package me.fivekfubi.raidcore.Music;

import io.papermc.paper.registry.data.dialog.ActionButton;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue_Button;
import me.fivekfubi.raidcore.Dialogue.MANAGER_Dialogue;
import me.fivekfubi.raidcore.EVENT_TYPE;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Input.Data.REQUEST_Input;
import me.fivekfubi.raidcore.Input.MANAGER_Input;
import me.fivekfubi.raidcore.Music.Data.*;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import javax.sound.midi.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Music {

    public static final String DIALOGUE_PATH = "Dialogues/music-editor.yml";
    public static final int STEPS_PER_PAGE = 16;

    public static String DEMO_ID = "demo";
    public static int MAX_STEPS = 4096;
    public static int MAX_TRACKS = 99;
    public static int VISIBLE_TRACKS = 7;
    public static int MIN_PITCH = 0;
    public static int MAX_PITCH = 24;
    public static int MIN_DELAY = 1;
    public static int MAX_DELAY = 100;
    public static int MAX_HISTORY = 50;
    public static int DEFAULT_TRACKS = 4;
    public static int DEFAULT_DELAY = 5;
    public static int DEFAULT_STEPS = 16;

    public final Map<String, DATA_Music_instrument> instruments = new LinkedHashMap<>();
    public final List<DATA_Music_button> toolbar = new ArrayList<>();
    public final List<DATA_Music_button> step_options = new ArrayList<>();
    public final Map<String, String> texts = new HashMap<>();

    public final Map<String, DATA_Music> music_cache = new ConcurrentHashMap<>();
    public static final String TOOLBAR_PREFIX = "tb_";
    public static final String STEP_HEADER_PREFIX = "hd_s";
    public static final String STEP_OPTION_PREFIX = "stepopt_";
    public static final String ACTION_UNDO = "tb_undo";
    public static final String ACTION_REDO = "tb_redo";
    public static final String ACTION_TRACK_RENAME = "trkopt_rename";

    public static final String SOUND_PICKER_PATH = "Dialogues/music-sound-picker.yml";
    public static final String SOUND_SEARCH_KEY = "search";
    public static final String SOUND_PREFIX = "sound=";
    public static final String NOTE_BLOCK_SOUND_PREFIX = "block.note_block.";
    public static final String SOUND_ACTION_PREFIX = "snd_";
    public static final String SOUND_PREVIEW_PREFIX = SOUND_ACTION_PREFIX + "prev_";
    public static final String SOUND_PICK_PREFIX = SOUND_ACTION_PREFIX + "pick_";
    public static final String SOUND_PAD_PREFIX = SOUND_ACTION_PREFIX + "pad_";
    public static final String ACTION_SOUND_SEARCH = SOUND_ACTION_PREFIX + "search";
    public static final String ACTION_SOUND_CLEAR = SOUND_ACTION_PREFIX + "clear";
    public static final float SOUND_PREVIEW_VOLUME = 1.0f;
    public static final float SOUND_PREVIEW_PITCH = 1.0f;
    public static int SOUND_PICKER_MAX_RESULTS = 100;

    public static final String KEY_ID = "music-id";
    public static final String KEY_VOLUME = "music-volume";
    public static final String KEY_WORLD = "music-world";
    public static final String KEY_LOCATION = "music-location";
    public static final String KEY_NAME = "music-name";
    public static final String KEY_DELAY = "music-delay";
    public static final String KEY_STEPS = "music-steps";
    public static final String KEY_LOOP = "music-loop";
    public static final String KEY_TRACKS = "music-tracks";
    public static final String KEY_SKIPPED = "music-skipped";
    public static final String KEY_ACTION = "music-action";
    public static final String KEY_SESSION = "music-session";
    public static final String KEY_CHANNEL = "music-channel";
    public static final String KEY_POSITION = "music-position";
    public static final String KEY_ROLL_TRACK = "roll-track";

    public static final String ITEM_TYPE_LIST = "music-list";
    public static final String DYNAMIC_EDITOR = "music-editor";
    public static final String DYNAMIC_ROLL = "music-piano-roll";
    public static final String DYNAMIC_SOUND_PICKER = "music-sound-picker";

    public static final String BUTTON_PREFIX = "music_";
    public static final String HEADER_PREFIX = "hd_";
    public static final String PANEL_PREFIX = "pnl_";
    public static final String PAD_PREFIX = "pad_";
    public static final String BLANK = " ";

    public static final int CELL_W = 20;
    public static final int SOUND_NAME_W = 190;
    public static final int PANEL_W = 46;
    public static final int SMALL_W = 20;
    public static final int WIDE_W = 66;
    public static final int PANEL_ROWS = 7;
    public static final int OPTION_PANEL_ROWS = 3;
    public static final int FIXED_COLUMNS = 4;
    public static final int BEAT_SIZE = 4;
    public static final float DEFAULT_PLAY_VOLUME = 1.0f;
    public static final SoundCategory PLAY_CATEGORY = SoundCategory.RECORDS;

    public static final String ROLL_PATH = "Dialogues/music-piano-roll.yml";
    public static final String ROLL_VOLUME_KEY = "roll_volume";
    public static final String ACTION_ROLL = TOOLBAR_PREFIX + "roll";
    public static final String ROLL_ACTION_PREFIX = "roll_";
    public static final String ROLL_CELL_PREFIX = ROLL_ACTION_PREFIX + "c_";
    public static final String ROLL_PAD_PREFIX = ROLL_ACTION_PREFIX + "pad_";
    public static final String ACTION_ROLL_UP = ROLL_ACTION_PREFIX + "up";
    public static final String ACTION_ROLL_DOWN = ROLL_ACTION_PREFIX + "down";
    public static final String ACTION_ROLL_COPY = ROLL_ACTION_PREFIX + "copy";
    public static final String ACTION_ROLL_PASTE = ROLL_ACTION_PREFIX + "paste";
    public static final String ACTION_ROLL_COPY_NEXT = ROLL_ACTION_PREFIX + "next";
    public static final String ACTION_ROLL_CLEAR_PAGE = ROLL_ACTION_PREFIX + "clear_page";
    public static final String ACTION_ROLL_CLEAR_ALL = ROLL_ACTION_PREFIX + "clear_all";
    public static final String ACTION_TRACK_CLEAR_PAGE = "trkopt_clear_page";
    public static final String ACTION_TRACK_CLEAR_ALL = "trkopt_clear_all";
    public static final String ACTION_CLOSE = TOOLBAR_PREFIX + "close";
    public static final String ACTION_TRACK_UP = TOOLBAR_PREFIX + "trk_up";
    public static final String ACTION_TRACK_DOWN = TOOLBAR_PREFIX + "trk_down";
    public static final String TRACK_ROLL_SUFFIX = "roll";
    public static int ROLL_PITCHES = 7;
    public static final String TRACK_NAME_PREFIX = "Track ";
    public static final String INPUT_DIALOGUE_PATH = "input-text.yml";

    public interface Step_handler {
        void run(Player player, DATA_Music_editor editor, DATA_Music music, int step);
    }

    public record Step_action(BiPredicate<DATA_Music, Integer> active, Step_handler handler) {}

    public final Map<UUID, DATA_Music_editor> editors = new ConcurrentHashMap<>();
    public final Map<String, Step_action> step_actions = build_step_actions();
    public final Map<String, BiPredicate<DATA_Music, DATA_Music_editor>> toolbar_active = build_toolbar_active();

    public void register_default(){
        register_dynamics();
        register_hooks();
        register_music_list();
    }

    public void register_music_list(){
        m_gui.register_item_type(ITEM_TYPE_LIST,
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<DATA_Music> songs = get_sorted();

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= songs.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(KEY_ID, "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    DATA_Music music = songs.get(placed);
                    item_holder.set(KEY_ID, music.id);
                    item_holder.set(KEY_NAME, music.name);
                    item_holder.set(KEY_DELAY, music.delay);
                    item_holder.set(KEY_STEPS, music.steps);
                    item_holder.set(KEY_LOOP, music.loop);
                    item_holder.set(KEY_TRACKS, music.tracks.size());

                    if (render) {
                        inventory.setItem(slot, m_gui.update_item_meta(
                                data.item,
                                data.model_data,
                                data.amount,
                                data.name,
                                data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                    return true;
                },
                true
        );
    }

    public record Button_sink(String plugin_name, String path_string, List<ActionButton> action_buttons, Map<String, Object[]> player_keys, HOLDER holder) {
        public void add(String id, String label, String tooltip, int width){
            DATA_Dialogue_Button button = new DATA_Dialogue_Button();
            button.id      = BUTTON_PREFIX + id;
            button.label   = label;
            button.tooltip = tooltip;
            button.width   = width;

            action_buttons.add(m_dialogue.build_action_button(plugin_name, path_string, button, player_keys, holder));
        }
    }

    public void register_dynamics(){
        m_dialogue.register_dynamic(DYNAMIC_EDITOR, (plugin_name, player, path_string, template, action_buttons, player_keys, global_holder) ->
                build_editor(new Button_sink(plugin_name, path_string, action_buttons, player_keys, global_holder), player));

        m_dialogue.register_dynamic(DYNAMIC_ROLL, (plugin_name, player, path_string, template, action_buttons, player_keys, global_holder) ->
                build_roll(new Button_sink(plugin_name, path_string, action_buttons, player_keys, global_holder), player));

        m_dialogue.register_dynamic(DYNAMIC_SOUND_PICKER, (plugin_name, player, path_string, template, action_buttons, player_keys, global_holder) ->
                build_sound_picker(new Button_sink(plugin_name, path_string, action_buttons, player_keys, global_holder), player));
    }

    public void register_hooks(){
        m_dialogue.register_hook(CORE_NAME, EVENT_TYPE.DIALOG_CLICK, context -> {
            if (!(context.data.get(MANAGER_Input.BUTTON_KEY) instanceof String button_id)) return;

            if (button_id.equals(MANAGER_Input.EXIT_BUTTON)) {
                if (DIALOGUE_PATH.equals(context.path_string)) {
                    close_editor(context.player);
                    m_dialogue.close(context.player);
                } else if (ROLL_PATH.equals(context.path_string)) {
                    leave_piano_roll(context.player);
                }
                return;
            }

            if (button_id.startsWith(BUTTON_PREFIX)) {
                handle_click(context.player, button_id.substring(BUTTON_PREFIX.length()), context.data);
                context.cancelled = true;
            }
        });
    }

    public boolean is_alt_beat(int index){
        return (index / BEAT_SIZE) % 2 != 0;
    }

    public String[] cell(String id, String path, Object... replace){
        return new String[]{id, text(path + ".label", replace), text_or_null(path + ".tooltip", replace)};
    }

    public String[] row(String[] left, String[] right){
        return new String[]{left[0], left[1], left[2], right[0], right[1], right[2]};
    }

    public void add_panel_row(Button_sink sink, String[][] panel, int row){
        String[] cells = row < panel.length ? panel[row] : null;
        for (int c = 0; c < 2; c++) {
            if (cells == null) {
                sink.add(PANEL_PREFIX + row + "_" + c, BLANK, null, PANEL_W);
            } else {
                sink.add(cells[c * 3], cells[c * 3 + 1], cells[c * 3 + 2], PANEL_W);
            }
        }
    }

    public void build_editor(Button_sink sink, Player player){
        DATA_Music_editor editor = get_or_open_editor(player);
        DATA_Music music = editor != null ? get_music(editor.music_id) : null;
        if (music == null) return;

        int playhead = editor.playing ? editor.playhead : -1;
        DATA_Music_note selected = get_selected_note(music, editor);
        boolean track_selected = editor.sel_track >= 0 && editor.sel_track < music.tracks.size();
        boolean step_selected = selected == null && editor.sel_step >= 0 && editor.sel_step < music.steps;

        sink.holder().set(KEY_NAME, music.name);
        sink.holder().set(KEY_DELAY, music.delay);

        String[][] panel = new String[PANEL_ROWS][];
        if (selected != null) {
            panel[0] = row(
                    cell(PANEL_PREFIX + "n1", "panel.note.title"),
                    cell(PANEL_PREFIX + "n2", "panel.note.position", "%track%", editor.selected_track + 1, "%step%", editor.selected_step + 1));
            panel[1] = row(
                    cell("note_apply", "panel.note.apply"),
                    cell(PANEL_PREFIX + "n3", "panel.note.values", "%pitch%", selected.pitch, "%volume%", String.format(Locale.US, "%.1f", selected.volume)));
            panel[2] = row(
                    cell("note_remove", "panel.note.remove"),
                    cell("note_deselect", "panel.note.deselect"));
        }
        if (step_selected) {
            List<String[]> cells = new ArrayList<>();
            cells.add(cell(PANEL_PREFIX + "s1", "panel.step.title", "%step%", editor.sel_step + 1));
            for (DATA_Music_button option : step_options) {
                boolean active = is_step_option_active(option.id, music, editor.sel_step);
                String label = active && option.active_label != null ? option.active_label : option.label;
                cells.add(new String[]{option.id, label, option.tooltip});
            }
            if (cells.size() % 2 != 0) cells.add(new String[]{PANEL_PREFIX + "s_pad", BLANK, null});

            for (int i = 0; i < cells.size() / 2 && i < OPTION_PANEL_ROWS; i++) {
                panel[i] = row(cells.get(i * 2), cells.get(i * 2 + 1));
            }
        }
        if (track_selected) {
            panel[3] = row(
                    cell(ACTION_TRACK_RENAME, "panel.track.title", "%track%", editor.sel_track + 1, "%name%", music.tracks.get(editor.sel_track).name),
                    cell("trkopt_deselect", "panel.track.deselect"));
            panel[4] = row(
                    cell("trkopt_up", "panel.track.up"),
                    cell("trkopt_down", "panel.track.down"));
            panel[5] = row(
                    cell("trkopt_dup", "panel.track.duplicate"),
                    cell("trkopt_del", "panel.track.delete"));
            panel[6] = row(
                    cell(ACTION_TRACK_CLEAR_PAGE, "panel.track.clear-page"),
                    cell(ACTION_TRACK_CLEAR_ALL, "panel.track.clear-all"));
        }

        int panel_row = 0;

        add_panel_row(sink, panel, panel_row++);
        sink.add(HEADER_PREFIX + "f0", BLANK, null, SMALL_W);
        sink.add(HEADER_PREFIX + "f1", BLANK, null, SMALL_W);
        for (DATA_Music_button button : toolbar) {
            boolean active = is_toolbar_active(button.id, music, editor);
            String label = active && button.active_label != null ? button.active_label : button.label;
            sink.add(button.id, label, button.tooltip, button.wide ? WIDE_W : CELL_W);
        }

        add_panel_row(sink, panel, panel_row++);
        sink.add(HEADER_PREFIX + "f3", BLANK, null, SMALL_W);
        sink.add(HEADER_PREFIX + "f2", BLANK, null, SMALL_W);
        sink.add(HEADER_PREFIX + "tracks", text("header.tracks.label"), text_or_null("header.tracks.tooltip"), WIDE_W);
        sink.add(HEADER_PREFIX + "inst", text("header.instrument.label"), text_or_null("header.instrument.tooltip"), WIDE_W);
        for (int i = 0; i < STEPS_PER_PAGE; i++) {
            int step = editor.page * STEPS_PER_PAGE + i;

            String state = is_alt_beat(i) ? "alt" : "normal";
            if (step < get_start(music) || step > get_end(music)) state = "outside";
            if (step == music.start_step) state = "start";
            if (step == music.end_step) state = "end";
            if (step == music.start_step && step == music.end_step) state = "start-end";
            if (step == playhead) state = "playing";

            String label = text("step-number." + state, "%step%", step + 1);
            if (step == editor.sel_step) label = text("step-number.selected", "%text%", label);

            String tooltip = text("step-number.tooltip", "%step%", step + 1);
            if (step == music.start_step) tooltip += text("step-number.tooltip-start");
            if (step == music.end_step) tooltip += text("step-number.tooltip-end");

            sink.add(STEP_HEADER_PREFIX + (step + 1), label, tooltip, CELL_W);
        }

        int first = editor.track_offset;
        int last = Math.min(music.tracks.size(), first + VISIBLE_TRACKS);
        for (int t = first; t < last; t++) {
            DATA_Music_track track = music.tracks.get(t);
            int number = t + 1;
            DATA_Music_instrument instrument = get_instrument(track.instrument);

            add_panel_row(sink, panel, panel_row++);
            sink.add("t" + number + "_" + TRACK_ROLL_SUFFIX, text("track.roll"), text_or_null("track.roll-tooltip", "%track%", number), SMALL_W);
            sink.add("t" + number + "_sel", text(editor.sel_track == t ? "track.selected" : "track.unselected"), text_or_null("track.select-tooltip"), SMALL_W);
            sink.add("t" + number + "_toggle", text(track.muted ? "track.muted" : "track.unmuted", "%name%", track.name), text_or_null("track.mute-tooltip"), WIDE_W);
            sink.add("t" + number + "_inst", instrument != null ? instrument.label : track.instrument, text_or_null("track.instrument-tooltip"), WIDE_W);

            for (int i = 0; i < STEPS_PER_PAGE; i++) {
                int step = editor.page * STEPS_PER_PAGE + i;
                DATA_Music_note note = track.notes.get(step);
                boolean is_selected = editor.selected_track == t && editor.selected_step == step;

                String state;
                String tooltip = text("cell.tooltip", "%track%", number, "%step%", step + 1);
                if (note == null) {
                    state = step == playhead ? "empty-playing" : (is_alt_beat(i) ? "empty-alt" : "empty");
                } else {
                    state = is_selected ? "note-selected" : (step == playhead ? "note-playing" : "note");
                    tooltip += text("cell.tooltip-note", "%pitch%", note.pitch);
                }
                sink.add("t" + number + "_s" + (step + 1), text("cell." + state), tooltip, CELL_W);
            }
        }

        while (panel_row < PANEL_ROWS) {
            add_panel_row(sink, panel, panel_row);
            for (int i = 0; i < FIXED_COLUMNS + STEPS_PER_PAGE; i++) {
                sink.add(PAD_PREFIX + panel_row + "_" + i, BLANK, null, i < 2 ? SMALL_W : (i < 4 ? WIDE_W : CELL_W));
            }
            panel_row++;
        }
    }

    public void build_roll(Button_sink sink, Player player){
        DATA_Music_editor editor = get_editor(player);
        DATA_Music music = editor != null ? get_music(editor.music_id) : null;
        if (music == null || !is_roll_valid(music, editor)) return;

        DATA_Music_track track = music.tracks.get(editor.roll_track);
        int playhead = editor.playing ? editor.playhead : -1;
        String pad = text("roll.pad");

        sink.holder().set(KEY_NAME, music.name);
        sink.holder().set(KEY_DELAY, music.delay);
        sink.holder().set(KEY_ROLL_TRACK, track.name);

        sink.add(ROLL_PAD_PREFIX + "f1", pad, null, SMALL_W);
        for (DATA_Music_button button : toolbar) {
            boolean active = is_toolbar_active(button.id, music, editor);
            String label = active && button.active_label != null ? button.active_label : button.label;
            String tooltip = button.tooltip;

            if (button.id.equals(ACTION_CLOSE)) {
                label = text("roll.back.label");
                tooltip = text_or_null("roll.back.tooltip");
            } else if (button.id.equals(ACTION_TRACK_UP)) {
                tooltip = text_or_null("roll.track-prev.tooltip");
            } else if (button.id.equals(ACTION_TRACK_DOWN)) {
                tooltip = text_or_null("roll.track-next.tooltip");
            }

            sink.add(button.id, label, tooltip, button.wide ? WIDE_W : CELL_W);
        }

        sink.add(ROLL_PAD_PREFIX + "h0", pad, null, SMALL_W);
        sink.add(ACTION_ROLL_UP, text("roll.up.label"), text_or_null("roll.up.tooltip"), WIDE_W);
        sink.add(ACTION_ROLL_DOWN, text("roll.down.label"), text_or_null("roll.down.tooltip"), WIDE_W);
        for (int i = 0; i < STEPS_PER_PAGE; i++) {
            int step = editor.page * STEPS_PER_PAGE + i;
            String state = step == playhead ? "playing" : (is_alt_beat(i) ? "alt" : "normal");
            sink.add(ROLL_PAD_PREFIX + "h" + (i + 1), text("step-number." + state, "%step%", step + 1), null, CELL_W);
        }

        for (int r = 0; r < ROLL_PITCHES; r++) {
            int pitch = editor.roll_top - r;
            if (pitch < MIN_PITCH) break;

            sink.add(ROLL_PAD_PREFIX + "p" + pitch, text("roll.pitch", "%pitch%", pitch), null, SMALL_W);
            String[] first  = {ROLL_PAD_PREFIX + "pa" + pitch, pad, null};
            String[] second = {ROLL_PAD_PREFIX + "pb" + pitch, pad, null};
            if (r == 0) {
                first  = new String[]{ACTION_ROLL_COPY, text("roll.copy.label"), text_or_null("roll.copy.tooltip")};
                second = new String[]{ACTION_ROLL_PASTE, text("roll.paste.label"), text_or_null("roll.paste.tooltip")};
            } else if (r == 1) {
                first  = new String[]{ACTION_ROLL_COPY_NEXT, text("roll.copy-next.label"), text_or_null("roll.copy-next.tooltip")};
            } else if (r == 2) {
                first  = new String[]{ACTION_ROLL_CLEAR_PAGE, text("roll.clear-page.label"), text_or_null("roll.clear-page.tooltip")};
                second = new String[]{ACTION_ROLL_CLEAR_ALL, text("roll.clear-all.label"), text_or_null("roll.clear-all.tooltip")};
            }
            sink.add(first[0], first[1], first[2], WIDE_W);
            sink.add(second[0], second[1], second[2], WIDE_W);

            for (int i = 0; i < STEPS_PER_PAGE; i++) {
                int step = editor.page * STEPS_PER_PAGE + i;
                DATA_Music_note note = track.notes.get(step);
                boolean here = note != null && note.pitch == pitch;

                String state;
                if (here) state = step == playhead ? "note-playing" : "note";
                else state = step == playhead ? "empty-playing" : (is_alt_beat(i) ? "empty-alt" : "empty");

                String tooltip = text("roll.cell.tooltip", "%pitch%", pitch, "%step%", step + 1);
                if (here) tooltip += text("roll.cell.tooltip-note", "%volume%", String.format(Locale.US, "%.1f", note.volume));

                sink.add(ROLL_CELL_PREFIX + pitch + "_" + step, text("cell." + state), tooltip, CELL_W);
            }
        }
    }

    public void build_sound_picker(Button_sink sink, Player player){
        DATA_Music_editor editor = get_editor(player);
        if (editor == null || editor.picker_track == null) return;

        List<String> results = search_sounds(editor.picker_query);
        int shown = Math.min(results.size(), SOUND_PICKER_MAX_RESULTS);
        String current = get_instrument(editor.picker_track.instrument).sound;

        sink.add(SOUND_PAD_PREFIX + 0, text("sound-picker.pad"), null, SMALL_W);
        sink.add(ACTION_SOUND_SEARCH, text("sound-picker.search.label"),
                text_or_null("sound-picker.search.tooltip", "%shown%", shown, "%matches%", results.size(), "%query%", editor.picker_query),
                SOUND_NAME_W);
        sink.add(SOUND_PAD_PREFIX + 1, text("sound-picker.pad"), null, SMALL_W);
        sink.add(ACTION_SOUND_CLEAR, text("sound-picker.clear.label"), text_or_null("sound-picker.clear.tooltip"), SOUND_NAME_W);

        for (int i = 0; i < shown; i++) {
            String sound = results.get(i);
            boolean selected = sound.equals(current);

            sink.add(SOUND_PREVIEW_PREFIX + sound, text("sound-picker.preview.label"),
                    text_or_null("sound-picker.preview.tooltip", "%name%", sound), SMALL_W);
            sink.add(SOUND_PICK_PREFIX + sound, text(selected ? "sound-picker.entry-selected" : "sound-picker.entry", "%name%", sound),
                    text_or_null("sound-picker.entry-tooltip", "%name%", sound), SOUND_NAME_W);
        }
    }

    public void load(){
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("music.yml"));
        if (config_data == null){
            utils.error_message("<white>Could not load <yellow>music.yml<white>, file does not exist.", null);
            return;
        }
        FileConfiguration config = config_data.config;

        String path = "defaults";
        DEMO_ID        = config.getString(path + ".demo-id", DEMO_ID);
        DEFAULT_TRACKS = config.getInt(path + ".tracks", DEFAULT_TRACKS);
        DEFAULT_DELAY  = config.getInt(path + ".delay", DEFAULT_DELAY);
        DEFAULT_STEPS  = config.getInt(path + ".steps", DEFAULT_STEPS);

        path = "limits";
        MAX_STEPS      = config.getInt(path + ".max-steps", MAX_STEPS);
        MAX_TRACKS     = config.getInt(path + ".max-tracks", MAX_TRACKS);
        VISIBLE_TRACKS = config.getInt(path + ".visible-tracks", VISIBLE_TRACKS);
        MIN_DELAY      = config.getInt(path + ".min-delay", MIN_DELAY);
        MAX_DELAY      = config.getInt(path + ".max-delay", MAX_DELAY);
        MIN_PITCH      = config.getInt(path + ".min-pitch", MIN_PITCH);
        MAX_PITCH      = config.getInt(path + ".max-pitch", MAX_PITCH);
        MAX_HISTORY    = config.getInt(path + ".max-history", MAX_HISTORY);
        SOUND_PICKER_MAX_RESULTS = config.getInt(path + ".sound-picker-max-results", SOUND_PICKER_MAX_RESULTS);
        ROLL_PITCHES   = config.getInt(path + ".roll-pitches", ROLL_PITCHES);

        load_instruments(config);
        load_toolbar(config);
        load_step_options(config);
        load_texts(config);

        if (get_music(DEMO_ID) == null) create_music(DEMO_ID);
    }

    public void load_instruments(FileConfiguration config){
        instruments.clear();

        ConfigurationSection section = config.getConfigurationSection("instruments");
        if (section == null){
            utils.warn_message("<white>Path: <yellow>music.yml<white> | Missing 'instruments' section.", new Throwable().getStackTrace()[0]);
            return;
        }

        for (String id : section.getKeys(false)){
            String sound = section.getString(id + ".sound");
            if (sound == null || sound.isEmpty()){
                utils.warn_message("<white>Path: <yellow>music.yml<white> | Missing 'instruments." + id + ".sound', skipping.", new Throwable().getStackTrace()[0]);
                continue;
            }

            DATA_Music_instrument instrument = new DATA_Music_instrument();
            instrument.id    = id;
            instrument.label = section.getString(id + ".label", id);
            instrument.sound = sound;
            instruments.put(id, instrument);
        }
    }

    public void load_toolbar(FileConfiguration config){
        toolbar.clear();

        ConfigurationSection section = config.getConfigurationSection("toolbar");
        if (section == null) return;

        for (String key : section.getKeys(false)){
            DATA_Music_button button = new DATA_Music_button();
            button.id           = TOOLBAR_PREFIX + key.replace('-', '_');
            button.label        = section.getString(key + ".label", key);
            button.active_label = section.getString(key + ".active-label");
            button.tooltip      = section.getString(key + ".tooltip");
            button.wide         = section.getBoolean(key + ".wide", false);
            toolbar.add(button);
        }
    }

    public void load_step_options(FileConfiguration config){
        step_options.clear();

        ConfigurationSection section = config.getConfigurationSection("step-options");
        if (section == null) return;

        for (String key : section.getKeys(false)){
            String id = STEP_OPTION_PREFIX + key;
            if (!step_actions.containsKey(id)){
                utils.warn_message("<white>Path: <yellow>music.yml<white> | Unknown step option '<yellow>" + key + "<white>', skipping.", new Throwable().getStackTrace()[0]);
                continue;
            }

            DATA_Music_button button = new DATA_Music_button();
            button.id           = id;
            button.label        = section.getString(key + ".label", key);
            button.active_label = section.getString(key + ".active-label");
            button.tooltip      = section.getString(key + ".tooltip");
            step_options.add(button);
        }
    }

    public void load_texts(FileConfiguration config){
        texts.clear();

        ConfigurationSection section = config.getConfigurationSection("text");
        if (section == null) return;

        for (String key : section.getKeys(true)){
            if (section.isString(key)) texts.put(key, section.getString(key));
        }
    }

    public String text(String path, Object... replace){
        String value = text_or_null(path, replace);
        return value != null ? value : path;
    }

    public String text_or_null(String path, Object... replace){
        String value = texts.get(path);
        if (value == null) return null;

        for (int i = 0; i + 1 < replace.length; i += 2) {
            value = value.replace(String.valueOf(replace[i]), String.valueOf(replace[i + 1]));
        }
        return value;
    }

    public DATA_Music_instrument get_instrument(String id){
        if (id != null && id.startsWith(SOUND_PREFIX)) {
            String sound = id.substring(SOUND_PREFIX.length());
            DATA_Music_instrument raw = new DATA_Music_instrument();
            raw.id    = id;
            raw.sound = sound;
            raw.label = text("track.sound", "%name%", short_sound_name(sound));
            return raw;
        }

        DATA_Music_instrument instrument = id != null ? instruments.get(id) : null;
        if (instrument != null) return instrument;
        return instruments.values().stream().findFirst().orElse(null);
    }

    public boolean is_toolbar_active(String id, DATA_Music music, DATA_Music_editor editor){
        BiPredicate<DATA_Music, DATA_Music_editor> condition = toolbar_active.get(id);
        return condition != null && condition.test(music, editor);
    }

    public boolean is_step_option_active(String id, DATA_Music music, int step){
        Step_action step_action = step_actions.get(id);
        return step_action != null && step_action.active().test(music, step);
    }

    public DATA_Music create_music(String id){
        if (music_cache.containsKey(id)) return null;

        DATA_Music music = new DATA_Music();
        music.id = id;
        music.name = id;
        music.delay = DEFAULT_DELAY;
        music.steps = DEFAULT_STEPS;
        for (int i = 0; i < DEFAULT_TRACKS; i++) add_track(music);
        music_cache.put(id, music);
        return music;
    }

    public DATA_Music get_music(String id){
        return music_cache.get(id);
    }

    public List<DATA_Music> get_sorted(){
        List<DATA_Music> list = new ArrayList<>(music_cache.values());
        list.sort(Comparator.comparing(m -> m.id, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public DATA_Music_editor open_editor(Player player, String music_id){
        if (!music_cache.containsKey(music_id)) return null;

        DATA_Music_editor old_editor = editors.get(player.getUniqueId());
        if (old_editor != null) stop_play(old_editor, true);

        DATA_Music_editor editor = new DATA_Music_editor();
        editor.player_uuid = player.getUniqueId();
        editor.music_id = music_id;
        editors.put(player.getUniqueId(), editor);
        return editor;
    }

    public DATA_Music_editor get_or_open_editor(Player player){
        DATA_Music_editor editor = editors.get(player.getUniqueId());
        if (editor != null && music_cache.containsKey(editor.music_id)) return editor;

        if (get_music(DEMO_ID) == null) create_music(DEMO_ID);
        return open_editor(player, DEMO_ID);
    }

    public DATA_Music_editor get_editor(Player player){
        return editors.get(player.getUniqueId());
    }

    public void play(Player player, String music_id){
        DATA_Music music = music_cache.get(music_id);
        if (music == null) return;

        DATA_Music_editor editor = open_editor(player, music_id);
        if (editor == null) return;
        start_play(player, music, editor);
    }

    public void edit(Player player, String music_id){
        DATA_Music music = music_cache.get(music_id);
        if (music == null) return;

        DATA_Music_editor editor = open_editor(player, music_id);
        if (editor == null) return;
        m_dialogue.open(CORE_NAME, player, DIALOGUE_PATH, build_prefill(music, editor), null);
    }

    public void close_editor(Player player){
        DATA_Music_editor editor = editors.remove(player.getUniqueId());
        if (editor != null) stop_play(editor, true);
    }

    public void start_play(Player player, DATA_Music music, DATA_Music_editor editor){
        if (editor.playing) return;
        editor.playing = true;
        if (editor.play_step < 0) editor.play_step = get_start(music);

        UUID uuid = player.getUniqueId();
        int[] wait = {0};

        editor.play_task = Bukkit.getScheduler().runTaskTimer(CORE, () -> {
            Player p = Bukkit.getPlayer(uuid);
            DATA_Music_editor current = editors.get(uuid);
            DATA_Music m = current != null ? music_cache.get(current.music_id) : null;
            if (p == null || current != editor || m == null) {
                stop_play(editor, true);
                return;
            }

            if (wait[0] > 0) {
                wait[0]--;
                return;
            }
            wait[0] = m.delay - 1;

            if (editor.play_step > get_end(m)) {
                if (m.loop) {
                    editor.play_step = get_start(m);
                } else {
                    stop_play(editor, true);
                    refresh_dialogue(p, m, editor);
                    return;
                }
            }

            play_step_at(m, editor.play_step, p, null, DEFAULT_PLAY_VOLUME);
            editor.playhead = editor.play_step;
            editor.play_step++;
            refresh_dialogue(p, m, editor);
        }, 0L, 1L);
    }

    public boolean delete_music(String id){
        if (music_cache.remove(id) == null) return false;

        for (DATA_Music_editor editor : new ArrayList<>(editors.values())) {
            if (!id.equals(editor.music_id)) continue;

            editors.remove(editor.player_uuid);
            stop_play(editor, true);

            Player player = Bukkit.getPlayer(editor.player_uuid);
            if (player != null) m_dialogue.close(player);
        }

        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
        return true;
    }

    public static final String MUSIC_PLAY = "play";
    public static final String MUSIC_PLAY_AT = "playat";
    public static final String MUSIC_CREATE = "create";
    public static final String MUSIC_RANDOM = "random";
    public static final String MUSIC_DELETE = "delete";
    public static final String MUSIC_IMPORT = "import";
    public static final String MUSIC_EXPORT = "export";
    public static final String MUSIC_USAGE  = "usage";
    public static final String MUSIC_SKIP = "skip";
    public static final String MUSIC_LOOP = "loop";
    public static final String MUSIC_PAUSE = "pause";
    public static final String MUSIC_RESUME = "resume";
    public static final String MUSIC_REMOVE = "remove";
    public static final String MUSIC_STOP = "stop";
    public static final String MUSIC_LIST = "list";
    public static final String MUSIC_NOW = "now";
    public static final String MUSIC_QUEUE = "queue";
    public static final List<String> MUSIC_ACTIONS = List.of(MUSIC_USAGE, MUSIC_PLAY, MUSIC_PLAY_AT, MUSIC_STOP, MUSIC_LIST, MUSIC_QUEUE, MUSIC_SKIP, MUSIC_PAUSE, MUSIC_RESUME, MUSIC_REMOVE, MUSIC_CREATE, MUSIC_IMPORT, MUSIC_EXPORT, MUSIC_DELETE);
    public static final List<String> MUSIC_MODES = List.of(MUSIC_NOW, MUSIC_QUEUE);

    public static final String CHANNEL_PREFIX = "channel:";
    public static final String ID_PREFIX = "id:";
    public static final int MAX_SESSIONS = 200;

    public record Queued_song(DATA_Music music, float volume, boolean loop, Location location) {}
    public record Play_result(DATA_Music_session session, boolean queued) {}

    // id -> running session
    public final Map<String, DATA_Music_session> sessions = new ConcurrentHashMap<>();
    // target key ("p:<uuid>" or "c:<channel>") -> running session
    public final Map<String, DATA_Music_session> current_songs = new ConcurrentHashMap<>();
    // target key -> queue
    public final Map<String, Deque<Queued_song>> queued_songs = new ConcurrentHashMap<>();
    private final AtomicInteger session_counter = new AtomicInteger();

    public static final double MS_PER_TICK = 50.0;
    public static final int MIDI_RESOLUTION = 480;
    public static final int MIDI_TICKS_PER_STEP = 120;
    public static final Map<String, Integer> INSTRUMENT_PROGRAM = Map.ofEntries(
            Map.entry("HARP", 0), Map.entry("BASS", 33), Map.entry("GUITAR", 25), Map.entry("FLUTE", 73),
            Map.entry("BELL", 9), Map.entry("CHIME", 14), Map.entry("XYLOPHONE", 13), Map.entry("IRON_XYLOPHONE", 11),
            Map.entry("COW_BELL", 113), Map.entry("DIDGERIDOO", 32), Map.entry("BIT", 80), Map.entry("BANJO", 105),
            Map.entry("PLING", 16)
    );
    public static final Map<String, Integer> DRUM_NOTES = Map.of("BASEDRUM", 36, "SNARE", 38, "HAT", 42);

    public int[] export_midi(DATA_Music music, File file) throws Exception {
        Sequence sequence = new Sequence(Sequence.PPQ, MIDI_RESOLUTION);

        int micros = Math.min(0xFFFFFF, music.delay * 200000);
        javax.sound.midi.Track tempo_track = sequence.createTrack();
        tempo_track.add(new MidiEvent(new MetaMessage(0x51, new byte[]{(byte) (micros >> 16), (byte) (micros >> 8), (byte) micros}, 3), 0));

        int channel = 0;
        int exported = 0;
        int skipped = 0;
        for (DATA_Music_track track : music.tracks) {
            if (track.muted || track.notes.isEmpty()) continue;

            Integer drum_note = DRUM_NOTES.get(track.instrument);
            int midi_channel = MIDI_DRUM_CHANNEL;
            if (drum_note == null) {
                if (channel == MIDI_DRUM_CHANNEL) channel++;
                if (channel > 15) {
                    skipped++;
                    continue;
                }
                midi_channel = channel++;
            }

            javax.sound.midi.Track midi_track = sequence.createTrack();
            byte[] name = track.name.getBytes(StandardCharsets.UTF_8);
            midi_track.add(new MidiEvent(new MetaMessage(0x03, name, name.length), 0));
            if (drum_note == null) {
                int program = INSTRUMENT_PROGRAM.getOrDefault(track.instrument, 0);
                midi_track.add(new MidiEvent(new ShortMessage(ShortMessage.PROGRAM_CHANGE, midi_channel, program, 0), 0));
            }

            int base = INSTRUMENT_BASE.getOrDefault(track.instrument, 54);
            for (Map.Entry<Integer, DATA_Music_note> entry : track.notes.entrySet()) {
                if (entry.getKey() >= music.steps) continue;

                long tick = (long) entry.getKey() * MIDI_TICKS_PER_STEP;
                int note = drum_note != null ? drum_note : Math.max(0, Math.min(127, base + entry.getValue().pitch));
                int velocity = Math.max(1, Math.min(127, Math.round(entry.getValue().volume * 127f)));
                midi_track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON, midi_channel, note, velocity), tick));
                midi_track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF, midi_channel, note, 0), tick + MIDI_TICKS_PER_STEP));
            }
            exported++;
        }

        if (exported > 0) MidiSystem.write(sequence, 1, file);
        return new int[]{exported, skipped};
    }

    public static final String MIDI_FOLDER = "Music";
    public static final int MIDI_DRUM_CHANNEL = 9;
    public static final Map<String, Integer> INSTRUMENT_BASE = Map.ofEntries(
            Map.entry("HARP", 54), Map.entry("BASS", 30), Map.entry("GUITAR", 42), Map.entry("FLUTE", 66),
            Map.entry("BELL", 78), Map.entry("CHIME", 78), Map.entry("XYLOPHONE", 78), Map.entry("IRON_XYLOPHONE", 54),
            Map.entry("COW_BELL", 66), Map.entry("DIDGERIDOO", 30), Map.entry("BIT", 54), Map.entry("BANJO", 54),
            Map.entry("PLING", 54)
    );

    public record Midi_note(int step, int channel, int note, int velocity) {}
    public record Midi_tempo(long tick, long micros, double ms) {}

    public File find_midi(String name){
        if (name.contains("/") || name.contains("\\")) return null;

        File file = new File(new File(CORE.getDataFolder(), MIDI_FOLDER), name);
        return file.isFile() ? file : null;
    }

    public List<String> list_midis(){
        List<String> names = new ArrayList<>();
        File folder = new File(CORE.getDataFolder(), MIDI_FOLDER);
        File[] files = folder.listFiles();
        if (files == null) return names;

        for (File file : files) {
            String lower = file.getName().toLowerCase();
            if (file.isFile() && (lower.endsWith(".mid") || lower.endsWith(".midi"))) names.add(file.getName());
        }
        return names;
    }

    public String music_label(DATA_Music music){
        return music.name.replaceAll("[^\\w.-]", "_");
    }

    public DATA_Music find_by_name(String label){
        for (DATA_Music music : music_cache.values()) {
            if (music_label(music).equalsIgnoreCase(label)) return music;
        }
        return null;
    }

    public String resolve_instrument(String id){
        if (instruments.containsKey(id)) return id;
        return instruments.keySet().stream().findFirst().orElse(id);
    }

    public String midi_instrument(int program){
        if (program < 8) return "HARP";
        if (program < 11) return "BELL";
        if (program == 11) return "IRON_XYLOPHONE";
        if (program < 14) return "XYLOPHONE";
        if (program == 14) return "CHIME";
        if (program == 15) return "HARP";
        if (program < 24) return "PLING";
        if (program < 32) return "GUITAR";
        if (program < 40) return "BASS";
        if (program < 48) return "HARP";
        if (program < 64) return "PLING";
        if (program < 80) return "FLUTE";
        if (program < 104) return "BIT";
        if (program == 105) return "BANJO";
        if (program == 112) return "BELL";
        if (program == 113) return "COW_BELL";
        return "HARP";
    }

    public String drum_instrument(int note){
        return switch (note) {
            case 35, 36, 41, 43, 45 -> "BASEDRUM";
            case 37, 38, 39, 40 -> "SNARE";
            default -> "HAT";
        };
    }

    public double midi_ms(long tick, List<Midi_tempo> tempos, Sequence sequence){
        if (sequence.getDivisionType() != Sequence.PPQ) {
            return tick * 1000.0 / (sequence.getDivisionType() * sequence.getResolution());
        }

        Midi_tempo current = tempos.get(0);
        for (Midi_tempo tempo : tempos) {
            if (tempo.tick() > tick) break;
            current = tempo;
        }
        return current.ms() + (tick - current.tick()) * current.micros() / 1000.0 / sequence.getResolution();
    }

    public DATA_Music import_midi(File file, String id, int delay_input) throws Exception {
        Sequence sequence = MidiSystem.getSequence(file);
        boolean ppq = sequence.getDivisionType() == Sequence.PPQ;

        List<long[]> raw_notes = new ArrayList<>();
        List<long[]> raw_tempos = new ArrayList<>();
        Map<Integer, Integer> programs = new HashMap<>();

        for (javax.sound.midi.Track midi_track : sequence.getTracks()) {
            for (int i = 0; i < midi_track.size(); i++) {
                MidiEvent event = midi_track.get(i);
                MidiMessage message = event.getMessage();
                if (message instanceof ShortMessage short_message) {
                    int channel = short_message.getChannel();
                    if (short_message.getCommand() == ShortMessage.NOTE_ON && short_message.getData2() > 0) {
                        raw_notes.add(new long[]{event.getTick(), channel, short_message.getData1(), short_message.getData2()});
                    } else if (short_message.getCommand() == ShortMessage.PROGRAM_CHANGE) {
                        programs.putIfAbsent(channel, short_message.getData1());
                    }
                } else if (message instanceof MetaMessage meta && meta.getType() == 0x51 && meta.getData().length == 3) {
                    byte[] d = meta.getData();
                    raw_tempos.add(new long[]{event.getTick(), ((d[0] & 0xFF) << 16) | ((d[1] & 0xFF) << 8) | (d[2] & 0xFF)});
                }
            }
        }
        if (raw_notes.isEmpty()) return null;

        raw_tempos.sort(Comparator.comparingLong(t -> t[0]));
        List<Midi_tempo> tempos = new ArrayList<>();
        tempos.add(new Midi_tempo(0, 500000, 0));
        for (long[] t : raw_tempos) {
            Midi_tempo last = tempos.get(tempos.size() - 1);
            if (t[0] == last.tick()) {
                tempos.set(tempos.size() - 1, new Midi_tempo(last.tick(), t[1], last.ms()));
                continue;
            }
            double ms = last.ms() + (t[0] - last.tick()) * last.micros() / 1000.0 / sequence.getResolution();
            tempos.add(new Midi_tempo(t[0], t[1], ms));
        }

        double last_ms = 0;
        for (long[] n : raw_notes) last_ms = Math.max(last_ms, midi_ms(n[0], tempos, sequence));

        int delay = delay_input;
        if (delay <= 0) {
            double sixteenth_ms = ppq ? tempos.get(0).micros() / 4000.0 : DEFAULT_DELAY * MS_PER_TICK;
            delay = Math.max(MIN_DELAY, Math.min(MAX_DELAY, (int) Math.floor(sixteenth_ms / MS_PER_TICK)));
            while (delay < MAX_DELAY && last_ms / (delay * MS_PER_TICK) >= MAX_STEPS) delay++;
        }
        delay = Math.max(MIN_DELAY, Math.min(MAX_DELAY, delay));

        double step_ms = delay * MS_PER_TICK;
        List<Midi_note> notes = new ArrayList<>();
        for (long[] n : raw_notes) {
            int step = (int) Math.round(midi_ms(n[0], tempos, sequence) / step_ms);
            if (step >= MAX_STEPS) continue;
            notes.add(new Midi_note(step, (int) n[1], (int) n[2], (int) n[3]));
        }
        if (notes.isEmpty()) return null;
        notes.sort(Comparator.comparingInt(Midi_note::step).thenComparing(Comparator.comparingInt(Midi_note::note).reversed()));

        Map<Integer, String> channel_instruments = new HashMap<>();
        Map<Integer, Integer> shifts = new HashMap<>();
        for (Midi_note n : notes) {
            if (n.channel() == MIDI_DRUM_CHANNEL || channel_instruments.containsKey(n.channel())) continue;
            channel_instruments.put(n.channel(), resolve_instrument(midi_instrument(programs.getOrDefault(n.channel(), 0))));
        }
        for (Map.Entry<Integer, String> entry : channel_instruments.entrySet()) {
            int base = INSTRUMENT_BASE.getOrDefault(entry.getValue(), 54);
            int best_shift = 0;
            int best_out = Integer.MAX_VALUE;
            for (int shift = -48; shift <= 48; shift += 12) {
                int out = 0;
                for (Midi_note n : notes) {
                    if (n.channel() != entry.getKey()) continue;
                    int p = n.note() + shift - base;
                    if (p < MIN_PITCH || p > MAX_PITCH) out++;
                }
                if (out < best_out || (out == best_out && Math.abs(shift) < Math.abs(best_shift))) {
                    best_out = out;
                    best_shift = shift;
                }
            }
            shifts.put(entry.getKey(), best_shift);
        }

        DATA_Music music = new DATA_Music();
        music.id = id;
        music.name = id;
        music.delay = delay;

        Map<String, List<DATA_Music_track>> voices = new HashMap<>();
        int last_step = 0;
        for (Midi_note n : notes) {
            boolean drum = n.channel() == MIDI_DRUM_CHANNEL;
            String instrument;
            String key;
            String name;
            int pitch;

            if (drum) {
                instrument = resolve_instrument(drum_instrument(n.note()));
                key = "drum_" + instrument;
                name = "Drums " + instrument;
                pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, DATA_Music_note.DEFAULT_PITCH));
            } else {
                instrument = channel_instruments.get(n.channel());
                key = "ch_" + n.channel();
                name = "Ch" + (n.channel() + 1) + " " + instrument;
                pitch = n.note() + shifts.get(n.channel()) - INSTRUMENT_BASE.getOrDefault(instrument, 54);
                while (pitch < MIN_PITCH) pitch += 12;
                while (pitch > MAX_PITCH) pitch -= 12;
                pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));
            }

            List<DATA_Music_track> list = voices.computeIfAbsent(key, k -> new ArrayList<>());
            DATA_Music_track target = null;
            for (DATA_Music_track t : list) {
                if (!t.notes.containsKey(n.step())) {
                    target = t;
                    break;
                }
            }
            if (target == null) {
                if (drum && !list.isEmpty()) continue;
                if (music.tracks.size() >= MAX_TRACKS) continue;
                target = new DATA_Music_track();
                target.name = name + (list.isEmpty() ? "" : " #" + (list.size() + 1));
                target.instrument = instrument;
                list.add(target);
                music.tracks.add(target);
            }

            DATA_Music_note note = new DATA_Music_note();
            note.pitch = pitch;
            note.volume = Math.max(DATA_Music_note.MIN_VOLUME, Math.round(n.velocity() / 127f * 10f) / 10f);
            target.notes.put(n.step(), note);
            last_step = Math.max(last_step, n.step());
        }
        if (music.tracks.isEmpty()) return null;

        music.steps = Math.min(MAX_STEPS, (last_step / STEPS_PER_PAGE + 1) * STEPS_PER_PAGE);
        music_cache.put(id, music);
        return music;
    }

    public Player resolve_music_target(CommandSender sender, String[] args, int index, HOLDER holder, Map<String, List<String>> messages){
        String name = args.length > index ? args[index] : "";
        Player target = !name.isEmpty() ? m_command.get_target(name) : (sender instanceof Player p ? p : null);

        holder.set(NKEY.target.getKey(), target);
        holder.set(NKEY.target_name.getKey(), target != null ? target.getName() : name);
        if (target == null) m_command.send_message(sender, messages.get(name.isEmpty() ? "player-only" : "target-not-found"), holder);
        return target;
    }

    public Float parse_volume(String input){
        try {
            float value = Float.parseFloat(input);
            return Float.isFinite(value) && value >= 0f ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public DATA_Music random_music(){
        List<DATA_Music> all = new ArrayList<>(music_cache.values());
        return all.isEmpty() ? null : all.get(RANDOM.nextInt(all.size()));
    }

    public void play_song(DATA_Music music, Player listener, Location location, float volume){
        play_song(music, listener, location, volume, false);
    }

    public void play_song(DATA_Music music, Player listener, Location location, float volume, boolean queue){
        play_song(music, listener, location, volume, queue, false);
    }

    public static String player_key(UUID uuid){
        return "p:" + uuid;
    }

    public static String channel_key(String channel){
        return "c:" + channel.toLowerCase(Locale.ROOT);
    }

    // Input: empty = sender, "channel:<name>" = a location channel, otherwise a player name
    public String resolve_key(CommandSender sender, String input, HOLDER holder, Map<String, List<String>> messages){
        if (input.regionMatches(true, 0, CHANNEL_PREFIX, 0, CHANNEL_PREFIX.length())) {
            String name = input.substring(CHANNEL_PREFIX.length());
            if (name.isEmpty()) {
                m_command.send_message(sender, messages.get("usage"), holder);
                return null;
            }
            holder.set(KEY_CHANNEL, name);
            holder.set(NKEY.target_name.getKey(), name);
            return channel_key(name);
        }

        Player target = resolve_music_target(sender, new String[]{input}, 0, holder, messages);
        if (target == null) return null;
        holder.set(KEY_CHANNEL, target.getName());
        return player_key(target.getUniqueId());
    }

    public List<DATA_Music_session> get_sessions(){
        List<DATA_Music_session> list = new ArrayList<>(sessions.values());
        list.sort(Comparator.comparingInt((DATA_Music_session s) -> s.id.length()).thenComparing(s -> s.id));
        return list;
    }

    public List<String> channel_names(){
        List<String> names = new ArrayList<>();
        for (DATA_Music_session session : sessions.values()) {
            if (session.listener == null && session.channel != null && !names.contains(session.channel)) names.add(session.channel);
        }
        return names;
    }

    public List<String> target_completions(){
        List<String> list = new ArrayList<>();
        for (Player online_player : Bukkit.getOnlinePlayers()) list.add(online_player.getName());
        for (String channel : channel_names()) list.add(CHANNEL_PREFIX + channel);
        return list;
    }

    public String describe_session(DATA_Music_session session){
        String where;
        if (session.listener != null) {
            Player player = Bukkit.getPlayer(session.listener);
            where = player != null ? player.getName() : session.listener.toString();
        } else {
            where = session.label + (session.channel != null ? " [" + session.channel + "]" : "");
        }
        Deque<Queued_song> queued = session.key != null ? queued_songs.get(session.key) : null;
        return where
                + (session.loop ? " | loop" : "")
                + (session.paused ? " | paused" : "")
                + (queued != null && !queued.isEmpty() ? " | queue " + queued.size() : "");
    }

    // PAUSE / RESUME / SKIP / STOP ------------------------------------------------------------------------------------

    public boolean pause_song(Player player){
        return pause_key(player_key(player.getUniqueId()));
    }

    public boolean resume_song(Player player){
        return resume_key(player_key(player.getUniqueId()));
    }

    public boolean skip_song(Player player){
        return skip_key(player_key(player.getUniqueId()));
    }

    public int stop_player(Player player){
        return stop_key(player_key(player.getUniqueId()));
    }

    public boolean remove_queued(Player player, String music_id){
        return remove_queued(player_key(player.getUniqueId()), music_id);
    }

    public boolean pause_key(String key){
        DATA_Music_session session = current_songs.get(key);
        if (session == null || session.stopped || session.paused) return false;
        session.paused = true;
        return true;
    }

    public boolean resume_key(String key){
        DATA_Music_session session = current_songs.get(key);
        if (session == null || session.stopped || !session.paused) return false;
        session.paused = false;
        return true;
    }

    public boolean skip_key(String key){
        DATA_Music_session session = current_songs.get(key);
        if (session == null || session.stopped) return false;
        end_session(session, true, false);
        return true;
    }

    // Stops the current song and clears the queue of that target
    public int stop_key(String key){
        DATA_Music_session session = current_songs.get(key);
        boolean had = session != null && !session.stopped;
        if (had) end_session(session, false, true);
        queued_songs.remove(key);
        return had ? 1 : 0;
    }

    public boolean stop_session(String id){
        DATA_Music_session session = sessions.get(id);
        if (session == null) return false;
        end_session(session, false, true);
        return true;
    }

    public int stop_all(){
        int count = 0;
        for (DATA_Music_session session : new ArrayList<>(sessions.values())) {
            if (session.stopped) continue;
            end_session(session, false, true);
            count++;
        }
        queued_songs.clear();
        return count;
    }

    // QUEUE -----------------------------------------------------------------------------------------------------------

    public List<Queued_song> get_queue(String key){
        Deque<Queued_song> queued = queued_songs.get(key);
        return queued == null ? new ArrayList<>() : new ArrayList<>(queued);
    }

    public boolean remove_queued(String key, String music_id){
        Deque<Queued_song> queued = queued_songs.get(key);
        if (queued == null) return false;

        for (Iterator<Queued_song> iterator = queued.iterator(); iterator.hasNext();) {
            if (iterator.next().music().id.equals(music_id)) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    public int clear_queue(String key){
        Deque<Queued_song> queued = queued_songs.remove(key);
        return queued == null ? 0 : queued.size();
    }

    public int shuffle_queue(String key){
        Deque<Queued_song> queued = queued_songs.get(key);
        if (queued == null || queued.size() < 2) return 0;

        List<Queued_song> list = new ArrayList<>(queued);
        Collections.shuffle(list, RANDOM);
        queued.clear();
        queued.addAll(list);
        return list.size();
    }

    // PLAYING ---------------------------------------------------------------------------------------------------------

    public void play_song(DATA_Music music, Player listener, Location location, float volume, boolean queue, boolean loop){
        start_song(music, listener, location, null, volume, queue, loop);
    }

    // Returns null when nothing could be started or queued
    // listener != null: plays to that player | listener == null: plays at location, channel (optional) allows queue/replace/stop by name
    public Play_result start_song(DATA_Music music, Player listener, Location location, String channel, float volume, boolean queue, boolean loop){
        if (music == null || (listener == null && (location == null || location.getWorld() == null))) return null;

        String key = listener != null ? player_key(listener.getUniqueId()) : (channel != null ? channel_key(channel) : null);
        if (key != null) {
            DATA_Music_session running = current_songs.get(key);
            if (running != null && !running.stopped) {
                if (queue) {
                    queued_songs.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>()).addLast(new Queued_song(music, volume, loop, location));
                    return new Play_result(null, true);
                }
                end_session(running, false, false);
            }
        }

        if (sessions.size() >= MAX_SESSIONS) {
            utils.console_message("<dark_gray>[<red>MUSIC<dark_gray>] <white>Active song limit (<yellow>" + MAX_SESSIONS + "<white>) reached, skipped: <yellow>" + music.id);
            return null;
        }

        DATA_Music_session session = new DATA_Music_session();
        session.id = String.valueOf(session_counter.incrementAndGet());
        session.key = key;
        session.music = music;
        session.listener = listener != null ? listener.getUniqueId() : null;
        session.channel = listener == null ? channel : null;
        session.volume = volume;
        session.loop = loop;
        session.step = get_start(music);
        session.end = get_end(music);
        if (listener == null) {
            session.location = location.clone();
            session.label = String.format(Locale.US, "%s %.0f %.0f %.0f", location.getWorld().getName(), location.getX(), location.getY(), location.getZ());
        }

        sessions.put(session.id, session);
        if (key != null) current_songs.put(key, session);
        session.task = Bukkit.getScheduler().runTaskTimer(CORE, () -> tick_session(session), 0L, 1L);
        return new Play_result(session, false);
    }

    private void tick_session(DATA_Music_session session){
        if (session.stopped) return;

        Player player = session.listener != null ? Bukkit.getPlayer(session.listener) : null;
        if (session.listener != null && player == null) {
            end_session(session, false, true);
            return;
        }
        if (session.listener == null && !session.location.isWorldLoaded()) {
            end_session(session, false, true);
            return;
        }
        if (session.paused) return;

        if (session.wait > 0) {
            session.wait--;
            return;
        }
        session.wait = Math.max(1, session.music.delay) - 1;

        if (session.loop && session.step > session.end) session.step = get_start(session.music);
        if (session.step > session.end) {
            end_session(session, true, false);
            return;
        }

        play_step_at(session.music, session.step, player, session.location, session.volume);
        session.step++;
    }

    // play_next: start the next queued song | clear_queue: drop the whole queue of that target
    private void end_session(DATA_Music_session session, boolean play_next, boolean clear_queue){
        if (session.stopped) return;
        session.stopped = true;
        if (session.task != null) session.task.cancel();
        sessions.remove(session.id);
        if (session.key == null) return;

        current_songs.remove(session.key, session);
        if (clear_queue) {
            queued_songs.remove(session.key);
            return;
        }
        if (!play_next) return;

        Deque<Queued_song> queued = queued_songs.get(session.key);
        if (queued == null) return;
        Queued_song next = queued.pollFirst();
        if (queued.isEmpty()) queued_songs.remove(session.key, queued);
        if (next == null) return;

        Player player = session.listener != null ? Bukkit.getPlayer(session.listener) : null;
        if (session.listener != null && player == null) return;
        start_song(next.music(), player, next.location(), session.channel, next.volume(), false, next.loop());
    }

    public void play_step_at(DATA_Music music, int step, Player player, Location location, float volume){
        for (DATA_Music_track track : music.tracks) {
            if (track.muted) continue;
            DATA_Music_note note = track.notes.get(step);
            if (note == null) continue;

            DATA_Music_instrument instrument = get_instrument(track.instrument);
            if (instrument == null) continue;

            float pitch = (float) Math.pow(2.0, (note.pitch - DATA_Music_note.DEFAULT_PITCH) / 12.0);
            float note_volume = note.volume * volume;

            if (player != null) {
                player.playSound(player.getLocation(), instrument.sound, PLAY_CATEGORY, note_volume, pitch);
            } else {
                location.getWorld().playSound(location, instrument.sound, PLAY_CATEGORY, note_volume, pitch);
            }
        }
    }

    public int get_start(DATA_Music music){
        return Math.min(Math.max(0, music.start_step), music.steps - 1);
    }

    public int get_end(DATA_Music music){
        return music.end_step < 0 ? music.steps - 1 : Math.min(music.end_step, music.steps - 1);
    }

    public Map<String, Step_action> build_step_actions(){
        Map<String, Step_action> map = new LinkedHashMap<>();
        map.put(STEP_OPTION_PREFIX + "play", new Step_action((m, s) -> false, (p, e, m, s) -> {
            stop_play(e, true);
            e.play_step = s;
            start_play(p, m, e);
        }));
        map.put(STEP_OPTION_PREFIX + "start", new Step_action((m, s) -> m.start_step == s, (p, e, m, s) -> {
            m.start_step = m.start_step == s ? -1 : s;
            if (m.end_step >= 0 && m.end_step < m.start_step) m.end_step = -1;
        }));
        map.put(STEP_OPTION_PREFIX + "end", new Step_action((m, s) -> m.end_step == s, (p, e, m, s) -> {
            m.end_step = m.end_step == s ? -1 : s;
            if (m.end_step >= 0 && m.start_step > m.end_step) m.start_step = -1;
        }));
        map.put(STEP_OPTION_PREFIX + "clear", new Step_action((m, s) -> false, (p, e, m, s) -> {
            m.start_step = -1;
            m.end_step = -1;
        }));
        map.put(STEP_OPTION_PREFIX + "close", new Step_action((m, s) -> false, (p, e, m, s) -> e.sel_step = -1));
        return map;
    }

    public Map<String, BiPredicate<DATA_Music, DATA_Music_editor>> build_toolbar_active(){
        Map<String, BiPredicate<DATA_Music, DATA_Music_editor>> map = new HashMap<>();
        map.put(TOOLBAR_PREFIX + "play", (m, e) -> e.playing);
        map.put(TOOLBAR_PREFIX + "loop", (m, e) -> m.loop);
        map.put(ACTION_UNDO, (m, e) -> !e.undo.isEmpty());
        map.put(ACTION_REDO, (m, e) -> !e.redo.isEmpty());
        map.put(ACTION_ROLL, (m, e) -> e.roll_track >= 0);
        return map;
    }

    public boolean handle_step_select(DATA_Music_editor editor, DATA_Music music, String action){
        int step;
        try {
            step = Integer.parseInt(action.substring(STEP_HEADER_PREFIX.length())) - 1;
        } catch (NumberFormatException e) {
            return false;
        }
        if (step < 0 || step >= music.steps) return false;

        editor.sel_step = editor.sel_step == step ? -1 : step;
        clear_selection(editor);
        return true;
    }

    public boolean handle_step_option(Player player, DATA_Music_editor editor, DATA_Music music, String action){
        int step = editor.sel_step;
        if (step < 0 || step >= music.steps) {
            editor.sel_step = -1;
            return true;
        }

        Step_action step_action = step_actions.get(action);
        if (step_action == null) return false;

        step_action.handler().run(player, editor, music, step);
        return true;
    }

    public void record_history(DATA_Music music, DATA_Music_editor editor, DATA_Music.Snapshot before){
        if (before.equals(music.snapshot())) return;

        editor.undo.addLast(before);
        while (editor.undo.size() > MAX_HISTORY) editor.undo.pollFirst();
        editor.redo.clear();
    }

    public void undo(DATA_Music music, DATA_Music_editor editor){
        DATA_Music.Snapshot previous = editor.undo.pollLast();
        if (previous == null) return;

        editor.redo.addLast(music.snapshot());
        restore(music, editor, previous);
    }

    public void redo(DATA_Music music, DATA_Music_editor editor){
        DATA_Music.Snapshot next = editor.redo.pollLast();
        if (next == null) return;

        editor.undo.addLast(music.snapshot());
        restore(music, editor, next);
    }

    public void restore(DATA_Music music, DATA_Music_editor editor, DATA_Music.Snapshot snapshot){
        music.restore(snapshot);
        clear_selection(editor);
        editor.sel_track = -1;
        editor.sel_step = -1;
        editor.page = Math.max(0, Math.min(editor.page, music.steps / STEPS_PER_PAGE - 1));
        editor.track_offset = Math.max(0, Math.min(editor.track_offset, Math.max(0, music.tracks.size() - VISIBLE_TRACKS)));
    }

    public void stop_play(DATA_Music_editor editor, boolean reset){
        if (editor.play_task != null) {
            editor.play_task.cancel();
            editor.play_task = null;
        }
        editor.playing = false;
        editor.playhead = -1;
        if (reset) editor.play_step = -1;
    }

    public void refresh_dialogue(Player player, DATA_Music music, DATA_Music_editor editor){
        Map<String, Object[]> keys = m_dialogue.pending.get(player.getUniqueId());
        if (keys == null) return;

        for (Object[] entry : keys.values()) {
            if (DIALOGUE_PATH.equals(entry[1])) {
                m_dialogue.open(CORE_NAME, player, DIALOGUE_PATH, build_prefill(music, editor), null);
                return;
            }
            if (ROLL_PATH.equals(entry[1])) {
                open_roll_dialogue(player, editor);
                return;
            }
        }
    }

    public boolean add_track(DATA_Music music){
        if (music.tracks.size() >= MAX_TRACKS) return false;

        DATA_Music_track track = new DATA_Music_track();
        track.name = next_track_name(music);
        List<String> ids = new ArrayList<>(instruments.keySet());
        if (!ids.isEmpty()) track.instrument = ids.get(music.tracks.size() % ids.size());
        music.tracks.add(track);
        return true;
    }

    public boolean is_roll_valid(DATA_Music music, DATA_Music_editor editor){
        return editor.roll_track >= 0 && editor.roll_track < music.tracks.size();
    }

    public void leave_piano_roll(Player player){
        DATA_Music_editor editor = get_editor(player);
        if (editor != null) editor.roll_track = -1;
    }

    public void close_piano_roll(Player player, DATA_Music music, DATA_Music_editor editor){
        editor.roll_track = -1;
        return_to_editor(player, music, editor);
    }

    public void reopen(Player player, DATA_Music music, DATA_Music_editor editor){
        if (editor.roll_track < 0) {
            m_dialogue.open(CORE_NAME, player, DIALOGUE_PATH, build_prefill(music, editor), null);
        } else if (is_roll_valid(music, editor)) {
            open_roll_dialogue(player, editor);
        } else {
            close_piano_roll(player, music, editor);
        }
    }

    public int clamp_roll_top(int top){
        int lowest = Math.min(MAX_PITCH, MIN_PITCH + ROLL_PITCHES - 1);
        return Math.max(lowest, Math.min(MAX_PITCH, top));
    }

    public void open_piano_roll(Player player, DATA_Music_editor editor, DATA_Music music, int index){
        if (index < 0 || index >= music.tracks.size()) return;

        editor.roll_track = index;
        editor.roll_top = clamp_roll_top(DATA_Music_note.DEFAULT_PITCH + ROLL_PITCHES / 2);
        open_roll_dialogue(player, editor);
    }

    public void open_roll_dialogue(Player player, DATA_Music_editor editor){
        m_dialogue.open(CORE_NAME, player, ROLL_PATH, Map.of(ROLL_VOLUME_KEY, editor.roll_volume), null);
    }

    public void place_roll_note(DATA_Music music, DATA_Music_track track, int pitch, int step, float volume){
        if (pitch < MIN_PITCH || pitch > MAX_PITCH || step < 0 || step >= music.steps) return;

        DATA_Music_note note = track.notes.get(step);
        if (note == null) {
            note = new DATA_Music_note();
            note.pitch = pitch;
            note.volume = volume;
            track.notes.put(step, note);
        } else if (note.pitch == pitch) {
            track.notes.remove(step);
        } else {
            note.pitch = pitch;
        }
    }

    public void clear_page(DATA_Music_track track, int page){
        int start = page * STEPS_PER_PAGE;
        for (int i = 0; i < STEPS_PER_PAGE; i++) track.notes.remove(start + i);
    }

    public void roll_copy(DATA_Music_editor editor, DATA_Music_track track){
        editor.roll_clipboard = new HashMap<>();

        int start = editor.page * STEPS_PER_PAGE;
        for (int i = 0; i < STEPS_PER_PAGE; i++) {
            DATA_Music_note note = track.notes.get(start + i);
            if (note != null) editor.roll_clipboard.put(i, note.copy());
        }
    }

    public void roll_paste(DATA_Music music, DATA_Music_editor editor, DATA_Music_track track){
        if (editor.roll_clipboard == null) return;

        int start = editor.page * STEPS_PER_PAGE;
        for (int i = 0; i < STEPS_PER_PAGE; i++) {
            int step = start + i;
            if (step >= music.steps) break;

            track.notes.remove(step);
            DATA_Music_note note = editor.roll_clipboard.get(i);
            if (note != null) track.notes.put(step, note.copy());
        }
    }

    public void roll_copy_next(DATA_Music music, DATA_Music_editor editor, DATA_Music_track track){
        if (editor.page + 1 >= music.steps / STEPS_PER_PAGE) {
            if (music.steps >= MAX_STEPS) return;
            music.steps += STEPS_PER_PAGE;
        }

        roll_copy(editor, track);
        editor.page++;
        roll_paste(music, editor, track);
    }

    public boolean handle_roll_action(Player player, DATA_Music_editor editor, DATA_Music music, String action, Map<String, Object> inputs){
        if (!is_roll_valid(music, editor)) {
            close_piano_roll(player, music, editor);
            return false;
        }
        DATA_Music_track track = music.tracks.get(editor.roll_track);

        if (action.startsWith(ROLL_PAD_PREFIX)) return false;

        if (action.startsWith(ROLL_CELL_PREFIX)) {
            String[] parts = action.substring(ROLL_CELL_PREFIX.length()).split("_");
            if (parts.length == 2) {
                try {
                    place_roll_note(music, track, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), editor.roll_volume);
                } catch (NumberFormatException ignored) {}
            }
        } else if (action.equals(ACTION_ROLL_UP)) {
            editor.roll_top = clamp_roll_top(editor.roll_top + 1);
        } else if (action.equals(ACTION_ROLL_DOWN)) {
            editor.roll_top = clamp_roll_top(editor.roll_top - 1);
        } else if (action.equals(ACTION_ROLL_COPY)) {
            roll_copy(editor, track);
        } else if (action.equals(ACTION_ROLL_PASTE)) {
            roll_paste(music, editor, track);
        } else if (action.equals(ACTION_ROLL_COPY_NEXT)) {
            roll_copy_next(music, editor, track);
        } else if (action.equals(ACTION_ROLL_CLEAR_PAGE)) {
            clear_page(track, editor.page);
        } else if (action.equals(ACTION_ROLL_CLEAR_ALL)) {
            track.notes.clear();
        }

        open_roll_dialogue(player, editor);
        return false;
    }

    public List<String> all_sounds = null;

    public List<String> get_all_sounds(){
        if (all_sounds != null) return all_sounds;

        List<String> list = new ArrayList<>();
        for (Sound sound : Registry.SOUNDS) {
            NamespacedKey key = Registry.SOUNDS.getKey(sound);
            if (key != null) list.add(key.getKey());
        }
        list.sort(Comparator.comparing((String s) -> !s.startsWith(NOTE_BLOCK_SOUND_PREFIX)).thenComparing(Comparator.naturalOrder()));

        all_sounds = list;
        return list;
    }

    public List<String> search_sounds(String query){
        List<String> all = get_all_sounds();
        if (query == null || query.isBlank()) return all;

        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String sound : all) {
            if (sound.contains(needle)) result.add(sound);
        }
        return result;
    }

    public String short_sound_name(String sound){
        int index = sound.lastIndexOf('.');
        return index == -1 ? sound : sound.substring(index + 1);
    }

    public void open_sound_picker(Player player, DATA_Music_editor editor, DATA_Music_track track, String query){
        editor.picker_track = track;
        editor.picker_query = query;
        m_dialogue.open(CORE_NAME, player, SOUND_PICKER_PATH, Map.of(SOUND_SEARCH_KEY, query), null);
    }

    public void set_track_sound(DATA_Music_track track, String sound){
        for (DATA_Music_instrument instrument : instruments.values()) {
            if (instrument.sound.equals(sound)) {
                track.instrument = instrument.id;
                return;
            }
        }
        track.instrument = SOUND_PREFIX + sound;
    }

    public void return_to_editor(Player player, DATA_Music music, DATA_Music_editor editor){
        Deque<MANAGER_Dialogue.Dialogue_Entry> history = m_dialogue.dialogue_history.get(player.getUniqueId());
        if (history != null && !history.isEmpty() && DIALOGUE_PATH.equals(history.peek().path_string())) {
            m_dialogue.back_dialogue(player);
        } else {
            m_dialogue.open(CORE_NAME, player, DIALOGUE_PATH, build_prefill(music, editor), null);
        }
    }

    public boolean handle_sound_action(Player player, DATA_Music_editor editor, DATA_Music music, String action, Map<String, Object> inputs){
        DATA_Music_track track = editor.picker_track;
        if (track == null || !music.tracks.contains(track)) {
            editor.picker_track = null;
            return_to_editor(player, music, editor);
            return false;
        }

        if (action.startsWith(SOUND_PREVIEW_PREFIX)) {
            player.playSound(player.getLocation(), action.substring(SOUND_PREVIEW_PREFIX.length()), SOUND_PREVIEW_VOLUME, SOUND_PREVIEW_PITCH);
            return false;
        }
        if (action.startsWith(SOUND_PICK_PREFIX)) {
            set_track_sound(track, action.substring(SOUND_PICK_PREFIX.length()));
            editor.picker_track = null;
            return_to_editor(player, music, editor);
            return false;
        }
        if (action.equals(ACTION_SOUND_SEARCH)) {
            String query = inputs != null && inputs.get(SOUND_SEARCH_KEY) instanceof String s ? s.trim() : "";
            open_sound_picker(player, editor, track, query);
            return false;
        }
        if (action.equals(ACTION_SOUND_CLEAR)) {
            open_sound_picker(player, editor, track, "");
            return false;
        }
        return false;
    }

    public String next_track_name(DATA_Music music){
        Set<String> used = new HashSet<>();
        for (DATA_Music_track track : music.tracks) used.add(track.name);

        int number = 1;
        while (used.contains(TRACK_NAME_PREFIX + number)) number++;
        return TRACK_NAME_PREFIX + number;
    }

    public boolean rename_track(Player player, DATA_Music_editor editor, DATA_Music music){
        int index = editor.sel_track;
        if (index < 0 || index >= music.tracks.size()) return true;

        DATA_Music_track track = music.tracks.get(index);
        m_input.request(REQUEST_Input.of(REQUEST_Input.SOURCE_DIALOGUE)
                .plugin(CORE_NAME)
                .player(player)
                .dialogue_path(INPUT_DIALOGUE_PATH)
                .prefill(Map.of(MANAGER_Input.VALUE_KEY, track.name))
                .callback(values -> {
                    boolean cancelled = MANAGER_Input.EXIT_BUTTON.equals(values.get(MANAGER_Input.BUTTON_KEY));
                    Object value = values.get(MANAGER_Input.VALUE_KEY);

                    if (!cancelled && value instanceof String name && !name.isBlank() && music.tracks.contains(track)) {
                        DATA_Music.Snapshot before = music.snapshot();
                        track.name = name;
                        record_history(music, editor, before);
                    }

                    if (get_editor(player) == editor) {
                        reopen(player, music, editor);
                    }
                }));
        return false;
    }

    public boolean remove_last_track(DATA_Music music, DATA_Music_editor editor){
        if (music.tracks.size() <= 1) return false;

        music.tracks.remove(music.tracks.size() - 1);
        if (editor.selected_track >= music.tracks.size()) clear_selection(editor);
        editor.track_offset = Math.max(0, Math.min(editor.track_offset, music.tracks.size() - VISIBLE_TRACKS));
        return true;
    }

    public DATA_Music_note get_selected_note(DATA_Music music, DATA_Music_editor editor){
        if (editor.selected_track < 0 || editor.selected_track >= music.tracks.size()) {
            clear_selection(editor);
            return null;
        }
        DATA_Music_note note = music.tracks.get(editor.selected_track).notes.get(editor.selected_step);
        if (note == null) clear_selection(editor);
        return note;
    }

    public void clear_selection(DATA_Music_editor editor){
        editor.selected_track = -1;
        editor.selected_step = -1;
    }

    public void handle_click(Player player, String action, Map<String, Object> inputs){
        DATA_Music_editor editor = get_editor(player);
        if (editor == null) return;
        DATA_Music music = music_cache.get(editor.music_id);
        if (music == null) return;

        boolean history_action = action.equals(ACTION_UNDO) || action.equals(ACTION_REDO);
        DATA_Music.Snapshot before = history_action ? null : music.snapshot();
        if (!history_action) apply_inputs(music, editor, inputs);

        boolean refresh = true;
        switch (action) {
            case "tb_page_prev" -> editor.page = Math.max(0, editor.page - 1);
            case "tb_page_next" -> {
                int pages = music.steps / STEPS_PER_PAGE;
                if (editor.page + 1 < pages) {
                    editor.page++;
                } else if (music.steps < MAX_STEPS) {
                    music.steps += STEPS_PER_PAGE;
                    editor.page++;
                }
            }
            case ACTION_TRACK_UP -> {
                if (editor.roll_track >= 0) editor.roll_track = Math.max(0, editor.roll_track - 1);
                else editor.track_offset = Math.max(0, editor.track_offset - 1);
            }
            case ACTION_TRACK_DOWN -> {
                if (editor.roll_track >= 0) editor.roll_track = Math.min(music.tracks.size() - 1, editor.roll_track + 1);
                else editor.track_offset = Math.max(0, Math.min(music.tracks.size() - VISIBLE_TRACKS, editor.track_offset + 1));
            }
            case "tb_bpm_dec" -> music.delay = Math.max(MIN_DELAY, music.delay - 1);
            case "tb_bpm_inc" -> music.delay = Math.min(MAX_DELAY, music.delay + 1);
            case "tb_trk_add" -> add_track(music);
            case "tb_trk_del" -> remove_last_track(music, editor);
            case "tb_loop" -> music.loop = !music.loop;
            case ACTION_ROLL -> {
                if (editor.roll_track >= 0) close_piano_roll(player, music, editor);
                else open_piano_roll(player, editor, music, editor.sel_track);
                refresh = false;
            }
            case ACTION_UNDO -> undo(music, editor);
            case ACTION_REDO -> redo(music, editor);
            case "tb_play" -> {
                stop_play(editor, true);
                editor.play_step = get_start(music);
                start_play(player, music, editor);
            }
            case "tb_stop" -> stop_play(editor, true);
            case "tb_save" -> {
                m_input.request(REQUEST_Input.of(REQUEST_Input.SOURCE_DIALOGUE)
                        .plugin(CORE_NAME)
                        .player(player)
                        .dialogue_path(INPUT_DIALOGUE_PATH)
                        .prefill(Map.of(MANAGER_Input.VALUE_KEY, music.name))
                        .callback(values -> {
                            boolean cancelled = MANAGER_Input.EXIT_BUTTON.equals(values.get(MANAGER_Input.BUTTON_KEY));
                            Object value = values.get(MANAGER_Input.VALUE_KEY);

                            if (!cancelled && value instanceof String name && !name.isBlank()) {
                                music.name = name;
                                Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
                                m_message.send_message(CORE_NAME, "messages.music.saved", player, null);
                            }

                            if (get_editor(player) == editor) {
                                reopen(player, music, editor);
                            }
                        }));
                refresh = false;
            }
            case ACTION_CLOSE -> {
                if (editor.roll_track >= 0) {
                    close_piano_roll(player, music, editor);
                    refresh = false;
                } else {
                    stop_play(editor, true);
                    m_dialogue.close(player);
                    return;
                }
            }
            default -> {
                if (action.startsWith(SOUND_ACTION_PREFIX)) {
                    refresh = handle_sound_action(player, editor, music, action, inputs);
                } else if (action.startsWith(ROLL_ACTION_PREFIX)) {
                    refresh = handle_roll_action(player, editor, music, action, inputs);
                } else if (action.startsWith("tb_")) {
                    HOLDER message_holder = new HOLDER();
                    message_holder.set(KEY_ACTION, action);
                    m_message.send_message(CORE_NAME, "messages.music.not-implemented", player, message_holder);
                    refresh = false;
                } else {
                    refresh = handle_cell_click(player, editor, music, action);
                }
            }
        }

        if (!history_action) record_history(music, editor, before);
        if (refresh) reopen(player, music, editor);
    }

    public void apply_inputs(DATA_Music music, DATA_Music_editor editor, Map<String, Object> inputs){
        if (inputs == null) return;
        if (inputs.get(ROLL_VOLUME_KEY) instanceof Number roll_volume) {
            editor.roll_volume = Math.max(DATA_Music_note.MIN_VOLUME, Math.min(DATA_Music_note.MAX_VOLUME, Math.round(roll_volume.floatValue() * 10f) / 10f));
        }
        DATA_Music_note note = get_selected_note(music, editor);
        if (note == null) return;

        if (inputs.get("note_pitch") instanceof Number n) {
            note.pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, Math.round(n.floatValue())));
        }
        if (inputs.get("note_volume") instanceof Number n) {
            note.volume = Math.max(DATA_Music_note.MIN_VOLUME, Math.min(DATA_Music_note.MAX_VOLUME, Math.round(n.floatValue() * 10f) / 10f));
        }
    }

    public Map<String, Object> build_prefill(DATA_Music music, DATA_Music_editor editor){
        Map<String, Object> prefill = new HashMap<>();
        DATA_Music_note note = get_selected_note(music, editor);
        prefill.put("note_pitch", note != null ? note.pitch : DATA_Music_note.DEFAULT_PITCH);
        prefill.put("note_volume", note != null ? note.volume : DATA_Music_note.DEFAULT_VOLUME);
        return prefill;
    }

    public boolean handle_cell_click(Player player, DATA_Music_editor editor, DATA_Music music, String action){
        if (action.startsWith(STEP_HEADER_PREFIX)) return handle_step_select(editor, music, action);
        if (action.startsWith(STEP_OPTION_PREFIX)) return handle_step_option(player, editor, music, action);
        if (action.startsWith("note_")) return handle_note_click(editor, music, action);
        if (action.equals(ACTION_TRACK_RENAME)) return rename_track(player, editor, music);
        if (action.startsWith("trkopt_")) return handle_track_option(editor, music, action);
        if (!action.startsWith("t")) return false;

        String[] parts = action.substring(1).split("_");
        if (parts.length != 2) return false;

        int track_index;
        try {
            track_index = Integer.parseInt(parts[0]) - 1;
        } catch (NumberFormatException e) {
            return false;
        }
        if (track_index < 0 || track_index >= music.tracks.size()) return false;
        DATA_Music_track track = music.tracks.get(track_index);

        if (parts[1].equals(TRACK_ROLL_SUFFIX)) {
            open_piano_roll(player, editor, music, track_index);
            return false;
        }
        if (parts[1].equals("sel")) {
            editor.sel_track = editor.sel_track == track_index ? -1 : track_index;
            return true;
        }
        if (parts[1].equals("toggle")) {
            track.muted = !track.muted;
            return true;
        }
        if (parts[1].equals("inst")) {
            open_sound_picker(player, editor, track, "");
            return false;
        }
        if (parts[1].startsWith("s")) {
            int step;
            try {
                step = Integer.parseInt(parts[1].substring(1)) - 1;
            } catch (NumberFormatException e) {
                return false;
            }
            if (step < 0 || step >= music.steps) return false;

            DATA_Music_note note = track.notes.get(step);
            boolean is_selected = editor.selected_track == track_index && editor.selected_step == step;
            editor.sel_step = -1;

            if (note == null) {
                track.notes.put(step, new DATA_Music_note());
                editor.selected_track = track_index;
                editor.selected_step = step;
            } else if (is_selected) {
                track.notes.remove(step);
                clear_selection(editor);
            } else {
                editor.selected_track = track_index;
                editor.selected_step = step;
            }
            return true;
        }
        return false;
    }

    public boolean handle_track_option(DATA_Music_editor editor, DATA_Music music, String action){
        int index = editor.sel_track;
        if (index < 0 || index >= music.tracks.size()) {
            editor.sel_track = -1;
            return true;
        }

        switch (action) {
            case "trkopt_up" -> {
                if (index == 0) return false;
                Collections.swap(music.tracks, index, index - 1);
                editor.sel_track = index - 1;
            }
            case "trkopt_down" -> {
                if (index >= music.tracks.size() - 1) return false;
                Collections.swap(music.tracks, index, index + 1);
                editor.sel_track = index + 1;
            }
            case "trkopt_dup" -> {
                if (music.tracks.size() >= MAX_TRACKS) return false;
                DATA_Music_track source = music.tracks.get(index);
                DATA_Music_track copy = new DATA_Music_track();
                copy.name = next_track_name(music);
                copy.instrument = source.instrument;
                copy.muted = source.muted;
                for (Map.Entry<Integer, DATA_Music_note> e : source.notes.entrySet()) copy.notes.put(e.getKey(), e.getValue().copy());
                music.tracks.add(index + 1, copy);
                editor.sel_track = index + 1;
            }
            case "trkopt_del" -> {
                if (music.tracks.size() <= 1) return false;
                music.tracks.remove(index);
                editor.sel_track = -1;
            }
            case ACTION_TRACK_CLEAR_PAGE -> clear_page(music.tracks.get(index), editor.page);
            case ACTION_TRACK_CLEAR_ALL -> music.tracks.get(index).notes.clear();
            case "trkopt_deselect" -> {
                editor.sel_track = -1;
                return true;
            }
            default -> {
                return false;
            }
        }

        clear_selection(editor);
        if (editor.sel_track >= 0) {
            if (editor.sel_track < editor.track_offset) editor.track_offset = editor.sel_track;
            else if (editor.sel_track >= editor.track_offset + VISIBLE_TRACKS) editor.track_offset = editor.sel_track - VISIBLE_TRACKS + 1;
        }
        editor.track_offset = Math.max(0, Math.min(editor.track_offset, Math.max(0, music.tracks.size() - VISIBLE_TRACKS)));
        return true;
    }

    public boolean handle_note_click(DATA_Music_editor editor, DATA_Music music, String action){
        DATA_Music_note note = get_selected_note(music, editor);
        if (note == null) return true;

        switch (action) {
            case "note_pitch_dec" -> note.pitch = Math.max(MIN_PITCH, note.pitch - 1);
            case "note_pitch_inc" -> note.pitch = Math.min(MAX_PITCH, note.pitch + 1);
            case "note_vol_dec" -> note.volume = Math.max(DATA_Music_note.MIN_VOLUME, Math.round((note.volume - DATA_Music_note.MIN_VOLUME) * 10f) / 10f);
            case "note_vol_inc" -> note.volume = Math.min(DATA_Music_note.MAX_VOLUME, Math.round((note.volume + DATA_Music_note.MIN_VOLUME) * 10f) / 10f);
            case "note_remove" -> {
                music.tracks.get(editor.selected_track).notes.remove(editor.selected_step);
                clear_selection(editor);
            }
            case "note_deselect" -> clear_selection(editor);
            case "note_apply" -> { }
            default -> {
                return false;
            }
        }
        return true;
    }
}