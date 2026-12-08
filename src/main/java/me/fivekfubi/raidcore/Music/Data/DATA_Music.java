package me.fivekfubi.raidcore.Music.Data;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class DATA_Music {
    public String id;
    public String name = "Untitled";
    public int delay = 5;
    public int steps = 16;
    public boolean loop = false;
    public int start_step = -1;
    public int end_step = -1;
    public String data = "";

    public transient List<DATA_Music_track> tracks = new CopyOnWriteArrayList<>();

    public record Snapshot(int delay, int steps, boolean loop, int start_step, int end_step, String data) {}

    public Snapshot snapshot(){
        return new Snapshot(delay, steps, loop, start_step, end_step, serialize());
    }

    public void restore(Snapshot s){
        delay = s.delay();
        steps = s.steps();
        loop = s.loop();
        start_step = s.start_step();
        end_step = s.end_step();
        deserialize(s.data());
    }

    public String serialize(){
        StringBuilder sb = new StringBuilder();
        for (DATA_Music_track track : tracks) {
            if (sb.length() > 0) sb.append(';');
            sb.append(URLEncoder.encode(track.name, StandardCharsets.UTF_8)).append('|')
                    .append(track.instrument).append('|')
                    .append(track.muted ? 1 : 0).append('|');

            boolean first = true;
            for (Map.Entry<Integer, DATA_Music_note> e : new TreeMap<>(track.notes).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(e.getKey()).append(':').append(e.getValue().pitch).append(':').append(e.getValue().volume);
            }
        }
        data = sb.toString();
        return data;
    }

    public void deserialize(String s){
        data = s == null ? "" : s;
        tracks.clear();
        if (data.isEmpty()) return;

        for (String t : data.split(";", -1)) {
            String[] p = t.split("\\|", -1);
            if (p.length < 4) continue;

            DATA_Music_track track = new DATA_Music_track();
            track.name = URLDecoder.decode(p[0], StandardCharsets.UTF_8);
            track.instrument = p[1];
            track.muted = p[2].equals("1");

            if (!p[3].isEmpty()) {
                for (String n : p[3].split(",")) {
                    String[] v = n.split(":");
                    if (v.length != 3) continue;
                    try {
                        DATA_Music_note note = new DATA_Music_note();
                        note.pitch = Integer.parseInt(v[1]);
                        note.volume = Float.parseFloat(v[2]);
                        track.notes.put(Integer.parseInt(v[0]), note);
                    } catch (NumberFormatException ignored) {}
                }
            }
            tracks.add(track);
        }
    }
}