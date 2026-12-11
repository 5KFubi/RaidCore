package me.fivekfubi.raidcore.Particle.Data;

import me.fivekfubi.raidcore.Holder.HOLDER;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DATA_Particle_active {
    public DATA_Particle data;
    public World world;
    public Location base;
    public Entity entity = null;
    public Entity anchor_entity = null;
    public Entity follow_target = null;
    public UUID owner = null;
    public HOLDER holder;
    public Map<String, Double> overrides = null;

    public List<DATA_Particle_layer> layers = new ArrayList<>();
    public List<double[]> values = new ArrayList<>();
    public List<Location> origins = new ArrayList<>();

    public boolean infinite = false;
    public boolean loop = false;
    public int end_tick = 0;
    public int tick = 0;
    public boolean stopped = false;
}