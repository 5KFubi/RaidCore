package me.fivekfubi.raidcore.Music.Data;

import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

public class DATA_Music_session {
    public String id;
    public String key = null;
    public DATA_Music music;
    public UUID listener = null;
    public String channel = null;
    public Location location = null;
    public String label = "";
    public float volume = 1.0f;
    public boolean loop = false;
    public boolean paused = false;
    public boolean stopped = false;
    public int step = 0;
    public int end = 0;
    public int wait = 0;
    public BukkitTask task;
}