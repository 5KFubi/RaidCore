package me.fivekfubi.raidcore.Placeholder;

import me.fivekfubi.raidcore.Ability.Data.DATA_Ability;
import me.fivekfubi.raidcore.GUI.Data.GUI_Inventory;
import me.fivekfubi.raidcore.GUI.MANAGER_GUI;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Variable.MANAGER_Variable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Placeholder {

    public final Pattern PLACEHOLDER_PATTERN = Pattern.compile("%([a-zA-Z0-9_.-]+)(?: (\\d+))?%");

    public String adventure_color_format = "adventure";
    public String format_time_weeks = "";
    public String format_time_days = "";
    public String format_time_hours = "";
    public String format_time_minutes = "";
    public String format_time_seconds = "";
    public String format_time_milliseconds = "";
    public String format_time_separator = ",";
    public String format_time_number = "%02d";
    public int format_time_max_units = 3;
    public boolean format_time_hide_zero = false;

    public String format_money_prefix = "";
    public String format_money_suffix = "";
    public String format_money_number = "%.1f";
    public final Map<Double, String> format_money_abbreviations = new TreeMap<>(Collections.reverseOrder());

    public boolean papi_enabled = false;

    public DATA_Format list_format = new DATA_Format();
    public DATA_Format map_format = new DATA_Format();

    public String plugin_current_version = "0";
    public String plugin_latest_version = "0";
    public String plugin_update_link = null;


    public void load(){
        replacement_data_cache.clear();
        format_data_cache.clear();
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("placeholders.yml"));
        FileConfiguration config = config_data.config;

        //plugin_current_version = PLUGIN.getCurrentVersion();
        //plugin_latest_version = PLUGIN.getLatestVersion();
        //plugin_update_link = PLUGIN.getPluginUpdateLink();

        String path = "format.color-format";
        adventure_color_format = config.getString(path);

        path = "format.time";
        format_time_weeks = config.getString(path + ".weeks");
        format_time_days = config.getString(path + ".days");
        format_time_hours = config.getString(path + ".hours");
        format_time_minutes = config.getString(path + ".minutes");
        format_time_seconds = config.getString(path + ".seconds");
        format_time_milliseconds = config.getString(path + ".milliseconds");
        format_time_separator = config.getString(path + ".separator", ",");
        format_time_number = "%0" + Math.max(1, config.getInt(path + ".padding", 2)) + "d";
        format_time_max_units = Math.max(1, config.getInt(path + ".max-units", 3));
        format_time_hide_zero = config.getBoolean(path + ".hide-zero", false);

        path = "format.money";
        format_money_prefix = config.getString(path + ".prefix");
        format_money_suffix = config.getString(path + ".suffix");
        format_money_number = "%." + Math.max(0, config.getInt(path + ".decimals", 1)) + "f";

        format_money_abbreviations.clear();
        ConfigurationSection abbreviations_section = config.getConfigurationSection(path + ".abbreviations");
        if (abbreviations_section != null){
            for (String abbreviation : abbreviations_section.getKeys(false)){
                double amount = abbreviations_section.getDouble(abbreviation);
                if (amount > 0) format_money_abbreviations.put(amount, abbreviation);
            }
        }

        list_format = load_format(config.getConfigurationSection("format.list"));
        map_format = load_format(config.getConfigurationSection("format.map"));
        if (map_format.line == null) map_format.line = "%key%";

        load_replacements(CORE_NAME);
        for (String plugin_name : new TreeSet<>(m_config.configs.keySet())){
            if (!plugin_name.equals(CORE_NAME)) load_replacements(plugin_name);
        }

        register_default();

        papi_enabled = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
        if (papi_enabled) {
            new HOOK_Papi().register();
        }
    }

    private void load_replacements(String plugin_name) {
        DATA_Config config_data = m_config.get_config_data(plugin_name, List.of("placeholders.yml"));
        if (config_data == null || config_data.config == null) return;

        ConfigurationSection section = config_data.config.getConfigurationSection("placeholders");
        if (section != null){
            for (String p : section.getKeys(false)){
                if (replacement_data_cache.containsKey("%" + p + "%")) continue;
                Map<String, DATA_Replacement> replacements = new LinkedHashMap<>();

                ConfigurationSection replacements_section = section.getConfigurationSection(p + ".replacements");
                if (replacements_section != null){
                    for (String replacement : replacements_section.getKeys(false)){
                        DATA_Replacement replacement_data = new DATA_Replacement();
                        replacement_data.condition = replacements_section.getString(replacement + ".condition");
                        replacement_data.text = replacements_section.getString(replacement + ".text");
                        replacement_data.remove_whole_line = replacements_section.getBoolean(replacement + ".remove-whole-line");
                        replacement_data.remove_empty_line = replacements_section.getBoolean(replacement + ".remove-empty-line");
                        replacements.put(replacement, replacement_data);
                    }
                }
                replacement_data_cache.put("%" + p + "%", replacements);

                ConfigurationSection format_section = section.getConfigurationSection(p + ".format");
                if (format_section != null){
                    format_data_cache.put("%" + p + "%", load_format(format_section));
                }
            }
        }
    }

    private DATA_Format load_format(ConfigurationSection section) {
        DATA_Format format = new DATA_Format();
        if (section == null) return format;

        format.line = section.getString("line");
        format.empty = section.getString("empty");
        if (format.empty != null && format.empty.isEmpty()) format.empty = null;
        format.max_lines = section.getInt("max-lines", 0);
        return format;
    }

    public final Map<String, Map<String, DATA_Replacement>> replacement_data_cache = new HashMap<>();
    public final Map<String, DATA_Format> format_data_cache = new HashMap<>();
    public final String fallback_replacement_key = "%default-null-replacement%";

    public String getOrDefault(Object o){
        if (o == null) return null;

        if (o instanceof List<?>) {
            return join_lines(format_lines(null, o, list_format, null));
        }
        if (o instanceof Map<?, ?>) {
            return join_lines(format_lines(null, o, map_format, null));
        }
        return o.toString();
    }

    public String to_string(Component component){
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
    public List<String> to_string(List<Component> list){
        return list.stream()
                .map(component -> PlainTextComponentSerializer.plainText().serialize(component))
                .collect(Collectors.toList());
    }
    public Component to_component(String string){
        return Component.text(string);
    }
    public List<Component> to_component(List<String> list) {
        List<Component> component_list = new LinkedList<>();
        for (String line : list){
            component_list.add(to_component(line));
        }
        return component_list;
    }

    public String format_money(Integer money) {
        if (money == null) money = 0;
        return format_money((double) money);
    }
    public String format_money(Double money) {
        double amount = money != null ? money : 0;

        for (Map.Entry<Double, String> entry : format_money_abbreviations.entrySet()) {
            if (amount >= entry.getKey()) {
                String result = String.format(format_money_number, amount / entry.getKey()) + entry.getValue();
                return format_money_prefix + result + format_money_suffix;
            }
        }

        return format_money_prefix + String.format("%.0f", amount) + format_money_suffix;
    }

    public String raw_money(double money) {
        return BigDecimal.valueOf(money).stripTrailingZeros().toPlainString();
    }

    public String format_time(long milliseconds, boolean in_ticks, boolean show_milliseconds) {
        if (milliseconds == 0){
            return String.format(format_time_number, 0) + format_time_seconds;
        }
        if (in_ticks){
            milliseconds *= 50;
        }
        if (show_milliseconds && milliseconds < 1000) {
            return String.format("%03d%s", milliseconds, format_time_milliseconds);
        }

        long seconds = milliseconds / 1000;
        long[] values = {
                seconds / 604800,
                (seconds % 604800) / 86400,
                (seconds % 86400) / 3600,
                (seconds % 3600) / 60,
                seconds % 60
        };
        String[] names = {
                format_time_weeks,
                format_time_days,
                format_time_hours,
                format_time_minutes,
                format_time_seconds
        };

        int first = 0;
        while (first < values.length - 1 && values[first] == 0) first++;
        int end = (int) Math.min(values.length, (long) first + format_time_max_units);

        StringBuilder result = new StringBuilder();
        for (int i = first; i < end; i++) {
            if (format_time_hide_zero && i != first && values[i] == 0) continue;
            if (!result.isEmpty()) result.append(format_time_separator);
            result.append(String.format(format_time_number, values[i])).append(names[i]);
        }
        return result.toString();
    }

    public interface HANDLER_Placeholder {
        Object handle(
                HOLDER holder
        );
    }
    public final Map<String, HANDLER_Placeholder> PLACEHOLDER_HANDLERS = new HashMap<>();

    public final Set<String> HOLDER_BOUND_PLACEHOLDERS = new HashSet<>();

    public void register_placeholder(String type, HANDLER_Placeholder handler) {
        register_placeholder(type, handler, false);
    }
    public void register_placeholder(String type, HANDLER_Placeholder handler, boolean holder_bound) {
        String formatted = type.toLowerCase(Locale.ROOT);
        PLACEHOLDER_HANDLERS.put(formatted, handler);
        if (holder_bound) HOLDER_BOUND_PLACEHOLDERS.add(formatted);
        else HOLDER_BOUND_PLACEHOLDERS.remove(formatted);
    }
    public boolean is_holder_bound(String name) {
        return HOLDER_BOUND_PLACEHOLDERS.contains("%" + name.toLowerCase(Locale.ROOT) + "%");
    }
    public HANDLER_Placeholder get_placeholder_handler(String type) {
        return apply_hooks(type, PLACEHOLDER_HANDLERS.get(type.toLowerCase(Locale.ROOT)));
    }

    public interface HANDLER_Placeholder_Hook {
        Object handle(HOLDER holder, Object result);
    }
    public final Map<String, List<HANDLER_Placeholder_Hook>> PLACEHOLDER_HOOKS = new HashMap<>();

    public void hook_placeholder(String type, HANDLER_Placeholder_Hook hook) {
        PLACEHOLDER_HOOKS.computeIfAbsent(type.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(hook);
    }

    private HANDLER_Placeholder apply_hooks(String placeholder, HANDLER_Placeholder handler) {
        if (handler == null || PLACEHOLDER_HOOKS.isEmpty()) return handler;

        List<HANDLER_Placeholder_Hook> hooks = PLACEHOLDER_HOOKS.get(placeholder.toLowerCase(Locale.ROOT));
        if (hooks == null) return handler;

        return holder -> {
            Object result = handler.handle(holder);
            for (HANDLER_Placeholder_Hook hook : hooks) {
                result = hook.handle(holder, result);
            }
            return result;
        };
    }

    public interface HANDLER_Placeholder_Prefix {
        Object handle(String key, HOLDER holder);
    }
    public final Map<String, HANDLER_Placeholder_Prefix> PREFIX_HANDLERS = new LinkedHashMap<>();

    public void register_prefix_placeholder(String prefix, HANDLER_Placeholder_Prefix handler) {
        PREFIX_HANDLERS.put(prefix.toLowerCase(Locale.ROOT), handler);
    }

    public HANDLER_Placeholder find_handler(String placeholder) {
        HANDLER_Placeholder native_handler = find_native_handler(placeholder);
        if (native_handler != null) return native_handler;
        if (!papi_enabled || placeholder.indexOf('_') == -1) return null;

        return holder -> {
            Player player = holder != null ? holder.get(NKEY.player.getKey(), Player.class, null) : null;
            String parsed = HOOK_Papi.parse(player, placeholder);
            return parsed.equals(placeholder) ? null : parsed;
        };
    }

    public HANDLER_Placeholder find_native_handler(String placeholder) {
        HANDLER_Placeholder exact = PLACEHOLDER_HANDLERS.get(placeholder);
        if (exact != null) return apply_hooks(placeholder, exact);
        if (placeholder.length() < 3) return null;

        String name = placeholder.substring(1, placeholder.length() - 1);
        String name_lower = name.toLowerCase(Locale.ROOT);

        for (Map.Entry<String, HANDLER_Placeholder_Prefix> entry : PREFIX_HANDLERS.entrySet()) {
            String prefix = entry.getKey();
            if (name_lower.startsWith(prefix) && name.length() > prefix.length()) {
                String key = name.substring(prefix.length());
                HANDLER_Placeholder_Prefix prefix_handler = entry.getValue();
                return apply_hooks(placeholder, holder -> prefix_handler.handle(key, holder));
            }
        }
        return null;
    }

    public void register_default() {

        register_placeholder("%random-value%", (holder) -> {
            return String.valueOf(Math.random());
        });

        register_placeholder("%plugin-current-version%", (holder) -> {
            String value = holder.get("plugin-current-version", String.class, null);
            return value;
        });

        register_placeholder("%plugin-latest-version%", (holder) -> {
            String value = holder.get("plugin-latest-version", String.class, null);
            return value;
        });

        register_placeholder("%plugin-update-link%", (holder) -> {
            String value = holder.get("plugin-update-link", String.class, null);
            return value;
        });

        register_placeholder("%player-name%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            return player != null ? player.getName() : "null";
        });

        register_placeholder("%player-uuid%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            return player != null ? player.getUniqueId().toString() : "null";
        });

        register_placeholder("%player-balance-money%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            return player != null
                    ? m_placeholder.raw_money(m_economy.get_balance(player))
                    : m_placeholder.raw_money(0);
        });

        register_placeholder("%player-balance-money-formatted%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            return player != null
                    ? m_placeholder.format_money(m_economy.get_balance(player))
                    : m_placeholder.format_money(0);
        });

        register_placeholder("%target-name%", (holder) -> {
            Entity target = holder.get(NKEY.target.getKey(), Entity.class, null);
            if (target == null){
                Set<Entity> targets = holder.get(NKEY.targets.getKey(), Set.class, null);
                if (targets != null && !targets.isEmpty()){
                    target = targets.iterator().next();
                }
            }

            // This is some moronic shit but I'm too lazy to fix it
            String raw = target != null ? target.getName() : holder.get(NKEY.target_name.getKey(), String.class, "null");
            return MiniMessage.miniMessage().serialize(LegacyComponentSerializer.legacySection().deserialize(raw));
            //return target != null ? target.getName() : holder.get(NKEY.target_name.getKey(), String.class, "null");
        });

        register_placeholder("%target-uuid%", (holder) -> {
            Entity target = holder.get(NKEY.target.getKey(), Entity.class, null);
            if (target == null){
                Set<Entity> targets = holder.get(NKEY.targets.getKey(), Set.class, null);
                if (targets != null && !targets.isEmpty()){
                    target = targets.iterator().next();
                }
            }
            return target != null ? target.getUniqueId().toString() : holder.get(NKEY.target_uuid.getKey(), String.class, "null");
        });

        register_placeholder("%target-balance-money%", (holder) -> {
            Entity target = holder.get(NKEY.target.getKey(), Entity.class, null);
            if (target == null){
                Set<Entity> targets = holder.get(NKEY.targets.getKey(), Set.class, null);
                if (targets != null && !targets.isEmpty()){
                    target = targets.iterator().next();
                }
            }

            if (target instanceof Player player){
                return m_placeholder.raw_money(m_economy.get_balance(player));
            }else{
                return null;
            }
        });

        register_placeholder("%target-balance-money-formatted%", (holder) -> {
            Entity target = holder.get(NKEY.target.getKey(), Entity.class, null);
            if (target == null){
                Set<Entity> targets = holder.get(NKEY.targets.getKey(), Set.class, null);
                if (targets != null && !targets.isEmpty()){
                    target = targets.iterator().next();
                }
            }

            if (target instanceof Player player){
                return m_placeholder.format_money(m_economy.get_balance(player));
            }else{
                return null;
            }
        });

        register_placeholder("%item-name%", (holder) -> {
            return String.valueOf(holder.get(NKEY.item_name.getKey(), Object.class, "null"));
        });

        register_placeholder("%item-amount%", (holder) -> {
            return String.valueOf(holder.get(NKEY.item_amount.getKey(), Object.class, "null"));
        });

        register_placeholder("%item-slot%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);

            if (holder.contains(NKEY.item_slot.getKey())) {
                return String.valueOf(holder.get(NKEY.item_slot.getKey(), Object.class, null));
            }

            if (player != null) {
                return String.valueOf(player.getInventory().getHeldItemSlot());
            }

            return "0";
        }, true);

        register_placeholder("%item-slot-category%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);

            if (holder.contains(NKEY.item_slot_category.getKey())) {
                return String.valueOf(holder.get(NKEY.item_slot_category.getKey(), Object.class, null));
            }

            if (player != null) {
                return t_inventory.get_slot_name(player.getInventory().getHeldItemSlot());
            }

            return "null";
        }, true);

        register_placeholder("%previous-gui-name%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            if (player == null) return "null";

            Deque<GUI_Inventory> history = m_gui.gui_history.get(player);
            if (history == null || history.isEmpty()) return "null";

            GUI_Inventory previous = history.peek();
            String name = previous.gui_data.placeholder_name;
            if (name == null || previous.holder_data == null) return name;
            return m_placeholder.replace_placeholders_string(name, previous.holder_data);
        });

        //hook_placeholder("%previous-gui-name%", (holder, result) -> {
        //    return result + " addition to the original result";
        //});

        register_placeholder("%previous-dialogue-name%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            if (player == null) return "null";

            Deque<me.fivekfubi.raidcore.Dialogue.MANAGER_Dialogue.Dialogue_Entry> history = m_dialogue.dialogue_history.get(player.getUniqueId());
            if (history == null || history.isEmpty()) return "null";

            me.fivekfubi.raidcore.Dialogue.MANAGER_Dialogue.Dialogue_Entry previous = history.peek();
            me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue previous_data = m_dialogue_loader.get_dialogue_data(previous.plugin_name(), previous.path_string());
            if (previous_data == null || previous_data.placeholder_name == null) return "null";

            return previous_data.placeholder_name;
        });

        register_placeholder("%storage-id%", (holder) -> String.valueOf(holder.get(NKEY.storage_id.getKey(), Object.class, "null")));
        register_placeholder("%storage-uid%", (holder) -> String.valueOf(holder.get(NKEY.storage_uid.getKey(), Object.class, "null")));
        register_placeholder("%storage-index%", (holder) -> String.valueOf(holder.get(NKEY.storage_index.getKey(), Object.class, "null")));
        register_placeholder("%storage-count%", (holder) -> String.valueOf(holder.get(NKEY.storage_count.getKey(), Object.class, "null")));
        register_placeholder("%storage-slots%", (holder) -> String.valueOf(holder.get(NKEY.storage_slots.getKey(), Object.class, "null")));
        register_placeholder("%storage-items%", (holder) -> String.valueOf(holder.get(NKEY.storage_items.getKey(), Object.class, "null")));
        register_placeholder("%storage-owner%", (holder) -> String.valueOf(holder.get(NKEY.storage_owner.getKey(), Object.class, "null")));
        register_placeholder("%storage-owner-uuid%", (holder) -> String.valueOf(holder.get(NKEY.storage_owner_uuid.getKey(), Object.class, "null")));
        register_placeholder("%storage-allowed%", (holder) -> String.valueOf(holder.get(NKEY.storage_allowed.getKey(), Object.class, "null")));
        register_placeholder("%storage-viewers%", (holder) -> String.valueOf(holder.get(NKEY.storage_viewers.getKey(), Object.class, "null")));
        register_placeholder("%storage-item%", (holder) -> String.valueOf(holder.get(NKEY.storage_item.getKey(), Object.class, "null")));
        register_placeholder("%storage-amount%", (holder) -> String.valueOf(holder.get(NKEY.storage_amount.getKey(), Object.class, "null")));
        register_placeholder("%currency-name%", (holder) -> String.valueOf(holder.get("currency-name", Object.class, "null")));
        register_placeholder("%currency-symbol%", (holder) -> String.valueOf(holder.get("currency-symbol", Object.class, "null")));
        register_placeholder("%currency-amount%", (holder) -> String.valueOf(holder.get("currency-amount", Object.class, "null")));
        register_placeholder("%transaction-missing%", (holder) -> String.valueOf(holder.get("transaction-missing", Object.class, "")));
        register_placeholder("%input%", (holder) -> String.valueOf(holder.get(NKEY.input.getKey(), Object.class, "null")));
        register_prefix_placeholder("input-", (key, holder) -> holder.get("input-" + key, Object.class, null));
        register_prefix_placeholder("var-", (key, holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            return m_variable.get_variable(player != null ? player.getUniqueId().toString() : null, key);
        });
        register_prefix_placeholder("gvar-", (key, holder) -> m_variable.get_variable(MANAGER_Variable.GLOBAL_OWNER, key));
        register_prefix_placeholder("stats-", (key, holder) -> m_stat.get_placeholder(key, holder.get(NKEY.player.getKey(), Player.class, null)));
        register_placeholder("%ability-name%", (holder) -> {
            DATA_Ability ability = holder.get(NKEY.ability.getKey(), DATA_Ability.class, null);
            return ability != null ? ability.name : "null";
        });
        register_placeholder("%ability-unlocked%", (holder) -> {
            Player player = holder.get(NKEY.player.getKey(), Player.class, null);
            DATA_Ability ability = holder.get(NKEY.ability.getKey(), DATA_Ability.class, null);
            return String.valueOf(player != null && m_ability.is_unlocked(player.getUniqueId(), ability));
        });
        register_prefix_placeholder("music-", (key, holder) -> holder.get("music-" + key, Object.class, null));

        register_placeholder("%admin-gui-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_gui_id.getKey(), Object.class, "null")));
        register_placeholder("%admin-gui-plugin%", (holder) -> String.valueOf(holder.get(NKEY.admin_gui_plugin.getKey(), Object.class, "null")));
        register_placeholder("%admin-gui-path%", (holder) -> String.valueOf(holder.get(NKEY.admin_gui_path.getKey(), Object.class, "null")));
        register_placeholder("%admin-gui-size%", (holder) -> String.valueOf(holder.get(NKEY.admin_gui_size.getKey(), Object.class, "null")));
        register_placeholder("%admin-gui-groups%", (holder) -> String.valueOf(holder.get(NKEY.admin_gui_groups.getKey(), Object.class, "null")));

        register_placeholder("%admin-placeholder-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_placeholder_id.getKey(), Object.class, "null")));
        register_placeholder("%admin-placeholder-type%", (holder) -> String.valueOf(holder.get(NKEY.admin_placeholder_type.getKey(), Object.class, "null")));
        register_placeholder("%admin-placeholder-bound%", (holder) -> String.valueOf(holder.get(NKEY.admin_placeholder_bound.getKey(), Object.class, "null")));

        register_placeholder("%admin-item-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_item_id.getKey(), Object.class, "null")));
        register_placeholder("%admin-item-plugin%", (holder) -> String.valueOf(holder.get(NKEY.admin_item_plugin.getKey(), Object.class, "null")));
        register_placeholder("%admin-item-path%", (holder) -> String.valueOf(holder.get(NKEY.admin_item_path.getKey(), Object.class, "null")));
        register_placeholder("%admin-item-material%", (holder) -> String.valueOf(holder.get(NKEY.admin_item_material.getKey(), Object.class, "null")));
        register_placeholder("%admin-item-amount%", (holder) -> String.valueOf(holder.get(NKEY.admin_item_amount.getKey(), Object.class, "null")));

        register_placeholder("%admin-event-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_event_id.getKey(), Object.class, "null")));

        register_placeholder("%admin-dialogue-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_dialogue_id.getKey(), Object.class, "null")));
        register_placeholder("%admin-dialogue-plugin%", (holder) -> String.valueOf(holder.get(NKEY.admin_dialogue_plugin.getKey(), Object.class, "null")));
        register_placeholder("%admin-dialogue-path%", (holder) -> String.valueOf(holder.get(NKEY.admin_dialogue_path.getKey(), Object.class, "null")));

        register_placeholder("%recipe-count%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_COUNT, Object.class, "null")));
        register_placeholder("%recipe-page%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_PAGE, Object.class, "null")));
        register_placeholder("%recipe-type%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_TYPE, Object.class, "null")));
        register_placeholder("%recipe-station%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_STATION, Object.class, "null")));
        register_placeholder("%recipe-index%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_INDEX, Object.class, "null")));
        register_placeholder("%recipe-total%", (holder) -> String.valueOf(holder.get(MANAGER_GUI.PH_RECIPE_TOTAL, Object.class, "null")));

        register_placeholder("%admin-particle-id%", (holder) -> String.valueOf(holder.get(NKEY.admin_particle_id.getKey(), Object.class, "null")));
        register_placeholder("%admin-particle-plugin%", (holder) -> String.valueOf(holder.get(NKEY.admin_particle_plugin.getKey(), Object.class, "null")));
        register_placeholder("%admin-particle-path%", (holder) -> String.valueOf(holder.get(NKEY.admin_particle_path.getKey(), Object.class, "null")));
        register_placeholder("%admin-particle-layers%", (holder) -> String.valueOf(holder.get(NKEY.admin_particle_layers.getKey(), Object.class, "null")));
        register_placeholder("%entry-name%", (holder) -> String.valueOf(holder.get(NKEY.entry_name.getKey(), Object.class, "null")));
        register_placeholder("%gui-ref%", (holder) -> String.valueOf(holder.get(NKEY.gui_ref.getKey(), Object.class, "null")));
    }

    public void register_message_placeholders(String plugin_name, String path) {
        String sub_path = path.substring("messages.".length());

        register_placeholder("%messages-" + plugin_name.toLowerCase(Locale.ROOT) + "-" + sub_path + "%", (holder) -> {
            List<String> message = m_message.get_message(plugin_name, path);
            return message != null ? replace_placeholders_string(message, holder) : null;
        });

        register_placeholder("%messages-" + sub_path + "%", (holder) -> {
            String holder_plugin = holder.get(NKEY.message_plugin.getKey(), String.class, CORE_NAME);
            List<String> message = m_message.get_message(holder_plugin, path);
            if (message == null) message = m_message.get_message(CORE_NAME, path);
            return message != null ? replace_placeholders_string(message, holder) : null;
        });
    }

    public static final Map<Character, String> LEGACY_TO_NAME = Map.ofEntries(
            Map.entry('0', "black"),
            Map.entry('1', "dark_blue"),
            Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"),
            Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"),
            Map.entry('7', "gray"),
            Map.entry('8', "dark_gray"),
            Map.entry('9', "blue"),
            Map.entry('a', "green"),
            Map.entry('b', "aqua"),
            Map.entry('c', "red"),
            Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"),
            Map.entry('f', "white"),
            Map.entry('k', "obfuscated"),
            Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"),
            Map.entry('n', "underlined"),
            Map.entry('o', "italic"),
            Map.entry('r', "reset")
    );
    public Component colorize(String text) {
        switch (adventure_color_format){
            case "legacy" -> {
                return Component.empty()
                        .decoration(TextDecoration.ITALIC, false)
                        .append(legacy_serializer.deserialize( "§o§r" + text));
            }
            case "both" -> {
                StringBuilder sb = new StringBuilder(text.length() + 20);
                sb.append("<italic:false>").append("<b></b>");
                int len = text.length();
                for (int i = 0; i < len; i++) {
                    char c = text.charAt(i);
                    if (c == '&' && i + 1 < len) {
                        String name = LEGACY_TO_NAME.get(text.charAt(i + 1));
                        if (name != null) {
                            sb.append('<').append(name).append('>');
                            i++;
                            continue;
                        }
                    }
                    sb.append(c);
                }
                return mini_message.deserialize(sb.toString());
            }
            default -> {
                return mini_message.deserialize("<italic:false>" + text);
            }
        }
    }
    public List<Component> colorize_list(String text) {
        switch (adventure_color_format){
            case "legacy" -> {
                return colorize_list(List.of(text));
            }
            case "both" -> {
                return List.of(colorize(text));
            }
            default -> {
                return colorize_list(List.of("<italic:false>" + text));
            }
        }
    }
    public List<Component> colorize_list(List<String> text) {
        switch (adventure_color_format){
            case "legacy" -> {
                return text.stream()
                        .map(t -> Component.empty()
                                .decoration(TextDecoration.ITALIC, false)
                                .append(legacy_serializer.deserialize(t)))
                        .collect(Collectors.toList());
            }
            case "both" -> {
                return text.stream()
                        .map(this::colorize)
                        .collect(Collectors.toList());
            }
            default -> {
                return text.stream()
                        .map(t -> mini_message.deserialize("<italic:false>" + t))
                        .collect(Collectors.toList());
            }
        }
    }

    // text == null means "remove the whole line", lines != null means the value is a list
    public record DATA_Resolved(String text, boolean remove_empty, List<DATA_Resolved> lines) {}

    public String replace_placeholders_string(String text, HOLDER holder_data) {
        if (text == null) return null;
        if (text.indexOf('%') == -1) return text;

        Map<String, DATA_Resolved> resolved = new HashMap<>();
        List<String> output = new ArrayList<>(1);

        for (String line : text.split("\n", -1)) {
            render_line(line, resolved, holder_data, false, output);
        }
        return String.join("\n", output);
    }

    public List<String> replace_placeholders_list_string(List<String> text, HOLDER holder_data) {
        if (text == null) return null;

        boolean any_found = false;
        for (String line : text) {
            if (line.indexOf('%') != -1) {
                any_found = true;
                break;
            }
        }
        if (!any_found) return text;

        Map<String, DATA_Resolved> resolved = new HashMap<>();
        List<String> output = new ArrayList<>(text.size());

        for (String line : text) {
            render_line(line, resolved, holder_data, true, output);
        }
        return output;
    }

    private void render_line(String line, Map<String, DATA_Resolved> resolved, HOLDER holder, boolean expand, List<String> output) {
        if (line.indexOf('%') == -1) {
            output.add(line);
            return;
        }

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(line);
        StringBuilder result = new StringBuilder(line.length() + 32);
        int last_end = 0;
        boolean remove_empty = false;

        String expand_key = null;
        List<DATA_Resolved> expand_lines = null;
        List<String> parts = null;

        while (matcher.find()) {
            String placeholder = "%" + matcher.group(1) + "%";
            DATA_Resolved value = resolve_placeholder(placeholder, resolved, holder);

            result.append(line, last_end, matcher.start());
            last_end = matcher.end();

            if (value.lines() == null) {
                if (value.text() == null) return;
                result.append(value.text());
                if (value.remove_empty()) remove_empty = true;
            } else if (expand && (expand_key == null || expand_key.equals(placeholder))) {
                expand_key = placeholder;
                expand_lines = value.lines();
                if (parts == null) parts = new ArrayList<>(2);
                parts.add(result.toString());
                result.setLength(0);
            } else {
                String joined = join_lines(value.lines());
                result.append(joined.isEmpty() ? "null" : joined);
            }
        }
        result.append(line, last_end, line.length());

        if (parts == null) {
            add_line(output, result.toString(), remove_empty);
            return;
        }

        parts.add(result.toString());
        for (DATA_Resolved element : expand_lines) {
            add_line(output, String.join(element.text(), parts), remove_empty || element.remove_empty());
        }
    }

    private void add_line(List<String> output, String line, boolean remove_empty) {
        if (remove_empty && (line.isEmpty() || line.equals("null"))) return;
        output.add(line);
    }

    private String join_lines(List<DATA_Resolved> lines) {
        return lines.stream().map(DATA_Resolved::text).collect(Collectors.joining("\n"));
    }

    private DATA_Resolved resolve_placeholder(String placeholder, Map<String, DATA_Resolved> resolved, HOLDER holder) {
        DATA_Resolved cached = resolved.get(placeholder);
        if (cached != null) return cached;

        HANDLER_Placeholder handler = find_handler(placeholder);
        Object value = handler != null ? handler.handle(holder) : null;

        DATA_Format format = format_data_cache.get(placeholder);
        if (format == null) format = value instanceof Map<?, ?> ? map_format : format_data_cache.get(fallback_replacement_key);

        if (value instanceof List<?> || value instanceof Map<?, ?>) {
            cached = new DATA_Resolved(null, false, format_lines(placeholder, value, format, holder));
        } else {
            String text = value != null ? value.toString() : "null";
            if (text.isEmpty()) text = "null";
            cached = apply_replacement(placeholder, text, holder);

            if (format != null && format.line != null && cached.text() != null && !cached.text().isEmpty()) {
                Map<String, String> locals = Map.of("value", cached.text(), "key", "", "index", "1");
                cached = new DATA_Resolved(fill_template(format.line, locals, holder), cached.remove_empty(), null);
            }
        }

        resolved.put(placeholder, cached);
        return cached;
    }

    private List<DATA_Resolved> format_lines(String placeholder, Object value, DATA_Format format, HOLDER holder) {
        Iterable<?> entries = value instanceof Map<?, ?> map ? map.entrySet() : (List<?>) value;
        List<DATA_Resolved> lines = new ArrayList<>();

        for (Object entry : entries) {
            if (format != null && format.max_lines > 0 && lines.size() >= format.max_lines) break;

            String key = "";
            String element;
            if (entry instanceof Map.Entry<?, ?> pair) {
                key = String.valueOf(pair.getKey());
                element = String.valueOf(pair.getValue());
            } else {
                element = String.valueOf(entry);
            }

            DATA_Resolved replaced = placeholder != null
                    ? apply_replacement(placeholder, element, holder)
                    : new DATA_Resolved(element, false, null);

            String text = replaced.text();
            if (text == null) continue;
            if (replaced.remove_empty() && text.isEmpty()) continue;

            if (format != null && format.line != null) {
                Map<String, String> locals = Map.of("value", text, "key", key, "index", String.valueOf(lines.size() + 1));
                text = fill_template(format.line, locals, holder);
            }
            lines.add(new DATA_Resolved(text, replaced.remove_empty(), null));
        }

        if (lines.isEmpty() && format != null && format.empty != null) {
            lines.add(new DATA_Resolved(format.empty, false, null));
        }
        return lines;
    }

    private DATA_Resolved apply_replacement(String placeholder, String value, HOLDER holder) {
        DATA_Replacement data = match_replacement(replacement_data_cache.get(placeholder), value, holder);
        if (data == null) data = match_replacement(replacement_data_cache.get(fallback_replacement_key), value, holder);

        if (data == null) return new DATA_Resolved(value, false, null);
        if (data.remove_whole_line) return new DATA_Resolved(null, false, null);

        String text;
        if (data.text != null) text = fill_template(data.text, Map.of("value", value), holder);
        else text = data.remove_empty_line ? "" : value;

        return new DATA_Resolved(text, data.remove_empty_line, null);
    }

    private DATA_Replacement match_replacement(Map<String, DATA_Replacement> replacements, String value, HOLDER holder) {
        if (replacements == null) return null;

        for (Map.Entry<String, DATA_Replacement> entry : replacements.entrySet()) {
            DATA_Replacement data = entry.getValue();
            boolean matches = data.condition == null
                    ? entry.getKey().equals(value)
                    : m_eval.evaluate(data.condition, name -> name.equals("value")
                    ? List.of(value)
                    : resolve_values(name, holder));
            if (matches) return data;
        }
        return null;
    }

    // Placeholders used inside a template do not get replacement rules, so they can never loop
    private String fill_template(String template, Map<String, String> locals, HOLDER holder) {
        if (template.indexOf('%') == -1) return template;

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder result = new StringBuilder(template.length() + 32);

        while (matcher.find()) {
            String replacement = locals.get(matcher.group(1));
            if (replacement == null) {
                HANDLER_Placeholder handler = holder != null ? find_handler("%" + matcher.group(1) + "%") : null;
                replacement = handler != null ? String.valueOf(handler.handle(holder)) : matcher.group();
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public String replace_placeholders_string(List<String> text, HOLDER holder_data) {
        return String.join("\n", replace_placeholders_list_string(text, holder_data));
    }
    public List<String> replace_placeholders_list_string(String text, HOLDER holder_data) {
        return replace_placeholders_list_string(Arrays.asList(text.split("\n")), holder_data);
    }
    public Component replace_placeholders_component(String text, HOLDER holder_data) {
        return colorize(replace_placeholders_string(text, holder_data));
    }
    public Component replace_placeholders_component(List<String> text, HOLDER holder_data) {
        return colorize(replace_placeholders_string(text, holder_data));
    }
    public List<Component> replace_placeholders_list_component(String text, HOLDER holder_data) {
        return colorize_list(replace_placeholders_list_string(text, holder_data));
    }
    public List<Component> replace_placeholders_list_component(List<String> text, HOLDER holder_data) {
        return colorize_list(replace_placeholders_list_string(text, holder_data));
    }

    public Collection<String> resolve_values(String name, HOLDER holder) {
        HANDLER_Placeholder handler = get_placeholder_handler("%" + name + "%");
        if (handler == null) handler = find_handler("%" + name + "%");
        if (handler == null) return List.of();

        Object value = handler.handle(holder);
        if (value == null) return List.of();

        if (value instanceof Collection<?> collection) {
            List<String> out = new ArrayList<>();
            for (Object o : collection) out.add(String.valueOf(o));
            return out;
        }
        return List.of(value.toString());
    }
}