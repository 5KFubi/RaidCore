package me.fivekfubi.raidcore.Executable;

import me.fivekfubi.raidcore.Executable.Data.DATA_Executable_args;
import me.fivekfubi.raidcore.Executable.Data.DATA_Executable_slot;
import me.fivekfubi.raidcore.GUI.Data.GUI_Inventory;
import me.fivekfubi.raidcore.GUI.Data.GUI_Item;
import me.fivekfubi.raidcore.GUI.MANAGER_GUI;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Message.MANAGER_Message;
import me.fivekfubi.raidcore.Music.Data.DATA_Music;
import me.fivekfubi.raidcore.Music.MANAGER_Music;
import me.fivekfubi.raidcore.Stat.MANAGER_Stat;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

import static me.fivekfubi.raidcore.Executable.Data.DATA_Executable_slot.*;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Executable {

    public final String FLAG_self_send = "--s";
    public final String FLAG_chance = "--c";
    public final String FLAG_delay = "--d";

    public final DATA_Executable_slot[] SLOTS_title = {
            positional_slot("fade-in", INTEGER),
            positional_slot("stay", INTEGER),
            positional_slot("fade-out", INTEGER),
            keyed_slot("title"),
            keyed_slot("subtitle")
    };
    public final DATA_Executable_slot[] SLOTS_actionbar = {
            positional_slot("duration", INTEGER),
            keyed_slot("refresh"),
            keyed_slot("text")
    };
    public final DATA_Executable_slot[] SLOTS_bossbar = {
            positional_slot("duration", INTEGER),
            positional_slot("color", val -> m_message.get_bossbar_color(val) != null),
            positional_slot("overlay", val -> m_message.get_bossbar_overlay(val) != null),
            positional_slot("progress", val -> NUMBER.test(val) || val.equalsIgnoreCase("drain") || val.equalsIgnoreCase("fill")),
            keyed_slot("id"),
            keyed_slot("refresh"),
            keyed_slot("flags"),
            keyed_slot("text")
    };
    public final DATA_Executable_slot[] SLOTS_bossbar_remove = {
            positional_slot("id", ANY)
    };
    public final DATA_Executable_slot[] SLOTS_teleport = {
            positional_slot("x", COORDINATE),
            positional_slot("y", COORDINATE),
            positional_slot("z", COORDINATE),
            positional_slot("world", val -> Bukkit.getWorld(val) != null),
            positional_slot("yaw", COORDINATE),
            positional_slot("pitch", COORDINATE)
    };
    public final DATA_Executable_slot[] SLOTS_velocity = {
            positional_slot("x", NUMBER_OR_PLACEHOLDER),
            positional_slot("y", NUMBER_OR_PLACEHOLDER),
            positional_slot("z", NUMBER_OR_PLACEHOLDER),
            keyed_slot("forward"),
            keyed_slot("up"),
            keyed_slot("right"),
            keyed_slot("max-speed"),
            keyed_slot("flat")
    };
    public final DATA_Executable_slot[] SLOTS_var_set = {
            positional_slot("name", ANY),
            keyed_slot("value"),
            keyed_slot("global")
    };
    public final DATA_Executable_slot[] SLOTS_var_add = {
            positional_slot("name", ANY),
            positional_slot("amount", NUMBER_OR_PLACEHOLDER),
            keyed_slot("min"),
            keyed_slot("max"),
            keyed_slot("default"),
            keyed_slot("global")
    };
    public final DATA_Executable_slot[] SLOTS_var_remove = {
            positional_slot("name", ANY),
            keyed_slot("global")
    };
    public final DATA_Executable_slot[] SLOTS_hologram = {
            positional_slot("ref", ANY),
            positional_slot("duration", INTEGER),
            keyed_slot("id"),
            keyed_slot("follow"),
            keyed_slot("private"),
            keyed_slot("x"),
            keyed_slot("y"),
            keyed_slot("z"),
            keyed_slot("world"),
            keyed_slot("yaw"),
            keyed_slot("pitch")
    };
    public final DATA_Executable_slot[] SLOTS_hologram_remove = {
            positional_slot("id", ANY)
    };

    public final DATA_Executable_slot[] SLOTS_run_on = {
            keyed_slot("radius"),
            keyed_slot("max"),
            keyed_slot("type"),
            keyed_slot("self")
    };

    public void execute(
            String plugin_name,
            LivingEntity sender,
            boolean self_use,
            String event_type,
            Set<Entity> targets,
            Set<Block> blocks,
            List<String> executables,
            HOLDER holder
    ){
        Set<Entity> entities = new HashSet<>();
        if (self_use){
            entities.add(sender);
        }else{
            if (targets != null){
                entities.addAll(targets);
            }
        }

        for (Entity target : entities){
            if (target == null) continue;
            for (String executable_string : executables){
                // ["tag", "<chance>", "<flags>", "executable"]
                String[] split = split_executable(executable_string);
                double chance = 100;
                try{
                    chance = Double.parseDouble(split[1]);
                }catch (Exception ignored){}
                if (Math.random() * 100 > chance) {
                    continue;
                }

                long delay = 0;
                String delay_value = get_flag_value(split[2], FLAG_delay);
                if (delay_value != null) {
                    try{
                        delay = Long.parseLong(delay_value);
                    }catch (NumberFormatException ignored){}
                }

                double final_chance = chance;
                if (delay > 0) {
                    Bukkit.getScheduler().runTaskLater(CORE, () -> {
                        run_executable(plugin_name, sender, target, self_use, event_type, targets, blocks, executables, holder, split, final_chance);
                    }, delay);
                } else {
                    run_executable(plugin_name, sender, target, self_use, event_type, targets, blocks, executables, holder, split, final_chance);
                }
            }
        }
    }

    private void run_executable(
            String plugin_name,
            LivingEntity sender,
            Entity target,
            boolean self_use,
            String event_type,
            Set<Entity> targets,
            Set<Block> blocks,
            List<String> executables,
            HOLDER holder,
            String[] split,
            double chance
    ){
        String tag = split[0];
        String chance_string = split[1];
        String flag = split[2];
        String to_execute = split[3];
        Location target_location = target.getLocation();

        switch (tag){
            case "message" -> {
                target.sendMessage(m_placeholder.replace_placeholders_component(to_execute, holder));
            }
            case "title" -> {
                if (target instanceof Player player) {
                    HOLDER title_holder = holder != null ? holder : new HOLDER();
                    DATA_Executable_args args = DATA_Executable_args.parse(to_execute, true, SLOTS_title);

                    String title = args.text;
                    String subtitle = "";
                    int separator = args.text.indexOf('|');
                    if (separator != -1) {
                        title = args.text.substring(0, separator).trim();
                        subtitle = args.text.substring(separator + 1).trim();
                    }
                    title = args.get_raw("title", title);
                    subtitle = args.get_raw("subtitle", subtitle);

                    long fade_in = args.get_int("fade-in", 10, title_holder);
                    long stay = args.get_int("stay", 70, title_holder);
                    long fade_out = args.get_int("fade-out", 20, title_holder);
                    m_message.show_title(player, title, subtitle, fade_in, stay, fade_out, title_holder);
                }
            }
            case "actionbar" -> {
                if (target instanceof Player player) {
                    HOLDER actionbar_holder = holder != null ? holder : new HOLDER();
                    DATA_Executable_args args = DATA_Executable_args.parse(to_execute, true, SLOTS_actionbar);

                    String text = args.get_raw("text", args.text);
                    long duration = args.get_int("duration", 0, actionbar_holder) * 20L;
                    long refresh = args.get_int("refresh", (int) MANAGER_Message.ACTIONBAR_REFRESH, actionbar_holder);
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        m_message.send_actionbar_timed(player, text, duration, refresh, actionbar_holder);
                    });
                }
            }
            case "bossbar" -> {
                if (target instanceof Player player) {
                    HOLDER bossbar_holder = holder != null ? holder : new HOLDER();
                    DATA_Executable_args args = DATA_Executable_args.parse(to_execute, true, SLOTS_bossbar);

                    String text = args.get_raw("text", args.text);
                    String id = args.get_string("id", null, bossbar_holder);
                    String progress = args.get_raw("progress", "1");
                    BossBar.Color color = Objects.requireNonNullElse(m_message.get_bossbar_color(args.get_string("color", "", bossbar_holder)), BossBar.Color.WHITE);
                    BossBar.Overlay overlay = Objects.requireNonNullElse(m_message.get_bossbar_overlay(args.get_string("overlay", "", bossbar_holder)), BossBar.Overlay.PROGRESS);
                    Set<BossBar.Flag> flags = m_message.get_bossbar_flags(args.get_string("flags", "", bossbar_holder));
                    long duration = args.get_int("duration", 5, bossbar_holder) * 20L;
                    long refresh = args.get_int("refresh", (int) MANAGER_Message.BOSSBAR_REFRESH, bossbar_holder);
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        m_message.show_bossbar_timed(player, id, text, progress, color, overlay, flags, duration, refresh, bossbar_holder);
                    });
                }
            }
            case "bossbar-remove" -> {
                if (target instanceof Player player) {
                    HOLDER bossbar_holder = holder != null ? holder : new HOLDER();
                    DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_bossbar_remove);

                    String id = args.get_string("id", null, bossbar_holder);
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        if (id == null) {
                            m_message.remove_bossbars(player.getUniqueId());
                        } else {
                            m_message.remove_bossbar(player.getUniqueId(), id);
                        }
                    });
                }
            }
            case "teleport" -> {
                HOLDER teleport_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_teleport);

                Location destination = resolve_teleport(target_location, args, teleport_holder);
                if (destination != null) {
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        target.teleport(destination);
                    });
                }
            }
            case "velocity-add", "velocity-set" -> {
                HOLDER velocity_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_velocity);

                boolean add = tag.equals("velocity-add");
                Vector change = resolve_velocity(target_location, args, velocity_holder);
                double max_speed = args.get_double("max-speed", -1.0, velocity_holder);
                Bukkit.getScheduler().runTask(CORE, () -> {
                    Vector result = add ? target.getVelocity().add(change) : change;
                    if (max_speed > 0 && result.length() > max_speed) {
                        result = result.normalize().multiply(max_speed);
                    }
                    target.setVelocity(result);
                });
            }
            case "var-set" -> {
                HOLDER variable_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, true, SLOTS_var_set);

                String owner = m_variable.get_owner(target, args.get_boolean("global", false, variable_holder));
                String name = args.get_string("name", null, variable_holder);
                if (owner != null && name != null) {
                    String val = args.has("value")
                            ? args.get_string("value", "", variable_holder)
                            : m_placeholder.replace_placeholders_string(args.text, variable_holder);
                    m_variable.set_variable(owner, name, val);
                }
            }
            case "var-add" -> {
                HOLDER variable_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_var_add);

                String owner = m_variable.get_owner(target, args.get_boolean("global", false, variable_holder));
                String name = args.get_string("name", null, variable_holder);
                if (owner != null && name != null) {
                    m_variable.add_variable(
                            owner,
                            name,
                            args.get_double("amount", 1, variable_holder),
                            args.get_double("min", Double.NEGATIVE_INFINITY, variable_holder),
                            args.get_double("max", Double.POSITIVE_INFINITY, variable_holder),
                            args.get_double("default", 0, variable_holder)
                    );
                }
            }
            case "var-remove" -> {
                HOLDER variable_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_var_remove);

                String owner = m_variable.get_owner(target, args.get_boolean("global", false, variable_holder));
                String name = args.get_string("name", null, variable_holder);
                if (owner != null && name != null) {
                    m_variable.remove_variable(owner, name);
                }
            }
            case "hologram" -> {
                HOLDER hologram_holder = holder != null ? holder.clone() : new HOLDER();
                if (target instanceof Player player) hologram_holder.set(NKEY.player.getKey(), player);
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_hologram);

                String ref = args.get_string("ref", "", hologram_holder);
                int ref_split = ref.indexOf(':');
                Location location = resolve_teleport(target_location, args, hologram_holder);
                if (ref_split > 0 && location != null) {
                    String id = args.get_string("id", null, hologram_holder);
                    boolean follow = args.get_boolean("follow", false, hologram_holder);
                    boolean private_view = args.get_boolean("private", false, hologram_holder);
                    long duration = args.get_int("duration", 0, hologram_holder) * 20L;
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        m_hologram.show(ref.substring(0, ref_split), ref.substring(ref_split + 1), id, target, location, follow, private_view, duration, hologram_holder);
                    });
                }
            }
            case "hologram-remove" -> {
                HOLDER hologram_holder = holder != null ? holder : new HOLDER();
                DATA_Executable_args args = DATA_Executable_args.parse(to_execute, false, SLOTS_hologram_remove);

                String id = args.get_string("id", null, hologram_holder);
                Bukkit.getScheduler().runTask(CORE, () -> {
                    if (id == null) {
                        m_hologram.remove_owner(target.getUniqueId());
                    } else {
                        m_hologram.remove_named(target.getUniqueId(), id);
                    }
                });
            }
            case "currency" -> {
                if (target instanceof Player player) {
                    HOLDER currency_holder = holder != null ? holder : new HOLDER();
                    String[] parts = m_placeholder.replace_placeholders_string(to_execute, currency_holder).trim().split("\\s+");
                    if (parts.length < 3) break;

                    String action = parts[0].toLowerCase(Locale.ROOT);
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        var currency = m_currency.get_currency(parts[1], plugin_name);
                        if (currency == null) {
                            utils.error_message("<white>Currency not found: <yellow>" + parts[1], null);
                            return;
                        }
                        try {
                            m_currency.apply(currency, player, action, Double.parseDouble(parts[2]));
                        } catch (NumberFormatException e) {
                            utils.error_message("<white>Invalid currency amount: <yellow>" + parts[2], null);
                        }
                    });
                }
            }
            case "transaction" -> {
                if (target instanceof Player player) {
                    HOLDER transaction_holder = holder != null ? holder.clone() : new HOLDER();
                    String transaction_ref = m_placeholder.replace_placeholders_string(to_execute, transaction_holder).trim();
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        m_transaction.run(plugin_name, player, transaction_ref, transaction_holder);
                    });
                }
            }
            case "command" -> {
                if (!to_execute.isEmpty()){
                    to_execute = to_execute
                            .replace("%target-name%", target.getName())
                            .replace("%target-uuid%", target.getUniqueId().toString())
                            .replace("%location-x%", String.valueOf(target.getLocation().getX()))
                            .replace("%location-y%", String.valueOf(target.getLocation().getY()))
                            .replace("%location-z%", String.valueOf(target.getLocation().getZ()))
                    ;
                }
                String final_to_execute = to_execute;
                Bukkit.getScheduler().runTask(CORE, () -> {
                    if (has_flag(flag, FLAG_self_send)){
                        Bukkit.getServer().dispatchCommand(target, final_to_execute);
                    }else{
                        Bukkit.getServer().dispatchCommand(Bukkit.getServer().getConsoleSender(), final_to_execute);
                    }
                });
            }
            case "effect" -> {
                if (target instanceof LivingEntity living) {
                    String[] splitted_effect = to_execute.split(" ");

                    if (splitted_effect.length < 3) {
                        break;
                    }

                    String effect = splitted_effect[0];
                    String timer = splitted_effect[1];
                    String amplifier = splitted_effect[2];

                    boolean hidden;
                    if (splitted_effect.length == 4) {
                        String hidden_string = splitted_effect[3];
                        hidden = hidden_string.equalsIgnoreCase("true");
                    } else {
                        hidden = false;
                    }

                    int effectTimer = Integer.parseInt(timer);
                    int effectAmplifier = Integer.parseInt(amplifier);

                    PotionEffectType effectType = PotionEffectType.getByName(effect);
                    if (effectType != null) {
                        Bukkit.getScheduler().runTask(CORE, () -> {
                            living.addPotionEffect(new PotionEffect(effectType, effectTimer * 20, effectAmplifier - 1, hidden));
                        });
                    }
                }
            }
            case "sound" -> {
                if (target instanceof LivingEntity living) {
                    try {
                        Sound sound = utils.get_sound(to_execute, to_execute);
                        if (sound != null){
                            Bukkit.getScheduler().runTask(CORE, () -> {
                                living.playSound(sound);
                            });
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            case "particle" -> {
                String[] particleData = to_execute.split(" ");

                if (particleData.length < 6) {
                    break;
                }

                try {
                    Particle particle = Particle.valueOf(particleData[0]);
                    int count = Integer.parseInt(particleData[1]);
                    double offsetX = Double.parseDouble(particleData[2]);
                    double offsetY = Double.parseDouble(particleData[3]);
                    double offsetZ = Double.parseDouble(particleData[4]);
                    double speed = Double.parseDouble(particleData[5]);

                    String directionMode = particleData.length > 6 ? particleData[6].toLowerCase() : "static";
                    double radius = particleData.length > 7 ? Double.parseDouble(particleData[7]) : 0;

                    Vector direction = new Vector(0, 0, 0);

                    switch (directionMode) {
                        case "up":
                            direction.setY(1);
                            break;
                        case "down":
                            direction.setY(-1);
                            break;
                        case "left":
                            direction = target_location.getDirection().rotateAroundY(Math.toRadians(90));
                            break;
                        case "right":
                            direction = target_location.getDirection().rotateAroundY(Math.toRadians(-90));
                            break;
                        case "forward":
                            direction = target_location.getDirection();
                            break;
                        case "backward":
                            direction = target_location.getDirection().multiply(-1);
                            break;
                        case "random":
                            direction.setX(Math.random() * 2 - 1);
                            direction.setY(Math.random() * 2 - 1);
                            direction.setZ(Math.random() * 2 - 1);
                            break;
                        default:
                            direction = new Vector(0, 0, 0);
                            break;
                    }

                    if (particleData.length > 8) {
                        try {
                            double customX = particleData.length > 8 ? Double.parseDouble(particleData[8]) : 0;
                            double customY = particleData.length > 9 ? Double.parseDouble(particleData[9]) : 0;
                            double customZ = particleData.length > 10 ? Double.parseDouble(particleData[10]) : 0;

                            direction.setX(customX);
                            direction.setY(customY);
                            direction.setZ(customZ);
                        } catch (NumberFormatException ignored) {}
                    }

                    Vector finalDirection = direction;
                    Bukkit.getScheduler().runTask(CORE, () -> {
                        if (radius > 0) {
                            for (double angle = 0; angle < Math.PI * 2; angle += Math.PI / 8) {
                                double x = target_location.getX() + radius * Math.cos(angle);
                                double z = target_location.getZ() + radius * Math.sin(angle);
                                Location particleLocation = new Location(target_location.getWorld(), x, target_location.getY(), z);
                                target_location.getWorld().spawnParticle(particle, particleLocation, count, offsetX, offsetY, offsetZ, speed);
                            }
                        } else {
                            target_location.getWorld().spawnParticle(particle, target_location, count, offsetX, offsetY, offsetZ, speed, finalDirection);
                        }
                    });

                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            case "special" -> {
                String[] executable_parts = to_execute.split(" ");

                try {
                    HANDLER_Executable handler = get_special_tag_handler(executable_parts[0]);

                    if (handler != null) {
                        handler.handle(
                                plugin_name,
                                executable_parts,
                                split,
                                tag,
                                chance_string,
                                flag,
                                to_execute,
                                chance,
                                sender,
                                target,
                                self_use,
                                event_type,
                                targets,
                                blocks,
                                executables,
                                holder
                        );
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
    }

    private Location resolve_teleport(Location current, DATA_Executable_args args, HOLDER holder){
        World world = current.getWorld();
        String world_name = args.get_string("world", null, holder);
        if (world_name != null) {
            world = Bukkit.getWorld(world_name.trim());
            if (world == null) return null;
        }

        double yaw_radians = Math.toRadians(current.getYaw());
        Vector left = new Vector(Math.cos(yaw_radians), 0, Math.sin(yaw_radians));
        Vector forward = current.getDirection();
        Vector up = forward.clone().crossProduct(left);

        String[] axis_keys = {"x", "y", "z"};
        double[] base = {current.getX(), current.getY(), current.getZ()};
        double[] local = new double[3];
        for (int i = 0; i < 3; i++) {
            String raw = args.get_string(axis_keys[i], null, holder);
            if (raw == null || raw.isBlank()) continue;
            raw = raw.trim();
            try {
                if (raw.startsWith("~")) {
                    base[i] += raw.length() > 1 ? Double.parseDouble(raw.substring(1)) : 0;
                } else if (raw.startsWith("^")) {
                    local[i] = raw.length() > 1 ? Double.parseDouble(raw.substring(1)) : 0;
                } else {
                    base[i] = Double.parseDouble(raw);
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        Vector offset = left.multiply(local[0]).add(up.multiply(local[1])).add(forward.multiply(local[2]));
        float yaw = resolve_angle(args.get_string("yaw", null, holder), current.getYaw());
        float pitch = resolve_angle(args.get_string("pitch", null, holder), current.getPitch());
        return new Location(world, base[0] + offset.getX(), base[1] + offset.getY(), base[2] + offset.getZ(), yaw, pitch);
    }

    private float resolve_angle(String raw, float current){
        if (raw == null || raw.isBlank()) return current;
        raw = raw.trim();
        try {
            if (raw.startsWith("~")) {
                return current + (raw.length() > 1 ? Float.parseFloat(raw.substring(1)) : 0f);
            }
            return Float.parseFloat(raw);
        } catch (NumberFormatException ignored) {
            return current;
        }
    }

    private Vector resolve_velocity(Location location, DATA_Executable_args args, HOLDER holder){
        double yaw_radians = Math.toRadians(location.getYaw());
        Vector left = new Vector(Math.cos(yaw_radians), 0, Math.sin(yaw_radians));
        Vector forward = location.getDirection();
        Vector up = new Vector(0, 1, 0);
        if (args.get_boolean("flat", false, holder)) {
            forward = new Vector(-Math.sin(yaw_radians), 0, Math.cos(yaw_radians));
        } else {
            up = forward.clone().crossProduct(left);
        }

        Vector result = new Vector(
                args.get_double("x", 0, holder),
                args.get_double("y", 0, holder),
                args.get_double("z", 0, holder)
        );
        result.add(forward.multiply(args.get_double("forward", 0, holder)));
        result.add(up.multiply(args.get_double("up", 0, holder)));
        result.add(left.multiply(-args.get_double("right", 0, holder)));
        return result;
    }

    public void register_default(){
        register_flag(FLAG_chance, true);
        register_flag(FLAG_delay, true, "--delay");
        register_flag(FLAG_self_send, false);

        register_special_tag("gui-open", (
                plugin_name,
                executable_parts,
                split,
                tag,
                chance_string,
                flag,
                to_execute,
                chance,
                sender,
                target,
                self_use,
                event_type,
                targets,
                blocks,
                executables,
                holder
        ) -> {
            if (target instanceof Player player){
                if (holder != null) {
                    holder.set(NKEY.player.getKey(), player);
                    if (executable_parts.length > 1) {
                        String gui_plugin = plugin_name;
                        String gui_id = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                        if (executable_parts.length > 2) {
                            gui_plugin = gui_id;
                            gui_id = m_placeholder.replace_placeholders_string(executable_parts[2], holder);
                        }
                        m_gui.open(gui_plugin, player, gui_id, holder);
                    }
                }
            }
            return true;
        });
        register_special_tag("gui-back", (
                plugin_name,
                executable_parts,
                split,
                tag,
                chance_string,
                flag,
                to_execute,
                chance,
                sender,
                target,
                self_use,
                event_type,
                targets,
                blocks,
                executables,
                holder
        ) -> {
            if (target instanceof Player player){
                m_gui.back_gui(player);
            }
            return true;
        });
        register_special_tag("gui-close", (
                plugin_name,
                executable_parts,
                split,
                tag,
                chance_string,
                flag,
                to_execute,
                chance,
                sender,
                target,
                self_use,
                event_type,
                targets,
                blocks,
                executables,
                holder
        ) -> {
            if (target instanceof Player player){
                Bukkit.getScheduler().runTask(CORE, () -> {
                    player.closeInventory();
                });
            }
            return true;
        });
        register_special_tag("change-page", (
                plugin_name,
                executable_parts,
                split,
                tag,
                chance_string,
                flag,
                to_execute,
                chance,
                sender,
                target,
                self_use,
                event_type,
                targets,
                blocks,
                executables,
                holder
        ) -> {
            if (target instanceof Player player){
                String[] page_change_split = to_execute.split(" ");
                String group_id = page_change_split[1];
                String direction;
                if (page_change_split.length >= 3) {
                    direction = page_change_split[2];
                } else {
                    direction = "forward";
                }
                Bukkit.getScheduler().runTask(CORE, () -> {
                    m_gui.change_page(player, group_id, direction, true);
                });
            }
            return true;
        });

        register_special_tag("dialog-open", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 1) {
                HOLDER h = holder != null ? new HOLDER(new HashMap<>(holder.get_data())) : new HOLDER();
                h.set(NKEY.player.getKey(), player);

                String dialogue_plugin = plugin_name;
                String path = m_placeholder.replace_placeholders_string(executable_parts[1], h);
                int prefill_start = 2;
                if (executable_parts.length > 2 && !executable_parts[2].contains("=")) {
                    dialogue_plugin = path;
                    path = m_placeholder.replace_placeholders_string(executable_parts[2], h);
                    prefill_start = 3;
                }

                Map<String, Object> prefill = new HashMap<>();
                for (int i = prefill_start; i < executable_parts.length; i++) {
                    String part = executable_parts[i];
                    int eq = part.indexOf('=');
                    if (eq <= 0) continue;
                    String key = part.substring(0, eq);
                    String value = part.substring(eq + 1);
                    prefill.put(key, value);
                }

                m_dialogue.open(dialogue_plugin, player, path, prefill.isEmpty() ? null : prefill, h);
            }
            return true;
        });

        register_special_tag("item-give", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 2) {
                String item_plugin = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                String item_path = m_placeholder.replace_placeholders_string(executable_parts[2], holder);
                int give_amount = 1;
                if (executable_parts.length > 3) {
                    try {
                        give_amount = Math.max(1, Integer.parseInt(m_placeholder.replace_placeholders_string(executable_parts[3], holder)));
                    } catch (NumberFormatException ignored) {}
                }
                me.fivekfubi.raidcore.Item.Data.DATA_Item give_data = m_item.get_item_data(item_plugin, item_path);
                if (give_data != null && give_data.original != null) {
                    m_item.give_items(player, give_data, new HOLDER(), give_amount);
                }
            }
            return true;
        });

        register_special_tag("item-browser-open", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 1) {
                String folder_path = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_open(player, folder_path));
            }
            return true;
        });

        register_special_tag("item-browser-up", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_up(player));
            }
            return true;
        });

        register_special_tag("item-browser-clear", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_clear(player));
            }
            return true;
        });

        register_special_tag("item-browser-search", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_search(player));
            }
            return true;
        });

        register_special_tag("item-browser-recipe", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 2) {
                String recipe_plugin = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                String recipe_path = m_placeholder.replace_placeholders_string(executable_parts[2], holder);
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_recipe(player, recipe_plugin, recipe_path));
            }
            return true;
        });

        register_special_tag("item-browser-recipe-next", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_recipe_step(player, 1));
            }
            return true;
        });

        register_special_tag("item-browser-recipe-prev", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_recipe_step(player, -1));
            }
            return true;
        });

        register_special_tag("item-browser-tab", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 1) {
                String station = executable_parts[1];
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_tab(player, station));
            }
            return true;
        });

        register_special_tag("item-browser-ingredient", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_gui.browser_recipe_ingredient(player));
            }
            return true;
        });

        register_special_tag("music-play", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 1) {
                String music_id = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                String mode = executable_parts.length > 2 ? executable_parts[2].toLowerCase() : MANAGER_Music.MUSIC_NOW;
                DATA_Music music = m_music.get_music(music_id);
                if (music != null && MANAGER_Music.MUSIC_MODES.contains(mode)) {
                    m_music.play_song(music, player, null, MANAGER_Music.DEFAULT_PLAY_VOLUME, mode.equals(MANAGER_Music.MUSIC_QUEUE));
                }
            }
            return true;
        });

        register_special_tag("music-edit", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 1) {
                String music_id = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                m_music.edit(player, music_id);
            }
            return true;
        });

        register_special_tag("music-stop", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                Bukkit.getScheduler().runTask(CORE, () -> m_music.stop_player(player));
            }
            return true;
        });

        register_special_tag("particle-play", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (executable_parts.length > 1) {
                HOLDER h = holder != null ? new HOLDER(new HashMap<>(holder.get_data())) : new HOLDER();
                if (target instanceof Player player) h.set(NKEY.player.getKey(), player);

                String particle_plugin = plugin_name;
                String path = m_placeholder.replace_placeholders_string(executable_parts[1], h);
                if (executable_parts.length > 2) {
                    particle_plugin = path;
                    path = m_placeholder.replace_placeholders_string(executable_parts[2], h);
                }

                String final_plugin = particle_plugin;
                String final_path = path;
                Bukkit.getScheduler().runTask(CORE, () -> m_particle.play(final_plugin, final_path, null, target, null, h));
            }
            return true;
        });

        register_special_tag("particle-stop", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            Bukkit.getScheduler().runTask(CORE, () -> m_particle.stop_owner(target.getUniqueId()));
            return true;
        });

        register_special_tag("dialog-close", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                m_dialogue.close(player);
            }
            return true;
        });

        register_special_tag("dialog-back", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player) {
                m_dialogue.back_dialogue(player);
            }
            return true;
        });

        register_special_tag("ability-use", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof LivingEntity living && executable_parts.length > 1) {
                String ref = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                String id = executable_parts.length > 2 ? m_placeholder.replace_placeholders_string(executable_parts[2], holder) : null;
                run_sync(() -> m_ability.use(plugin_name, living, ref, id, event_type, targets, blocks, holder));
            }
            return true;
        });

        register_special_tag("stat-add", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof Player player && executable_parts.length > 2) {
                String pool_id = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                double amount = m_stat.resolve_amount(join_parts(executable_parts, 2), holder);
                run_sync(() -> {
                    if (amount > 0 && pool_id.equals(MANAGER_Stat.POOL_HEALTH)) {
                        m_stat.heal(player, amount);
                    } else {
                        m_stat.add_current(player, pool_id, amount);
                    }
                });
            }
            return true;
        });

        register_special_tag("damage", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            if (target instanceof LivingEntity living && executable_parts.length > 2) {
                String type_id = m_placeholder.replace_placeholders_string(executable_parts[1], holder);
                double amount = m_stat.resolve_amount(join_parts(executable_parts, 2), holder);
                Bukkit.getScheduler().runTask(CORE, () -> m_stat.deal_damage(sender, living, type_id, amount));
            }
            return true;
        });

        register_special_tag("run-on", (
                plugin_name, executable_parts, split, tag, chance_string, flag,
                to_execute, chance, sender, target, self_use, event_type, targets, blocks, executables, holder
        ) -> {
            int line_start = to_execute.indexOf('[');
            if (line_start == -1) return true;

            String line = to_execute.substring(line_start);
            HOLDER h = holder != null ? holder : new HOLDER();
            DATA_Executable_args args = DATA_Executable_args.parse(to_execute.substring(executable_parts[0].length(), line_start), false, SLOTS_run_on);

            double radius = args.get_double("radius", 5, h);
            int max = args.get_int("max", 0, h);
            String type = args.get_string("type", "mobs", h);
            boolean self = args.get_boolean("self", false, h);
            Bukkit.getScheduler().runTask(CORE, () -> {
                for (LivingEntity found : find_targets(target, sender, radius, max, type, self)) {
                    HOLDER target_holder = h.clone();
                    target_holder.set(NKEY.target.getKey(), found);
                    execute(plugin_name, sender, false, event_type, Set.of(found), blocks, List.of(line), target_holder);
                }
            });
            return true;
        });
    }

    private void run_sync(Runnable runnable) {
        if (Bukkit.isPrimaryThread()) {
            runnable.run();
        } else {
            Bukkit.getScheduler().runTask(CORE, runnable);
        }
    }

    private String join_parts(String[] parts, int start) {
        return String.join(" ", Arrays.copyOfRange(parts, start, parts.length));
    }

    public List<LivingEntity> find_targets(Entity center, LivingEntity sender, double radius, int max, String type, boolean self) {
        Set<String> types = new HashSet<>(List.of(type.toLowerCase(Locale.ROOT).split(",")));
        Location location = center.getLocation();

        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity living : location.getNearbyLivingEntities(radius)) {
            if (living.isDead() || living instanceof ArmorStand) continue;
            if (living == sender && !self) continue;
            if (living instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) continue;

            boolean matches = types.contains("all")
                    || types.contains(living instanceof Player ? "players" : "mobs")
                    || types.contains(living.getType().getKey().getKey())
                    || living == sender;
            if (matches && living.getLocation().distanceSquared(location) <= radius * radius) found.add(living);
        }

        found.sort(Comparator.comparingDouble(living -> living.getLocation().distanceSquared(location)));
        return max > 0 && found.size() > max ? new ArrayList<>(found.subList(0, max)) : found;
    }
    public interface HANDLER_Executable {
        boolean handle(
                String       plugin_name,
                String[]     executable_parts,
                String[]     split,
                String       tag,
                String       chance_string,
                String       flag,
                String       to_execute,
                double       chance,
                LivingEntity sender,
                Entity       target,
                boolean      self_use,
                String       event_type,
                Set<Entity>  targets,
                Set<Block>   blocks,
                List<String> executables,
                HOLDER       holder
        );
    }
    public final Map<String, HANDLER_Executable> SPECIAL_TAG_HANDLERS = new HashMap<>();

    public void register_special_tag(String type, HANDLER_Executable handler) {
        String formatted = type.toLowerCase(Locale.ROOT);
        SPECIAL_TAG_HANDLERS.put(formatted, handler);
    }
    public HANDLER_Executable get_special_tag_handler(String type) {
        return SPECIAL_TAG_HANDLERS.get(type.toLowerCase(Locale.ROOT));
    }

    public String[] split_executable(String input) {
        String inside = input.substring(1, input.indexOf(']')).trim();
        String after = input.substring(input.indexOf(']') + 1).trim();
        String[] parts = inside.split(" ");
        String command = parts[0].toLowerCase();
        String num = "100";
        List<String> flags = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            if (parts[i].startsWith("--")) {
                String lowered = parts[i].toLowerCase();
                String name = FLAG_ALIASES.getOrDefault(lowered, lowered);
                boolean has_value = i + 1 < parts.length && !parts[i + 1].startsWith("--");
                if (FLAG_VALUES.getOrDefault(name, false) && has_value) {
                    flags.add(name + "=" + parts[++i]);
                } else {
                    flags.add(name);
                }
            } else {
                num = parts[i];
            }
        }
        String flag = String.join(" ", flags);
        String chance_value = get_flag_value(flag, FLAG_chance);
        if (chance_value != null) num = chance_value;
        return new String[] {command, num, flag, after};
    }

    public final Map<String, String> FLAG_ALIASES = new HashMap<>();
    public final Map<String, Boolean> FLAG_VALUES = new HashMap<>();

    public void register_flag(String name, boolean takes_value, String... aliases) {
        String formatted = name.toLowerCase(Locale.ROOT);
        FLAG_VALUES.put(formatted, takes_value);
        FLAG_ALIASES.put(formatted, formatted);
        for (String alias : aliases) {
            FLAG_ALIASES.put(alias.toLowerCase(Locale.ROOT), formatted);
        }
    }

    public boolean has_flag(String flags, String name) {
        for (String flag : flags.split(" ")) {
            int eq = flag.indexOf('=');
            String key = eq == -1 ? flag : flag.substring(0, eq);
            if (key.equals(name)) return true;
        }
        return false;
    }

    public String get_flag_value(String flags, String name) {
        for (String flag : flags.split(" ")) {
            int eq = flag.indexOf('=');
            if (eq == -1) continue;
            if (flag.substring(0, eq).equals(name)) return flag.substring(eq + 1);
        }
        return null;
    }
}
