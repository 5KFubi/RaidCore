package me.fivekfubi.raidcore.Transaction.Data;

import java.util.ArrayList;
import java.util.List;

public class DATA_Transaction_cost {
    public String id = null;
    public String type = "";
    public String path = null;
    public double amount = 0;
    public String name = null;
    public String line = null;
    public List<String> fail_actions = new ArrayList<>();
}