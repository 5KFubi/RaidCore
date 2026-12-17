package me.fivekfubi.raidcore.Cooldown;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Cooldown.Data.DATA_Cooldown;
import me.fivekfubi.raidcore.Cooldown.Data.DATA_Cooldown_saved;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Cooldown {
    public Map<String, Map<UUID, Map<Object, DATA_Cooldown>>> cooldown_map = new HashMap<>();
    public ConcurrentHashMap<String, DATA_Cooldown_saved> saved_cache = new ConcurrentHashMap<>();
    public long persist_min_ticks = 400L;


    public void load(){
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        persist_min_ticks = config_data.config.getLong("cooldown.persist-min-ticks", 400L);
    }

    public void load_saved(){
        long now = System.currentTimeMillis();
        for (DATA_Cooldown_saved saved : saved_cache.values()){
            if (now >= saved.end_time){
                saved_cache.remove(saved.id);
                continue;
            }

            try {
                DATA_Cooldown data = new DATA_Cooldown();
                data.plugin_name = saved.plugin.isEmpty() ? null : saved.plugin;
                data.key = saved.cooldown_key;
                data.uuid = UUID.fromString(saved.player_uuid);
                data.start = saved.start_time;
                data.end = saved.end_time;
                cooldown_map
                        .computeIfAbsent(data.plugin_name, p -> new HashMap<>())
                        .computeIfAbsent(data.uuid, u -> new HashMap<>())
                        .put(data.key, data);
            } catch (Throwable t) {
                saved_cache.remove(saved.id);
            }
        }
    }


    private Object get_key(Object key){
        if (key instanceof DATA_Action_Condition condition && condition.id != null) return condition.id;
        return key;
    }

    private String get_saved_id(String plugin_name, UUID uuid, Object key){
        return (plugin_name == null ? "" : plugin_name) + "|" + uuid + "|" + key;
    }

    private void remove_saved(String plugin_name, UUID uuid, Object key){
        if (saved_cache.isEmpty()) return;
        saved_cache.remove(get_saved_id(plugin_name, uuid, key));
    }


    public void add_cooldown(String plugin_name, UUID uuid, Object key, long ticks) {
        Object stored_key = get_key(key);

        DATA_Cooldown data = new DATA_Cooldown();
        data.plugin_name = plugin_name;
        data.key = stored_key;
        data.uuid = uuid;
        data.start = System.currentTimeMillis();
        data.end = data.start + (ticks * 50);
        cooldown_map
                .computeIfAbsent(plugin_name, p -> new HashMap<>())
                .computeIfAbsent(uuid, u -> new HashMap<>())
                .put(stored_key, data);

        boolean persistable = key instanceof DATA_Action_Condition condition && condition.id != null;
        if (!persistable) return;

        if (ticks < persist_min_ticks) {
            remove_saved(plugin_name, uuid, stored_key);
            return;
        }

        DATA_Cooldown_saved saved = new DATA_Cooldown_saved();
        saved.id = get_saved_id(plugin_name, uuid, stored_key);
        saved.plugin = plugin_name == null ? "" : plugin_name;
        saved.player_uuid = uuid.toString();
        saved.cooldown_key = (String) stored_key;
        saved.start_time = data.start;
        saved.end_time = data.end;
        saved_cache.put(saved.id, saved);
    }


    public void clear_cooldowns(UUID uuid) {
        for (Map<UUID, Map<Object, DATA_Cooldown>> plugin_map : cooldown_map.values()) {
            plugin_map.remove(uuid);
        }

        String uuid_string = uuid.toString();
        for (DATA_Cooldown_saved saved : saved_cache.values()) {
            if (saved.player_uuid.equals(uuid_string)) saved_cache.remove(saved.id);
        }
    }


    public Map<Object, DATA_Cooldown> get_cooldowns(String plugin_name, UUID uuid){
        Map<UUID, Map<Object, DATA_Cooldown>> plugin_map = cooldown_map.get(plugin_name);
        if (plugin_map == null) return null;
        return plugin_map.get(uuid);
    }
    public DATA_Cooldown get_cooldown(String plugin_name, UUID uuid, Object key){
        Map<Object, DATA_Cooldown> cooldowns = get_cooldowns(plugin_name, uuid);
        if (cooldowns == null) return null;
        return cooldowns.get(get_key(key));
    }


    public boolean on_cooldown(String plugin_name, UUID uuid, Object key) {
        Map<UUID, Map<Object, DATA_Cooldown>> plugin_map = cooldown_map.get(plugin_name);
        if (plugin_map == null) return false;

        Map<Object, DATA_Cooldown> player_map = plugin_map.get(uuid);
        if (player_map == null) return false;

        Object stored_key = get_key(key);
        DATA_Cooldown data = player_map.get(stored_key);
        if (data == null || data.end == null) return false;

        long now = System.currentTimeMillis();
        if (now >= data.end) {
            player_map.remove(stored_key);
            if (player_map.isEmpty()) plugin_map.remove(uuid);
            remove_saved(plugin_name, uuid, stored_key);
            return false;
        }

        return true;
    }


    public boolean on_cooldown(DATA_Cooldown data) {
        long now = System.currentTimeMillis();
        if (now >= data.end) {
            Map<UUID, Map<Object, DATA_Cooldown>> plugin_map = cooldown_map.get(data.plugin_name);
            if (plugin_map != null){
                Map<Object, DATA_Cooldown> player_map = plugin_map.get(data.uuid);
                if (player_map != null){
                    player_map.remove(data.key);
                    if (player_map.isEmpty()) plugin_map.remove(data.uuid);
                }
            }
            remove_saved(data.plugin_name, data.uuid, data.key);
            return false;
        }
        return true;
    }


    public void remove_cooldown(String plugin_name, UUID uuid, Object key) {
        Map<UUID, Map<Object, DATA_Cooldown>> plugin_map = cooldown_map.get(plugin_name);
        if (plugin_map == null) return;
        Map<Object, DATA_Cooldown> player_map = plugin_map.get(uuid);
        Object stored_key = get_key(key);
        if (player_map != null) {
            player_map.remove(stored_key);
            if (player_map.isEmpty()) plugin_map.remove(uuid);
        }
        remove_saved(plugin_name, uuid, stored_key);
    }
}