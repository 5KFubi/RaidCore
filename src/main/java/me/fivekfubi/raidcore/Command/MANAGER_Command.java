package me.fivekfubi.raidcore.Command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.fivekfubi.raidcore.Command.Data.DATA_Command;
import me.fivekfubi.raidcore.Command.Data.DATA_Sub_command;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.GUI.Data.DATA_Storage;
import me.fivekfubi.raidcore.GUI.MANAGER_Storage;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_placed;
import me.fivekfubi.raidcore.Input.Data.REQUEST_Input;
import me.fivekfubi.raidcore.Item.Data.DATA_Item;
import me.fivekfubi.raidcore.Music.Data.DATA_Music;
import me.fivekfubi.raidcore.Music.Data.DATA_Music_session;
import me.fivekfubi.raidcore.Music.MANAGER_Music;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle_placed;
import me.fivekfubi.raidcore.Recipe.Data.DATA_Recipe;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;

import static me.fivekfubi.raidcore.Music.MANAGER_Music.*;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Command {

    public final Map<String, DATA_Command> commands = new HashMap<>();

    public final Map<JavaPlugin, Map<String, COMMAND_Entry>> registered_commands = new LinkedHashMap<>();

    @FunctionalInterface
    public interface COMMAND_Logic {
        void run(CommandSender sender, String[] args, HOLDER holder);
    }

    @FunctionalInterface
    public interface TAB_Logic {
        List<String> run(Player player, String[] args);
    }

    public class COMMAND_Entry {
        public final JavaPlugin plugin;
        public final String command_name;
        public COMMAND_Logic logic;
        public TAB_Logic tab_logic;
        public final List<String> aliases = new ArrayList<>();
        public final Map<String, SUB_COMMAND_Entry> sub_commands = new LinkedHashMap<>();

        public COMMAND_Entry(JavaPlugin plugin, String command_name) {
            this.plugin = plugin;
            this.command_name = command_name;
        }

        public COMMAND_Entry logic(COMMAND_Logic logic) {
            this.logic = logic;
            return this;
        }

        public COMMAND_Entry tab_logic(TAB_Logic tab_logic) {
            this.tab_logic = tab_logic;
            return this;
        }

        public COMMAND_Entry aliases(String... alias_list) {
            this.aliases.addAll(Arrays.asList(alias_list));
            return this;
        }

        public COMMAND_Entry aliases(List<String> alias_list) {
            this.aliases.addAll(alias_list);
            return this;
        }

        public SUB_COMMAND_Entry sub_command(String sub_command_name) {
            SUB_COMMAND_Entry entry = new SUB_COMMAND_Entry(this, sub_command_name);
            sub_commands.put(sub_command_name, entry);
            return entry;
        }
    }

    public class SUB_COMMAND_Entry extends COMMAND_Entry {
        public final COMMAND_Entry parent;
        public final String sub_command_name;

        public SUB_COMMAND_Entry(COMMAND_Entry parent, String sub_command_name) {
            super(parent.plugin, sub_command_name);
            this.parent = parent;
            this.sub_command_name = sub_command_name;
        }

        @Override
        public SUB_COMMAND_Entry logic(COMMAND_Logic logic) {
            this.logic = logic;
            return this;
        }

        @Override
        public SUB_COMMAND_Entry tab_logic(TAB_Logic tab_logic) {
            this.tab_logic = tab_logic;
            return this;
        }

        public COMMAND_Entry and() {
            return parent;
        }
    }

    public COMMAND_Entry register_command(JavaPlugin plugin, String command_name) {
        COMMAND_Entry entry = new COMMAND_Entry(plugin, command_name);
        registered_commands
                .computeIfAbsent(plugin, k -> new LinkedHashMap<>())
                .put(command_name, entry);

        plugin.getLifecycleManager().registerEventHandler(
                io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents.COMMANDS,
                event -> {
                    io.papermc.paper.command.brigadier.Commands commands = event.registrar();
                    commands.register(
                            plugin.getPluginMeta(),
                            command_name,
                            null,
                            entry.aliases,
                            new io.papermc.paper.command.brigadier.BasicCommand() {
                                @Override
                                public void execute(io.papermc.paper.command.brigadier.@NotNull CommandSourceStack source, String @NotNull [] args) {
                                    handle_command(plugin, source.getSender(), command_name, args);
                                }

                                @Override
                                public java.util.Collection<String> suggest(io.papermc.paper.command.brigadier.@NotNull CommandSourceStack source, String @NotNull [] args) {
                                    List<String> result = handle_tab_complete(plugin, source.getSender(), command_name, args);
                                    return result != null ? result : Collections.emptyList();
                                }
                            }
                    );
                    register_standalone_commands(plugin, commands, command_name);
                }
        );

        return entry;
    }

    private void register_standalone_commands(JavaPlugin plugin, Commands registrar, String command_name){
        DATA_Command command_data = get_command_data(command_name.toLowerCase());
        COMMAND_Entry entry = get_registered_command(plugin, command_name);
        if (command_data == null || command_data.sub_commands == null || entry == null) return;

        for (DATA_Sub_command sub_command_data : command_data.sub_commands.values()){
            if (sub_command_data.standalone_name == null || sub_command_data.standalone_name.isBlank()) continue;

            String sub_command_id = sub_command_data.sub_command_id;
            if (!entry.sub_commands.containsKey(sub_command_id)) continue;

            registrar.register(
                    plugin.getPluginMeta(),
                    sub_command_data.standalone_name.toLowerCase(),
                    null,
                    sub_command_data.standalone_aliases,
                    new BasicCommand() {
                        @Override
                        public void execute(@NotNull CommandSourceStack source, String @NotNull [] args) {
                            handle_command(plugin, source.getSender(), command_name, prepend_arg(sub_command_id, args));
                        }

                        @Override
                        public Collection<String> suggest(@NotNull CommandSourceStack source, String @NotNull [] args) {
                            List<String> result = handle_standalone_tab_complete(plugin, source.getSender(), command_name, sub_command_id, args);
                            return result != null ? result : Collections.emptyList();
                        }
                    }
            );
        }
    }

    public COMMAND_Entry get_registered_command(JavaPlugin plugin, String command_name){
        Map<String, COMMAND_Entry> plugin_commands = registered_commands.get(plugin);
        if (plugin_commands == null) return null;
        return plugin_commands.get(command_name);
    }

    public DATA_Command get_command_data(String command_name){
        return commands.get(command_name);
    }

    public boolean handle_command(JavaPlugin plugin, CommandSender sender, String command_name, String[] args) {
        HOLDER holder_data = new HOLDER();

        command_name = command_name.toLowerCase();
        DATA_Command command_data = commands.get(command_name);
        COMMAND_Entry entry = get_registered_command(plugin, command_name);

        if (entry == null) return true;

        int args_length = args.length;
        if (args_length == 0){
            if (!has_permission(sender, command_data)){
                send_missing_permission_message(sender, command_data, holder_data);
                return true;
            }
            if (entry.logic != null) entry.logic.run(sender, args, holder_data);
            return true;
        }

        String sub_command_name = args[0].toLowerCase();
        SUB_COMMAND_Entry sub_entry = entry.sub_commands.get(sub_command_name);

        if (sub_entry == null){
            if (!has_permission(sender, command_data)){
                send_missing_permission_message(sender, command_data, holder_data);
                return true;
            }
            if (entry.logic != null) entry.logic.run(sender, args, holder_data);
            return true;
        }

        DATA_Sub_command sub_command_data = command_data != null ? command_data.sub_commands.get(sub_command_name) : null;
        if (!has_permission(sender, sub_command_data)){
            send_missing_permission_message(sender, sub_command_data, holder_data);
            return true;
        }

        int depth = 0;
        while (args_length > depth + 1){
            String nested_name = args[depth + 1].toLowerCase();
            SUB_COMMAND_Entry nested_entry = sub_entry.sub_commands.get(nested_name);
            if (nested_entry == null) break;

            DATA_Sub_command nested_data = sub_command_data != null && sub_command_data.sub_commands != null ? sub_command_data.sub_commands.get(nested_name) : null;
            if (!has_permission(sender, nested_data)){
                send_missing_permission_message(sender, nested_data, holder_data);
                return true;
            }
            sub_entry = nested_entry;
            sub_command_data = nested_data;
            depth++;
        }

        String[] sub_args = Arrays.copyOfRange(args, depth, args_length);
        if (sub_entry.logic != null) sub_entry.logic.run(sender, sub_args, holder_data);
        return true;
    }

    public Player get_target(String name){
        try { return Bukkit.getPlayer(name);
        }catch (Throwable ignored){ return null; }
    }

    public List<String> fuzzy_match(Collection<String> candidates, String typed, int limit){
        List<String> result = new ArrayList<>();
        String typed_low = typed.toLowerCase();
        if (typed_low.isEmpty()) return result;

        int max_distance = Math.max(1, typed_low.length() / 3);
        Map<String, Integer> scores = new HashMap<>();

        for (String candidate : candidates){
            String low = candidate.toLowerCase();
            String file_part = low.contains("/") ? low.substring(low.lastIndexOf('/') + 1) : low;

            int cut = Math.min(file_part.length(), typed_low.length());
            int distance = Math.min(
                    edit_distance(typed_low, file_part.substring(0, cut)),
                    edit_distance(typed_low, file_part)
            );
            if (distance <= max_distance) scores.put(candidate, distance);
        }

        result.addAll(scores.keySet());
        result.sort(Comparator.<String>comparingInt(scores::get).thenComparing(String.CASE_INSENSITIVE_ORDER));
        if (result.size() > limit) return new ArrayList<>(result.subList(0, limit));
        return result;
    }

    private int edit_distance(String a, String b){
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++){
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++){
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = curr; curr = tmp;
        }
        return prev[b.length()];
    }

    public List<String> handle_tab_complete(JavaPlugin plugin, CommandSender sender, String command_name, String[] args){
        return handle_tab_complete(plugin, sender, command_name, args, true);
    }

    public List<String> handle_standalone_tab_complete(JavaPlugin plugin, CommandSender sender, String command_name, String sub_command_id, String[] args){
        DATA_Command command_data = get_command_data(command_name.toLowerCase());
        DATA_Sub_command sub_command_data = command_data != null ? command_data.sub_commands.get(sub_command_id) : null;
        if (!has_permission(sender, sub_command_data)) return null;

        String[] typed_args = args.length == 0 ? new String[]{""} : args;
        return handle_tab_complete(plugin, sender, command_name, prepend_arg(sub_command_id, typed_args), false);
    }

    private String[] prepend_arg(String first, String[] args){
        String[] result = new String[args.length + 1];
        result[0] = first;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }

    public List<String> handle_tab_complete(JavaPlugin plugin, CommandSender sender, String command_name, String[] args, boolean check_parent_permission){
        Player player = (sender instanceof Player) ? (Player) sender : null;
        if (player == null) return null;

        command_name = command_name.toLowerCase();
        DATA_Command command_data = commands.get(command_name);
        COMMAND_Entry entry = get_registered_command(plugin, command_name);

        if (check_parent_permission && !has_permission(player, command_data)){
            return null;
        }
        if (entry == null) return null;

        int args_length = args.length;
        List<String> completions = new ArrayList<>();

        if (args_length == 0) {
            for (SUB_COMMAND_Entry sub_entry : entry.sub_commands.values()) {
                DATA_Sub_command sub_command_data = command_data != null ? command_data.sub_commands.get(sub_entry.sub_command_name) : null;
                if (has_permission(player, sub_command_data)) {
                    completions.add(sub_entry.sub_command_name);
                }
            }
            return completions;
        }

        if (args_length == 1) {
            String typed_sub = args[0].toLowerCase();
            for (SUB_COMMAND_Entry sub_entry : entry.sub_commands.values()) {
                DATA_Sub_command sub_command_data = command_data != null ? command_data.sub_commands.get(sub_entry.sub_command_name) : null;
                if (has_permission(player, sub_command_data) && sub_entry.sub_command_name.toLowerCase().contains(typed_sub)) {
                    completions.add(sub_entry.sub_command_name);
                }
            }
            return completions;
        }

        String sub_command_name = args[0].toLowerCase();
        SUB_COMMAND_Entry sub_entry = entry.sub_commands.get(sub_command_name);
        DATA_Sub_command sub_command_data = command_data != null && sub_entry != null ? command_data.sub_commands.get(sub_command_name) : null;

        int depth = 0;
        while (sub_entry != null && args_length > depth + 2){
            String nested_name = args[depth + 1].toLowerCase();
            SUB_COMMAND_Entry nested_entry = sub_entry.sub_commands.get(nested_name);
            if (nested_entry == null) break;

            sub_command_data = sub_command_data != null && sub_command_data.sub_commands != null ? sub_command_data.sub_commands.get(nested_name) : null;
            sub_entry = nested_entry;
            depth++;
        }

        if (sub_entry != null && args_length == depth + 2 && !sub_entry.sub_commands.isEmpty()) {
            for (SUB_COMMAND_Entry nested_entry : sub_entry.sub_commands.values()) {
                DATA_Sub_command nested_data = sub_command_data != null && sub_command_data.sub_commands != null ? sub_command_data.sub_commands.get(nested_entry.sub_command_name) : null;
                if (has_permission(player, nested_data)) {
                    completions.add(nested_entry.sub_command_name);
                }
            }
            return completions;
        }

        String[] sub_args = Arrays.copyOfRange(args, depth, args_length);
        if (sub_entry != null && sub_entry.tab_logic != null) {
            List<String> result = sub_entry.tab_logic.run(player, sub_args);
            if (result != null) completions.addAll(result);
        } else if (entry.tab_logic != null) {
            List<String> result = entry.tab_logic.run(player, args);
            if (result != null) completions.addAll(result);
        }

        String typed_text = args[args_length - 1].toLowerCase();
        List<String> filtered = new ArrayList<>();
        for (String completion : completions) {
            if (completion.toLowerCase().contains(typed_text)) filtered.add(completion);
        }
        return filtered.isEmpty() ? completions : filtered;
    }

    public void load(){
        commands.clear();

        for (JavaPlugin plugin : registered_commands.keySet()){
            Map<String, COMMAND_Entry> plugin_commands = registered_commands.get(plugin);
            if (plugin_commands == null || plugin_commands.isEmpty()) continue;

            DATA_Config config_data = m_config.get_config_data(plugin.getName(), List.of("commands.yml"));
            if (config_data == null) continue;
            FileConfiguration config = config_data.config;

            for (String command_id : plugin_commands.keySet()){
                String path = "commands.";
                ConfigurationSection command_section = config.getConfigurationSection(path + command_id);

                if (command_section != null){
                    String permission = command_section.getString("permission");
                    List<String> description = command_section.getStringList("description");
                    List<String> aliases = command_section.getStringList("aliases");
                    DATA_Command command_data = new DATA_Command();
                    command_data.command_id = command_id;
                    command_data.permission = permission;
                    command_data.aliases = aliases;
                    command_data.description = description;

                    ConfigurationSection messages_section = command_section.getConfigurationSection("messages");
                    if (messages_section != null){
                        Map<String, List<String>> messages_map = new HashMap<>();
                        for (String message_id : messages_section.getKeys(false)){
                            messages_map.put(message_id, messages_section.getStringList(message_id));
                        }
                        command_data.messages = messages_map;
                    }

                    command_data.sub_commands = load_sub_commands(command_section.getConfigurationSection("sub-commands"));

                    commands.put(command_id, command_data);

                    COMMAND_Entry command_entry = plugin_commands.get(command_id);
                    command_entry.aliases.clear();
                    command_entry.aliases.addAll(aliases);
                }
            }
        }
    }

    private Map<String, DATA_Sub_command> load_sub_commands(ConfigurationSection sub_command_section){
        Map<String, DATA_Sub_command> sub_commands = new HashMap<>();
        if (sub_command_section == null) return sub_commands;

        for (String sub_command_id : sub_command_section.getKeys(false)){
            String sub_permission = sub_command_section.getString(sub_command_id + ".permission");
            List<String> sub_description = sub_command_section.getStringList(sub_command_id + ".description");

            DATA_Sub_command sub_command_data = new DATA_Sub_command();
            sub_command_data.sub_command_id = sub_command_id;
            sub_command_data.permission = sub_permission;
            sub_command_data.description = sub_description;
            ConfigurationSection standalone_section = sub_command_section.getConfigurationSection(sub_command_id + ".standalone");
            if (standalone_section != null){
                sub_command_data.standalone_name = standalone_section.getString("name", "");
                sub_command_data.standalone_aliases = standalone_section.getStringList("aliases");
            }
            ConfigurationSection sub_messages_section = sub_command_section.getConfigurationSection(sub_command_id + ".messages");
            if (sub_messages_section != null){
                Map<String, List<String>> messages_map = new HashMap<>();
                for (String message_id : sub_messages_section.getKeys(false)){
                    messages_map.put(message_id, sub_messages_section.getStringList(message_id));
                }
                sub_command_data.messages = messages_map;
            }
            sub_command_data.sub_commands = load_sub_commands(sub_command_section.getConfigurationSection(sub_command_id + ".sub-commands"));

            sub_commands.put(sub_command_id, sub_command_data);
        }
        return sub_commands;
    }

    public void send_message(CommandSender commandSender, List<String> message, HOLDER holder_data){
        if (message == null || message.isEmpty()){
            return;
        }
        commandSender.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
    }
    public void send_message(Player player, List<String> message, HOLDER holder_data){
        if (message == null || message.isEmpty()){
            return;
        }
        player.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
    }
    public void send_missing_permission_message(CommandSender commandSender, DATA_Sub_command commandData, HOLDER holder_data){
        if (commandData != null) {
            List<String> message = commandData.messages.get("missing-permission");
            if (message != null && !message.isEmpty()) {
                commandSender.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
            }
        }
    }
    public void send_missing_permission_message(Player player, DATA_Sub_command commandData, HOLDER holder_data){
        if (commandData != null){
            List<String> message = commandData.messages.get("missing-permission");
            if (message != null && !message.isEmpty()){
                player.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
            }
        }
    }
    public void send_missing_permission_message(CommandSender commandSender, DATA_Command commandData, HOLDER holder_data){
        if (commandData != null) {
            List<String> message = commandData.messages.get("missing-permission");
            if (message != null && !message.isEmpty()) {
                commandSender.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
            }
        }
    }
    public void send_missing_permission_message(Player player, DATA_Command commandData, HOLDER holder_data){
        if (commandData != null){
            List<String> message = commandData.messages.get("missing-permission");
            if (message != null && !message.isEmpty()){
                player.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
            }
        }
    }
    public boolean has_permission(CommandSender command_sender, DATA_Command command_data){
        return command_data != null && command_sender.hasPermission(command_data.permission);
    }
    public boolean has_permission(Player player, DATA_Command command_data){
        return command_data != null && player.hasPermission(command_data.permission);
    }
    public boolean has_permission(CommandSender command_sender, DATA_Sub_command command_data){
        return command_data != null && command_sender.hasPermission(command_data.permission);
    }
    public boolean has_permission(Player player, DATA_Sub_command command_data){
        return command_data != null && player.hasPermission(command_data.permission);
    }
    public String listToString(List<String> list) {
        return String.join("\n", list);
    }



    public void register_default(){
        register_command(CORE, "raidcore")
                .logic((sender, args, holder) -> {
                    if (args.length > 0) return;
                    if (!(sender instanceof Player player)) return;
                    m_gui.open(CORE_NAME, player, "GUIs/admin/main-admin.yml", new HOLDER());
                })
                .sub_command("reload").logic((sender, args, holder) -> {
                    CORE.load();
                    send_message(sender, get_command_data("raidcore").sub_commands.get("reload").messages.get("success"), holder);
                }).and()

                .sub_command("test").logic((sender, args, holder) -> {
                    if (sender instanceof Player player) {
                        m_particle.play(CORE_NAME, "Particles/showcase-full.yml", player);
                    }
                    //String lines =
                    //        "# ╔══════════════════════════════════════════════════════════════════════════════════════════════════════════════════╗\n" +
                    //                "# ║                                                PROTECTION SETTINGS                                               ║\n" +
                    //                "# ╚══════════════════════════════════════════════════════════════════════════════════════════════════════════════════╝\n" +
                    //                "\n" +
                    //                "    # Other protection related settings can be customized per-protection (inside the protection item file)\n" +
                    //                "\n" +
                    //                "protection:\n" +
                    //                "  invite:\n" +
                    //                "    timer: 1200 # Ticks | Base invites will expire after X ticks\n" +
                    //                "  offsets:\n" +
                    //                "    gap-buffer: 2 # Blocks | Makes it so there must be at least an X block gap between the edges of protected zones\n" +
                    //                "    border-display: 5 # Blocks | Display the border when the player is 5 blocks away from the edge of a protected zone"
                    //        ;
                    //m_config.append_to_config(CORE_NAME, List.of("config.yml"), lines);
                    //send_message(sender, get_command_data("raidcore").sub_commands.get("test").messages.get("success"), holder);
                }).and()


                .sub_command("particle").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("particle");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1].toLowerCase() : "";
                    String value_2 = args.length > 2 ? args[2] : "";
                    String value_3 = args.length > 3 ? args[3] : "";

                    if (value_1.equals("stop")){
                        if (value_2.equalsIgnoreCase("all")){
                            holder.set(NKEY.input.getKey(), m_particle.stop_all());
                            send_message(sender, messages.get("stop-all-success"), holder);
                            return;
                        }

                        Player stop_target = value_2.isEmpty() ? (sender instanceof Player p ? p : null) : get_target(value_2);
                        holder.set(NKEY.target.getKey(), stop_target);
                        holder.set(NKEY.target_name.getKey(), stop_target != null ? stop_target.getName() : value_2);
                        if (stop_target == null){
                            send_message(sender, messages.get("target-not-found"), holder);
                            return;
                        }

                        holder.set(NKEY.input.getKey(), m_particle.stop_owner(stop_target.getUniqueId()));
                        send_message(sender, messages.get("stop-success"), holder);
                        return;
                    }

                    if (value_1.equals("list")){
                        List<DATA_Particle_placed> placed_list = new ArrayList<>(m_particle.placed_cache.values());
                        if (placed_list.isEmpty()){
                            send_message(sender, messages.get("list-empty"), holder);
                            return;
                        }
                        placed_list.sort(Comparator.comparingInt((DATA_Particle_placed p) -> p.id.length()).thenComparing(p -> p.id));

                        holder.set(NKEY.input.getKey(), placed_list.size());
                        send_message(sender, messages.get("list-header"), holder);
                        for (DATA_Particle_placed placed : placed_list){
                            holder.set(NKEY.input.getKey(), placed.id);
                            holder.set(NKEY.gui_ref.getKey(), placed.plugin + ":" + placed.path);
                            holder.set(NKEY.entry_name.getKey(), String.format(Locale.US, "%s %.1f %.1f %.1f", placed.world, placed.x, placed.y, placed.z));
                            send_message(sender, messages.get("list-entry"), holder);
                        }
                        return;
                    }

                    if (value_1.equals("remove")){
                        holder.set(NKEY.input.getKey(), value_2);
                        if (value_2.isEmpty()){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        send_message(sender, messages.get(m_particle.remove_placed(value_2) ? "remove-success" : "remove-missing"), holder);
                        return;
                    }

                    if (value_1.equals("removenear")){
                        if (!(sender instanceof Player near_player)){
                            send_message(sender, messages.get("player-only"), holder);
                            return;
                        }
                        double radius = 3.0;
                        if (!value_2.isEmpty()){
                            try {
                                radius = Double.parseDouble(value_2);
                            } catch (NumberFormatException e){
                                holder.set(NKEY.input.getKey(), value_2);
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                        }
                        holder.set(NKEY.input.getKey(), m_particle.remove_placed_near(near_player.getLocation(), radius).size());
                        send_message(sender, messages.get("removenear-success"), holder);
                        return;
                    }

                    if (value_1.equals("place")){
                        holder.set(NKEY.gui_ref.getKey(), value_2);
                        if (!(sender instanceof Player place_player)){
                            send_message(sender, messages.get("player-only"), holder);
                            return;
                        }

                        int place_split = value_2.indexOf(':');
                        if (place_split <= 0 || place_split == value_2.length() - 1){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        String place_plugin = value_2.substring(0, place_split);
                        String place_path = value_2.substring(place_split + 1);

                        if (m_particle.get_particle_data(place_plugin, place_path) == null){
                            send_message(sender, messages.get("particle-not-found"), holder);
                            return;
                        }

                        DATA_Particle_placed placed = m_particle.place(place_plugin, place_path, place_player.getLocation());
                        holder.set(NKEY.input.getKey(), placed != null ? placed.id : "-");
                        send_message(sender, messages.get("place-success"), holder);
                        return;
                    }

                    if ((!value_1.equals("play") && !value_1.equals("playat")) || value_2.isEmpty()){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    if (value_1.equals("play")){
                        Player target;
                        String ref;
                        if (value_3.isEmpty() && value_2.contains(":")){
                            target = sender instanceof Player p ? p : null;
                            ref = value_2;
                        }else{
                            target = get_target(value_2);
                            ref = value_3;
                        }

                        holder.set(NKEY.target.getKey(), target);
                        holder.set(NKEY.target_name.getKey(), target != null ? target.getName() : value_2);
                        holder.set(NKEY.gui_ref.getKey(), ref);
                        if (target == null){
                            send_message(sender, messages.get("target-not-found"), holder);
                            return;
                        }

                        int split = ref.indexOf(':');
                        if (split <= 0 || split == ref.length() - 1){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        String plugin_name = ref.substring(0, split);
                        String path = ref.substring(split + 1);

                        if (m_particle.get_particle_data(plugin_name, path) == null){
                            send_message(sender, messages.get("particle-not-found"), holder);
                            return;
                        }

                        HOLDER particle_holder = new HOLDER();
                        particle_holder.set(NKEY.player.getKey(), target);
                        m_particle.play(plugin_name, path, null, target, null, particle_holder);
                        send_message(sender, messages.get("play-success"), holder);
                        return;
                    }

                    // playat
                    String ref = value_2;
                    holder.set(NKEY.gui_ref.getKey(), ref);
                    if (args.length < 7){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    int split = ref.indexOf(':');
                    if (split <= 0 || split == ref.length() - 1){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }
                    String plugin_name = ref.substring(0, split);
                    String path = ref.substring(split + 1);

                    if (m_particle.get_particle_data(plugin_name, path) == null){
                        send_message(sender, messages.get("particle-not-found"), holder);
                        return;
                    }

                    holder.set(NKEY.input.getKey(), value_3);
                    World world = Bukkit.getWorld(value_3);
                    if (world == null){
                        send_message(sender, messages.get("world-not-found"), holder);
                        return;
                    }

                    double[] coordinates = new double[3];
                    for (int i = 0; i < 3; i++){
                        try {
                            coordinates[i] = Double.parseDouble(args[4 + i]);
                        } catch (NumberFormatException e){
                            holder.set(NKEY.input.getKey(), args[4 + i]);
                            send_message(sender, messages.get("invalid-number"), holder);
                            return;
                        }
                    }

                    Location location = new Location(world, coordinates[0], coordinates[1], coordinates[2]);
                    holder.set(NKEY.input.getKey(), String.format(Locale.US, "%s %.1f %.1f %.1f", world.getName(), coordinates[0], coordinates[1], coordinates[2]));

                    m_particle.play(plugin_name, path, location);
                    send_message(sender, messages.get("playat-success"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    String action = args[1].toLowerCase();

                    List<String> refs = new ArrayList<>();
                    for (Map.Entry<String, Map<String, DATA_Particle>> plugin_entry : m_particle.particles.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            refs.add(plugin_entry.getKey() + ":" + path);
                        }
                    }
                    refs.sort(String.CASE_INSENSITIVE_ORDER);

                    switch (args.length) {
                        case 2 -> completions.addAll(List.of("play", "playat", "stop", "place", "remove", "removenear", "list"));
                        case 3 -> {
                            if (action.equals("play") || action.equals("stop")) {
                                for (Player online_player : Bukkit.getServer().getOnlinePlayers()) {
                                    completions.add(online_player.getName());
                                }
                            }
                            switch (action) {
                                case "stop" -> completions.add("all");
                                case "remove" -> completions.addAll(m_particle.placed_cache.keySet());
                                case "removenear" -> completions.addAll(List.of("3", "5", "10", "<radius>"));
                                case "list" -> {}
                                default -> completions.addAll(refs);
                            }
                        }
                        case 4 -> {
                            if (action.equals("play") && !args[2].contains(":")) completions.addAll(refs);
                            else if (action.equals("playat")) {
                                for (World world : Bukkit.getWorlds()) completions.add(world.getName());
                            }
                        }
                        case 5 -> {
                            if (action.equals("playat")) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockX()), "<x>"));
                        }
                        case 6 -> {
                            if (action.equals("playat")) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockY()), "<y>"));
                        }
                        case 7 -> {
                            if (action.equals("playat")) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockZ()), "<z>"));
                        }
                    }
                    return completions;
                }).and()

                .sub_command("hologram").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("hologram");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String action = args.length > 1 ? args[1].toLowerCase() : "";
                    String id = args.length > 2 ? args[2] : "";
                    holder.set(NKEY.input.getKey(), id);

                    if (action.equals("list")){
                        List<DATA_Hologram_placed> placed_list = new ArrayList<>(m_hologram.placed_cache.values());
                        if (placed_list.isEmpty()){
                            send_message(sender, messages.get("list-empty"), holder);
                            return;
                        }
                        placed_list.sort(Comparator.comparing((DATA_Hologram_placed p) -> p.id));

                        holder.set(NKEY.input.getKey(), placed_list.size());
                        send_message(sender, messages.get("list-header"), holder);
                        for (DATA_Hologram_placed listed : placed_list){
                            holder.set(NKEY.input.getKey(), listed.id);
                            holder.set(NKEY.gui_ref.getKey(), listed.path.isEmpty() ? "-" : listed.plugin + ":" + listed.path);
                            holder.set(NKEY.entry_name.getKey(), String.format(Locale.US, "%s %.1f %.1f %.1f", listed.world, listed.x, listed.y, listed.z));
                            send_message(sender, messages.get("list-entry"), holder);
                        }
                        return;
                    }

                    if (id.isEmpty()){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    if (action.equals("create") || action.equals("createat")){
                        boolean create_at = action.equals("createat");
                        int text_start = create_at ? 7 : 3;
                        Location create_location;

                        if (create_at){
                            if (args.length < 7){
                                send_message(sender, messages.get("usage"), holder);
                                return;
                            }
                            World create_world = Bukkit.getWorld(args[3]);
                            if (create_world == null){
                                holder.set(NKEY.input.getKey(), args[3]);
                                send_message(sender, messages.get("world-not-found"), holder);
                                return;
                            }
                            double[] create_coordinates = new double[3];
                            for (int i = 0; i < 3; i++){
                                try {
                                    create_coordinates[i] = Double.parseDouble(args[4 + i]);
                                } catch (NumberFormatException e){
                                    holder.set(NKEY.input.getKey(), args[4 + i]);
                                    send_message(sender, messages.get("invalid-number"), holder);
                                    return;
                                }
                            }
                            create_location = new Location(create_world, create_coordinates[0], create_coordinates[1], create_coordinates[2]);
                        }else{
                            if (!(sender instanceof Player create_player)){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            create_location = create_player.getLocation();
                        }

                        if (!m_hologram.is_valid_id(id)){
                            send_message(sender, messages.get("invalid-id"), holder);
                            return;
                        }
                        if (m_hologram.placed_cache.containsKey(id)){
                            send_message(sender, messages.get("exists"), holder);
                            return;
                        }

                        String create_text = args.length > text_start
                                ? String.join(" ", Arrays.copyOfRange(args, text_start, args.length))
                                : m_hologram.default_text;
                        m_hologram.create(id, create_location, create_text);
                        send_message(sender, messages.get("create-success"), holder);
                        return;
                    }

                    if (action.equals("place") || action.equals("placeat")){
                        boolean place_at = action.equals("placeat");
                        int mode_index = place_at ? 8 : 4;
                        String ref = args.length > 3 ? args[3] : "";
                        holder.set(NKEY.gui_ref.getKey(), ref);

                        int split = ref.indexOf(':');
                        if (split <= 0 || split == ref.length() - 1 || (place_at && args.length < 8)){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        String mode = args.length > mode_index ? args[mode_index].toLowerCase() : m_hologram.default_place_mode;
                        if (!mode.equals("link") && !mode.equals("copy")){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        String place_plugin = ref.substring(0, split);
                        String place_path = ref.substring(split + 1);
                        if (m_hologram.get_hologram_data(place_plugin, place_path) == null){
                            send_message(sender, messages.get("source-not-found"), holder);
                            return;
                        }

                        Location place_location;
                        if (place_at){
                            World place_world = Bukkit.getWorld(args[4]);
                            if (place_world == null){
                                holder.set(NKEY.input.getKey(), args[4]);
                                send_message(sender, messages.get("world-not-found"), holder);
                                return;
                            }
                            double[] place_coordinates = new double[3];
                            for (int i = 0; i < 3; i++){
                                try {
                                    place_coordinates[i] = Double.parseDouble(args[5 + i]);
                                } catch (NumberFormatException e){
                                    holder.set(NKEY.input.getKey(), args[5 + i]);
                                    send_message(sender, messages.get("invalid-number"), holder);
                                    return;
                                }
                            }
                            place_location = new Location(place_world, place_coordinates[0], place_coordinates[1], place_coordinates[2]);
                        }else{
                            if (!(sender instanceof Player place_player)){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            place_location = place_player.getLocation();
                        }

                        if (!m_hologram.is_valid_id(id)){
                            send_message(sender, messages.get("invalid-id"), holder);
                            return;
                        }
                        if (m_hologram.placed_cache.containsKey(id)){
                            send_message(sender, messages.get("exists"), holder);
                            return;
                        }

                        m_hologram.place(id, place_plugin, place_path, place_location, mode.equals("link"));
                        send_message(sender, messages.get("place-success"), holder);
                        return;
                    }

                    DATA_Hologram_placed placed = m_hologram.placed_cache.get(id);
                    if (placed == null){
                        send_message(sender, messages.get("not-found"), holder);
                        return;
                    }

                    if (action.equals("delete")){
                        m_hologram.remove_placed(id);
                        send_message(sender, messages.get("delete-success"), holder);
                        return;
                    }

                    if (action.equals("movehere")){
                        if (!(sender instanceof Player move_player)){
                            send_message(sender, messages.get("player-only"), holder);
                            return;
                        }
                        m_hologram.move_placed(id, move_player.getLocation());
                        send_message(sender, messages.get("move-success"), holder);
                        return;
                    }

                    DATA_Hologram placed_data = m_hologram.get_placed_data(placed);

                    if (action.equals("lines")){
                        if (placed_data == null){
                            send_message(sender, messages.get("source-not-found"), holder);
                            return;
                        }
                        holder.set(NKEY.gui_ref.getKey(), id);
                        send_message(sender, messages.get("lines-header"), holder);
                        for (int i = 0; i < placed_data.lines.size(); i++){
                            holder.set(NKEY.input.getKey(), i + 1);
                            holder.set(NKEY.entry_name.getKey(), mini_message.escapeTags(placed_data.lines.get(i).text));
                            send_message(sender, messages.get("lines-entry"), holder);
                        }
                        return;
                    }

                    if (action.equals("clicks")){
                        if (args.length < 4){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        if (placed_data == null){
                            send_message(sender, messages.get("source-not-found"), holder);
                            return;
                        }
                        int list_line = args[3].equalsIgnoreCase("all") ? -1 : m_hologram.parse_line_index(args[3], placed_data.lines.size());
                        if (list_line < 0 && !args[3].equalsIgnoreCase("all")){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        Map<String, Object> click_raw = m_hologram.get_click_raw(placed_data, list_line);
                        if (click_raw.isEmpty()){
                            send_message(sender, messages.get("click-empty"), holder);
                            return;
                        }
                        for (String click_key : click_raw.keySet()){
                            holder.set(NKEY.input.getKey(), click_key);
                            List<String> click_list = m_hologram.get_click_list(click_raw, click_key);
                            if (click_list.isEmpty()){
                                holder.set(NKEY.entry_name.getKey(), "(set in yml)");
                                send_message(sender, messages.get("click-entry"), holder);
                                continue;
                            }
                            for (int i = 0; i < click_list.size(); i++){
                                holder.set(NKEY.entry_name.getKey(), (i + 1) + ". " + mini_message.escapeTags(click_list.get(i)));
                                send_message(sender, messages.get("click-entry"), holder);
                            }
                        }
                        return;
                    }

                    if (placed.linked){
                        send_message(sender, messages.get("linked"), holder);
                        return;
                    }
                    int size = placed_data != null ? placed_data.lines.size() : 0;

                    if (action.equals("addclick") || action.equals("removeclick")){
                        if (args.length < 6){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        int click_line = args[3].equalsIgnoreCase("all") ? -1 : m_hologram.parse_line_index(args[3], size);
                        if (click_line < 0 && !args[3].equalsIgnoreCase("all")){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        String click_type = args[4].toUpperCase(Locale.ROOT);
                        boolean done;
                        if (action.equals("addclick")){
                            done = m_hologram.add_click(placed, click_line, click_type, String.join(" ", Arrays.copyOfRange(args, 5, args.length)));
                        }else{
                            int number;
                            try {
                                number = Integer.parseInt(args[5]);
                            } catch (NumberFormatException e){
                                holder.set(NKEY.input.getKey(), args[5]);
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                            done = m_hologram.remove_click(placed, click_line, click_type, number - 1);
                        }
                        if (!done){
                            holder.set(NKEY.input.getKey(), args[4]);
                            send_message(sender, messages.get("invalid-value"), holder);
                            return;
                        }
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("addline")){
                        if (args.length < 4){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        m_hologram.add_line(placed, -1, String.join(" ", Arrays.copyOfRange(args, 3, args.length)));
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("insertline") || action.equals("setline")){
                        if (args.length < 5){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        boolean insert = action.equals("insertline");
                        int text_index = m_hologram.parse_line_index(args[3], insert ? size + 1 : size);
                        if (text_index < 0){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        String line_text = String.join(" ", Arrays.copyOfRange(args, 4, args.length));
                        if (insert) m_hologram.add_line(placed, text_index, line_text);
                        else m_hologram.set_line_property(placed, text_index, "text", line_text);
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("removeline")){
                        if (args.length < 4){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        int remove_index = m_hologram.parse_line_index(args[3], size);
                        if (remove_index < 0){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        m_hologram.remove_line(placed, remove_index);
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("moveline")){
                        if (args.length < 5){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        int from_index = m_hologram.parse_line_index(args[3], size);
                        int to_index = m_hologram.parse_line_index(args[4], size);
                        if (from_index < 0 || to_index < 0){
                            holder.set(NKEY.input.getKey(), from_index < 0 ? args[3] : args[4]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        m_hologram.move_line(placed, from_index, to_index);
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("lineprop")){
                        if (args.length < 6){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        int prop_index = m_hologram.parse_line_index(args[3], size);
                        if (prop_index < 0){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-line"), holder);
                            return;
                        }
                        String line_value = String.join(" ", Arrays.copyOfRange(args, 5, args.length));
                        if (!m_hologram.set_line_property(placed, prop_index, args[4], line_value)){
                            holder.set(NKEY.input.getKey(), args[4]);
                            send_message(sender, messages.get("invalid-value"), holder);
                            return;
                        }
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    if (action.equals("set")){
                        if (args.length < 5){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                        String setting_value = String.join(" ", Arrays.copyOfRange(args, 4, args.length));
                        if (!m_hologram.set_setting(placed, args[3], setting_value)){
                            holder.set(NKEY.input.getKey(), args[3]);
                            send_message(sender, messages.get("invalid-value"), holder);
                            return;
                        }
                        send_message(sender, messages.get("edit-success"), holder);
                        return;
                    }

                    send_message(sender, messages.get("usage"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    String action = args[1].toLowerCase();

                    List<String> refs = new ArrayList<>();
                    for (Map.Entry<String, Map<String, DATA_Hologram>> plugin_entry : m_hologram.holograms.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            refs.add(plugin_entry.getKey() + ":" + path);
                        }
                    }
                    refs.sort(String.CASE_INSENSITIVE_ORDER);

                    DATA_Hologram_placed tab_placed = args.length > 3 ? m_hologram.placed_cache.get(args[2]) : null;
                    DATA_Hologram tab_data = tab_placed != null ? m_hologram.get_placed_data(tab_placed) : null;
                    List<String> line_numbers = new ArrayList<>();
                    if (tab_data != null) {
                        for (int i = 1; i <= tab_data.lines.size(); i++) line_numbers.add(String.valueOf(i));
                    }
                    String x = String.valueOf(player.getLocation().getBlockX());
                    String y = String.valueOf(player.getLocation().getBlockY());
                    String z = String.valueOf(player.getLocation().getBlockZ());

                    switch (args.length) {
                        case 2 -> completions.addAll(List.of("create", "createat", "place", "placeat", "delete", "movehere", "list", "lines", "addline", "insertline", "setline", "removeline", "moveline", "lineprop", "set", "clicks", "addclick", "removeclick"));
                        case 3 -> {
                            if (!List.of("create", "createat", "place", "placeat", "list").contains(action)) {
                                completions.addAll(m_hologram.placed_cache.keySet());
                            }
                        }
                        case 4 -> {
                            switch (action) {
                                case "place", "placeat" -> completions.addAll(refs);
                                case "createat" -> {
                                    for (World world : Bukkit.getWorlds()) completions.add(world.getName());
                                }
                                case "set" -> completions.addAll(m_hologram.SETTING_HANDLERS.keySet());
                                case "insertline", "setline", "removeline", "moveline", "lineprop" -> completions.addAll(line_numbers);
                                case "clicks", "addclick", "removeclick" -> {
                                    completions.add("all");
                                    completions.addAll(line_numbers);
                                }
                            }
                        }
                        case 5 -> {
                            switch (action) {
                                case "place" -> completions.addAll(List.of("link", "copy"));
                                case "placeat" -> {
                                    for (World world : Bukkit.getWorlds()) completions.add(world.getName());
                                }
                                case "createat" -> completions.add(x);
                                case "moveline" -> completions.addAll(line_numbers);
                                case "lineprop" -> completions.addAll(m_hologram.LINE_HANDLERS.keySet());
                                case "set" -> completions.addAll(m_hologram.get_property_suggestions(args[3]));
                                case "addclick", "removeclick" -> completions.addAll(m_hologram.CLICK_TYPES);
                            }
                        }
                        case 6 -> {
                            switch (action) {
                                case "createat" -> completions.add(y);
                                case "placeat" -> completions.add(x);
                                case "lineprop" -> completions.addAll(m_hologram.get_property_suggestions(args[4]));
                                case "addclick" -> completions.addAll(List.of("[message]", "[command]", "[sound]", "[title]", "[actionbar]", "[hologram]"));
                                case "removeclick" -> {
                                    if (tab_data == null) break;
                                    int click_line = args[3].equalsIgnoreCase("all") ? -1 : m_hologram.parse_line_index(args[3], tab_data.lines.size());
                                    if (click_line < 0 && !args[3].equalsIgnoreCase("all")) break;
                                    int count = m_hologram.get_click_list(m_hologram.get_click_raw(tab_data, click_line), args[4].toUpperCase(Locale.ROOT)).size();
                                    for (int i = 1; i <= count; i++) completions.add(String.valueOf(i));
                                }
                            }
                        }
                        case 7 -> {
                            if (action.equals("createat")) completions.add(z);
                            if (action.equals("placeat")) completions.add(y);
                        }
                        case 8 -> {
                            if (action.equals("placeat")) completions.add(z);
                        }
                        case 9 -> {
                            if (action.equals("placeat")) completions.addAll(List.of("link", "copy"));
                        }
                    }
                    if (args[args.length - 1].isEmpty()) {
                        if (args.length == 3 && List.of("create", "createat", "place", "placeat").contains(action)) completions.add("<new-id>");
                        boolean wants_text = switch (action) {
                            case "create", "addline" -> args.length == 4;
                            case "insertline", "setline" -> args.length == 5;
                            case "createat" -> args.length == 8;
                            default -> false;
                        };
                        if (wants_text) completions.add("<text>");
                        int coordinate = action.equals("createat") ? args.length - 5 : action.equals("placeat") ? args.length - 6 : -1;
                        if (coordinate >= 0 && coordinate < 3) completions.add(List.of("<x>", "<y>", "<z>").get(coordinate));
                    }
                    return completions;
                }).and()

                .sub_command("give").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("give");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1] : "";
                    String value_2 = args.length > 2 ? args[2] : "";
                    String value_3 = args.length > 3 ? args[3] : "";

                    Player target = get_target(value_1);
                    holder.set(NKEY.target.getKey(), target);
                    if (target == null){
                        send_message(sender, messages.get("target-not-found"), holder);
                        return;
                    }

                    holder.set(NKEY.item_name.getKey(), value_2);

                    DATA_Item item_data = m_item.get_item_data(value_2);
                    if (item_data == null){
                        send_message(sender, messages.get("item-not-found"), holder);
                        return;
                    }

                    holder.set(NKEY.item_name.getKey(), item_data.name);

                    int amount = 1;
                    try{
                        amount = Integer.parseInt(value_3);
                    }catch (Throwable ignored){}

                    holder.set(NKEY.item_amount.getKey(), amount);
                    m_item.give_items(target, item_data, holder, amount);
                    if (target == sender){
                        send_message(sender, messages.get("sender-success"), holder);
                    }else{
                        send_message(target, messages.get("target-success"), holder);
                    }
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    switch (args.length) {
                        case 2 -> {
                            for (Player online_player : Bukkit.getServer().getOnlinePlayers()) {
                                completions.add(online_player.getName());
                            }
                        }
                        case 3 -> {
                            String typed = args[2].toLowerCase();
                            Map<String, Map<String, DATA_Item>> item_cache = m_item.item_cache;
                            List<String> starts_with = new ArrayList<>();
                            List<String> contains = new ArrayList<>();

                            for (String plugin_name : item_cache.keySet()){
                                Map<String, DATA_Item> map = item_cache.get(plugin_name);
                                for (String path : map.keySet()){
                                    String full = plugin_name + "/" + path;
                                    String full_low = full.toLowerCase();
                                    String file_part = full_low.contains("/") ? full_low.substring(full_low.lastIndexOf('/') + 1) : full_low;

                                    if (typed.isEmpty() || full_low.startsWith(typed) || file_part.startsWith(typed)) {
                                        starts_with.add(full);
                                    } else if (full_low.contains(typed) || file_part.contains(typed)) {
                                        contains.add(full);
                                    }
                                }
                            }

                            starts_with.sort(String.CASE_INSENSITIVE_ORDER);
                            contains.sort(String.CASE_INSENSITIVE_ORDER);
                            completions.addAll(starts_with);
                            completions.addAll(contains);
                            if (starts_with.isEmpty() && contains.isEmpty()){
                                List<String> all_items = new ArrayList<>();
                                for (String plugin_name : item_cache.keySet()){
                                    for (String path : item_cache.get(plugin_name).keySet()) all_items.add(plugin_name + "/" + path);
                                }
                                completions.addAll(fuzzy_match(all_items, typed, 10));
                            }
                        }
                        case 4 -> {
                            completions.add("1");
                            completions.add("4");
                            completions.add("8");
                            completions.add("16");
                            completions.add("32");
                            completions.add("64");
                            completions.add("<amount>");
                        }
                    }
                    return completions;
                }).and()

                .sub_command("recipe").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("recipe");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1] : "";
                    String value_2 = args.length > 2 ? args[2] : "";

                    Player target = get_target(value_1);
                    holder.set(NKEY.target.getKey(), target);
                    if (target == null){
                        send_message(sender, messages.get("target-not-found"), holder);
                        return;
                    }

                    m_recipe.discover_recipe(target, value_2);
                    send_message(sender, messages.get("success"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    switch (args.length) {
                        case 2 -> {
                            for (Player online_player : Bukkit.getServer().getOnlinePlayers()) {
                                completions.add(online_player.getName());
                            }
                        }
                        case 3 -> {
                            String typed = args[2].toLowerCase();
                            if ("all".startsWith(typed)) completions.add("all");

                            for (DATA_Recipe recipe : m_recipe.recipes) {
                                if (recipe.file_path.toLowerCase().contains(typed)) completions.add(recipe.file_path);
                            }
                        }
                    }
                    return completions;
                }).and()

                .sub_command("1").logic((sender, args, holder) -> {
                    if (!(sender instanceof Player player)) return;
                    m_input.request(REQUEST_Input.of("chat")
                            .plugin(CORE_NAME)
                            .player(player)
                            .holder(new HOLDER())
                            .message_path("admin.rename.prompt")
                            .title("<gray>Enter a name")
                            .subtitle("<dark_gray>Type 'cancel' to abort")
                            .fade_in(10L)
                            .stay(40L)
                            .fade_out(10L)
                            .callback(values -> {
                                String name = (String) values.get("value");
                                player.sendMessage("You entered: " + name);
                            }));
                }).and()

                .sub_command("2").logic((sender, args, holder) -> {
                    if (!(sender instanceof Player player)) return;
                    m_input.request(REQUEST_Input.of("dialogue")
                            .plugin(CORE_NAME)
                            .player(player)
                            .holder(new HOLDER())
                            .dialogue_path("Dialogues/input-text.yml")
                            .callback(values -> {
                                String value = (String) values.get("value");
                                player.sendMessage("Got: " + value);
                            }));
                }).and()

                .sub_command("storage").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("storage");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1].toLowerCase() : "";
                    String value_2 = args.length > 2 ? args[2] : "";
                    String value_3 = args.length > 3 ? args[3] : "";
                    String value_4 = args.length > 4 ? args[4] : "";

                    if (!STORAGE_ACTIONS.contains(value_1)){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    if (value_1.equals("save")){
                        m_storage.save_all_open();
                        send_message(sender, messages.get("save-success"), holder);
                        return;
                    }

                    if (value_1.equals("list")){
                        List<String> keys = new ArrayList<>(m_storage.storage_cache.keySet());
                        keys.sort(String.CASE_INSENSITIVE_ORDER);
                        if (!value_2.isEmpty()) keys.removeIf(k -> !MANAGER_Storage.key_id(k).equalsIgnoreCase(value_2));

                        if (keys.isEmpty()){
                            send_message(sender, messages.get("list-empty"), holder);
                            return;
                        }

                        holder.set(NKEY.storage_count.getKey(), keys.size());
                        send_message(sender, messages.get("list-header"), holder);
                        for (String k : keys){
                            DATA_Storage s = m_storage.get(k);
                            if (s == null) continue;
                            holder.set(NKEY.storage_id.getKey(), MANAGER_Storage.key_id(k));
                            holder.set(NKEY.storage_uid.getKey(), m_storage.display_uid(MANAGER_Storage.key_uid(k)));
                            holder.set(NKEY.storage_slots.getKey(), s.slots);
                            holder.set(NKEY.storage_items.getKey(), s.item_count());
                            send_message(sender, messages.get("list-entry"), holder);
                        }
                        return;
                    }

                    holder.set(NKEY.storage_id.getKey(), value_2);
                    holder.set(NKEY.storage_uid.getKey(), value_3);

                    if (args.length < 4){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    String key = m_storage.resolve_key(value_2, value_3);
                    if (key == null){
                        send_message(sender, messages.get("not-found"), holder);
                        return;
                    }
                    DATA_Storage storage = m_storage.get(key);
                    if (storage == null){
                        send_message(sender, messages.get("not-found"), holder);
                        return;
                    }

                    holder.set(NKEY.storage_id.getKey(), MANAGER_Storage.key_id(key));
                    holder.set(NKEY.storage_uid.getKey(), m_storage.display_uid(MANAGER_Storage.key_uid(key)));

                    int parsed = -1;
                    try{
                        parsed = Integer.parseInt(value_4.trim());
                    }catch (Throwable ignored){}
                    final int number = parsed;
                    holder.set(NKEY.input.getKey(), value_4);

                    Player player = sender instanceof Player p ? p : null;

                    List<String> allowed = new ArrayList<>();
                    if (storage.allowed_players != null && !storage.allowed_players.isBlank()){
                        for (String part : storage.allowed_players.split(",")){
                            part = part.trim();
                            if (!part.isEmpty()) allowed.add(part);
                        }
                    }

                    switch (value_1) {
                        case "info" -> {
                            String[] owner = m_storage.owner_of(MANAGER_Storage.key_uid(key));
                            List<String> viewer_names = new ArrayList<>();
                            for (Player viewer : m_storage.viewers(key)) viewer_names.add(viewer.getName());

                            List<String> allowed_names = new ArrayList<>();
                            for (String entry : allowed) allowed_names.add(m_storage.display_uid(entry));

                            holder.set(NKEY.storage_owner.getKey(), owner[0].isEmpty() ? "-" : owner[0]);
                            holder.set(NKEY.storage_owner_uuid.getKey(), owner[1].isEmpty() ? "-" : owner[1]);
                            holder.set(NKEY.storage_slots.getKey(), storage.slots);
                            holder.set(NKEY.storage_items.getKey(), storage.item_count());
                            holder.set(NKEY.storage_allowed.getKey(), allowed_names.isEmpty() ? "-" : String.join(", ", allowed_names));
                            holder.set(NKEY.storage_viewers.getKey(), viewer_names.isEmpty() ? "-" : String.join(", ", viewer_names));
                            send_message(sender, messages.get("info"), holder);
                        }

                        case "view" -> {
                            if (player == null){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            if (!m_storage.view(player, key)){
                                send_message(sender, messages.get("view-unavailable"), holder);
                                return;
                            }
                            send_message(sender, messages.get("view-success"), holder);
                        }

                        case "getitem" -> {
                            if (player == null){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            if (number < 0){
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                            holder.set(NKEY.storage_index.getKey(), number);

                            ItemStack item = storage.get_item(number);
                            if (item == null){
                                send_message(sender, messages.get("slot-empty"), holder);
                                return;
                            }
                            Map<Integer, ItemStack> left = player.getInventory().addItem(item);
                            for (ItemStack extra : left.values()) {
                                player.getWorld().dropItemNaturally(player.getLocation(), extra);
                            }
                            holder.set(NKEY.storage_item.getKey(), item.getType().name());
                            holder.set(NKEY.storage_amount.getKey(), item.getAmount());
                            send_message(sender, messages.get("getitem-success"), holder);
                        }

                        case "setitem" -> {
                            if (player == null){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            if (number < 0){
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                            holder.set(NKEY.storage_index.getKey(), number);

                            ItemStack held = player.getInventory().getItemInMainHand();
                            if (held.getType().isAir()){
                                send_message(sender, messages.get("no-held-item"), holder);
                                return;
                            }
                            final ItemStack copy = held.clone();
                            m_storage.edit(key, s -> s.set_item(number, copy));

                            holder.set(NKEY.storage_item.getKey(), copy.getType().name());
                            holder.set(NKEY.storage_amount.getKey(), copy.getAmount());
                            send_message(sender, messages.get("setitem-success"), holder);
                        }

                        case "give" -> {
                            if (player == null){
                                send_message(sender, messages.get("player-only"), holder);
                                return;
                            }
                            ItemStack held = player.getInventory().getItemInMainHand();
                            if (held.getType().isAir()){
                                send_message(sender, messages.get("no-held-item"), holder);
                                return;
                            }
                            int free = -1;
                            for (int i = 0; i < storage.slots; i++) {
                                if (!storage.has_item(i)) {
                                    free = i;
                                    break;
                                }
                            }
                            if (free == -1){
                                send_message(sender, messages.get("storage-full"), holder);
                                return;
                            }
                            final int target_index = free;
                            final ItemStack copy = held.clone();
                            m_storage.edit(key, s -> s.set_item(target_index, copy));

                            holder.set(NKEY.storage_index.getKey(), target_index);
                            holder.set(NKEY.storage_item.getKey(), copy.getType().name());
                            holder.set(NKEY.storage_amount.getKey(), copy.getAmount());
                            send_message(sender, messages.get("give-success"), holder);
                        }

                        case "removeitem" -> {
                            if (number < 0){
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                            holder.set(NKEY.storage_index.getKey(), number);

                            if (!storage.has_item(number)){
                                send_message(sender, messages.get("slot-empty"), holder);
                                return;
                            }
                            m_storage.edit(key, s -> s.set_item(number, null));
                            send_message(sender, messages.get("removeitem-success"), holder);
                        }

                        case "clear" -> {
                            m_storage.edit(key, DATA_Storage::clear);
                            send_message(sender, messages.get("clear-success"), holder);
                        }

                        case "setslots", "addslots", "removeslots" -> {
                            if (number < 0){
                                send_message(sender, messages.get("invalid-number"), holder);
                                return;
                            }
                            final int final_slots = switch (value_1) {
                                case "setslots" -> number;
                                case "addslots" -> storage.slots + number;
                                default -> Math.max(0, storage.slots - number);
                            };
                            m_storage.edit(key, s -> s.slots = final_slots);

                            holder.set(NKEY.storage_slots.getKey(), final_slots);
                            send_message(sender, messages.get("slots-success"), holder);
                        }

                        case "allow", "disallow" -> {
                            if (value_4.isEmpty()){
                                send_message(sender, messages.get("usage"), holder);
                                return;
                            }

                            String uuid = null;
                            Player online = Bukkit.getPlayerExact(value_4);
                            if (online != null){
                                uuid = online.getUniqueId().toString();
                            }else{
                                org.bukkit.OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(value_4);
                                if (cached != null) uuid = cached.getUniqueId().toString();
                            }
                            final String final_uuid = uuid;

                            if (value_1.equals("allow")){
                                if (final_uuid == null){
                                    send_message(sender, messages.get("player-unknown"), holder);
                                    return;
                                }
                                boolean exists = allowed.stream().anyMatch(e -> e.equalsIgnoreCase(final_uuid));
                                if (exists){
                                    send_message(sender, messages.get("allow-already"), holder);
                                    return;
                                }
                                allowed.add(final_uuid);
                                storage.allowed_players = String.join(",", allowed);
                                send_message(sender, messages.get("allow-success"), holder);
                            }else{
                                boolean removed = allowed.removeIf(e -> e.equalsIgnoreCase(value_4) || (e.equalsIgnoreCase(final_uuid)));
                                if (!removed){
                                    send_message(sender, messages.get("disallow-missing"), holder);
                                    return;
                                }
                                storage.allowed_players = String.join(",", allowed);
                                send_message(sender, messages.get("disallow-success"), holder);
                            }
                        }

                        case "delete" -> {
                            m_storage.close_viewers(key);
                            m_storage.storage_cache.remove(key);
                            send_message(sender, messages.get("delete-success"), holder);
                        }
                    }
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    String value_1 = args[1].toLowerCase();
                    switch (args.length) {
                        case 2 -> completions.addAll(STORAGE_ACTIONS);
                        case 3 -> {
                            if (!value_1.equals("save")) completions.addAll(m_storage.ids());
                        }
                        case 4 -> {
                            if (STORAGE_ACTIONS.contains(value_1) && !value_1.equals("list") && !value_1.equals("save")) {
                                completions.addAll(m_storage.uids_for(args[2]));
                            }
                        }
                        case 5 -> {
                            String key = m_storage.resolve_key(args[2], args[3]);
                            DATA_Storage storage = key == null ? null : m_storage.get(key);

                            switch (value_1) {
                                case "getitem", "removeitem" -> {
                                    if (storage != null) {
                                        int count = 0;
                                        for (int index : storage.used_indexes()) {
                                            completions.add(String.valueOf(index));
                                            if (++count >= 45) break;
                                        }
                                    }
                                }
                                case "setitem" -> {
                                    for (int i = 0; i < 9; i++) completions.add(String.valueOf(i));
                                    completions.add("<index>");
                                }
                                case "setslots", "addslots", "removeslots" -> completions.addAll(List.of("9", "18", "27", "36", "45", "54", "60", "<amount>"));
                                case "allow" -> {
                                    for (Player online_player : Bukkit.getOnlinePlayers()) completions.add(online_player.getName());
                                }
                                case "disallow" -> {
                                    if (storage != null && storage.allowed_players != null && !storage.allowed_players.isBlank()) {
                                        for (String part : storage.allowed_players.split(",")) {
                                            part = part.trim();
                                            if (!part.isEmpty()) completions.add(m_storage.display_uid(part));
                                        }
                                    }
                                }
                            }
                        }
                    }
                    return completions;
                }).and()

                .sub_command("currency").logic((sender, args, holder) -> {
                    m_currency.handle_admin(sender, args);
                }).tab_logic((player, args) -> {
                    return m_currency.admin_completions(args);
                }).and()

                .sub_command("gui").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("gui");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1].toLowerCase() : "";
                    String value_2 = args.length > 2 ? args[2] : "";
                    String value_3 = args.length > 3 ? args[3] : "";

                    if (!value_1.equals("open") || value_2.isEmpty()){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    Player target;
                    String ref;
                    if (value_3.isEmpty() && value_2.contains(":")){
                        target = sender instanceof Player p ? p : null;
                        ref = value_2;
                    }else{
                        target = get_target(value_2);
                        ref = value_3;
                    }

                    holder.set(NKEY.target.getKey(), target);
                    holder.set(NKEY.target_name.getKey(), target != null ? target.getName() : value_2);
                    holder.set(NKEY.gui_ref.getKey(), ref);
                    if (target == null){
                        send_message(sender, messages.get("target-not-found"), holder);
                        return;
                    }

                    int split = ref.indexOf(':');
                    if (split <= 0 || split == ref.length() - 1){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }
                    String plugin_name = ref.substring(0, split);
                    String path = ref.substring(split + 1);

                    if (m_gui_loader.get_gui_data(plugin_name, path) == null){
                        send_message(sender, messages.get("gui-not-found"), holder);
                        return;
                    }

                    m_gui.open(plugin_name, target, path, new HOLDER());
                    send_message(sender, messages.get("success"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();

                    List<String> refs = new ArrayList<>();
                    for (Map.Entry<String, Map<String, me.fivekfubi.raidcore.GUI.Data.DATA_GUI>> plugin_entry : m_gui_loader.guis.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            refs.add(plugin_entry.getKey() + ":" + path);
                        }
                    }
                    refs.sort(String.CASE_INSENSITIVE_ORDER);

                    switch (args.length) {
                        case 2 -> completions.add("open");
                        case 3 -> {
                            for (Player online_player : Bukkit.getServer().getOnlinePlayers()) {
                                completions.add(online_player.getName());
                            }
                            completions.addAll(refs);
                        }
                        case 4 -> {
                            if (!args[2].contains(":")) completions.addAll(refs);
                        }
                    }
                    return completions;
                }).and()

                .sub_command("dialogue").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("dialogue");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String value_1 = args.length > 1 ? args[1].toLowerCase() : "";
                    String value_2 = args.length > 2 ? args[2] : "";
                    String value_3 = args.length > 3 ? args[3] : "";

                    if (!value_1.equals("open") || value_2.isEmpty()){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    Player target;
                    String ref;
                    if (value_3.isEmpty() && value_2.contains(":")){
                        target = sender instanceof Player p ? p : null;
                        ref = value_2;
                    }else{
                        target = get_target(value_2);
                        ref = value_3;
                    }

                    holder.set(NKEY.target.getKey(), target);
                    holder.set(NKEY.target_name.getKey(), target != null ? target.getName() : value_2);
                    holder.set(NKEY.gui_ref.getKey(), ref);
                    if (target == null){
                        send_message(sender, messages.get("target-not-found"), holder);
                        return;
                    }

                    int split = ref.indexOf(':');
                    if (split <= 0 || split == ref.length() - 1){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }
                    String plugin_name = ref.substring(0, split);
                    String path = ref.substring(split + 1);

                    if (m_dialogue_loader.get_dialogue_data(plugin_name, path) == null){
                        send_message(sender, messages.get("dialogue-not-found"), holder);
                        return;
                    }

                    m_dialogue.open(plugin_name, target, path, new HOLDER());
                    send_message(sender, messages.get("success"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();

                    List<String> refs = new ArrayList<>();
                    for (Map.Entry<String, Map<String, me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue>> plugin_entry : m_dialogue_loader.dialogues.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            refs.add(plugin_entry.getKey() + ":" + path);
                        }
                    }
                    refs.sort(String.CASE_INSENSITIVE_ORDER);

                    switch (args.length) {
                        case 2 -> completions.add("open");
                        case 3 -> {
                            for (Player online_player : Bukkit.getServer().getOnlinePlayers()) {
                                completions.add(online_player.getName());
                            }
                            completions.addAll(refs);
                        }
                        case 4 -> {
                            if (!args[2].contains(":")) completions.addAll(refs);
                        }
                    }
                    return completions;
                }).and()

                .sub_command("music").logic((sender, args, holder) -> {
                    DATA_Command command_data = get_command_data("raidcore");
                    DATA_Sub_command sub_command_data = command_data.sub_commands.get("music");
                    Map<String, List<String>> messages = sub_command_data.messages;

                    String action = args.length > 1 ? args[1].toLowerCase() : "";
                    String song = args.length > 2 ? args[2] : "";

                    if (action.equals(MUSIC_PAUSE) || action.equals(MUSIC_RESUME)){
                        String pause_key = m_music.resolve_key(sender, args.length > 2 ? args[2] : "", holder, messages);
                        if (pause_key == null) return;

                        boolean pausing = action.equals(MUSIC_PAUSE);
                        boolean changed = pausing ? m_music.pause_key(pause_key) : m_music.resume_key(pause_key);
                        String message_id = (pausing ? "pause" : "resume") + (changed ? "-success" : "-failed");
                        send_message(sender, messages.get(message_id), holder);
                        return;
                    }

                    if (action.equals(MUSIC_REMOVE)){
                        if (song.isEmpty()){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        String remove_key = m_music.resolve_key(sender, args.length > 3 ? args[3] : "", holder, messages);
                        if (remove_key == null) return;

                        DATA_Music found = m_music.get_music(song);
                        if (found == null) found = m_music.find_by_name(song);
                        holder.set(MANAGER_Music.KEY_ID, found != null ? found.id : song);

                        boolean removed = found != null && m_music.remove_queued(remove_key, found.id);
                        send_message(sender, messages.get(removed ? "remove-success" : "not-queued"), holder);
                        return;
                    }

                    if (action.equals(MUSIC_SKIP)){
                        String skip_key = m_music.resolve_key(sender, args.length > 2 ? args[2] : "", holder, messages);
                        if (skip_key == null) return;

                        send_message(sender, messages.get(m_music.skip_key(skip_key) ? "skip-success" : "nothing-playing"), holder);
                        return;
                    }

                    if (action.equals(MUSIC_STOP)){
                        String stop_input = args.length > 2 ? args[2] : "";

                        if (stop_input.equalsIgnoreCase("all")){
                            holder.set(NKEY.input.getKey(), m_music.stop_all());
                            send_message(sender, messages.get("stop-all-success"), holder);
                            return;
                        }

                        if (stop_input.regionMatches(true, 0, MANAGER_Music.ID_PREFIX, 0, MANAGER_Music.ID_PREFIX.length())){
                            String stop_id = stop_input.substring(MANAGER_Music.ID_PREFIX.length());
                            holder.set(NKEY.input.getKey(), stop_id);
                            send_message(sender, messages.get(m_music.stop_session(stop_id) ? "stop-id-success" : "stop-id-missing"), holder);
                            return;
                        }

                        String stop_key = m_music.resolve_key(sender, stop_input, holder, messages);
                        if (stop_key == null) return;

                        send_message(sender, messages.get(m_music.stop_key(stop_key) > 0 ? "stop-success" : "nothing-playing"), holder);
                        return;
                    }

                    if (action.equals(MUSIC_LIST)){
                        List<DATA_Music_session> active_sessions = m_music.get_sessions();
                        if (active_sessions.isEmpty()){
                            send_message(sender, messages.get("list-empty"), holder);
                            return;
                        }

                        holder.set(NKEY.input.getKey(), active_sessions.size());
                        send_message(sender, messages.get("list-header"), holder);
                        for (DATA_Music_session active_session : active_sessions){
                            holder.set(MANAGER_Music.KEY_SESSION, active_session.id);
                            holder.set(MANAGER_Music.KEY_ID, active_session.music.id);
                            holder.set(NKEY.entry_name.getKey(), m_music.describe_session(active_session));
                            send_message(sender, messages.get("list-entry"), holder);
                        }
                        return;
                    }

                    if (action.equals(MUSIC_QUEUE)){
                        String queue_action = args.length > 2 ? args[2].toLowerCase() : "";
                        if (!List.of("list", "clear", "shuffle").contains(queue_action)){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        String queue_key = m_music.resolve_key(sender, args.length > 3 ? args[3] : "", holder, messages);
                        if (queue_key == null) return;

                        switch (queue_action) {
                            case "clear" -> {
                                holder.set(NKEY.input.getKey(), m_music.clear_queue(queue_key));
                                send_message(sender, messages.get("queue-clear-success"), holder);
                            }
                            case "shuffle" -> {
                                holder.set(NKEY.input.getKey(), m_music.shuffle_queue(queue_key));
                                send_message(sender, messages.get("queue-shuffle-success"), holder);
                            }
                            default -> {
                                List<MANAGER_Music.Queued_song> queued_list = m_music.get_queue(queue_key);
                                if (queued_list.isEmpty()){
                                    send_message(sender, messages.get("queue-empty"), holder);
                                    return;
                                }

                                holder.set(NKEY.input.getKey(), queued_list.size());
                                send_message(sender, messages.get("queue-header"), holder);
                                int position = 1;
                                for (MANAGER_Music.Queued_song queued_song : queued_list){
                                    holder.set(MANAGER_Music.KEY_POSITION, position++);
                                    holder.set(MANAGER_Music.KEY_ID, queued_song.music().id);
                                    send_message(sender, messages.get("queue-entry"), holder);
                                }
                            }
                        }
                        return;
                    }

                    if (song.isEmpty()){
                        Player gui_target = action.isEmpty() ? (sender instanceof Player p ? p : null) : get_target(args[1]);
                        holder.set(NKEY.target.getKey(), gui_target);
                        holder.set(NKEY.target_name.getKey(), gui_target != null ? gui_target.getName() : (args.length > 1 ? args[1] : ""));
                        if (gui_target == null){
                            send_message(sender, messages.get(action.isEmpty() ? "player-only" : "target-not-found"), holder);
                            return;
                        }
                        m_gui.open(CORE_NAME, gui_target, "GUIs/music-list.yml", new HOLDER());
                        return;
                    }

                    if (!MUSIC_ACTIONS.contains(action) || action.equals("usage")){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    holder.set(MANAGER_Music.KEY_ID, song);
                    if (!action.equals(MUSIC_IMPORT) && m_music.get_music(song) == null){
                        DATA_Music named = m_music.find_by_name(song);
                        if (named != null) song = named.id;
                    }

                    switch (action) {
                        case MUSIC_EXPORT -> {
                            DATA_Music music = m_music.get_music(song);
                            if (music == null) {
                                send_message(sender, messages.get("song-not-found"), holder);
                                return;
                            }

                            File file = new File(new File(CORE.getDataFolder(), MIDI_FOLDER), music.name.replaceAll("[^\\w.-]", "_") + ".mid");
                            int[] result;
                            try {
                                result = m_music.export_midi(music, file);
                            } catch (Exception e) {
                                send_message(sender, messages.get("export-failed"), holder);
                                return;
                            }
                            if (result[0] == 0) {
                                send_message(sender, messages.get("export-empty"), holder);
                                return;
                            }

                            holder.set(KEY_TRACKS, result[0]);
                            holder.set(KEY_SKIPPED, result[1]);
                            send_message(sender, messages.get("export-success"), holder);
                            return;
                        }
                        case MUSIC_IMPORT -> {
                            File file = m_music.find_midi(song);
                            if (file == null) {
                                send_message(sender, messages.get("import-not-found"), holder);
                                return;
                            }

                            String id = file.getName().replaceFirst("(?i)\\.midi?$", "");
                            holder.set(MANAGER_Music.KEY_ID, id);
                            if (m_music.get_music(id) != null) {
                                send_message(sender, messages.get("already-exists"), holder);
                                return;
                            }

                            int delay = 0;
                            if (args.length > 3) {
                                try {
                                    delay = Integer.parseInt(args[3]);
                                } catch (NumberFormatException e) {
                                    holder.set(NKEY.input.getKey(), args[3]);
                                    send_message(sender, messages.get("invalid-number"), holder);
                                    return;
                                }
                            }

                            DATA_Music imported;
                            try {
                                imported = m_music.import_midi(file, id, delay);
                            } catch (Exception e) {
                                send_message(sender, messages.get("import-failed"), holder);
                                return;
                            }
                            if (imported == null) {
                                send_message(sender, messages.get("import-empty"), holder);
                                return;
                            }

                            holder.set(KEY_TRACKS, imported.tracks.size());
                            holder.set(KEY_STEPS, imported.steps);
                            holder.set(KEY_DELAY, imported.delay);
                            Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
                            send_message(sender, messages.get("import-success"), holder);
                            return;
                        }
                        case MUSIC_CREATE -> {
                            if (m_music.get_music(song) != null) {
                                send_message(sender, messages.get("already-exists"), holder);
                                return;
                            }

                            Player target = m_music.resolve_music_target(sender, args, 3, holder, messages);
                            if (target == null) return;

                            m_music.create_music(song);
                            m_music.edit(target, song);
                            Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
                            send_message(sender, messages.get("create-success"), holder);
                            return;
                        }
                        case MUSIC_DELETE -> {
                            if (song.equals(MANAGER_Music.DEMO_ID)) {
                                send_message(sender, messages.get("cannot-delete-demo"), holder);
                                return;
                            }
                            if (!m_music.delete_music(song)) {
                                send_message(sender, messages.get("song-not-found"), holder);
                                return;
                            }
                            send_message(sender, messages.get("delete-success"), holder);
                            return;
                        }
                    }

                    // play / playat
                    boolean random = song.equalsIgnoreCase(MUSIC_RANDOM);
                    DATA_Music music = random ? m_music.random_music() : m_music.get_music(song);
                    if (music == null){
                        send_message(sender, messages.get(random ? "no-songs" : "song-not-found"), holder);
                        return;
                    }
                    holder.set(MANAGER_Music.KEY_ID, music.id);

                    float volume = MANAGER_Music.DEFAULT_PLAY_VOLUME;
                    int volume_index = action.equals(MUSIC_PLAY) ? 4 : 7;
                    if (args.length > volume_index){
                        Float parsed = m_music.parse_volume(args[volume_index]);
                        if (parsed == null){
                            holder.set(NKEY.input.getKey(), args[volume_index]);
                            send_message(sender, messages.get("invalid-number"), holder);
                            return;
                        }
                        volume = parsed;
                    }
                    holder.set(MANAGER_Music.KEY_VOLUME, volume);

                    if (action.equals(MUSIC_PLAY)){
                        String mode = args.length > 5 ? args[5].toLowerCase() : MUSIC_NOW;
                        if (!MUSIC_MODES.contains(mode)){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        boolean loop = args.length > 6 && args[6].equalsIgnoreCase(MUSIC_LOOP);
                        if (args.length > 6 && !loop){
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }

                        Player target = m_music.resolve_music_target(sender, args, 3, holder, messages);
                        if (target == null) return;

                        MANAGER_Music.Play_result play_result = m_music.start_song(music, target, null, null, volume, mode.equals(MUSIC_QUEUE), loop);
                        if (play_result == null){
                            send_message(sender, messages.get("play-failed"), holder);
                            return;
                        }
                        holder.set(MANAGER_Music.KEY_SESSION, play_result.session() != null ? play_result.session().id : "-");
                        send_message(sender, messages.get(play_result.queued() ? "queued-success" : "play-success"), holder);
                        return;
                    }

                    // playat
                    if (args.length < 7){
                        send_message(sender, messages.get("usage"), holder);
                        return;
                    }

                    holder.set(MANAGER_Music.KEY_WORLD, args[3]);
                    World world = Bukkit.getWorld(args[3]);
                    if (world == null){
                        send_message(sender, messages.get("world-not-found"), holder);
                        return;
                    }

                    double[] coordinates = new double[3];
                    for (int i = 0; i < 3; i++){
                        try {
                            coordinates[i] = Double.parseDouble(args[4 + i]);
                        } catch (NumberFormatException e){
                            holder.set(NKEY.input.getKey(), args[4 + i]);
                            send_message(sender, messages.get("invalid-number"), holder);
                            return;
                        }
                    }

                    Location location = new Location(world, coordinates[0], coordinates[1], coordinates[2]);
                    holder.set(MANAGER_Music.KEY_LOCATION, String.format(Locale.US, "%s %.1f %.1f %.1f", world.getName(), coordinates[0], coordinates[1], coordinates[2]));

                    // optional after volume, any order: loop | queue | now | <channel>
                    String channel = null;
                    boolean at_queue = false;
                    boolean at_loop = false;
                    for (int i = 8; i < args.length; i++){
                        String token = args[i];
                        if (token.equalsIgnoreCase(MUSIC_LOOP)) at_loop = true;
                        else if (token.equalsIgnoreCase(MUSIC_QUEUE)) at_queue = true;
                        else if (token.equalsIgnoreCase(MUSIC_NOW)) at_queue = false;
                        else if (channel == null) channel = token;
                        else {
                            send_message(sender, messages.get("usage"), holder);
                            return;
                        }
                    }
                    if (at_queue && channel == null){
                        send_message(sender, messages.get("channel-required"), holder);
                        return;
                    }
                    holder.set(MANAGER_Music.KEY_CHANNEL, channel != null ? channel : "-");

                    MANAGER_Music.Play_result at_result = m_music.start_song(music, null, location, channel, volume, at_queue, at_loop);
                    if (at_result == null){
                        send_message(sender, messages.get("play-failed"), holder);
                        return;
                    }
                    holder.set(MANAGER_Music.KEY_SESSION, at_result.session() != null ? at_result.session().id : "-");
                    send_message(sender, messages.get(at_result.queued() ? "queued-success" : "playat-success"), holder);
                }).tab_logic((player, args) -> {
                    List<String> completions = new ArrayList<>();
                    String action = args.length > 2 ? args[1].toLowerCase() : "";

                    switch (args.length) {
                        case 2 -> {
                            completions.addAll(MUSIC_ACTIONS);
                            for (Player online_player : Bukkit.getServer().getOnlinePlayers()) completions.add(online_player.getName());
                        }
                        case 3 -> {
                            switch (action) {
                                case MUSIC_PLAY, MUSIC_PLAY_AT -> {
                                    completions.add(MUSIC_RANDOM);
                                    for (DATA_Music music : m_music.get_sorted())
                                        completions.add(m_music.music_label(music));
                                }
                                case MUSIC_IMPORT -> completions.addAll(m_music.list_midis());
                                case MUSIC_CREATE -> {
                                    if (args[2].isEmpty()) completions.add("<new-song-name>");
                                }
                                case MUSIC_SKIP, MUSIC_PAUSE, MUSIC_RESUME -> completions.addAll(m_music.target_completions());
                                case MUSIC_STOP -> {
                                    completions.add("all");
                                    completions.addAll(m_music.target_completions());
                                    for (String session_id : m_music.sessions.keySet()) completions.add(MANAGER_Music.ID_PREFIX + session_id);
                                }
                                case MUSIC_QUEUE -> completions.addAll(List.of("list", "clear", "shuffle"));
                                case MUSIC_DELETE, MUSIC_EXPORT, MUSIC_REMOVE -> {
                                    for (DATA_Music music : m_music.get_sorted())
                                        completions.add(m_music.music_label(music));
                                }
                            }
                        }
                        case 4 -> {
                            if (action.equals(MUSIC_PLAY) || action.equals(MUSIC_CREATE)) {
                                for (Player online_player : Bukkit.getServer().getOnlinePlayers()) completions.add(online_player.getName());
                            } else if (action.equals(MUSIC_REMOVE) || action.equals(MUSIC_QUEUE)) {
                                completions.addAll(m_music.target_completions());
                            } else if (action.equals(MUSIC_PLAY_AT)) {
                                for (World world : Bukkit.getWorlds()) completions.add(world.getName());
                            } else if (action.equals(MUSIC_IMPORT) && args[3].isEmpty()) {
                                completions.addAll(List.of("0", "1", "2", "4", "<delay-ticks>"));
                            }
                        }
                        case 5 -> {
                            if (action.equals(MUSIC_PLAY)) completions.addAll(List.of("0.5", "1.0", "2.0", "<volume>"));
                            else if (action.equals(MUSIC_PLAY_AT) && player != null) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockX()), "<x>"));
                        }
                        case 6 -> {
                            if (action.equals(MUSIC_PLAY)) completions.addAll(MUSIC_MODES);
                            else if (action.equals(MUSIC_PLAY_AT) && player != null) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockY()), "<y>"));
                        }
                        case 7 -> {
                            if (action.equals(MUSIC_PLAY)) completions.add(MUSIC_LOOP);
                            else if (action.equals(MUSIC_PLAY_AT) && player != null) completions.addAll(List.of(String.valueOf(player.getLocation().getBlockZ()), "<z>"));
                        }
                        case 8 -> {
                            if (action.equals(MUSIC_PLAY_AT)) completions.addAll(List.of("0.5", "1.0", "2.0", "<volume>"));
                        }
                        case 9, 10, 11 -> {
                            if (action.equals(MUSIC_PLAY_AT)) {
                                completions.addAll(List.of(MUSIC_LOOP, MUSIC_QUEUE, MUSIC_NOW));
                                completions.addAll(m_music.channel_names());
                            }
                        }
                    }
                    return completions;
                });
    }

    private static final List<String> STORAGE_ACTIONS = List.of(
            "list", "info", "view", "getitem", "setitem", "give", "removeitem", "clear",
            "setslots", "addslots", "removeslots", "allow", "disallow", "delete", "save"
    );
}