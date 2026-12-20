package me.fivekfubi.raidcore.GUI;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.GUI.Data.*;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;
import java.util.*;

import static me.fivekfubi.raidcore.RaidCore.*;


public class MANAGER_GUI_loader {

    public final Map<String, Map<String, DATA_GUI>> guis = new HashMap<>();
    public final Map<String, Map<List<Integer>, String>> group_slot = new HashMap<>();
    public static int MAX_HISTORY = 14;

    public DATA_GUI get_gui_data(String plugin_name, String path){
        Map<String, DATA_GUI> map = guis.get(plugin_name);
        if (map == null) return null;
        if (!path.startsWith("GUIs/")){
            path = "GUIs/" + path;
        }
        return map.get(path);
    }
    public String get_slot_in_group(String plugin_name, int slot){
        Map<List<Integer>, String> map = group_slot.get(plugin_name);
        if (map != null){
            for (List<Integer> slots : map.keySet()){
                if (slots.contains(slot)){
                    return map.get(slots);
                }
            }
        }
        return null;
    }

    public void load_local(){
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        FileConfiguration config = config_data.config;

        MAX_HISTORY = config.getInt("gui.max-history", 14);
    }
    public void load_all(){
        for (String plugin_name : CORE.registered_plugins.keySet()){
            load(plugin_name);
        }
    }

    public void load(String plugin_name) {
        guis.remove(plugin_name);
        group_slot.remove(plugin_name);

        JavaPlugin plugin = CORE.registered_plugins.get(plugin_name);
        if (plugin == null) return;

        List<DATA_Config> configs = m_config.get_configs_from_root(plugin_name,"GUIs");
        if (configs == null || configs.isEmpty()) return;

        Map<String, DATA_GUI> g_map = new HashMap<>();

        for (DATA_Config config_data : configs) {
            if (config_data == null) continue;

            List<String> path = config_data.path;
            String path_string = config_data.string_path();
            FileConfiguration config = config_data.config;
            if (config == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to load GUI file: config is null.", null);
                continue;
            }
            if (config.getBoolean("template")) continue;
            config = resolve_extends(plugin_name, config_data, new HashSet<>());

            ConfigurationSection gui_section = config.getConfigurationSection("gui");
            if (gui_section == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'gui' section. Skipping file.", null);
                continue;
            }

            DATA_GUI gData = new DATA_GUI();

            String title = gui_section.getString("title");
            String placeholder_name = gui_section.getString("placeholder-name");
            if (title == null || title.isEmpty()) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Missing 'gui.title', defaulting to blank.", new Throwable().getStackTrace()[0]);
                title = " ";
            }
            if (placeholder_name == null || placeholder_name.isEmpty()) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Missing 'gui.placeholder-name'.", new Throwable().getStackTrace()[0]);
            }

            int raw_size = gui_section.getInt("size");
            int size = Math.max(1, Math.min(raw_size, 6));
            if (raw_size < 1 || raw_size > 6) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | 'gui.size' (" + raw_size + ") out of range 1-6, clamped to " + size + ".", new Throwable().getStackTrace()[0]);
            }

            List<Integer> used_slots = new ArrayList<>();
            long refresh_rate = gui_section.getLong("refresh-rate");
            long inactivity_timer = gui_section.getLong("inactivity-timer");
            List<String> inactivity_message = gui_section.getStringList("inactivity-message");
            try{
                String string = gui_section.getString("open-sound");
                if (string != null && !string.isEmpty()){
                    gData.sound_gui_open = utils.get_sound(string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>gui.open-sound<white>', invalid sound: <red>" + string);
                }
            }catch (Exception t){
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to parse 'gui.open-sound'.", t);
            }

            try{
                String string = gui_section.getString("close-sound");
                if (string != null && !string.isEmpty()){
                    gData.sound_gui_close = utils.get_sound(string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>gui.close-sound<white>', invalid sound: <red>" + string);
                }
            }catch (Exception t){
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to parse 'gui.close-sound'.", t);
            }

            try{
                String string = gui_section.getString("switch-sound");
                if (string != null && !string.isEmpty()){
                    gData.sound_gui_switch = utils.get_sound(string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>gui.switch-sound<white>', invalid sound: <red>" + string);
                }
            }catch (Exception t){
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to parse 'gui.switch-sound'.", t);
            }

            gData.path               = path;
            gData.path_string        = path_string;
            gData.title              = title;
            gData.placeholder_name   = placeholder_name;
            gData.size               = size;
            gData.refresh_rate       = refresh_rate;
            gData.inactivity_timer   = inactivity_timer;
            gData.inactivity_message = inactivity_message;

            ConfigurationSection gui_actions_section = config.getConfigurationSection("actions");
            if (gui_actions_section != null) {
                gData.action_data = m_item.get_action_data(CORE_NAME, gui_actions_section, path_string);
            }

            // -------------------------------------------------------------------------------------------------------------------
            // EMPTY SLOT ITEM
            // -------------------------------------------------------------------------------------------------------------------

            ConfigurationSection empty_slot_section = config.getConfigurationSection("empty-slots");
            if (empty_slot_section != null){
                Map<NamespacedKey, Object> container_data = new HashMap<>();
                container_data.put(NKEY.gui_item, "yes");
                container_data.put(NKEY.should_cancel, true);
                container_data.put(NKEY.item_variant, "gui");
                container_data.put(NKEY.file_plugin, plugin_name);
                container_data.put(NKEY.file_path, path_string);
                container_data.put(NKEY.gui_item_empty_slot, "yes");

                ItemStack item = null;
                Material material = null;
                try{
                    String material_string = empty_slot_section.getString("material");
                    if (material_string != null) {
                        if (material_string.contains(":")){
                            try{
                                String[] material_string_split = material_string.split(":");
                                material_string = material_string_split[0];

                                material = utils.get_material(material_string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>empty-slots.material<white>', invalid material: <red>" + material_string);

                                if (material == Material.PLAYER_HEAD){
                                    String extra = material_string_split[1];
                                    if (extra != null && extra.isEmpty()){
                                        item = utils.get_head_url(extra);
                                    }
                                }
                            }catch (Exception t){
                                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Malformed 'empty-slots.material' value: <yellow>" + material_string, t);
                            }
                        }else{
                            material = utils.get_material(material_string, "<white>Path: <yellow>" + path_string + "<gray> | <white>At '<yellow>empty-slots.material<white>', invalid material: <red>" + material_string);
                        }
                    } else {
                        utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | 'empty-slots' section present but missing 'material', defaulting to DIRT.", new Throwable().getStackTrace()[0]);
                    }
                }catch (Exception e){
                    utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to parse 'empty-slots.material'.", e);
                }

                if (material == null) material = Material.DIRT;
                if (item == null) item = new ItemStack(material, 1);

                int model_data = empty_slot_section.getInt("model-data");
                String name = empty_slot_section.getString("name");
                boolean hide_tooltip = empty_slot_section.getBoolean("hide-tooltip");

                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    PersistentDataContainer container = meta.getPersistentDataContainer();
                    utils.apply_container_data(container, container_data);

                    if (model_data > 0){
                        meta.setCustomModelData(model_data);
                    }

                    if (name != null) meta.displayName(Component.text(name));

                    if (hide_tooltip){
                        try {
                            Method method = meta.getClass().getMethod("setHideTooltip", boolean.class);
                            method.invoke(meta, true);
                        }catch (Throwable t) {
                            utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to apply 'empty-slots.hide-tooltip' (server version may not support hidden tooltips).", t);
                        }
                    }

                    item.setItemMeta(meta);
                } else {
                    utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | 'empty-slots' item has no ItemMeta, skipping name/model-data/tooltip.", new Throwable().getStackTrace()[0]);
                }
                gData.empty_slot_item = item;
            }

            // -------------------------------------------------------------------------------------------------------------------
            // GUI PAGES
            // -------------------------------------------------------------------------------------------------------------------

            ConfigurationSection groups_section = config.getConfigurationSection("groups");
            if (groups_section != null){
                Map<String, GUI_Group> groups = new HashMap<>();

                if (groups_section.getKeys(false).isEmpty()) {
                    utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | 'groups' section is present but empty. GUI will have no items.", new Throwable().getStackTrace()[0]);
                }

                for (String group_id : groups_section.getKeys(false)) {
                    GUI_Group gGroup = new GUI_Group();
                    gGroup.group_id = group_id;

                    // group / paged group;

                    ConfigurationSection group_section = groups_section.getConfigurationSection(group_id);
                    if (group_section == null) {
                        utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' has no valid section, skipping.", new Throwable().getStackTrace()[0]);
                        continue;
                    }
                    Map<Integer, GUI_Page> pages = new HashMap<>();

                    GUI_Group_settings group_settings = new GUI_Group_settings();

                    boolean is_paged = group_section.getKeys(false).stream()
                            .anyMatch(key -> key.matches("\\d+"));

                    ConfigurationSection settings_section = group_section.getConfigurationSection("settings");
                    if (settings_section != null) {
                        boolean fill_empty = settings_section.getBoolean("fill-empty");
                        group_settings.fill_empty = fill_empty;

                        if (settings_section.isString("repeat-last-page")
                                && settings_section.getString("repeat-last-page", "").equalsIgnoreCase("auto")) {
                            group_settings.repeat_last_page_auto = true;
                            group_settings.repeat_last_page = 0;
                        } else {
                            group_settings.repeat_last_page = settings_section.getInt("repeat-last-page");
                        }

                        ConfigurationSection switch_section = settings_section.getConfigurationSection("switch");
                        if (switch_section != null){
                            boolean auto = switch_section.getBoolean("auto");
                            List<String> order = new LinkedList<>(switch_section.getStringList("order"));
                            long delay = switch_section.getLong("delay");
                            boolean interact_stop = switch_section.getBoolean("interact.stop");
                            long interact_timer = switch_section.getLong("interact.timer");

                            if (auto && order.isEmpty()) {
                                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' has 'settings.switch.auto: true' but empty 'order' list.", new Throwable().getStackTrace()[0]);
                            }

                            group_settings.switch_enable              = auto;
                            group_settings.switch_order               = order;
                            group_settings.switch_delay               = delay;
                            group_settings.switch_interact_stop       = interact_stop;
                            group_settings.switch_interact_stop_timer = interact_timer;
                        }
                    }
                    gGroup.group_settings = group_settings;

                    ConfigurationSection group_actions_section = is_paged ? group_section.getConfigurationSection("actions") : null;
                    if (group_actions_section != null) {
                        gGroup.action_data = m_item.get_action_data(CORE_NAME, group_actions_section, path_string);
                    }

                    int page_number = 1;
                    if (is_paged){
                        for (String page_key : group_section.getKeys(false)){
                            if (!page_key.matches("\\d+")) continue;

                            GUI_Page gPage = new GUI_Page();
                            gPage.page_number = page_number;

                            ConfigurationSection items_section = group_section.getConfigurationSection(page_key);
                            if (items_section != null) {
                                if (items_section.getKeys(false).isEmpty()) {
                                    utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' page '<yellow>" + page_key + "<white>' has no items.", new Throwable().getStackTrace()[0]);
                                }

                                Map<String, GUI_Item> page_items = new HashMap<>();

                                for (String item_id : items_section.getKeys(false)) {
                                    ConfigurationSection item_section = items_section.getConfigurationSection(item_id);
                                    if (item_section == null) {
                                        utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' page '<yellow>" + page_key + "<white>' item '<yellow>" + item_id + "<white>' has no valid section, skipping.", new Throwable().getStackTrace()[0]);
                                        continue;
                                    }
                                    //
                                    GUI_Item gui_item = section_to_gui_item(plugin_name, item_section, path_string, group_id, page_number, item_id, "gui", null);
                                    if (gui_item == null) {
                                        utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' page '<yellow>" + page_key + "<white>' item '<yellow>" + item_id + "<white>' failed to load, skipping.", new Throwable().getStackTrace()[0]);
                                        continue;
                                    }
                                    List<Integer> slots = gui_item.slots;
                                    if (slots == null || slots.isEmpty()) {
                                        utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' page '<yellow>" + page_key + "<white>' item '<yellow>" + item_id + "<white>' has no valid slots.", new Throwable().getStackTrace()[0]);
                                    }
                                    used_slots.addAll(slots);
                                    group_slot.computeIfAbsent(plugin_name, k -> new HashMap<>());
                                    group_slot.get(plugin_name).put(slots, group_id);
                                    gui_item.item_id = item_id;
                                    //
                                    page_items.put(item_id, gui_item);
                                }
                                gPage.items = page_items;
                            } else {
                                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' page '<yellow>" + page_key + "<white>' has no valid section.", new Throwable().getStackTrace()[0]);
                            }
                            pages.put(page_number, gPage);
                            page_number++;
                        }
                    }else{
                        GUI_Page gPage = new GUI_Page();
                        gPage.page_number = page_number;

                        Map<String, GUI_Item> page_items = new HashMap<>();
                        //
                        GUI_Item gui_item = section_to_gui_item(plugin_name, group_section, path_string, group_id, page_number, group_id, "gui", null);
                        if (gui_item == null) {
                            utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' (non-paged) failed to load its item.", new Throwable().getStackTrace()[0]);
                        } else {
                            List<Integer> slots = gui_item.slots;
                            if (slots == null || slots.isEmpty()) {
                                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' has no valid slots.", new Throwable().getStackTrace()[0]);
                            }
                            used_slots.addAll(slots);
                            group_slot.computeIfAbsent(plugin_name, k -> new HashMap<>());
                            group_slot.get(plugin_name).put(slots, group_id);
                            gui_item.item_id = group_id;
                            //
                            page_items.put(group_id, gui_item);
                        }
                        gPage.items = page_items;
                        pages.put(page_number, gPage);
                        page_number++;
                    }

                    if (group_settings.repeat_last_page > 0 && !pages.isEmpty()) {
                        GUI_Page last_page = pages.get(page_number - 1);
                        if (last_page == null || last_page.items == null || last_page.items.isEmpty()) {
                            utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Group '<yellow>" + group_id + "<white>' has 'repeat-last-page' set but the last page has no items to repeat.", new Throwable().getStackTrace()[0]);
                        } else {
                            for (int r = 0; r < group_settings.repeat_last_page; r++) {
                                GUI_Page repeated = new GUI_Page();
                                repeated.page_number = page_number;

                                Map<String, GUI_Item> repeated_items = new HashMap<>();
                                for (Map.Entry<String, GUI_Item> entry : last_page.items.entrySet()) {
                                    GUI_Item original_item = entry.getValue();
                                    GUI_Item copied_item = original_item.clone();
                                    copied_item.start_index = original_item.slots.size() * (r + 1);
                                    repeated_items.put(entry.getKey(), copied_item);
                                }

                                repeated.items = repeated_items;
                                pages.put(page_number, repeated);
                                page_number++;
                            }
                        }
                    }
                    //

                    gGroup.pages = pages;

                    //
                    groups.put(group_id, gGroup);
                }
                gData.item_groups = groups;
            } else {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | No 'groups' section found. GUI will have no items.", new Throwable().getStackTrace()[0]);
            }
            gData.used_slots = used_slots;
            g_map.put(path_string, gData);
        }
        guis.put(plugin_name, g_map);
    }

    public FileConfiguration resolve_extends(String plugin_name, DATA_Config config_data, Set<String> chain) {
        FileConfiguration config = config_data.config;
        String path_string = config_data.string_path();

        String extends_path = config.getString("extends");
        if (extends_path == null || extends_path.isEmpty()) return config;

        if (!extends_path.startsWith("GUIs/")) {
            extends_path = "GUIs/" + extends_path;
        }
        if (!chain.add(path_string)) {
            utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Circular 'extends' at <yellow>" + extends_path, null);
            return config;
        }

        DATA_Config base_data = m_config.get_config_data(plugin_name, new ArrayList<>(Arrays.asList(extends_path.split("/"))));
        if (base_data == null || base_data.config == null) {
            utils.error_message("<red>Path: <yellow>" + path_string + "<white> | 'extends' file not found: <yellow>" + extends_path, null);
            return config;
        }

        YamlConfiguration merged = new YamlConfiguration();
        merge_config(merged, resolve_extends(plugin_name, base_data, chain));

        for (String group_id : config.getStringList("remove-groups")) {
            merged.set("groups." + group_id, null);
        }

        merge_config(merged, config);
        return merged;
    }

    public void merge_config(YamlConfiguration target, ConfigurationSection source) {
        for (String key : source.getKeys(true)) {
            if (key.equals("extends") || key.equals("template") || key.equals("remove-groups")) continue;
            if (source.isConfigurationSection(key)) continue;
            target.set(key, source.get(key));
        }
    }

    public GUI_Item section_to_gui_item(String plugin_name, ConfigurationSection section, String path_string, String group_id, int page_number, String item_id, String variant, String variation_id) {
        if (section == null) return null;

        GUI_Item g_item = new GUI_Item();
        g_item.item_id = item_id;
        try {
            g_item.container_data = new HashMap<>();

            g_item.container_data.put(NKEY.gui_item, "yes");
            g_item.container_data.put(NKEY.should_cancel, true);
            g_item.container_data.put(NKEY.item_variant, variant);
            g_item.container_data.put(NKEY.file_plugin, plugin_name);
            g_item.container_data.put(NKEY.file_path, path_string);
            g_item.container_data.put(NKEY.gui_item_group, group_id);
            g_item.container_data.put(NKEY.gui_item_id, item_id);
            g_item.container_data.put(NKEY.gui_item_page, page_number);
            if (variation_id != null){
                g_item.container_data.put(NKEY.item_variant_id, variation_id);
                section = section.getConfigurationSection("variations." + variation_id);
                if (section == null){
                    utils.error_message("<red>Path: <yellow>" + path_string + "<gray> | <white>Item: <yellow>" + item_id + "<white> | Variation '<yellow>" + variation_id + "<white>' section is null or invalid.", null);
                    return null;
                }
            }

            String raw_item_type = section.getString("item-type", "none");
            int item_type_end = raw_item_type.indexOf(' ');
            g_item.item_type = item_type_end == -1
                    ? raw_item_type.toLowerCase()
                    : raw_item_type.substring(0, item_type_end).toLowerCase() + raw_item_type.substring(item_type_end);
            g_item.model_data = section.getInt("model-data");
            g_item.enchants = utils.get_enchants(section.getStringList("enchants"), path_string);
            g_item.flags = utils.get_item_flags(section.getStringList("flags"), path_string);
            g_item.item = utils.get_item(section.getString("material"), path_string);
            g_item.name = section.getString("name");
            g_item.lore = section.getStringList("lore");
            g_item.hide_tooltip = section.getBoolean("hide-tooltip");

            if (g_item.item_type.contains(" ")) {
                int type_end = g_item.item_type.indexOf(' ');
                String type_args = g_item.item_type.substring(type_end + 1).trim();
                g_item.item_type = g_item.item_type.substring(0, type_end);
                g_item.extra_data = type_args.isEmpty() ? null : type_args;

                // engine rule kept as before: a number in the 1st or 2nd argument is the start index
                String[] args = type_args.split("\\s+");
                for (int i = 0; i < Math.min(args.length, 2); i++) {
                    try {
                        g_item.start_index = Integer.parseInt(args[i]);
                    } catch (NumberFormatException ignored) {}
                }
            }


            g_item.slots = new ArrayList<>();
            List<String> slotStrings = section.getStringList("slots");
            for (String s : slotStrings) {
                if (s.contains("-")) {
                    String[] parts = s.split("-");
                    try {
                        int start = Integer.parseInt(parts[0].trim());
                        int end = Integer.parseInt(parts[1].trim());
                        for (int i = start; i <= end; i++) {
                            g_item.slots.add(i);
                        }
                    } catch (Throwable t) {
                        utils.error_message("<red>Gui error. ", t);
                    }
                } else {
                    try {
                        g_item.slots.add(Integer.parseInt(s.trim()));
                    } catch (Throwable t) {
                        utils.error_message("<red>Gui error. ", t);
                    }
                }
            }

            g_item.amount = section.getInt("amount");
            g_item.gradual_amount = section.getBoolean("gradual-amount");
            g_item.gradual_model_data = section.getBoolean("gradual-model-data");

            if (g_item.amount > 0){
                g_item.item.setAmount(g_item.amount);
            }

            // --

            ConfigurationSection actions_section = section.getConfigurationSection("actions");
            if (actions_section != null){
                g_item.action_data = m_item.get_action_data(CORE_NAME, actions_section, path_string);
            }

            ItemMeta meta = g_item.item.getItemMeta();
            if (meta != null) {
                PersistentDataContainer container = meta.getPersistentDataContainer();
                utils.apply_container_data(container, g_item.container_data);
                if (g_item.model_data > 0){
                    meta.setCustomModelData(g_item.model_data);
                }
                if (g_item.hide_tooltip) {
                    try {
                        Method method = meta.getClass().getMethod("setHideTooltip", boolean.class);
                        method.invoke(meta, true);
                    } catch (Exception ignored) {
                    }
                }
                for (Map.Entry<Enchantment, Integer> entry : g_item.enchants.entrySet()) {
                    meta.addEnchant(entry.getKey(), entry.getValue(), true);
                }

                for (ItemFlag flag : g_item.flags) {
                    meta.addItemFlags(flag);
                }
            }
            g_item.item.setItemMeta(meta);
            //item.addUnsafeEnchantments(enchants);

            g_item.variations = new HashMap<>();
            ConfigurationSection v_section = section.getConfigurationSection("variations");
            if (v_section != null) {
                for (String var_id : v_section.getKeys(false)) {
                    ConfigurationSection variation_section = v_section.getConfigurationSection(var_id);
                    if (variation_section == null) {
                        continue;
                    }

                    GUI_Item variation = section_to_gui_item(plugin_name, section, path_string, group_id, page_number, item_id, variant, var_id);
                    g_item.variations.put(var_id, variation);
                }
            }

            return g_item;
        }catch (Throwable t){
            utils.error_message("<red>Path: <yellow>" + path_string + "<gray> | <white>Group: <yellow>" + group_id + "<gray> | <white>Page: <yellow>" + page_number + "<gray> | <white>Item: <yellow>" + item_id + "<gray> | <white>Variant: <yellow>" + variant + "<white> | Failed to load GUI item.", t);
            return null;
        }
    }

}
