package me.fivekfubi.raidcore.Particle.Data;

import me.fivekfubi.raidcore.Eval.Data.Formula;
import org.bukkit.Color;
import org.bukkit.Particle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DATA_Particle_layer {
    public String id;
    public Particle particle;
    public Object data = null;

    public int duration = 20;
    public int interval = 2;
    public int delay = 0;
    public boolean live = false;

    public String anchor = "feet";
    public double anchor_x = 0.0;
    public double anchor_y = 0.0;
    public double anchor_z = 0.0;

    public boolean facing = false;
    public double yaw = 0.0;
    public double pitch = 0.0;

    public int points = 16;
    public int count = 1;
    public double speed = 0.0;

    public double offset_x = 0.0;
    public double offset_y = 0.0;
    public double offset_z = 0.0;

    public String x = "0";
    public String y = "0";
    public String z = "0";

    public Formula formula_x = null;
    public Formula formula_y = null;
    public Formula formula_z = null;

    public String r = null;
    public String g = null;
    public String b = null;

    public Formula formula_r = null;
    public Formula formula_g = null;
    public Formula formula_b = null;

    public boolean colored = false;
    public float size = 1.0f;
    public Color to_color = Color.WHITE;

    // variable order for the double[] (n, frame, time, i, t, yml variables, placeholder variables, registered variables)
    public List<String> names = new ArrayList<>();
    public Map<String, Double> variables = new LinkedHashMap<>();
    public Map<String, String> placeholder_variables = new LinkedHashMap<>();
    public List<String> registered_names = new ArrayList<>();
    public int registered_start = 0;
}