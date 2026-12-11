package me.fivekfubi.raidcore.Particle;

import com.destroystokyo.paper.ParticleBuilder;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle_active;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle_layer;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle_placed;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Particle {

    public static final int MAX_POINTS = 256;
    public static final int MAX_ACTIVE = 200;
    public static final int MAX_INCLUDE_DEPTH = 5;
    public static final int PLACED_CHECK_INTERVAL = 20;

    public final Map<String, Map<String, DATA_Particle>> particles = Collections.synchronizedMap(new HashMap<>());
    public final Map<String, DATA_Particle_placed> placed_cache = new ConcurrentHashMap<>();
    private final Map<String, DATA_Particle_active> placed_active = new HashMap<>();
    private final List<DATA_Particle_active> active = new ArrayList<>();
    private BukkitTask timer = null;
    private int timer_ticks = 0;

    // VARIABLES -------------------------------------------------------------------------------------------------------

    @FunctionalInterface
    public interface HANDLER_Particle_Variable {
        double handle(Entity entity, Location origin, HOLDER holder);
    }

    public final Map<String, HANDLER_Particle_Variable> VARIABLE_HANDLERS = new LinkedHashMap<>();

    // Variables registered after a load are only available after the next reload
    public void register_variable(String name, HANDLER_Particle_Variable handler) {
        VARIABLE_HANDLERS.put(name.toLowerCase(Locale.ROOT), handler);
    }

    public void register_default() {
        register_variable("health", (entity, origin, holder) -> entity instanceof LivingEntity living ? living.getHealth() : 0.0);
        register_variable("max_health", (entity, origin, holder) -> {
            if (!(entity instanceof LivingEntity living)) return 0.0;
            AttributeInstance attribute = living.getAttribute(Attribute.MAX_HEALTH);
            return attribute != null ? attribute.getValue() : 0.0;
        });
        register_variable("sneaking", (entity, origin, holder) -> entity instanceof Player player && player.isSneaking() ? 1.0 : 0.0);
    }

    // LOADING ---------------------------------------------------------------------------------------------------------

    public DATA_Particle get_particle_data(String plugin_name, String path){
        Map<String, DATA_Particle> map = particles.get(plugin_name);
        if (map == null) return null;
        if (!path.startsWith("Particles/")){
            path = "Particles/" + path;
        }
        return map.get(path);
    }

    public void load(){
        stop_all();
        placed_active.clear();
        for (String plugin_name : CORE.registered_plugins.keySet()){
            load(plugin_name);
        }
        if (!placed_cache.isEmpty()) start_timer();
    }

    public void load(String plugin_name) {
        particles.remove(plugin_name);

        JavaPlugin plugin = CORE.registered_plugins.get(plugin_name);
        if (plugin == null) return;

        List<DATA_Config> configs = m_config.get_configs_from_root(plugin_name, "Particles");
        if (configs == null || configs.isEmpty()) return;

        Map<String, DATA_Particle> p_map = new HashMap<>();

        for (DATA_Config config_data : configs) {
            if (config_data == null) continue;

            String path_string = config_data.string_path();
            FileConfiguration config = config_data.config;
            if (config == null) {
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Failed to load particle file: config is null.", null);
                continue;
            }

            DATA_Particle data = read_particle(plugin_name, path_string, config);
            if (data != null) p_map.put(path_string, data);
        }

        particles.put(plugin_name, p_map);
    }

    private DATA_Particle read_particle(String plugin_name, String path_string, FileConfiguration config) {
        DATA_Particle data = new DATA_Particle();
        data.id = path_string;

        ConfigurationSection settings_section = config.getConfigurationSection("settings");
        if (settings_section != null) {
            int duration = settings_section.getInt("duration", 20);
            data.duration    = duration < 0 ? -1 : Math.max(1, duration);
            data.interval    = Math.max(1, settings_section.getInt("interval", 2));
            data.delay       = Math.max(0, settings_section.getInt("delay", 0));
            data.loop_delay  = Math.max(0, settings_section.getInt("loop-delay", 0));
            data.place_range = Math.max(1.0, settings_section.getDouble("place-range", 48.0));
            data.live        = settings_section.getBoolean("live-placeholders", false);
            data.follow      = settings_section.getBoolean("follow", false);
            data.force       = settings_section.getBoolean("force", false);
            data.view_range  = Math.max(0.0, settings_section.getDouble("view-range", 0.0));
            data.anchor      = settings_section.getString("anchor", "feet").toLowerCase(Locale.ROOT);
            data.anchor_x    = settings_section.getDouble("anchor-offset.x", 0.0);
            data.anchor_y    = settings_section.getDouble("anchor-offset.y", 0.0);
            data.anchor_z    = settings_section.getDouble("anchor-offset.z", 0.0);
            data.facing      = settings_section.getBoolean("rotation.facing", false);
            data.yaw         = settings_section.getDouble("rotation.yaw", 0.0);
            data.pitch       = settings_section.getDouble("rotation.pitch", 0.0);
        }

        ConfigurationSection layers_section = config.getConfigurationSection("layers");
        if (layers_section == null) {
            utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'layers' section. Skipping file.", null);
            return null;
        }

        for (String layer_id : layers_section.getKeys(false)) {
            ConfigurationSection layer_section = layers_section.getConfigurationSection(layer_id);
            if (layer_section == null) {
                utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | Layer '<yellow>" + layer_id + "<white>' has no valid section, skipping.", new Throwable().getStackTrace()[0]);
                continue;
            }

            ConfigurationSection resolved = resolve_include(plugin_name, path_string + " -> " + layer_id, layer_section, 0);
            DATA_Particle_layer layer = read_layer(path_string, layer_id, resolved, data);
            if (layer != null) data.layers.put(layer_id, layer);
        }

        if (data.layers.isEmpty()) {
            utils.warn_message("<white>Path: <yellow>" + path_string + "<white> | No valid layers, skipping file.", new Throwable().getStackTrace()[0]);
            return null;
        }
        return data;
    }

    private ConfigurationSection resolve_include(String plugin_name, String info, ConfigurationSection section, int depth) {
        String include = section.getString("include");
        if (include == null || include.isEmpty()) return section;

        if (depth >= MAX_INCLUDE_DEPTH) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Include depth limit (<yellow>" + MAX_INCLUDE_DEPTH + "<white>) reached, ignoring 'include'.", null);
            return section;
        }

        String include_plugin = plugin_name;
        String include_path = include;
        int split = include.indexOf(':');
        if (split > 0) {
            include_plugin = include.substring(0, split);
            include_path = include.substring(split + 1);
        }
        if (!include_path.startsWith("Particles/")) include_path = "Particles/" + include_path;

        DATA_Config include_config = m_config.get_config_data(include_plugin, Arrays.asList(include_path.split("/")));
        if (include_config == null || include_config.config == null) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Included file not found: <yellow>" + include_plugin + ":" + include_path, null);
            return section;
        }

        ConfigurationSection include_layers = include_config.config.getConfigurationSection("layers");
        if (include_layers == null || include_layers.getKeys(false).isEmpty()) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Included file has no 'layers': <yellow>" + include_path, null);
            return section;
        }

        String include_layer = section.getString("include-layer", include_layers.getKeys(false).iterator().next());
        ConfigurationSection base = include_layers.getConfigurationSection(include_layer);
        if (base == null) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Layer '<yellow>" + include_layer + "<white>' not found in <yellow>" + include_path, null);
            return section;
        }
        base = resolve_include(include_plugin, include_path + " -> " + include_layer, base, depth + 1);

        MemoryConfiguration merged = new MemoryConfiguration();
        copy_values(base, merged);
        copy_values(section, merged);
        merged.set("include", null);
        merged.set("include-layer", null);
        return merged;
    }

    private void copy_values(ConfigurationSection from, ConfigurationSection to) {
        for (Map.Entry<String, Object> entry : from.getValues(true).entrySet()) {
            if (entry.getValue() instanceof ConfigurationSection) continue;
            to.set(entry.getKey(), entry.getValue());
        }
    }

    private DATA_Particle_layer read_layer(String path_string, String layer_id, ConfigurationSection section, DATA_Particle data) {
        String info = path_string + " -> " + layer_id;

        ConfigurationSection particle_section = section.getConfigurationSection("particle");
        if (particle_section == null) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Missing required 'particle' section. Skipping layer.", null);
            return null;
        }

        Particle particle = utils.get_particle(particle_section.getString("type"), info);
        if (particle == null) {
            utils.console_message("<dark_gray>[<red>PARTICLE<dark_gray>] <white>Unknown particle in <yellow>" + info);
            return null;
        }

        DATA_Particle_layer layer = new DATA_Particle_layer();
        layer.id       = layer_id;
        layer.particle = particle;
        layer.points   = Math.min(MAX_POINTS, Math.max(1, particle_section.getInt("points", 16)));
        layer.count    = Math.max(0, particle_section.getInt("count", 1));
        layer.speed    = particle_section.getDouble("speed", 0.0);
        layer.offset_x = particle_section.getDouble("offset.x", 0.0);
        layer.offset_y = particle_section.getDouble("offset.y", 0.0);
        layer.offset_z = particle_section.getDouble("offset.z", 0.0);

        layer.duration = data.duration;
        layer.interval = data.interval;
        layer.delay    = data.delay;
        layer.live     = data.live;
        layer.anchor   = data.anchor;
        layer.anchor_x = data.anchor_x;
        layer.anchor_y = data.anchor_y;
        layer.anchor_z = data.anchor_z;
        layer.facing   = data.facing;
        layer.yaw      = data.yaw;
        layer.pitch    = data.pitch;

        ConfigurationSection layer_settings = section.getConfigurationSection("settings");
        if (layer_settings != null) {
            if (layer_settings.contains("duration")) {
                int duration = layer_settings.getInt("duration");
                layer.duration = duration < 0 ? -1 : Math.max(1, duration);
            }
            if (layer_settings.contains("interval"))          layer.interval = Math.max(1, layer_settings.getInt("interval"));
            if (layer_settings.contains("delay"))             layer.delay    = Math.max(0, layer_settings.getInt("delay"));
            if (layer_settings.contains("live-placeholders")) layer.live     = layer_settings.getBoolean("live-placeholders");
            if (layer_settings.contains("anchor"))            layer.anchor   = layer_settings.getString("anchor", "feet").toLowerCase(Locale.ROOT);
            if (layer_settings.contains("anchor-offset.x"))   layer.anchor_x = layer_settings.getDouble("anchor-offset.x");
            if (layer_settings.contains("anchor-offset.y"))   layer.anchor_y = layer_settings.getDouble("anchor-offset.y");
            if (layer_settings.contains("anchor-offset.z"))   layer.anchor_z = layer_settings.getDouble("anchor-offset.z");
            if (layer_settings.contains("rotation.facing"))   layer.facing   = layer_settings.getBoolean("rotation.facing");
            if (layer_settings.contains("rotation.yaw"))      layer.yaw      = layer_settings.getDouble("rotation.yaw");
            if (layer_settings.contains("rotation.pitch"))    layer.pitch    = layer_settings.getDouble("rotation.pitch");
        }

        layer.data = read_data(particle, particle_section.getConfigurationSection("data"), info);
        if (particle.getDataType() != Void.class && layer.data == null) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Particle '<yellow>" + particle.name() + "<white>' needs a valid 'particle.data' section. Skipping layer.", null);
            return null;
        }

        ConfigurationSection formula_section = section.getConfigurationSection("formula");
        if (formula_section != null) {
            layer.x = formula_section.getString("x", "0");
            layer.y = formula_section.getString("y", "0");
            layer.z = formula_section.getString("z", "0");
            layer.r = formula_section.getString("r");
            layer.g = formula_section.getString("g");
            layer.b = formula_section.getString("b");
        }

        if (layer.r != null || layer.g != null || layer.b != null) {
            Color base = null;
            if (layer.data instanceof Particle.DustTransition transition) {
                base = transition.getColor();
                layer.to_color = transition.getToColor();
                layer.size = transition.getSize();
            } else if (layer.data instanceof Particle.DustOptions dust) {
                base = dust.getColor();
                layer.size = dust.getSize();
            } else if (layer.data instanceof Color color) {
                base = color;
            }

            if (base == null) {
                utils.warn_message("<white>Path: <yellow>" + info + "<white> | Particle '<yellow>" + particle.name() + "<white>' has no color, ignoring 'formula.r/g/b'.", new Throwable().getStackTrace()[0]);
            } else {
                if (layer.r == null) layer.r = String.valueOf(base.getRed());
                if (layer.g == null) layer.g = String.valueOf(base.getGreen());
                if (layer.b == null) layer.b = String.valueOf(base.getBlue());
                layer.colored = true;
            }
        }

        ConfigurationSection variables_section = section.getConfigurationSection("variables");
        if (variables_section != null) {
            for (String key : variables_section.getKeys(false)) {
                if (variables_section.isDouble(key) || variables_section.isInt(key)) {
                    layer.variables.put(key, variables_section.getDouble(key));
                } else if (variables_section.isString(key)) {
                    layer.placeholder_variables.put(key, variables_section.getString(key));
                }
            }
        }

        layer.names = new ArrayList<>(List.of("n", "frame", "time", "i", "t"));
        layer.names.addAll(layer.variables.keySet());
        layer.names.addAll(layer.placeholder_variables.keySet());
        layer.registered_start = layer.names.size();
        for (String name : VARIABLE_HANDLERS.keySet()) {
            if (layer.names.contains(name)) continue;
            layer.names.add(name);
            layer.registered_names.add(name);
        }

        try {
            layer.formula_x = m_eval.compile_math(layer.x, layer.names);
            layer.formula_y = m_eval.compile_math(layer.y, layer.names);
            layer.formula_z = m_eval.compile_math(layer.z, layer.names);
            if (layer.colored) {
                layer.formula_r = m_eval.compile_math(layer.r, layer.names);
                layer.formula_g = m_eval.compile_math(layer.g, layer.names);
                layer.formula_b = m_eval.compile_math(layer.b, layer.names);
            }
        } catch (Throwable t) {
            utils.error_message("<white>Invalid formula in <yellow>" + info, t);
            return null;
        }

        return layer;
    }

    private Object read_data(Particle particle, ConfigurationSection section, String info) {
        Class<?> type = particle.getDataType();
        if (type == Void.class || section == null) return null;

        float size = (float) section.getDouble("size", 1.0);

        if (type == Particle.DustOptions.class) {
            return new Particle.DustOptions(parse_color(section.getString("color", "#FFFFFF"), info), size);
        }
        if (type == Particle.DustTransition.class) {
            Color from = parse_color(section.getString("color", "#FFFFFF"), info);
            Color to = parse_color(section.getString("to-color", "#FFFFFF"), info);
            return new Particle.DustTransition(from, to, size);
        }
        if (type == Color.class) {
            return parse_color(section.getString("color", "#FFFFFF"), info);
        }
        if (type == BlockData.class) {
            String block = section.getString("block");
            if (block == null) return null;
            Material material = utils.get_material(block, "<white>Path: <yellow>" + info + "<gray> | <white>At '<yellow>particle.data.block<white>', invalid material: <red>" + block);
            return material == null || !material.isBlock() ? null : material.createBlockData();
        }
        if (type == ItemStack.class) {
            String item = section.getString("item");
            if (item == null) return null;
            Material material = utils.get_material(item, "<white>Path: <yellow>" + info + "<gray> | <white>At '<yellow>particle.data.item<white>', invalid material: <red>" + item);
            return material == null || !material.isItem() ? null : new ItemStack(material);
        }
        return null;
    }

    private Color parse_color(String value, String info) {
        try {
            return Color.fromRGB(Integer.parseInt(value.replace("#", ""), 16));
        } catch (Throwable t) {
            utils.error_message("<red>Path: <yellow>" + info + "<white> | Invalid color <yellow>" + value + "<white>, defaulting to white.", t);
            return Color.WHITE;
        }
    }

    // PLAYING ---------------------------------------------------------------------------------------------------------

    public Object play(String plugin_name, String path, Location location) {
        return play(plugin_name, path, location, null, null, null);
    }

    public Object play(String plugin_name, String path, Location location, Map<String, Double> overrides) {
        return play(plugin_name, path, location, null, overrides, null);
    }

    public Object play(String plugin_name, String path, Entity entity) {
        return play(plugin_name, path, null, entity, null, null);
    }

    public Object play(String plugin_name, String path, Entity entity, Map<String, Double> overrides) {
        return play(plugin_name, path, null, entity, overrides, null);
    }

    public Object play(String plugin_name, String path, Location location, Entity entity, Map<String, Double> overrides, HOLDER holder) {
        DATA_Particle data = get_particle_data(plugin_name, path);
        if (data == null) {
            utils.console_message("<dark_gray>[<red>PARTICLE<dark_gray>] <white>Particle not found: <yellow>" + plugin_name + ":" + path);
            return null;
        }

        Location base = location != null ? location : (entity != null ? entity.getLocation() : null);
        if (base == null || base.getWorld() == null) return null;
        if (count_active() >= MAX_ACTIVE) {
            utils.console_message("<dark_gray>[<red>PARTICLE<dark_gray>] <white>Active limit (<yellow>" + MAX_ACTIVE + "<white>) reached, skipped: <yellow>" + plugin_name + ":" + path);
            return null;
        }

        DATA_Particle_active particle = new DATA_Particle_active();
        particle.data          = data;
        particle.world         = base.getWorld();
        particle.base          = base.clone();
        particle.entity        = entity;
        particle.anchor_entity = location == null ? entity : null;
        particle.follow_target = data.follow ? entity : null;
        particle.owner         = entity != null ? entity.getUniqueId() : null;
        particle.overrides     = overrides;
        particle.holder        = holder != null ? holder : new HOLDER();

        for (DATA_Particle_layer layer : data.layers.values()) {
            double[] values = new double[layer.names.size()];
            resolve_variables(layer, values, overrides, particle.holder, false);
            particle.layers.add(layer);
            particle.values.add(values);
            particle.origins.add(base.clone());

            if (layer.duration == -1) particle.infinite = true;
            else particle.end_tick = Math.max(particle.end_tick, layer.delay + layer.duration);
        }

        active.add(particle);
        start_timer();
        return particle;
    }

    private void start_timer() {
        if (timer == null) timer = Bukkit.getScheduler().runTaskTimer(CORE, this::tick, 1L, 1L);
    }

    private void tick() {
        Iterator<DATA_Particle_active> iterator = active.iterator();
        while (iterator.hasNext()) {
            DATA_Particle_active particle = iterator.next();
            if (particle.stopped || !step(particle)) {
                particle.stopped = true;
                iterator.remove();
            }
        }

        timer_ticks++;
        if (timer_ticks % PLACED_CHECK_INTERVAL == 0) check_placed();

        if (active.isEmpty() && placed_cache.isEmpty() && timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    private boolean step(DATA_Particle_active particle) {
        if (!particle.infinite && particle.tick >= particle.end_tick) {
            if (!particle.loop) return false;
            particle.tick = -particle.data.loop_delay;
        }
        int current = particle.tick;

        Entity target = particle.follow_target;
        if (target != null) {
            if (!target.isValid() || target.getWorld() != particle.world) return false;
            Location target_location = target.getLocation();
            particle.base.set(target_location.getX(), target_location.getY(), target_location.getZ());
            particle.base.setYaw(target_location.getYaw());
            particle.base.setPitch(target_location.getPitch());
        }

        List<Player> receivers = receivers(particle.data, particle.world, particle.base);
        if (receivers != null && receivers.isEmpty()) {
            particle.tick++;
            return true;
        }

        for (int l = 0; l < particle.layers.size(); l++) {
            DATA_Particle_layer layer = particle.layers.get(l);
            int local = current - layer.delay;
            if (local < 0 || local % layer.interval != 0) continue;
            if (layer.duration != -1 && local >= layer.duration) continue;

            Location origin = particle.origins.get(l);
            place_origin(origin, particle.base, layer, particle.anchor_entity);

            double[] values = particle.values.get(l);
            if (layer.live && !layer.placeholder_variables.isEmpty()) {
                resolve_variables(layer, values, particle.overrides, particle.holder, true);
            }
            for (int r = 0; r < layer.registered_names.size(); r++) {
                String name = layer.registered_names.get(r);
                Double override = particle.overrides != null ? particle.overrides.get(name) : null;
                HANDLER_Particle_Variable handler = VARIABLE_HANDLERS.get(name);
                values[layer.registered_start + r] = override != null ? override : (handler != null ? handler.handle(particle.entity, origin, particle.holder) : 0.0);
            }

            if (!draw(particle.data, layer, particle.world, origin, values, local / layer.interval, local, receivers)) return false;
        }

        particle.tick++;
        return true;
    }

    private void place_origin(Location origin, Location base, DATA_Particle_layer layer, Entity entity) {
        double anchor_height = 0.0;
        if (entity != null) {
            switch (layer.anchor) {
                case "eyes" -> anchor_height = entity instanceof LivingEntity living ? living.getEyeHeight() : entity.getHeight();
                case "center" -> anchor_height = entity.getHeight() / 2.0;
            }
        }
        origin.set(base.getX() + layer.anchor_x, base.getY() + anchor_height + layer.anchor_y, base.getZ() + layer.anchor_z);
        origin.setYaw(base.getYaw());
        origin.setPitch(base.getPitch());
    }

    private List<Player> receivers(DATA_Particle data, World world, Location base) {
        if (data.view_range <= 0) return null;

        List<Player> receivers = new ArrayList<>();
        double range = data.view_range * data.view_range;
        for (Player player : world.getPlayers()) {
            if (player.getLocation().distanceSquared(base) <= range) receivers.add(player);
        }
        return receivers;
    }

    private void resolve_variables(DATA_Particle_layer layer, double[] values, Map<String, Double> overrides, HOLDER holder, boolean placeholders_only) {
        for (int k = 5; k < layer.registered_start; k++) {
            String name = layer.names.get(k);
            Double override = overrides != null ? overrides.get(name) : null;
            if (override != null) {
                if (!placeholders_only) values[k] = override;
            } else if (layer.variables.containsKey(name)) {
                if (!placeholders_only) values[k] = layer.variables.get(name);
            } else if (layer.placeholder_variables.containsKey(name)) {
                String resolved = m_placeholder.replace_placeholders_string(layer.placeholder_variables.get(name), holder);
                try {
                    values[k] = Double.parseDouble(resolved.trim());
                } catch (Throwable t) {
                    values[k] = 0.0;
                }
            }
        }
    }

    private boolean draw(DATA_Particle data, DATA_Particle_layer layer, World world, Location origin,
                         double[] values, int frame, int elapsed, List<Player> receivers) {
        values[0] = layer.points;
        values[1] = frame;
        values[2] = elapsed;

        double yaw = layer.yaw + (layer.facing ? origin.getYaw() : 0.0);
        double pitch = layer.pitch + (layer.facing ? origin.getPitch() : 0.0);
        boolean rotate = yaw != 0.0 || pitch != 0.0;
        double yaw_rad = Math.toRadians(-yaw);
        double pitch_rad = Math.toRadians(pitch);
        double cos_yaw = Math.cos(yaw_rad);
        double sin_yaw = Math.sin(yaw_rad);
        double cos_pitch = Math.cos(pitch_rad);
        double sin_pitch = Math.sin(pitch_rad);

        ParticleBuilder builder = new ParticleBuilder(layer.particle)
                .count(layer.count)
                .offset(layer.offset_x, layer.offset_y, layer.offset_z)
                .extra(layer.speed)
                .data(layer.data)
                .force(data.force)
                .receivers(receivers);

        try {
            for (int i = 0; i < layer.points; i++) {
                values[3] = i;
                values[4] = 360.0 * i / layer.points;

                double px = layer.formula_x.eval(values);
                double py = layer.formula_y.eval(values);
                double pz = layer.formula_z.eval(values);

                if (rotate) {
                    double ry = py * cos_pitch - pz * sin_pitch;
                    double rz = py * sin_pitch + pz * cos_pitch;
                    double rx = px * cos_yaw + rz * sin_yaw;
                    pz = -px * sin_yaw + rz * cos_yaw;
                    px = rx;
                    py = ry;
                }

                if (layer.colored) builder.data(color_data(layer, values));

                builder.location(world, origin.getX() + px, origin.getY() + py, origin.getZ() + pz).spawn();
            }
            return true;
        } catch (Throwable t) {
            utils.error_message("<white>Particle formula failed, stopping: <yellow>" + data.id + " -> " + layer.id, t);
            t.printStackTrace();
            return false;
        }
    }

    private Object color_data(DATA_Particle_layer layer, double[] values) {
        Color color = Color.fromRGB(
                channel(layer.formula_r.eval(values)),
                channel(layer.formula_g.eval(values)),
                channel(layer.formula_b.eval(values))
        );
        if (layer.data instanceof Particle.DustTransition) return new Particle.DustTransition(color, layer.to_color, layer.size);
        if (layer.data instanceof Particle.DustOptions) return new Particle.DustOptions(color, layer.size);
        return color;
    }

    private int channel(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }

    // PLACED ----------------------------------------------------------------------------------------------------------

    public DATA_Particle_placed place(String plugin_name, String path, Location location) {
        DATA_Particle data = get_particle_data(plugin_name, path);
        if (data == null || location == null || location.getWorld() == null) return null;

        int number = 1;
        while (placed_cache.containsKey(String.valueOf(number))) number++;

        DATA_Particle_placed placed = new DATA_Particle_placed();
        placed.id     = String.valueOf(number);
        placed.plugin = plugin_name;
        placed.path   = data.id;
        placed.world  = location.getWorld().getName();
        placed.x      = location.getX();
        placed.y      = location.getY();
        placed.z      = location.getZ();
        placed.yaw    = location.getYaw();
        placed.pitch  = location.getPitch();

        placed_cache.put(placed.id, placed);
        start_timer();
        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
        return placed;
    }

    public boolean remove_placed(String id) {
        if (placed_cache.remove(id) == null) return false;

        DATA_Particle_active running = placed_active.remove(id);
        if (running != null) running.stopped = true;
        Bukkit.getScheduler().runTaskAsynchronously(CORE, () -> m_database.update_databases());
        return true;
    }

    public List<String> remove_placed_near(Location location, double radius) {
        List<String> removed = new ArrayList<>();
        if (location == null || location.getWorld() == null) return removed;

        String world_name = location.getWorld().getName();
        double range = radius * radius;
        for (DATA_Particle_placed placed : new ArrayList<>(placed_cache.values())) {
            if (!placed.world.equals(world_name)) continue;

            double dx = placed.x - location.getX();
            double dy = placed.y - location.getY();
            double dz = placed.z - location.getZ();
            if (dx * dx + dy * dy + dz * dz <= range && remove_placed(placed.id)) removed.add(placed.id);
        }
        return removed;
    }

    private void check_placed() {
        Iterator<Map.Entry<String, DATA_Particle_active>> running = placed_active.entrySet().iterator();
        while (running.hasNext()) {
            Map.Entry<String, DATA_Particle_active> entry = running.next();
            if (!placed_cache.containsKey(entry.getKey()) || entry.getValue().stopped) {
                entry.getValue().stopped = true;
                running.remove();
            }
        }

        for (DATA_Particle_placed placed : placed_cache.values()) {
            DATA_Particle data = get_particle_data(placed.plugin, placed.path);
            if (data == null) continue;

            World world = Bukkit.getWorld(placed.world);
            boolean near = world != null && is_player_near(world, placed, data.place_range);
            DATA_Particle_active current = placed_active.get(placed.id);

            if (near && current == null) {
                Location location = new Location(world, placed.x, placed.y, placed.z, (float) placed.yaw, (float) placed.pitch);
                if (play(placed.plugin, placed.path, location) instanceof DATA_Particle_active particle) {
                    particle.loop = true;
                    placed_active.put(placed.id, particle);
                }
            } else if (!near && current != null) {
                current.stopped = true;
                placed_active.remove(placed.id);
            }
        }
    }

    private boolean is_player_near(World world, DATA_Particle_placed placed, double range) {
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

    // STOPPING --------------------------------------------------------------------------------------------------------

    private int count_active() {
        int count = 0;
        for (DATA_Particle_active particle : active) {
            if (!particle.stopped) count++;
        }
        return count;
    }

    public void stop(Object handle) {
        if (handle instanceof DATA_Particle_active particle) particle.stopped = true;
    }

    public int stop_owner(UUID owner) {
        int count = 0;
        for (DATA_Particle_active particle : active) {
            if (particle.stopped || !owner.equals(particle.owner)) continue;
            particle.stopped = true;
            count++;
        }
        return count;
    }

    public int stop_all() {
        int count = 0;
        for (DATA_Particle_active particle : active) {
            if (particle.stopped) continue;
            particle.stopped = true;
            count++;
        }
        return count;
    }
}