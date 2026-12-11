package me.fivekfubi.raidcore.Executable;

import me.fivekfubi.raidcore.GUI.Data.GUI_Inventory;
import me.fivekfubi.raidcore.GUI.Data.GUI_Item;
import me.fivekfubi.raidcore.GUI.MANAGER_GUI;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Music.Data.DATA_Music;
import me.fivekfubi.raidcore.Music.MANAGER_Music;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Executable {

    public final String FLAG_self_send = "--s";
    public final String FLAG_chance = "--c";
    public final String FLAG_delay = "--d";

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
