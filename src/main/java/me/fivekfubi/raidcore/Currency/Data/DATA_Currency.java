package me.fivekfubi.raidcore.Currency.Data;

import java.util.ArrayList;
import java.util.List;

public class DATA_Currency {
    public String plugin = null;
    public String path = null;

    public String name = "";
    public String symbol = "";
    public double default_value = 0;
    public double min = 0;
    public double max = -1;
    public int decimals = 0;
    public String format = "%currency-symbol% %currency-amount%";

    public String command_name = "";
    public List<String> command_aliases = new ArrayList<>();
    public boolean command_pay = false;

    public boolean insufficient_partial = false;
    public List<String> insufficient_actions = new ArrayList<>();
    public boolean overflow_partial = true;
    public List<String> overflow_actions = new ArrayList<>();

    public String ref(){
        return plugin + ":" + path;
    }
}