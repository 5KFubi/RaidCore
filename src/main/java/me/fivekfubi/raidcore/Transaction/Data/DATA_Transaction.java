package me.fivekfubi.raidcore.Transaction.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DATA_Transaction {
    public String plugin = null;
    public String path = null;

    public Map<String, DATA_Transaction_cost> costs = new LinkedHashMap<>();
    public List<String> success_actions = new ArrayList<>();

    public String fail_line = null;
    public String fail_line_met = null;
    public List<String> fail_actions = null;

    public String ref(){
        return plugin + ":" + path;
    }
}