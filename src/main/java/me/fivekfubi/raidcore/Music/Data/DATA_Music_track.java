package me.fivekfubi.raidcore.Music.Data;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DATA_Music_track {
    public String name = "Track";
    public String instrument = "HARP";
    public boolean muted = false;
    public Map<Integer, DATA_Music_note> notes = new ConcurrentHashMap<>();
}