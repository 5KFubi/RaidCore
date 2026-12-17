package me.fivekfubi.raidcore.Hologram;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_active;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_click;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
import org.bukkit.entity.Interaction;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_line;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_placed;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_state;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import static me.fivekfubi.raidcore.EVENT_TYPE.*;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Hologram {

    public static final int PLACED_CHECK_INTERVAL = 20;

    public final Map<String, Map<String, DATA_Hologram>> holograms = Collections.synchronizedMap(new HashMap<>());
    public final Map<String, DATA_Hologram_placed> placed_cache = new ConcurrentHashMap<>();
    private final Map<String, DATA_Hologram_active> placed_active = new HashMap<>();
    private final List<DATA_Hologram_active> active = new ArrayList<>();
    private final Map<String, DATA_Hologram_active> named = new HashMap<>();
    private BukkitTask timer = null;
    private int timer_ticks = 0;

    public String default_text = "New line";
    public String default_place_mode = "link";

    public final Map<UUID, DATA_Hologram_click> hitboxes = new HashMap<>();
    public final List<String> CLICK_TYPES = new ArrayList<>(List.of(
            LEFT_CLICK, RIGHT_CLICK, SNEAK_LEFT_CLICK, SNEAK_RIGHT_CLICK, SPRINT_LEFT_CLICK, SPRINT_RIGHT_CLICK
    ));


    @FunctionalInterface
    public interface HANDLER_Hologram_property<T> {
        boolean handle(T target, String value);
    }

    public interface HANDLER_Hologram_type {
        Entity spawn(Location location, DATA_Hologram_line line, boolean global, Component text);
        void set_text(Entity entity, Component text);
    }

    public final Map<String, HANDLER_Hologram_type> TYPE_HANDLERS = new LinkedHashMap<>();
    public final Map<String, HANDLER_Hologram_property<DATA_Hologram>> SETTING_HANDLERS = new LinkedHashMap<>();
    public final Map<String, HANDLER_Hologram_property<DATA_Hologram_line>> LINE_HANDLERS = new LinkedHashMap<>();

    public void register_type(String name, HANDLER_Hologram_type handler) {
        TYPE_HANDLERS.put(name.toLowerCase(Locale.ROOT), handler);
    }

    public void register_setting(String name, HANDLER_Hologram_property<DATA_Hologram> handler) {
        SETTING_HANDLERS.put(name, handler);
    }

    public void register_line_property(String name, HANDLER_Hologram_property<DATA_Hologram_line> handler) {
        LINE_HANDLERS.put(name, handler);
    }

    private void register_setting_number(String name, BiConsumer<DATA_Hologram, Double> setter) {
        register_setting(name, (data, val) -> {
            Double number = parse_number(val);
            if (number == null) return false;
            setter.accept(data, number);
            return true;
        });
    }

    private void register_line_number(String name, BiConsumer<DATA_Hologram_line, Double> setter) {
        register_line_property(name, (line, val) -> {
            Double number = parse_number(val);
            if (number == null) return false;
            setter.accept(line, number);
            return true;
        });
    }

    private void register_line_boolean(String name, BiConsumer<DATA_Hologram_line, Boolean> setter) {
        register_line_property(name, (line, val) -> {
            Boolean bool = parse_boolean(val);
            if (bool == null) return false;
            setter.accept(line, bool);
            return true;
        });
    }

    public Double parse_number(String value) {
        try {
            double number = Double.parseDouble(value.trim());
            return Double.isNaN(number) || Double.isInfinite(number) ? null : number;
        } catch (Throwable t) {
            return null;
        }
    }

    public Boolean parse_boolean(String value) {
        String lower = value.trim().toLowerCase(Locale.ROOT);
        if (lower.equals("true")) return true;
        if (lower.equals("false")) return false;
        return null;
    }

    public <E extends Enum<E>> E parse_enum(Class<E> type, String value) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (Throwable t) {
            return null;
        }
    }

    public Color parse_color(String value) {
        String hex = value.trim().replace("#", "");
        try {
            if (hex.length() == 6) return Color.fromRGB(Integer.parseInt(hex, 16));
            if (hex.length() == 8) return Color.fromARGB((int) Long.parseLong(hex, 16));
        } catch (Throwable ignored) {}
        return null;
    }

    public int parse_line_index(String value, int size) {
        try {
            int number = Integer.parseInt(value.trim());
            return number >= 1 && number <= size ? number - 1 : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public List<String> get_property_suggestions(String name) {
        List<String> list = new ArrayList<>();
        switch (name) {
            case "type" -> list.addAll(TYPE_HANDLERS.keySet());
            case "global-render", "display.shadow", "display.see-through", "stand.small" -> list.addAll(List.of("true", "false"));
            case "display.billboard" -> {
                for (Display.Billboard billboard : Display.Billboard.values()) list.add(billboard.name());
            }
            case "display.alignment" -> {
                for (TextDisplay.TextAlignment alignment : TextDisplay.TextAlignment.values()) list.add(alignment.name());
            }
            case "display.background" -> list.addAll(List.of("default", "transparent", "<#RRGGBB>", "<#AARRGGBB>", "#000000"));
            case "text" -> list.add("<text>");
            case "condition" -> list.add("<condition>");
            case "refresh-rate" -> list.addAll(List.of("<whole-number-ticks>", "1", "4", "20"));
            case "view-range" -> list.addAll(List.of("<blocks>", "16", "48"));
            case "offset.x", "offset.y", "offset.z", "hitbox.offset.x", "hitbox.offset.y", "hitbox.offset.z" -> list.addAll(List.of("<decimal-blocks>", "0.0", "0.5", "-0.5"));
            case "spacing" -> list.addAll(List.of("<decimal-blocks>", "0.3", "0.5"));
            case "hitbox.width" -> list.addAll(List.of("<decimal-blocks>", "1.5"));
            case "hitbox.height" -> list.addAll(List.of("<decimal-blocks>", "0.3"));
            case "display.line-width" -> list.addAll(List.of("<whole-number-pixels>", "200"));
            case "display.text-opacity" -> list.addAll(List.of("<-1-to-255>", "-1", "128", "255"));
            case "display.scale" -> list.addAll(List.of("<decimal>", "0.5", "1.0", "2.0"));
            case "display.brightness.block", "display.brightness.sky" -> list.addAll(List.of("<-1-to-15>", "-1", "15"));
            case "display.view-range" -> list.addAll(List.of("<decimal-multiplier>", "0", "1.0"));
        }
        return list;
    }

    public boolean is_valid_id(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]+");
    }


    public void register_default() {
        register_type("stand", new HANDLER_Hologram_type() {
            @Override
            public Entity spawn(Location location, DATA_Hologram_line line, boolean global, Component text) {
                return location.getWorld().spawn(location, ArmorStand.class, stand -> {
                    stand.setVisibleByDefault(global);
                    stand.setPersistent(false);
                    stand.setInvisible(true);
                    stand.setMarker(true);
                    stand.setGravity(false);
                    stand.setInvulnerable(true);
                    stand.setSilent(true);
                    stand.setBasePlate(false);
                    stand.setSmall(line.stand_small);
                    stand.customName(text);
                    stand.setCustomNameVisible(true);
                });
            }

            @Override
            public void set_text(Entity entity, Component text) {
                if (entity instanceof ArmorStand stand) stand.customName(text);
            }
        });

        register_type("display", new HANDLER_Hologram_type() {
            @Override
            public Entity spawn(Location location, DATA_Hologram_line line, boolean global, Component text) {
                return location.getWorld().spawn(location, TextDisplay.class, display -> {
                    display.setVisibleByDefault(global);
                    display.setPersistent(false);
                    display.text(text);
                    display.setBillboard(line.billboard);
                    display.setShadowed(line.shadow);
                    display.setSeeThrough(line.see_through);
                    display.setAlignment(line.alignment);
                    display.setLineWidth(line.line_width);
                    if (line.text_opacity >= 0) display.setTextOpacity((byte) line.text_opacity);
                    if (line.background != null) display.setBackgroundColor(line.background);
                    if (line.view_range > 0.0) display.setViewRange((float) line.view_range);
                    if (line.brightness_block >= 0 || line.brightness_sky >= 0) {
                        display.setBrightness(new Display.Brightness(Math.max(0, line.brightness_block), Math.max(0, line.brightness_sky)));
                    }
                    if (line.scale != 1.0) {
                        float scale = (float) line.scale;
                        display.setTransformation(new Transformation(
                                new Vector3f(0.0f, 0.0f, 0.0f),
                                new AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f),
                                new Vector3f(scale, scale, scale),
                                new AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f)
                        ));
                    }
                });
            }

            @Override
            public void set_text(Entity entity, Component text) {
                if (entity instanceof TextDisplay display) display.text(text);
            }
        });

        register_setting("type", (data, val) -> {
            String type = val.toLowerCase(Locale.ROOT);
            if (!TYPE_HANDLERS.containsKey(type)) return false;
            data.type = type;
            return true;
        });
        register_setting_number("refresh-rate", (data, number) -> data.refresh_rate = Math.max(1, number.intValue()));
        register_setting_number("view-range", (data, number) -> data.view_range = Math.max(1.0, number));
        register_setting_number("offset.x", (data, number) -> data.offset_x = number);
        register_setting_number("offset.y", (data, number) -> data.offset_y = number);
        register_setting_number("offset.z", (data, number) -> data.offset_z = number);
        register_setting("condition", (data, val) -> {
            data.condition = val;
            return true;
        });

        register_line_property("text", (line, val) -> {
            line.text = val;
            return true;
        });
        register_line_property("type", (line, val) -> {
            String type = val.toLowerCase(Locale.ROOT);
            if (!TYPE_HANDLERS.containsKey(type)) return false;
            line.type = type;
            return true;
        });
        register_line_number("spacing", (line, number) -> line.spacing = number);
        register_line_number("offset.x", (line, number) -> line.offset_x = number);
        register_line_number("offset.y", (line, number) -> line.offset_y = number);
        register_line_number("offset.z", (line, number) -> line.offset_z = number);
        register_line_boolean("global-render", (line, bool) -> line.global = bool);
        register_line_property("condition", (line, val) -> {
            line.condition = val;
            return true;
        });
        register_line_property("display.billboard", (line, val) -> {
            Display.Billboard billboard = parse_enum(Display.Billboard.class, val);
            if (billboard == null) return false;
            line.billboard = billboard;
            return true;
        });
        register_line_property("display.background", (line, val) -> {
            String lower = val.trim().toLowerCase(Locale.ROOT);
            if (lower.equals("default")) {
                line.background = null;
                return true;
            }
            if (lower.equals("transparent")) {
                line.background = Color.fromARGB(0, 0, 0, 0);
                return true;
            }
            Color color = parse_color(val);
            if (color == null) return false;
            line.background = color;
            return true;
        });
        register_line_boolean("display.shadow", (line, bool) -> line.shadow = bool);
        register_line_boolean("display.see-through", (line, bool) -> line.see_through = bool);
        register_line_property("display.alignment", (line, val) -> {
            TextDisplay.TextAlignment alignment = parse_enum(TextDisplay.TextAlignment.class, val);
            if (alignment == null) return false;
            line.alignment = alignment;
            return true;
        });
        register_line_number("display.line-width", (line, number) -> line.line_width = Math.max(1, number.intValue()));
        register_line_number("display.text-opacity", (line, number) -> line.text_opacity = Math.max(-1, Math.min(255, number.intValue())));
        register_line_number("display.scale", (line, number) -> line.scale = Math.max(0.01, number));
        register_line_number("display.brightness.block", (line, number) -> line.brightness_block = Math.max(-1, Math.min(15, number.intValue())));
        register_line_number("display.brightness.sky", (line, number) -> line.brightness_sky = Math.max(-1, Math.min(15, number.intValue())));
        register_line_number("display.view-range", (line, number) -> line.view_range = Math.max(0.0, number));
        register_line_boolean("stand.small", (line, bool) -> line.stand_small = bool);
        register_line_number("hitbox.width", (line, number) -> line.hitbox_width = Math.max(0.01, number));
        register_line_number("hitbox.height", (line, number) -> line.hitbox_height = Math.max(0.01, number));
        register_line_number("hitbox.offset.x", (line, number) -> line.hitbox_x = number);
        register_line_number("hitbox.offset.y", (line, number) -> line.hitbox_y = number);
        register_line_number("hitbox.offset.z", (line, number) -> line.hitbox_z = number);
    }


    public DATA_Hologram get_hologram_data(String plugin_name, String path) {
        Map<String, DATA_Hologram> map = holograms.get(plugin_name);
        if (map == null) return null;
        if (!path.startsWith("Holograms/")) {
            path = "Holograms/" + path;
        }
        return map.get(path);
    }

    public DATA_Hologram get_placed_data(DATA_Hologram_placed placed) {
        if (placed.linked) return get_hologram_data(placed.plugin, placed.path);
        if (placed.hologram == null) {
            placed.hologram = deserialize(placed.data, placed.id);
            placed.hologram.plugin = placed.plugin;
        }
        return placed.hologram;
    }

    public void load() {
        stop_all();
        placed_active.clear();

        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        default_text = config_data.config.getString("hologram.default-text", "New line");
        default_place_mode = config_data.config.getString("hologram.default-place-mode", "link").toLowerCase(Locale.ROOT);

        for (String plugin_name : CORE.registered_plugins.keySet()) {
            load(plugin_name);
        }
        if (!placed_cache.isEmpty()) start_timer();
    }

    public void load(String plugin_name) {
        holograms.remove(plugin_name);

        JavaPlugin plugin = CORE.registered_plugins.get(plugin_name);
        if (plugin == null) return;

        List<DATA_Config> configs = m_config.get_configs_from_root(plugin_name, "Holograms");
        if (configs == null || configs.isEmpty()) return;

        Map<String, DATA_Hologram> hologram_map = new HashMap<>();

        for (DATA_Config config_data : configs) {
            if (config_data == null) continue;

            String path_string = config_data.string_path();
            FileConfiguration config = config_data.config;
            if (config == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to load hologram file: config is null.", null);
                continue;
            }

            ConfigurationSection section = config.getConfigurationSection("hologram");
            if (section == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'hologram' section. Skipping file.", null);
                continue;
            }

            DATA_Hologram data = read_hologram(section, path_string, path_string);
            data.plugin = plugin_name;
            if (data.lines.isEmpty()) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | No lines, skipping file.", new Throwable().getStackTrace()[0]);
                continue;
            }
            hologram_map.put(path_string, data);
        }

        holograms.put(plugin_name, hologram_map);
    }

    public DATA_Hologram read_hologram(ConfigurationSection section, String id, String info) {
        DATA_Hologram data = new DATA_Hologram();
        data.id = id;
        apply_properties(data, section, SETTING_HANDLERS, data.raw, "lines", info);
        read_actions(section, data.actions_raw);
        data.actions = build_actions(data.actions_raw, info);

        ConfigurationSection lines_section = section.getConfigurationSection("lines");
        if (lines_section == null) return data;

        for (String line_id : lines_section.getKeys(false)) {
            ConfigurationSection line_section = lines_section.getConfigurationSection(line_id);
            if (line_section == null) {
                utils.warn_message("<white>Path: <yellow>" + info + "<white> | Line '<yellow>" + line_id + "<white>' has no valid section, skipping.", new Throwable().getStackTrace()[0]);
                continue;
            }

            DATA_Hologram_line line = new DATA_Hologram_line();
            apply_properties(line, line_section, LINE_HANDLERS, line.raw, null, info + " -> line " + line_id);
            read_actions(line_section, line.actions_raw);
            line.actions = build_actions(line.actions_raw, info + "|line " + line_id);
            data.lines.add(line);
        }
        return data;
    }

    public void read_actions(ConfigurationSection section, Map<String, Object> raw) {
        ConfigurationSection actions_section = section.getConfigurationSection("actions");
        if (actions_section == null) return;
        for (String key : actions_section.getKeys(true)) {
            if (!actions_section.isConfigurationSection(key)) raw.put(key, actions_section.get(key));
        }
    }

    public DATA_Action build_actions(Map<String, Object> raw, String path) {
        if (raw.isEmpty()) return null;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            yaml.set("actions." + entry.getKey(), entry.getValue());
        }
        return m_item.get_action_data(CORE_NAME, yaml.getConfigurationSection("actions"), path);
    }

    private <T> void apply_properties(T target, ConfigurationSection section, Map<String, HANDLER_Hologram_property<T>> handlers, Map<String, String> raw, String ignored, String info) {
        for (String key : section.getKeys(true)) {
            if (section.isConfigurationSection(key)) continue;
            if (ignored != null && (key.equals(ignored) || key.startsWith(ignored + "."))) continue;
            if (key.equals("actions") || key.startsWith("actions.")) continue;

            HANDLER_Hologram_property<T> handler = handlers.get(key);
            if (handler == null) {
                utils.warn_message("<white>Path: <yellow>" + info + "<white> | Unknown option '<yellow>" + key + "<white>', ignoring.", new Throwable().getStackTrace()[0]);
                continue;
            }

            String val = section.getString(key);
            if (val == null) continue;

            if (!handler.handle(target, val)) {
                utils.warn_message("<white>Path: <yellow>" + info + "<white> | Invalid value '<yellow>" + val + "<white>' at '<yellow>" + key + "<white>', ignoring.", new Throwable().getStackTrace()[0]);
                continue;
            }
            raw.put(key, val);
        }
    }

    private <T> boolean apply_property(T target, Map<String, HANDLER_Hologram_property<T>> handlers, Map<String, String> raw, String name, String value) {
        HANDLER_Hologram_property<T> handler = handlers.get(name);
        if (handler == null || value == null || !handler.handle(target, value)) return false;
        raw.put(name, value);
        return true;
    }

    public String serialize(DATA_Hologram data) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, String> entry : data.raw.entrySet()) {
            yaml.set("hologram." + entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Object> entry : data.actions_raw.entrySet()) {
            yaml.set("hologram.actions." + entry.getKey(), entry.getValue());
        }
        for (int i = 0; i < data.lines.size(); i++) {
            DATA_Hologram_line line = data.lines.get(i);
            String prefix = "hologram.lines." + (i + 1) + ".";
            if (line.raw.isEmpty()) yaml.set(prefix + "text", line.text);
            for (Map.Entry<String, String> entry : line.raw.entrySet()) {
                yaml.set(prefix + entry.getKey(), entry.getValue());
            }
            for (Map.Entry<String, Object> entry : line.actions_raw.entrySet()) {
                yaml.set(prefix + "actions." + entry.getKey(), entry.getValue());
            }
        }
        return yaml.saveToString();
    }

    public DATA_Hologram deserialize(String text, String id) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (text != null && !text.isEmpty()) yaml.loadFromString(text);
        } catch (Throwable t) {
            utils.error_message("<white>Failed to read placed hologram data.", t);
        }

        ConfigurationSection section = yaml.getConfigurationSection("hologram");
        if (section == null) return new DATA_Hologram();
        return read_hologram(section, "placed", "placed:" + id);
    }


    public DATA_Hologram_active spawn(String plugin_name, String path, Location location) {
        return spawn(plugin_name, path, location, null, null);
    }

    public DATA_Hologram_active spawn(String plugin_name, String path, Entity entity) {
        return spawn(plugin_name, path, null, entity, null);
    }

    public DATA_Hologram_active spawn(String plugin_name, String path, Location location, Entity entity, HOLDER holder) {
        DATA_Hologram data = get_hologram_data(plugin_name, path);
        if (data == null) {
            utils.console_message("<dark_gray>[<red>HOLOGRAM<dark_gray>] <white>Hologram not found: <yellow>" + plugin_name + ":" + path);
            return null;
        }
        return spawn(data, location, entity, holder);
    }

    public DATA_Hologram_active spawn(DATA_Hologram data, Location location, Entity entity, HOLDER holder) {
        Location base = location != null ? location : (entity != null ? entity.getLocation() : null);
        if (data == null || base == null || base.getWorld() == null) return null;

        DATA_Hologram_active hologram = new DATA_Hologram_active();
        hologram.data   = data;
        hologram.world  = base.getWorld();
        hologram.base   = base.clone();
        hologram.follow = location == null ? entity : null;
        hologram.owner  = entity != null ? entity.getUniqueId() : null;
        hologram.holder = holder != null ? holder : new HOLDER();

        active.add(hologram);
        start_timer();
        return hologram;
    }

    public void show(String plugin_name, String path, String id, Entity target, Location location, boolean follow, boolean private_view, long duration, HOLDER holder) {
        DATA_Hologram_active hologram = spawn(plugin_name, path, follow ? null : location, target, holder);
        if (hologram == null) return;

        if (follow) hologram.offset = location.toVector().subtract(target.getLocation().toVector());
        if (private_view && target instanceof Player) hologram.viewer = target.getUniqueId();

        if (id != null) {
            DATA_Hologram_active previous = named.get(target.getUniqueId() + ":" + id);
            if (previous != null) stop(previous);
            named.put(target.getUniqueId() + ":" + id, hologram);
        }
        if (duration > 0) Bukkit.getScheduler().runTaskLater(CORE, () -> stop(hologram), duration);
    }

    public void remove_named(UUID owner, String id) {
        DATA_Hologram_active hologram = named.get(owner + ":" + id);
        if (hologram != null) stop(hologram);
    }

    public void remove(Object handle) {
        if (handle instanceof DATA_Hologram_active hologram) stop(hologram);
    }

    public int remove_owner(UUID owner) {
        int count = 0;
        for (DATA_Hologram_active hologram : new ArrayList<>(active)) {
            if (hologram.stopped || !owner.equals(hologram.owner)) continue;
            stop(hologram);
            count++;
        }
        return count;
    }

    public int stop_all() {
        int count = 0;
        for (DATA_Hologram_active hologram : new ArrayList<>(active)) {
            if (hologram.stopped) continue;
            stop(hologram);
            count++;
        }
        placed_active.clear();
        return count;
    }

    private void stop(DATA_Hologram_active hologram) {
        if (hologram.stopped) return;
        hologram.stopped = true;
        named.values().remove(hologram);
        despawn(hologram);
    }


    private void start_timer() {
        if (timer == null) timer = Bukkit.getScheduler().runTaskTimer(CORE, this::tick, 1L, 1L);
    }

    private void tick() {
        Iterator<DATA_Hologram_active> iterator = active.iterator();
        while (iterator.hasNext()) {
            DATA_Hologram_active hologram = iterator.next();
            if (hologram.stopped) {
                iterator.remove();
                continue;
            }

            if (hologram.tick % hologram.data.refresh_rate == 0) {
                boolean keep;
                try {
                    keep = update(hologram);
                } catch (Throwable t) {
                    utils.error_message("<white>Hologram update failed, stopping: <yellow>" + hologram.data.id, t);
                    keep = false;
                }
                if (!keep) {
                    stop(hologram);
                    iterator.remove();
                    continue;
                }
            }
            hologram.tick++;
        }

        timer_ticks++;
        if (timer_ticks % PLACED_CHECK_INTERVAL == 0) check_placed();

        if (active.isEmpty() && placed_cache.isEmpty() && timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    private boolean update(DATA_Hologram_active hologram) {
        DATA_Hologram data = hologram.data;

        if (hologram.follow != null) {
            if (!hologram.follow.isValid()) return false;
            hologram.world = hologram.follow.getWorld();
            hologram.base = hologram.follow.getLocation().add(hologram.offset);
        }

        while (hologram.states.size() < data.lines.size()) hologram.states.add(new DATA_Hologram_state());
        while (hologram.states.size() > data.lines.size()) {
            clear_state(hologram.states.remove(hologram.states.size() - 1));
        }

        List<Player> viewers = get_viewers(hologram);
        if (viewers.isEmpty()) {
            for (DATA_Hologram_state state : hologram.states) clear_state(state);
            return true;
        }

        double y = hologram.base.getY() + data.offset_y;
        for (int i = 0; i < data.lines.size(); i++) {
            DATA_Hologram_line line = data.lines.get(i);
            DATA_Hologram_state state = hologram.states.get(i);
            if (i > 0) y -= line.spacing;

            HANDLER_Hologram_type type = TYPE_HANDLERS.get(line.type != null ? line.type : data.type);
            if (type == null) continue;

            Location location = new Location(
                    hologram.world,
                    hologram.base.getX() + data.offset_x + line.offset_x,
                    y + line.offset_y,
                    hologram.base.getZ() + data.offset_z + line.offset_z
            );
            if (!location.isChunkLoaded()) continue;
            sync_hitbox(hologram, state, line, location);

            if (line.global && hologram.viewer == null) {
                HOLDER line_holder = new HOLDER(hologram.holder.get_data());
                if (!line.condition.isEmpty() && !utils.evaluate_condition(line.condition, line_holder)) {
                    remove_entity(state.shared);
                    state.shared = null;
                    continue;
                }
                String text = m_placeholder.replace_placeholders_string(line.text, line_holder);
                state.shared = sync_entity(state, state.shared, type, line, location, text, true, null);
                continue;
            }

            Set<UUID> present = new HashSet<>();
            for (Player viewer : viewers) {
                HOLDER viewer_holder = new HOLDER(hologram.holder.get_data());
                viewer_holder.set(NKEY.player.getKey(), viewer);
                if (!line.condition.isEmpty() && !utils.evaluate_condition(line.condition, viewer_holder)) continue;

                present.add(viewer.getUniqueId());
                String text = m_placeholder.replace_placeholders_string(line.text, viewer_holder);
                Entity entity = sync_entity(state, state.viewers.get(viewer.getUniqueId()), type, line, location, text, false, viewer);
                if (entity != null) state.viewers.put(viewer.getUniqueId(), entity);
            }

            Iterator<Map.Entry<UUID, Entity>> iterator = state.viewers.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Entity> entry = iterator.next();
                if (present.contains(entry.getKey())) continue;
                state.last_text.remove(entry.getValue().getUniqueId());
                remove_entity(entry.getValue());
                iterator.remove();
            }
        }
        return true;
    }

    private List<Player> get_viewers(DATA_Hologram_active hologram) {
        List<Player> viewers = new ArrayList<>();
        double range = hologram.data.view_range * hologram.data.view_range;

        for (Player player : hologram.world.getPlayers()) {
            if (hologram.viewer != null && !player.getUniqueId().equals(hologram.viewer)) continue;
            if (player.getLocation().distanceSquared(hologram.base) > range) continue;

            if (!hologram.data.condition.isEmpty()) {
                HOLDER holder = new HOLDER(hologram.holder.get_data());
                holder.set(NKEY.player.getKey(), player);
                if (!utils.evaluate_condition(hologram.data.condition, holder)) continue;
            }
            viewers.add(player);
        }
        return viewers;
    }

    private Entity sync_entity(DATA_Hologram_state state, Entity entity, HANDLER_Hologram_type type, DATA_Hologram_line line, Location location, String text, boolean global, Player viewer) {
        if (entity == null || !entity.isValid()) {
            if (entity != null) state.last_text.remove(entity.getUniqueId());

            Entity spawned = type.spawn(location, line, global, utils.colorize(text));
            if (spawned == null) return null;
            if (viewer != null) viewer.showEntity(CORE, spawned);
            state.last_text.put(spawned.getUniqueId(), text);
            return spawned;
        }

        if (!entity.getWorld().equals(location.getWorld()) || entity.getLocation().distanceSquared(location) > 0.0001) {
            entity.teleport(location);
        }

        if (!text.equals(state.last_text.get(entity.getUniqueId()))) {
            type.set_text(entity, utils.colorize(text));
            state.last_text.put(entity.getUniqueId(), text);
        }
        return entity;
    }

    private void remove_entity(Entity entity) {
        if (entity != null && entity.isValid()) entity.remove();
    }

    private void clear_state(DATA_Hologram_state state) {
        remove_entity(state.shared);
        state.shared = null;
        remove_hitbox(state);
        for (Entity entity : state.viewers.values()) remove_entity(entity);
        state.viewers.clear();
        state.last_text.clear();
    }

    private void despawn(DATA_Hologram_active hologram) {
        for (DATA_Hologram_state state : hologram.states) clear_state(state);
        hologram.states.clear();
    }


    private void remove_hitbox(DATA_Hologram_state state) {
        if (state.hitbox == null) return;
        hitboxes.remove(state.hitbox.getUniqueId());
        remove_entity(state.hitbox);
        state.hitbox = null;
    }

    private void sync_hitbox(DATA_Hologram_active hologram, DATA_Hologram_state state, DATA_Hologram_line line, Location location) {
        boolean needed = hologram.data.actions != null || line.actions != null;
        if (needed && line.global && !line.condition.isEmpty()) {
            needed = utils.evaluate_condition(line.condition, new HOLDER(hologram.holder.get_data()));
        }
        if (!needed) {
            remove_hitbox(state);
            return;
        }

        String type = line.type != null ? line.type : hologram.data.type;
        double type_offset = type.equals("stand") ? 0.35 : 0.0;
        Location hitbox_location = location.clone().add(line.hitbox_x, line.hitbox_y + type_offset, line.hitbox_z);

        if (state.hitbox == null || !state.hitbox.isValid()) {
            remove_hitbox(state);
            state.hitbox = hitbox_location.getWorld().spawn(hitbox_location, Interaction.class, interaction -> {
                interaction.setVisibleByDefault(hologram.viewer == null);
                interaction.setPersistent(false);
                interaction.setResponsive(true);
                interaction.setInteractionWidth((float) line.hitbox_width);
                interaction.setInteractionHeight((float) line.hitbox_height);
            });
            Player private_viewer = hologram.viewer != null ? Bukkit.getPlayer(hologram.viewer) : null;
            if (private_viewer != null) private_viewer.showEntity(CORE, state.hitbox);
        } else if (state.hitbox.getLocation().distanceSquared(hitbox_location) > 0.0001) {
            state.hitbox.teleport(hitbox_location);
        }

        DATA_Hologram_click click = new DATA_Hologram_click();
        click.hologram = hologram;
        click.line = line;
        hitboxes.put(state.hitbox.getUniqueId(), click);
    }

    public boolean is_hitbox(Entity entity) {
        return hitboxes.containsKey(entity.getUniqueId());
    }

    public void handle_click(Player player, Entity entity, boolean left) {
        DATA_Hologram_click click = hitboxes.get(entity.getUniqueId());
        if (click == null) return;
        if (click.hologram.viewer != null && !click.hologram.viewer.equals(player.getUniqueId())) return;

        DATA_Hologram data = click.hologram.data;
        String plugin_name = data.plugin.isEmpty() ? CORE_NAME : data.plugin;
        UUID player_uuid = player.getUniqueId();

        String clump_key = NKEY.CLUMP_KEY_EVENT + ":hologram";
        if (m_cooldown.on_cooldown(plugin_name, player_uuid, clump_key)) return;
        m_cooldown.add_cooldown(plugin_name, player_uuid, clump_key, 1);

        HOLDER check_holder = new HOLDER(click.hologram.holder.get_data());
        check_holder.set(NKEY.player.getKey(), player);
        if (!data.condition.isEmpty() && !utils.evaluate_condition(data.condition, check_holder)) return;
        if (!click.line.condition.isEmpty() && !utils.evaluate_condition(click.line.condition, check_holder)) return;

        Set<String> actions = new LinkedHashSet<>();
        actions.add(left ? LEFT_CLICK : RIGHT_CLICK);
        if (player.isSneaking()) actions.add(left ? SNEAK_LEFT_CLICK : SNEAK_RIGHT_CLICK);
        if (player.isSprinting()) actions.add(left ? SPRINT_LEFT_CLICK : SPRINT_RIGHT_CLICK);

        run_actions(plugin_name, player, entity, data.actions, actions, click.hologram.holder);
        run_actions(plugin_name, player, entity, click.line.actions, actions, click.hologram.holder);
    }

    private void run_actions(String plugin_name, Player player, Entity entity, DATA_Action action_data, Set<String> actions, HOLDER base_holder) {
        if (action_data == null) return;
        UUID player_uuid = player.getUniqueId();
        Set<Entity> targets = new HashSet<>();
        targets.add(entity);

        for (String action_string : actions) {
            List<DATA_Action_State> states = action_data.action_event.get(action_string);
            if (states == null) continue;

            for (DATA_Action_State state : states) {
                int slot = player.getInventory().getHeldItemSlot();
                HOLDER holder = new HOLDER(base_holder.get_data());
                holder.set(NKEY.player.getKey(), player);
                holder.set(NKEY.item_slot.getKey(), String.valueOf(slot));
                holder.set(NKEY.item_slot_category.getKey(), t_inventory.get_slot_name(slot));

                DATA_Action_Condition resolved = utils.resolve_condition(state.conditions, holder);
                if (resolved == null) continue;

                if (m_cooldown.on_cooldown(plugin_name, player_uuid, resolved)) {
                    resolved = resolved.cooldown_branch;
                    if (resolved == null || m_cooldown.on_cooldown(plugin_name, player_uuid, resolved)) continue;
                } else if (!m_transaction.charge(plugin_name, player, state.transaction, holder)) {
                    continue;
                }
                m_cooldown.add_cooldown(plugin_name, player_uuid, resolved, resolved.cooldown);
                m_executable.execute(plugin_name, player, resolved.self_use, "HOLOGRAM_CLICK", targets, null, resolved.then, holder);
            }
        }
    }


    private void check_placed() {
        Iterator<Map.Entry<String, DATA_Hologram_active>> running = placed_active.entrySet().iterator();
        while (running.hasNext()) {
            Map.Entry<String, DATA_Hologram_active> entry = running.next();
            if (!placed_cache.containsKey(entry.getKey()) || entry.getValue().stopped) {
                stop(entry.getValue());
                running.remove();
            }
        }

        for (DATA_Hologram_placed placed : placed_cache.values()) {
            DATA_Hologram data = get_placed_data(placed);
            if (data == null) continue;

            World world = Bukkit.getWorld(placed.world);
            boolean near = world != null && is_player_near(world, placed, data.view_range);
            DATA_Hologram_active current = placed_active.get(placed.id);

            if (near && current == null) {
                Location location = new Location(world, placed.x, placed.y, placed.z);
                DATA_Hologram_active hologram = spawn(data, location, null, null);
                if (hologram != null) {
                    hologram.id = placed.id;
                    placed_active.put(placed.id, hologram);
                }
            } else if (!near && current != null) {
                stop(current);
                placed_active.remove(placed.id);
            }
        }
    }

    private boolean is_player_near(World world, DATA_Hologram_placed placed, double range) {
        double range_squared = range * range;
        for (Player player : world.getPlayers()) {
            Location location = player.getLocation();
            double dx = location.getX() - placed.x;
            double dy = location.getY() - placed.y;
            double dz = location.getZ() - placed.z;
            if (dx * dx + dy * dy + dz * dz <= range_squared) return true;
        }
        return false;
    }


    public DATA_Hologram_line create_line(String text) {
        DATA_Hologram_line line = new DATA_Hologram_line();
        apply_property(line, LINE_HANDLERS, line.raw, "text", text);
        return line;
    }

    private void set_location(DATA_Hologram_placed placed, Location location) {
        placed.world = location.getWorld().getName();
        placed.x     = location.getX();
        placed.y     = location.getY();
        placed.z     = location.getZ();
    }

    private boolean can_place(String id, Location location) {
        return is_valid_id(id) && !placed_cache.containsKey(id) && location != null && location.getWorld() != null;
    }

    private DATA_Hologram_placed register_placed(DATA_Hologram_placed placed) {
        if (placed.hologram != null) placed.data = serialize(placed.hologram);
        placed_cache.put(placed.id, placed);
        start_timer();
        refresh_placed(placed.id);
        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
        return placed;
    }

    public DATA_Hologram_placed create(String id, Location location, String text) {
        if (!can_place(id, location)) return null;

        DATA_Hologram data = new DATA_Hologram();
        data.lines.add(create_line(text));

        DATA_Hologram_placed placed = new DATA_Hologram_placed();
        placed.id = id;
        placed.hologram = data;
        set_location(placed, location);
        return register_placed(placed);
    }

    public DATA_Hologram_placed place(String id, String plugin_name, String path, Location location, boolean linked) {
        DATA_Hologram source = get_hologram_data(plugin_name, path);
        if (source == null || !can_place(id, location)) return null;

        DATA_Hologram_placed placed = new DATA_Hologram_placed();
        placed.id     = id;
        placed.plugin = plugin_name;
        placed.path   = source.id;
        placed.linked = linked;
        if (!linked) {
            placed.hologram = deserialize(serialize(source), id);
            placed.hologram.plugin = plugin_name;
        }
        set_location(placed, location);
        return register_placed(placed);
    }

    public boolean remove_placed(String id) {
        if (placed_cache.remove(id) == null) return false;

        DATA_Hologram_active running = placed_active.remove(id);
        if (running != null) stop(running);
        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
        return true;
    }

    public boolean move_placed(String id, Location location) {
        DATA_Hologram_placed placed = placed_cache.get(id);
        if (placed == null || location == null || location.getWorld() == null) return false;

        set_location(placed, location);
        save_placed(placed);
        return true;
    }

    public void refresh_placed(String id) {
        DATA_Hologram_active running = placed_active.remove(id);
        if (running != null) stop(running);
        check_placed();
    }

    public void save_placed(DATA_Hologram_placed placed) {
        if (placed.hologram != null) placed.data = serialize(placed.hologram);
        refresh_placed(placed.id);
        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
    }

    private DATA_Hologram get_editable(DATA_Hologram_placed placed) {
        return placed.linked ? null : get_placed_data(placed);
    }

    public boolean add_line(DATA_Hologram_placed placed, int index, String text) {
        DATA_Hologram data = get_editable(placed);
        if (data == null) return false;

        int position = index < 0 ? data.lines.size() : index;
        if (position > data.lines.size()) return false;

        data.lines.add(position, create_line(text));
        save_placed(placed);
        return true;
    }

    public boolean remove_line(DATA_Hologram_placed placed, int index) {
        DATA_Hologram data = get_editable(placed);
        if (data == null || index < 0 || index >= data.lines.size()) return false;

        data.lines.remove(index);
        save_placed(placed);
        return true;
    }

    public boolean move_line(DATA_Hologram_placed placed, int from, int to) {
        DATA_Hologram data = get_editable(placed);
        if (data == null || from < 0 || from >= data.lines.size() || to < 0 || to >= data.lines.size()) return false;

        data.lines.add(to, data.lines.remove(from));
        save_placed(placed);
        return true;
    }

    public boolean set_line_property(DATA_Hologram_placed placed, int index, String name, String value) {
        DATA_Hologram data = get_editable(placed);
        if (data == null || index < 0 || index >= data.lines.size()) return false;

        DATA_Hologram_line line = data.lines.get(index);
        if (!apply_property(line, LINE_HANDLERS, line.raw, name, value)) return false;

        save_placed(placed);
        return true;
    }

    public Map<String, Object> get_click_raw(DATA_Hologram data, int index) {
        return index < 0 ? data.actions_raw : data.lines.get(index).actions_raw;
    }

    public List<String> get_click_list(Map<String, Object> raw, String click) {
        List<String> list = new ArrayList<>();
        if (raw.get(click) instanceof List<?> found) {
            for (Object entry : found) list.add(String.valueOf(entry));
        }
        return list;
    }

    public boolean add_click(DATA_Hologram_placed placed, int index, String click, String executable) {
        DATA_Hologram data = get_editable(placed);
        if (data == null || !CLICK_TYPES.contains(click)) return false;

        Map<String, Object> raw = get_click_raw(data, index);
        if (raw.keySet().stream().anyMatch(key -> key.startsWith(click + "."))) return false;

        List<String> list = get_click_list(raw, click);
        list.add(executable);
        raw.put(click, list);
        save_clicks(placed, data);
        return true;
    }

    public boolean remove_click(DATA_Hologram_placed placed, int index, String click, int number) {
        DATA_Hologram data = get_editable(placed);
        if (data == null) return false;

        Map<String, Object> raw = get_click_raw(data, index);
        List<String> list = get_click_list(raw, click);
        if (number < 0 || number >= list.size()) return false;

        list.remove(number);
        if (list.isEmpty()) raw.remove(click);
        else raw.put(click, list);
        save_clicks(placed, data);
        return true;
    }

    private void save_clicks(DATA_Hologram_placed placed, DATA_Hologram data) {
        placed.data = serialize(data);
        placed.hologram = null;
        save_placed(placed);
    }

    public boolean set_setting(DATA_Hologram_placed placed, String name, String value) {
        DATA_Hologram data = get_editable(placed);
        if (data == null) return false;
        if (!apply_property(data, SETTING_HANDLERS, data.raw, name, value)) return false;

        save_placed(placed);
        return true;
    }
}