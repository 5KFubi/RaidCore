package me.fivekfubi.raidcore.Stat.Data;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DATA_Stat_player {
    public final Map<String, Map<String, Double>> sources = new ConcurrentHashMap<>(); // source id | stats
    public final Map<String, Double> values = new ConcurrentHashMap<>();
    public final Map<String, Double> current = new ConcurrentHashMap<>();
    public final Map<String, Double> max = new ConcurrentHashMap<>();
    public final Map<String, Long> regen_until = new ConcurrentHashMap<>();
    public long hurt_until = 0;
    public boolean frozen = false;
    public boolean dead = false;
}
