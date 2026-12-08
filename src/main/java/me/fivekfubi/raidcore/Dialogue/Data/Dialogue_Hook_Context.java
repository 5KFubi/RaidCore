package me.fivekfubi.raidcore.Dialogue.Data;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;

import java.util.Map;

public class Dialogue_Hook_Context {
    public final String hook;
    public final Player player;
    public final String plugin_name;
    public final String path_string;
    public final Event event;
    public final Map<String, Object> data;
    public boolean cancelled = false;

    public Dialogue_Hook_Context(String hook, Player player, String plugin_name, String path_string, Event event, Map<String, Object> data) {
        this.hook = hook;
        this.player = player;
        this.plugin_name = plugin_name;
        this.path_string = path_string;
        this.event = event;
        this.data = data;
    }
}