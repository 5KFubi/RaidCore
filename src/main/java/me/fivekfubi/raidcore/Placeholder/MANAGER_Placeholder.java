package me.fivekfubi.raidcore.Placeholder;

import me.fivekfubi.raidcore.GUI.Data.GUI_Inventory;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Placeholder {

    public final Pattern PLACEHOLDER_PATTERN = Pattern.compile("%([a-zA-Z0-9_-]+)(?: (\\d+))?%");

    public String adventure_color_format = "adventure";
    public String format_time_weeks = "";
    public String format_time_days = "";
    public String format_time_hours = "";
    public String format_time_minutes = "";
    public String format_time_seconds = "";
    public String format_time_milliseconds = "";

    public String format_money_prefix = "";
    public String format_money_suffix = "";

    public String format_list_prefix = "";
    public String format_list_suffix = "";

    public String format_map_prefix = "";
    public String format_map_suffix = "";

    public String plugin_current_version = "0";
    public String plugin_latest_version = "0";
    public String plugin_update_link = null;


    public void load(){
        replacement_data_cache.clear();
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

        path = "format.money";
        format_money_prefix = config.getString(path + ".prefix");
        format_money_suffix = config.getString(path + ".suffix");

        path = "format.list";
        format_list_prefix = config.getString(path + ".prefix");
        format_list_suffix = config.getString(path + ".suffix");

        path = "format.map";
        format_map_prefix = config.getString(path + ".prefix");
        format_map_suffix = config.getString(path + ".suffix");

        path = "placeholders";
        ConfigurationSection section = config.getConfigurationSection(path);
        if (section != null){
            for (String p : section.getKeys(false)){
                Map<String, DATA_Replacement> replacements = new HashMap<>();

                ConfigurationSection replacements_section = section.getConfigurationSection(p + ".replacements");
                if (replacements_section != null){
                    for (String replacement : replacements_section.getKeys(false)){
                        DATA_Replacement replacement_data = new DATA_Replacement();
                        replacement_data.text = replacements_section.getString(replacement + ".text");
                        replacement_data.remove_whole_line = replacements_section.getBoolean(replacement + ".remove-whole-line");
                        replacement_data.remove_empty_line = replacements_section.getBoolean(replacement + ".remove-empty-line");
                        replacements.put(replacement, replacement_data);
                    }
                }
                replacement_data_cache.put("%" + p + "%", replacements);
            }
        }

        register_default();
    }

    public final Map<String, Map<String, DATA_Replacement>> replacement_data_cache = new HashMap<>();
    //
    public String getOrDefault(Object o){
        if (o == null) return null;

        if (o instanceof List<?> list) {
            return list.stream()
                    .map(s -> format_list_prefix + s + format_list_suffix)
                    .collect(Collectors.joining("\n"));
        }
        if (o instanceof Map<?, ?> map) {
            StringBuilder result = new StringBuilder();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = (String) entry.getKey();
                String value = String.valueOf(entry.getValue());

                String line = format_map_prefix + key + format_map_suffix;
                line = line.replace("%map-value-amount%", value);

                result.append(line).append("\n");
            }
            return result.toString().trim();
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
        String result;
        if (money == null){
            result = "0";
        }else if (money >= 1e9) {
            result = String.format("%.1fB", money / 1e9);
        } else if (money >= 1e6) {
            result = String.format("%.1fM", money / 1e6);
        } else if (money >= 1e3) {
            result = String.format("%.1fK", money / 1e3);
        } else {
            result = String.format("%.0f", money);
        }

        return format_money_prefix + result + format_money_suffix;
    }

    public String format_time(long milliseconds, boolean in_ticks, boolean show_milliseconds) {
        if (milliseconds == 0){
            return "00" + format_time_seconds;
        }
        if (in_ticks){
            milliseconds *= 50;
        }
        if (show_milliseconds && milliseconds < 1000) {
            return String.format("%03d%s", milliseconds, format_time_milliseconds);
        }

        long seconds = milliseconds / 1000;
        long weeks = seconds / 604800; // 60 sec * 60 min * 24 hrs * 7 days = 604800 seconds
        long days = (seconds % 604800) / 86400; // 60 sec * 60 min * 24 hrs = 86400 seconds
        long hours = (seconds % 86400) / 3600; // 60 sec * 60 min = 3600 seconds
        long minutes = (seconds % 3600) / 60;
        seconds %= 60;

        if (weeks > 0) {
            return String.format("%02d%s,%02d%s,%02d%s",
                    weeks, format_time_weeks, days, format_time_days, hours, format_time_hours);
        } else if (days > 0) {
            return String.format("%02d%s,%02d%s,%02d%s",
                    days, format_time_days, hours, format_time_hours, minutes, format_time_minutes);
        } else if (hours > 0) {
            return String.format("%02d%s,%02d%s,%02d%s",
                    hours, format_time_hours, minutes, format_time_minutes, seconds, format_time_seconds);
        } else if (minutes > 0) {
            return String.format("%02d%s,%02d%s",
                    minutes, format_time_minutes, seconds, format_time_seconds);
        } else {
            return String.format("%02d%s",
                    seconds, format_time_seconds);
        }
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
        return PLACEHOLDER_HANDLERS.get(type.toLowerCase(Locale.ROOT));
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

            return history.peek().gui_data.placeholder_name;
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
        register_placeholder("%input%", (holder) -> String.valueOf(holder.get(NKEY.input.getKey(), Object.class, "null")));
        register_placeholder("%gui-ref%", (holder) -> String.valueOf(holder.get(NKEY.gui_ref.getKey(), Object.class, "null")));

        register_placeholder("%protection-fuel-price-money", (holder) -> {
            return "0";
        });

        register_placeholder("%upgrade-price-money", (holder) -> {
            return "0";
        });

        register_placeholder("%upgrade-price-items", (holder) -> {
            return "0";
        });
    }


    //
    //
    //
    //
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
    //
    //
    //
    //
    public String replace_placeholders_string(String text, HOLDER holder_data) {
        if (text == null) return null;
        if (text.indexOf('%') == -1) return text;

        java.util.regex.Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        if (!matcher.find()) return text;

        Map<String, Object> resolved = new HashMap<>();
        StringBuilder result = new StringBuilder(text.length() + 32);
        int last_end = 0;

        do {
            String placeholder = "%" + matcher.group(1) + "%";
            Object value = resolved.get(placeholder);
            if (value == null) {
                HANDLER_Placeholder handler = PLACEHOLDER_HANDLERS.get(placeholder);
                value = handler != null ? handler.handle(holder_data) : null;
                if (value == null) value = "null";
                resolved.put(placeholder, value);
            }

            String replacement;
            if (value instanceof List<?> list) {
                replacement = list.stream().map(Object::toString).collect(Collectors.joining("\n"));
            } else {
                replacement = value.toString();
            }
            if (replacement.isEmpty()) replacement = "null";

            result.append(text, last_end, matcher.start());
            result.append(replacement);
            last_end = matcher.end();
        } while (matcher.find());

        result.append(text, last_end, text.length());
        return result.toString();
    }

    public List<String> replace_placeholders_list_string(List<String> text, HOLDER holder_data) {
        if (text == null) return null;

        Map<String, Object> resolved = new HashMap<>();
        boolean any_found = false;

        for (String line : text) {
            if (line.indexOf('%') == -1) continue;
            java.util.regex.Matcher matcher = PLACEHOLDER_PATTERN.matcher(line);
            while (matcher.find()) {
                String placeholder = "%" + matcher.group(1) + "%";
                if (resolved.containsKey(placeholder)) continue;
                HANDLER_Placeholder handler = PLACEHOLDER_HANDLERS.get(placeholder);
                Object value = handler != null ? handler.handle(holder_data) : null;
                if (value == null) value = "null";
                resolved.put(placeholder, value);
                any_found = true;
            }
        }

        if (!any_found) return text;

        List<String> output = new ArrayList<>(text.size());

        for (String line : text) {
            if (line.indexOf('%') == -1) {
                output.add(line);
                continue;
            }

            java.util.regex.Matcher probe = PLACEHOLDER_PATTERN.matcher(line);
            String expand_key = null;
            List<String> expand_values = null;
            while (probe.find()) {
                String key = "%" + probe.group(1) + "%";
                Object value = resolved.get(key);
                if (value instanceof List<?> list) {
                    expand_key = key;
                    expand_values = list.stream().map(Object::toString).toList();
                    break;
                }
            }

            if (expand_key != null) {
                Map<String, DATA_Replacement> replacements = replacement_data_cache.get(expand_key);
                for (String element : expand_values) {
                    String actual = element;
                    boolean skip_element = false;
                    boolean remove_if_empty = false;

                    if (replacements != null) {
                        DATA_Replacement rd = replacements.containsKey(actual)
                                ? replacements.get(actual)
                                : replacements.get("default-null-replacement");
                        if (rd != null) {
                            if (rd.remove_whole_line) { skip_element = true; }
                            else {
                                if (rd.remove_empty_line) remove_if_empty = true;
                                actual = rd.text;
                            }
                        }
                    }
                    if (skip_element) continue;

                    String expanded = replace_resolved_single_pass(line, resolved, expand_key, actual);

                    if (remove_if_empty && (expanded.isEmpty() || expanded.equals("null"))) continue;
                    output.add(expanded);
                }
                continue;
            }

            String result_line = replace_resolved_single_pass(line, resolved, null, null);
            if (result_line == null) continue; // whole-line removal triggered
            output.add(result_line);
        }
        return output;
    }

    /**
     * Replaces all resolved (non-list) placeholders in a single pass.
     * If override_key/override_value is set, that key is substituted with override_value
     * instead of its resolved value (used for list expansion).
     * Returns null if a DATA_Replacement with remove_whole_line triggers.
     */
    private String replace_resolved_single_pass(String line, Map<String, Object> resolved, String override_key, String override_value) {
        java.util.regex.Matcher matcher = PLACEHOLDER_PATTERN.matcher(line);
        StringBuilder result = new StringBuilder(line.length() + 32);
        int last_end = 0;
        boolean any_empty_removal = false;

        while (matcher.find()) {
            String key = "%" + matcher.group(1) + "%";
            String replacement_value;

            if (key.equals(override_key)) {
                replacement_value = override_value;
            } else {
                Object value = resolved.get(key);
                if (value == null) {
                    result.append(line, last_end, matcher.end());
                    last_end = matcher.end();
                    continue; // unresolved placeholder, leave as-is
                }
                if (value instanceof List<?> list) {
                    replacement_value = list.stream().map(Object::toString).collect(Collectors.joining("\n"));
                } else {
                    replacement_value = value.toString();
                }
                if (replacement_value.isEmpty()) replacement_value = "null";

                Map<String, DATA_Replacement> replacements = replacement_data_cache.get(key);
                if (replacements != null) {
                    DATA_Replacement rd = replacements.containsKey(replacement_value)
                            ? replacements.get(replacement_value)
                            : replacements.get("default-null-replacement");
                    if (rd != null) {
                        if (rd.remove_whole_line) return null;
                        replacement_value = rd.text;
                        if (rd.remove_empty_line) any_empty_removal = true;
                    }
                }
            }

            result.append(line, last_end, matcher.start());
            result.append(replacement_value);
            last_end = matcher.end();
        }
        result.append(line, last_end, line.length());

        String final_line = result.toString();
        if (any_empty_removal && (final_line.isEmpty() || final_line.equals("null"))) return null;
        return final_line;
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
        HANDLER_Placeholder handler = PLACEHOLDER_HANDLERS.get("%" + name.toLowerCase(Locale.ROOT) + "%");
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

    public final Set<String> CONDITION_PLACEHOLDERS = new HashSet<>(List.of(
            "%random-value%",
            "%player-name%",
            "%player-uuid%",
            "%player-balance-money%",
            "%item-slot%",
            "%item-slot-category%"
    ));

    public String replace_condition_placeholders(String text, HOLDER holder) {
        if (text == null) return null;
        if (text.indexOf('%') == -1) return text;

        Player player = holder != null ? holder.get(NKEY.player.getKey(), Player.class, null) : null;

        String result = text;
        for (String placeholder : CONDITION_PLACEHOLDERS) {
            if (!result.contains(placeholder)) continue;

            String value = null;
            boolean number = false;
            switch (placeholder) {
                case "%random-value%" -> {
                    value = String.valueOf(Math.random());
                    number = true;
                }
                case "%player-name%" -> {
                    value = player != null ? player.getName() : null;
                }
                case "%player-uuid%" -> {
                    value = player != null ? player.getUniqueId().toString() : null;
                }
                case "%player-balance-money%" -> {
                    value = m_placeholder.format_money(m_economy.get_balance(player));
                }
                case "%item-slot%" -> {
                    if (holder != null && holder.contains(NKEY.item_slot.getKey())) {
                        value = (String) holder.get(NKEY.item_slot.getKey(), Object.class, null);
                    } else if (player != null) {
                        value = String.valueOf(player.getInventory().getHeldItemSlot());
                    }
                    number = true;
                }
                case "%item-slot-category%" -> {
                    if (holder != null && holder.contains(NKEY.item_slot_category.getKey())) {
                        value = (String) holder.get(NKEY.item_slot_category.getKey(), Object.class, null);
                    }
                }
            }

            if (value != null) {
                result = result.replace(placeholder, format_condition(value, number));
            }
        }

        return result;
    }

    public String format_condition(String value, boolean number){
        if (!number){
            return "\"" + value + "\"";
        }else{
            return value;
        }
    }


}
