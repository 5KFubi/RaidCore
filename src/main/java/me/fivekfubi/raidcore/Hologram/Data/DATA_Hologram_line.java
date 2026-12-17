package me.fivekfubi.raidcore.Hologram.Data;

import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

import java.util.LinkedHashMap;
import java.util.Map;

public class DATA_Hologram_line {
    public Map<String, String> raw = new LinkedHashMap<>();
    public String text = "";
    public String type = null;
    public double spacing = 0.3;
    public double offset_x = 0.0;
    public double offset_y = 0.0;
    public double offset_z = 0.0;
    public boolean global = true;
    public String condition = "";
    public Display.Billboard billboard = Display.Billboard.CENTER;
    public Color background = null;
    public boolean shadow = false;
    public boolean see_through = false;
    public TextDisplay.TextAlignment alignment = TextDisplay.TextAlignment.CENTER;
    public int line_width = 200;
    public int text_opacity = -1;
    public double scale = 1.0;
    public int brightness_block = -1;
    public int brightness_sky = -1;
    public double view_range = 0.0;
    public boolean stand_small = false;
    public double hitbox_width = 1.5;
    public double hitbox_height = 0.3;
    public double hitbox_x = 0.0;
    public double hitbox_y = 0.0;
    public double hitbox_z = 0.0;
    public Map<String, Object> actions_raw = new LinkedHashMap<>();
    public DATA_Action actions = null;
}