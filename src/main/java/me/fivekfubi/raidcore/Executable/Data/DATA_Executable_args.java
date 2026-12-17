package me.fivekfubi.raidcore.Executable.Data;

import me.fivekfubi.raidcore.Holder.HOLDER;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static me.fivekfubi.raidcore.RaidCore.*;

public class DATA_Executable_args {
    public final Map<String, String> values = new HashMap<>();
    public String text = "";

    public boolean has(String key) {
        return values.containsKey(key);
    }

    public String get_raw(String key, String default_value) {
        String value = values.get(key);
        return value != null ? value : default_value;
    }

    public String get_string(String key, String default_value, HOLDER holder) {
        String value = values.get(key);
        if (value == null) return default_value;
        return m_placeholder.replace_placeholders_string(value, holder != null ? holder : new HOLDER());
    }

    public double get_double(String key, double default_value, HOLDER holder) {
        String value = get_string(key, null, holder);
        if (value == null) return default_value;
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ignored) {
            return default_value;
        }
    }

    public int get_int(String key, int default_value, HOLDER holder) {
        return (int) Math.round(get_double(key, default_value, holder));
    }

    public boolean get_boolean(String key, boolean default_value, HOLDER holder) {
        String value = get_string(key, null, holder);
        if (value == null) return default_value;
        return value.trim().equalsIgnoreCase("true");
    }

    public static DATA_Executable_args parse(String input, boolean has_text, DATA_Executable_slot... slots) {
        DATA_Executable_args args = new DATA_Executable_args();
        if (input == null) return args;

        Map<String, DATA_Executable_slot> keyed = new HashMap<>();
        List<DATA_Executable_slot> positional = new ArrayList<>();
        for (DATA_Executable_slot slot : slots) {
            keyed.put(slot.key(), slot);
            if (slot.positional()) positional.add(slot);
        }

        int pointer = 0;
        int index = 0;
        int length = input.length();

        while (index < length) {
            if (input.charAt(index) == ' ') {
                index++;
                continue;
            }

            int token_start = index;
            int token_end = index;
            boolean in_quotes = false;
            while (token_end < length) {
                char character = input.charAt(token_end);
                if (character == '"' && (in_quotes || (token_end > token_start && input.charAt(token_end - 1) == '='))) {
                    in_quotes = !in_quotes;
                } else if (character == ' ' && !in_quotes) {
                    break;
                }
                token_end++;
            }
            String token = input.substring(token_start, token_end);
            index = token_end;

            int equals = token.indexOf('=');
            if (equals > 0) {
                String key = token.substring(0, equals).toLowerCase(Locale.ROOT);
                if (keyed.containsKey(key) && !args.values.containsKey(key)) {
                    String value = token.substring(equals + 1);
                    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                        value = value.substring(1, value.length() - 1);
                    } else if (value.startsWith("\"")) {
                        value = value.substring(1);
                    }
                    args.values.put(key, value);
                    continue;
                }
            }

            boolean matched = false;
            for (int i = pointer; i < positional.size(); i++) {
                DATA_Executable_slot slot = positional.get(i);
                if (args.values.containsKey(slot.key())) continue;
                if (slot.validator().test(token)) {
                    args.values.put(slot.key(), token);
                    pointer = i + 1;
                    matched = true;
                    break;
                }
            }
            if (matched) continue;

            if (has_text) {
                args.text = input.substring(token_start).trim();
                break;
            }
        }
        return args;
    }
}