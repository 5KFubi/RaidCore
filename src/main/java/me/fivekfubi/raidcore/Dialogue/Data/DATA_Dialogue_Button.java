package me.fivekfubi.raidcore.Dialogue.Data;

import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;

import java.util.HashMap;
import java.util.Map;

public class DATA_Dialogue_Button {
    public String id;
    public String type;
    public String label;
    public String tooltip;
    public String icon;
    public int width = 150;
    public DATA_Action action_data = null;
    public Map<String, DATA_Dialogue_Button> variations = new HashMap<>();

    public DATA_Dialogue_Button variation(String variation_id) {
        DATA_Dialogue_Button variation = variations.get(variation_id);
        return variation != null ? variation : this;
    }

    public DATA_Dialogue_Button copy(String new_id) {
        DATA_Dialogue_Button copy = new DATA_Dialogue_Button();
        copy.id          = new_id;
        copy.type        = this.type;
        copy.label       = this.label;
        copy.tooltip     = this.tooltip;
        copy.icon        = this.icon;
        copy.width       = this.width;
        copy.action_data = this.action_data != null ? this.action_data.clone() : null;
        copy.variations  = this.variations;
        return copy;
    }
}