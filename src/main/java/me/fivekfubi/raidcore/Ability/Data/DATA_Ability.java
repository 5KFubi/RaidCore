package me.fivekfubi.raidcore.Ability.Data;

import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;

public class DATA_Ability {
    public String plugin = null;
    public String path = null;

    public String name = "";
    public DATA_Action action_data = null;

    public String ref(){
        return plugin + ":" + path;
    }
}
