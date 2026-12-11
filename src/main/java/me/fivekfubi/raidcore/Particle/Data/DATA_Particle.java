package me.fivekfubi.raidcore.Particle.Data;

import java.util.LinkedHashMap;
import java.util.Map;

public class DATA_Particle {
    public String id;

    public int duration = 20;
    public int interval = 2;
    public int delay = 0;
    public int loop_delay = 0;
    public double place_range = 48.0;
    public boolean live = false;
    public boolean follow = false;
    public boolean force = false;
    public double view_range = 0.0;

    public String anchor = "feet";
    public double anchor_x = 0.0;
    public double anchor_y = 0.0;
    public double anchor_z = 0.0;

    public boolean facing = false;
    public double yaw = 0.0;
    public double pitch = 0.0;

    public Map<String, DATA_Particle_layer> layers = new LinkedHashMap<>();
}