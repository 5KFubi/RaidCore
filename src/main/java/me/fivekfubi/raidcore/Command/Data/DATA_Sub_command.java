package me.fivekfubi.raidcore.Command.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DATA_Sub_command {
    public String sub_command_id = null;
    public String permission = null;
    public List<String> description = null;
    public String standalone_name = null;
    public List<String> standalone_aliases = new ArrayList<>();
    public Map<String, List<String>> messages = null;
    public Map<String, DATA_Sub_command> sub_commands = null;
}