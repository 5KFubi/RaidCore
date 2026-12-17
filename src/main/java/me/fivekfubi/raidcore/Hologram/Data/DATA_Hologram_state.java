package me.fivekfubi.raidcore.Hologram.Data;

import org.bukkit.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DATA_Hologram_state {
    public Entity shared = null;
    public Entity hitbox = null;
    public final Map<UUID, Entity> viewers = new HashMap<>();
    public final Map<UUID, String> last_text = new HashMap<>();
}