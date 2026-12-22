package me.fivekfubi.raidcore.Stat.Data;

import org.bukkit.damage.DamageType;

import java.util.ArrayList;
import java.util.List;

public class DATA_Stat_damage {
    public String id = null;
    public DamageType source = null;
    public DATA_Stat_formula dealt = null;
    public DATA_Stat_formula crit_chance = null;
    public DATA_Stat_formula crit_damage = null;
    public DATA_Stat_formula dodge_chance = null;
    public DATA_Stat_formula taken = null;
    public DATA_Stat_formula heal = null;
    public DATA_Stat_formula reflect = null;
    public List<String> crit_actions = new ArrayList<>();
    public List<String> dodge_actions = new ArrayList<>();
}
