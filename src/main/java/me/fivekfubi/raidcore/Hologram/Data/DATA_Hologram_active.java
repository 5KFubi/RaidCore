package me.fivekfubi.raidcore.Hologram.Data;

import me.fivekfubi.raidcore.Holder.HOLDER;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DATA_Hologram_active {
    public String id = null;
    public DATA_Hologram data;
    public World world;
    public Location base;
    public Entity follow = null;
    public UUID owner = null;
    public UUID viewer = null;
    public Vector offset = new Vector();
    public HOLDER holder = new HOLDER();
    public final List<DATA_Hologram_state> states = new ArrayList<>();
    public boolean stopped = false;
    public int tick = 0;
}