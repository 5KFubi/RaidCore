package me.fivekfubi.raidcore.Message;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Message.Data.DATA_Bossbar_active;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Message {
    public Map<String, Map<String, List<String>>> messages = new HashMap<>();
    public List<String> get_message(String plugin_name, String path){
        Map<String, List<String>> plugin_messages = messages.get(plugin_name);
        if (plugin_messages != null){
            return plugin_messages.get(path);
        }
        return null;
    }

    public void send_message(LivingEntity entity, List<String> message, HOLDER holder_data){
        if (entity == null) return;
        if (message == null) return;
        entity.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
    }
    public void send_message(String plugin_name, String path, LivingEntity entity, HOLDER holder_data){
        if (entity == null) return;
        if (path == null) return;
        List<String> message = get_message(plugin_name, path);
        if (message == null) return;
        if (holder_data == null) holder_data = new HOLDER();
        holder_data.set(NKEY.message_plugin.getKey(), plugin_name);
        entity.sendMessage(m_placeholder.replace_placeholders_component(message, holder_data));
    }
    public void send_actionbar(String plugin_name, String path, Player player, HOLDER holder_data){
        if (player == null) return;
        if (path == null) return;
        List<String> message = get_message(plugin_name, path);
        if (message == null) return;
        if (holder_data == null) holder_data = new HOLDER();
        holder_data.set(NKEY.message_plugin.getKey(), plugin_name);
        last_actionbars.put(player.getUniqueId(), System.currentTimeMillis());
        player.sendActionBar(m_placeholder.replace_placeholders_component(message, holder_data));
    }
    public void send_actionbar(Player player, String text, HOLDER holder_data){
        if (player == null) return;
        if (text == null) return;
        if (holder_data == null) holder_data = new HOLDER();
        last_actionbars.put(player.getUniqueId(), System.currentTimeMillis());
        player.sendActionBar(m_placeholder.replace_placeholders_component(text, holder_data));
    }
    public void load_messages(JavaPlugin plugin){
        load_messages(plugin.getName());
    }
    public void load_messages(String plugin_name){
        DATA_Config config_data = m_config.get_config_data(plugin_name,List.of("messages.yml"));
        if (config_data == null){
            utils.console_message(true, " <red>Could not load messages.yml for plugin `" + plugin_name + "`, file does not exist.");
            return;
        }
        FileConfiguration config = config_data.config;

        ConfigurationSection root = config.getConfigurationSection("messages");
        if (root != null){
            load_section_recursive(plugin_name, "messages", root);
        }
    }

    public void load_section_recursive(String plugin_name, String prefix, ConfigurationSection section) {
        for (String key : section.getKeys(false)) {
            String path = prefix + "." + key;
            if (section.isConfigurationSection(key)) {
                ConfigurationSection child = section.getConfigurationSection(key);
                if (child != null){
                    load_section_recursive(plugin_name, path, child);
                }
            } else {
                List<String> list = section.getStringList(key);
                if (!list.isEmpty()) {
                    Map<String, List<String>> plugin_messages = messages.computeIfAbsent(plugin_name, k -> new HashMap<>());
                    plugin_messages.put(path, list);
                    m_placeholder.register_message_placeholders(plugin_name, path);
                } else {
                    String str = section.getString(key);
                    if (str != null) {
                        Map<String, List<String>> plugin_messages = messages.computeIfAbsent(plugin_name, k -> new HashMap<>());
                        plugin_messages.put(path, List.of(str));
                        m_placeholder.register_message_placeholders(plugin_name, path);
                    }
                }
            }
        }
    }

    public BossBar show_bossbar(Player player, String text, float progress, BossBar.Color color, BossBar.Overlay overlay, HOLDER holder){
        BossBar bossbar = BossBar.bossBar(
                m_placeholder.replace_placeholders_component(text, holder),
                progress,
                color,
                overlay
        );
        player.showBossBar(bossbar);
        return bossbar;
    }

    public void show_title(Player player, String title, String subtitle, long fade_in, long stay, long fade_out, HOLDER holder){
        player.showTitle(Title.title(
                m_placeholder.replace_placeholders_component(title, holder),
                m_placeholder.replace_placeholders_component(subtitle, holder),
                Title.Times.times(
                        Duration.ofMillis(fade_in * 50L),
                        Duration.ofMillis(stay * 50L),
                        Duration.ofMillis(fade_out * 50L)
                )
        ));
    }

    public static final long BOSSBAR_REFRESH = 10;
    public static final long ACTIONBAR_REFRESH = 20;
    public final Map<UUID, Map<String, DATA_Bossbar_active>> active_bossbars = new HashMap<>();
    public final Map<UUID, BukkitTask> active_actionbars = new HashMap<>();
    public final Map<UUID, Long> last_actionbars = new ConcurrentHashMap<>();

    public boolean has_actionbar(UUID uuid, long ticks){
        if (active_actionbars.containsKey(uuid)) return true;
        Long last = last_actionbars.get(uuid);
        return last != null && System.currentTimeMillis() - last < ticks * 50;
    }

    public void send_actionbar_timed(Player player, String text, long duration, long refresh, HOLDER holder){
        if (player == null) return;
        if (text == null) return;
        UUID uuid = player.getUniqueId();
        BukkitTask previous = active_actionbars.remove(uuid);
        if (previous != null) previous.cancel();

        HOLDER actionbar_holder = holder != null ? holder.clone() : new HOLDER();
        actionbar_holder.set(NKEY.player.getKey(), player);
        send_actionbar(player, text, actionbar_holder);
        if (duration <= 0) return;

        long period = Math.max(1, refresh);
        long[] elapsed = {0};
        active_actionbars.put(uuid, Bukkit.getScheduler().runTaskTimer(CORE, () -> {
            elapsed[0] += period;
            if (!player.isOnline() || elapsed[0] >= duration){
                BukkitTask finished = active_actionbars.remove(uuid);
                if (finished != null) finished.cancel();
                return;
            }
            send_actionbar(player, text, actionbar_holder);
        }, period, period));
    }

    public DATA_Bossbar_active show_bossbar_timed(Player player, String id, String text, String progress, BossBar.Color color, BossBar.Overlay overlay, Set<BossBar.Flag> flags, long duration, long refresh, HOLDER holder){
        if (player == null) return null;
        if (id == null || id.isEmpty()) id = UUID.randomUUID().toString();
        UUID uuid = player.getUniqueId();
        remove_bossbar(uuid, id);

        DATA_Bossbar_active active = new DATA_Bossbar_active();
        active.id = id;
        active.uuid = uuid;
        active.text = text != null ? text : "";
        active.progress = progress;
        active.duration = duration;
        active.refresh = Math.max(1, refresh);
        active.holder = holder != null ? holder.clone() : new HOLDER();
        active.holder.set(NKEY.player.getKey(), player);
        active.bar = BossBar.bossBar(
                m_placeholder.replace_placeholders_component(active.text, active.holder),
                get_bossbar_progress(active),
                color,
                overlay,
                flags
        );
        player.showBossBar(active.bar);
        active_bossbars.computeIfAbsent(uuid, key -> new HashMap<>()).put(id, active);

        active.task = Bukkit.getScheduler().runTaskTimer(CORE, () -> tick_bossbar(active), active.refresh, active.refresh);
        if (duration > 0){
            active.end_task = Bukkit.getScheduler().runTaskLater(CORE, () -> remove_bossbar(uuid, active.id), duration);
        }
        return active;
    }

    public void tick_bossbar(DATA_Bossbar_active active){
        Player player = Bukkit.getPlayer(active.uuid);
        if (player == null || !player.isOnline()){
            remove_bossbar(active.uuid, active.id);
            return;
        }
        active.elapsed += active.refresh;
        active.bar.name(m_placeholder.replace_placeholders_component(active.text, active.holder));
        active.bar.progress(get_bossbar_progress(active));
    }

    public float get_bossbar_progress(DATA_Bossbar_active active){
        String spec = active.progress == null ? "1" : active.progress.trim();
        float value;
        if (spec.equalsIgnoreCase("drain")){
            value = active.duration > 0 ? 1f - ((float) active.elapsed / active.duration) : 1f;
        }else if (spec.equalsIgnoreCase("fill")){
            value = active.duration > 0 ? (float) active.elapsed / active.duration : 1f;
        }else{
            try{
                value = Float.parseFloat(m_placeholder.replace_placeholders_string(spec, active.holder).trim());
            }catch (NumberFormatException ignored){
                value = 1f;
            }
        }
        if (Float.isNaN(value)) value = 1f;
        return Math.max(0f, Math.min(1f, value));
    }

    public void remove_bossbar(UUID uuid, String id){
        Map<String, DATA_Bossbar_active> player_bars = active_bossbars.get(uuid);
        if (player_bars == null) return;
        DATA_Bossbar_active active = player_bars.remove(id);
        if (player_bars.isEmpty()) active_bossbars.remove(uuid);
        if (active != null) close_bossbar(active);
    }

    public void remove_bossbars(UUID uuid){
        Map<String, DATA_Bossbar_active> player_bars = active_bossbars.remove(uuid);
        if (player_bars == null) return;
        for (DATA_Bossbar_active active : player_bars.values()){
            close_bossbar(active);
        }
    }

    public void close_bossbar(DATA_Bossbar_active active){
        if (active.task != null) active.task.cancel();
        if (active.end_task != null) active.end_task.cancel();
        Player player = Bukkit.getPlayer(active.uuid);
        if (player != null) player.hideBossBar(active.bar);
    }

    public void clear_player(UUID uuid){
        remove_bossbars(uuid);
        BukkitTask actionbar = active_actionbars.remove(uuid);
        if (actionbar != null) actionbar.cancel();
        last_actionbars.remove(uuid);
    }

    public BossBar.Color get_bossbar_color(String value){
        if (value == null) return null;
        try{
            return BossBar.Color.valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        }catch (IllegalArgumentException ignored){
            return null;
        }
    }

    public BossBar.Overlay get_bossbar_overlay(String value){
        if (value == null) return null;
        try{
            return BossBar.Overlay.valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        }catch (IllegalArgumentException ignored){
            return null;
        }
    }

    public Set<BossBar.Flag> get_bossbar_flags(String value){
        Set<BossBar.Flag> flags = EnumSet.noneOf(BossBar.Flag.class);
        if (value == null || value.isBlank()) return flags;
        for (String part : value.split(",")){
            BossBar.Flag flag = switch (part.trim().toLowerCase(Locale.ROOT).replace('_', '-')){
                case "darken-sky", "darken-screen", "darken" -> BossBar.Flag.DARKEN_SCREEN;
                case "fog", "create-world-fog" -> BossBar.Flag.CREATE_WORLD_FOG;
                case "music", "boss-music", "play-boss-music" -> BossBar.Flag.PLAY_BOSS_MUSIC;
                default -> null;
            };
            if (flag != null) flags.add(flag);
        }
        return flags;
    }
}