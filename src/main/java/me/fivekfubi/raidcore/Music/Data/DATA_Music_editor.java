package me.fivekfubi.raidcore.Music.Data;

import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;

public class DATA_Music_editor {
    public UUID player_uuid;
    public String music_id;
    public int page = 0;
    public int track_offset = 0;
    public int selected_track = -1;
    public int selected_step = -1;
    public int sel_track = -1;
    public int sel_step = -1;
    public final Deque<DATA_Music.Snapshot> undo = new ArrayDeque<>();
    public final Deque<DATA_Music.Snapshot> redo = new ArrayDeque<>();
    public boolean playing = false;
    public int play_step = -1;
    public int playhead = -1;
    public BukkitTask play_task;
    public DATA_Music_track picker_track = null;
    public String picker_query = "";
    public int roll_track = -1;
    public int roll_top = 0;
    public float roll_volume = DATA_Music_note.DEFAULT_VOLUME;
    public Map<Integer, DATA_Music_note> roll_clipboard = null;
}