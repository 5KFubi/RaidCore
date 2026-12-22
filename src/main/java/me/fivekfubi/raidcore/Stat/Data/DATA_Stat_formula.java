package me.fivekfubi.raidcore.Stat.Data;

import me.fivekfubi.raidcore.Eval.Data.Formula;

import java.util.ArrayList;
import java.util.List;

public class DATA_Stat_formula {
    public String expression = null;
    public Formula formula = null;
    public List<String> variables = new ArrayList<>();
    public boolean failed = false;
}
