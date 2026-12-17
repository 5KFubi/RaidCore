package me.fivekfubi.raidcore.Hologram.Data;

import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DATA_Hologram {
    public String id = "";
    public Map<String, String> raw = new LinkedHashMap<>();
    public String type = "display";
    public int refresh_rate = 4;
    public double view_range = 48.0;
    public double offset_x = 0.0;
    public double offset_y = 0.0;
    public double offset_z = 0.0;
    public String condition = "";
    public List<DATA_Hologram_line> lines = new ArrayList<>();
    public String plugin = "";
    public Map<String, Object> actions_raw = new LinkedHashMap<>();
    public DATA_Action actions = null;
}