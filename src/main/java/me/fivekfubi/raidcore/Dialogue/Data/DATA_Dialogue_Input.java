package me.fivekfubi.raidcore.Dialogue.Data;

import java.util.List;

public class DATA_Dialogue_Input {
    public String type;
    public String key;
    public String label;

    public List<String> options;

    public float min = 0f;
    public float max = 100f;
    public float step = 1f;
    public float initial = 0f;
    public int width = 200;
    public String label_format;

    public boolean label_visible = true;
    public String text_initial = "";
    public int max_length = 300;
    public boolean multiline = false;
    public int multiline_lines = 4;
    public int multiline_height = 40;
}