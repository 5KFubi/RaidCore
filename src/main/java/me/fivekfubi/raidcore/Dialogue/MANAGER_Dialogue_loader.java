package me.fivekfubi.raidcore.Dialogue;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue_Button;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue_Input;
import me.fivekfubi.raidcore.Input.MANAGER_Input;
import net.kyori.adventure.sound.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Dialogue_loader {

    public final Map<String, Map<String, DATA_Dialogue>> dialogues = new HashMap<>();

    public DATA_Dialogue get_dialogue_data(String plugin_name, String path) {
        Map<String, DATA_Dialogue> map = dialogues.get(plugin_name);
        if (map == null) return null;
        if (!path.startsWith("Dialogues/")) path = "Dialogues/" + path;
        return map.get(path);
    }

    public void load_all() {
        for (String plugin_name : CORE.registered_plugins.keySet()) {
            load(plugin_name);
        }
    }

    public void load(String plugin_name) {
        dialogues.remove(plugin_name);

        JavaPlugin plugin = CORE.registered_plugins.get(plugin_name);
        if (plugin == null) return;

        List<DATA_Config> configs = m_config.get_configs_from_root(plugin_name, "Dialogues");
        if (configs == null || configs.isEmpty()) return;

        Map<String, DATA_Dialogue> d_map = new HashMap<>();

        for (DATA_Config config_data : configs) {
            if (config_data == null) continue;
            FileConfiguration config = config_data.config;
            if (config == null) continue;

            String path_string = config_data.string_path();

            ConfigurationSection dialogue_section = config.getConfigurationSection("dialogue");
            if (dialogue_section == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'dialogue' section. Skipping file.", null);
                continue;
            }

            DATA_Dialogue data = new DATA_Dialogue();
            data.path_string      = path_string;
            data.title            = dialogue_section.getString("title", " ");
            data.external_title   = dialogue_section.getString("external-title");
            data.placeholder_name = dialogue_section.getString("placeholder-name");
            data.body             = dialogue_section.getStringList("body");
            data.body_item        = dialogue_section.getString("body-item");
            data.type             = dialogue_section.getString("type", "notice").toLowerCase();
            data.after_action     = dialogue_section.getString("after-action", "close").toLowerCase();
            data.can_close_escape = dialogue_section.getBoolean("can-close-escape", true);
            data.columns          = dialogue_section.getInt("columns", 1);

            if (data.placeholder_name == null || data.placeholder_name.isEmpty()) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Missing 'dialogue.placeholder-name'.", new Throwable().getStackTrace()[0]);
            }

            data.sound_dialogue_open   = parse_sound(dialogue_section, "open-sound",   path_string);
            data.sound_dialogue_close  = parse_sound(dialogue_section, "close-sound",  path_string);
            data.sound_dialogue_switch = parse_sound(dialogue_section, "switch-sound", path_string);

            ConfigurationSection exit_section = config.getConfigurationSection("exit-button");
            if (exit_section != null) {
                data.exit_button = parse_button(path_string, exit_section, MANAGER_Input.EXIT_BUTTON, "Close", null);
            }

            List<DATA_Dialogue_Input> inputs = new ArrayList<>();
            ConfigurationSection inputs_section = config.getConfigurationSection("inputs");
            if (inputs_section != null) {
                for (String input_id : inputs_section.getKeys(false)) {
                    ConfigurationSection inp = inputs_section.getConfigurationSection(input_id);
                    if (inp == null) continue;

                    DATA_Dialogue_Input i = new DATA_Dialogue_Input();
                    i.key                 = input_id;
                    i.type                = inp.getString("type", "text").toLowerCase();
                    i.label               = inp.getString("label", input_id);
                    i.options             = inp.getStringList("options");
                    i.min                 = (float) inp.getDouble("min", 0.0);
                    i.max                 = (float) inp.getDouble("max", 100.0);
                    i.step                = (float) inp.getDouble("step", 1.0);
                    i.initial             = (float) inp.getDouble("initial", 0.0);
                    i.width               = inp.getInt("width", 200);
                    i.label_format        = inp.getString("label-format");
                    i.label_visible       = inp.getBoolean("label-visible", true);
                    i.text_initial        = inp.getString("initial", "");
                    i.max_length          = inp.getInt("max-length", 300);
                    i.multiline           = inp.getBoolean("multiline", false);
                    i.multiline_lines     = inp.getInt("multiline-lines", 4);
                    i.multiline_height    = inp.getInt("multiline-height", 40);
                    inputs.add(i);
                }
            }
            data.inputs = inputs;

            List<DATA_Dialogue_Button> buttons = new ArrayList<>();
            ConfigurationSection buttons_section = config.getConfigurationSection("buttons");
            if (buttons_section != null) {
                for (String btn_id : buttons_section.getKeys(false)) {
                    ConfigurationSection btn = buttons_section.getConfigurationSection(btn_id);
                    if (btn == null) continue;
                    buttons.add(parse_button(path_string, btn, btn_id, btn_id, null));
                }
            }
            data.buttons = buttons;

            List<DATA_Dialogue_Button> dynamic_buttons = new ArrayList<>();
            ConfigurationSection dynamic_section = config.getConfigurationSection("dynamic-buttons");
            if (dynamic_section != null) {
                for (String dyn_id : dynamic_section.getKeys(false)) {
                    ConfigurationSection dyn = dynamic_section.getConfigurationSection(dyn_id);
                    if (dyn == null) continue;
                    dynamic_buttons.add(parse_button(path_string, dyn, dyn_id, dyn_id, null));
                }
            }
            data.dynamic_buttons = dynamic_buttons;

            d_map.put(path_string, data);
        }

        dialogues.put(plugin_name, d_map);
    }

    private DATA_Dialogue_Button parse_button(String path_string, ConfigurationSection section, String id, String default_label, DATA_Dialogue_Button parent) {
        DATA_Dialogue_Button b = new DATA_Dialogue_Button();
        b.id      = id;
        b.type    = section.getString("type", "").toLowerCase();
        b.label   = section.getString("label",   parent != null ? parent.label   : default_label);
        b.tooltip = section.getString("tooltip", parent != null ? parent.tooltip : null);
        b.icon    = section.getString("icon",    parent != null ? parent.icon    : null);
        b.width   = section.getInt   ("width",   parent != null ? parent.width   : 150);

        ConfigurationSection actions_section = section.getConfigurationSection("actions");
        if (actions_section != null) {
            b.action_data = m_item.get_action_data(CORE_NAME, actions_section, path_string);
        } else if (parent != null) {
            b.action_data = parent.action_data;
        }

        if (parent == null) {
            ConfigurationSection variations_section = section.getConfigurationSection("variations");
            if (variations_section != null) {
                for (String variation_id : variations_section.getKeys(false)) {
                    ConfigurationSection variation_section = variations_section.getConfigurationSection(variation_id);
                    if (variation_section == null) {
                        utils.error_message("<red>Path: <yellow>" + path_string + "<gray> | <white>Button: <yellow>" + id + "<white> | Variation '<yellow>" + variation_id + "<white>' section is null or invalid.", null);
                        continue;
                    }
                    b.variations.put(variation_id, parse_button(path_string, variation_section, id, default_label, b));
                }
            }
        }
        return b;
    }

    private Sound parse_sound(ConfigurationSection section, String key, String path_string) {
        try {
            String string = section.getString(key);
            if (string == null || string.isEmpty()) return null;
            return utils.get_sound(string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>dialogue." + key + "<white>', invalid sound: <red>" + string);
        } catch (Exception t) {
            utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to parse 'dialogue." + key + "'.", t);
            return null;
        }
    }
}