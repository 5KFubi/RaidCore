package me.fivekfubi.raidcore.Ability;

import me.fivekfubi.raidcore.Ability.Data.DATA_Ability;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
import me.fivekfubi.raidcore.Item.Data.DATA_Item;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Ability {

    public final Map<String, Map<String, DATA_Ability>> abilities = new HashMap<>();
    public final Map<UUID, Map<String, Set<String>>> unlocked_abilities = new ConcurrentHashMap<>(); // player | source id | ability refs
    private final Set<String> running = new HashSet<>();


    public void load(){
        for (String plugin_name : CORE.registered_plugins.keySet()) load(plugin_name);
    }

    public void load(String plugin_name){
        Map<String, DATA_Ability> plugin_abilities = new LinkedHashMap<>();

        for (DATA_Config config_data : m_config.get_configs_from_root(plugin_name, "Abilities")){
            if (config_data == null || config_data.config == null) continue;

            String path_string = config_data.string_path();
            ConfigurationSection actions_section = config_data.config.getConfigurationSection("actions");
            if (actions_section == null){
                utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'actions' section. Skipping file.", null);
                continue;
            }

            DATA_Ability data = new DATA_Ability();
            data.plugin = plugin_name;
            data.path = path_string;
            data.name = config_data.config.getString("display.name", config_data.file_name);
            data.action_data = m_item.get_action_data(plugin_name, actions_section, path_string);
            plugin_abilities.put(path_string, data);
        }

        abilities.put(plugin_name, plugin_abilities);
    }


    public String get_ref(String ref, String default_plugin){
        return ref.indexOf(':') == -1 ? default_plugin + ":" + ref : ref;
    }

    public DATA_Ability get_ability(String ref, String default_plugin){
        if (ref == null) return null;

        String full_ref = get_ref(ref, default_plugin);
        int split = full_ref.indexOf(':');
        Map<String, DATA_Ability> plugin_abilities = abilities.get(full_ref.substring(0, split));
        return plugin_abilities != null ? plugin_abilities.get(full_ref.substring(split + 1)) : null;
    }

    public List<DATA_Ability> get_item_abilities(String plugin_name, DATA_Item item_data){
        if (item_data == null || item_data.abilities.isEmpty()) return List.of();

        List<DATA_Ability> item_abilities = new ArrayList<>();
        for (String ref : item_data.abilities){
            DATA_Ability data = get_ability(ref, plugin_name);
            if (data != null && !item_abilities.contains(data)) item_abilities.add(data);
        }
        return item_abilities;
    }

    public boolean has_event(String plugin_name, DATA_Item item_data, String action){
        for (DATA_Ability data : get_item_abilities(plugin_name, item_data)){
            if (data.action_data.action_event.containsKey(action)) return true;
        }
        return false;
    }

    public boolean has_passive(String plugin_name, DATA_Item item_data){
        for (DATA_Ability data : get_item_abilities(plugin_name, item_data)){
            if (!data.action_data.action_passive.isEmpty()) return true;
        }
        return false;
    }


    public void set_unlocked(UUID uuid, String source, String default_plugin, Collection<String> refs){
        Set<String> full_refs = new HashSet<>();
        for (String ref : refs) full_refs.add(get_ref(ref, default_plugin));
        unlocked_abilities.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(source, full_refs);
    }

    public void remove_unlocked(UUID uuid, String source){
        Map<String, Set<String>> sources = unlocked_abilities.get(uuid);
        if (sources == null) return;
        sources.remove(source);
        if (sources.isEmpty()) unlocked_abilities.remove(uuid);
    }

    public void clear_player(UUID uuid){
        unlocked_abilities.remove(uuid);
    }

    public boolean is_unlocked(UUID uuid, DATA_Ability data){
        Map<String, Set<String>> sources = unlocked_abilities.get(uuid);
        if (sources == null || data == null) return false;
        for (Set<String> refs : sources.values()){
            if (refs.contains(data.ref())) return true;
        }
        return false;
    }


    public HOLDER create_holder(DATA_Ability data, LivingEntity entity, HOLDER holder){
        HOLDER ability_holder = holder != null ? holder.clone() : new HOLDER();
        if (entity instanceof Player player) ability_holder.set(NKEY.player.getKey(), player);
        ability_holder.set(NKEY.ability.getKey(), data);
        return ability_holder;
    }

    public boolean run_event(DATA_Ability data, LivingEntity entity, String event_type, String action, Set<Entity> targets, Set<Block> blocks, HOLDER holder, boolean was_cancelled){
        List<DATA_Action_State> states = data.action_data.action_event.get(action);
        if (states == null) return was_cancelled;
        return m_event.run_states(data.plugin, entity, event_type, action, states, targets, blocks, create_holder(data, entity, holder), true, was_cancelled);
    }

    public void run_passive(DATA_Ability data, LivingEntity entity, HOLDER holder){
        if (data.action_data.action_passive.isEmpty()) return;
        HOLDER ability_holder = create_holder(data, entity, holder);
        for (List<DATA_Action_State> states : data.action_data.action_passive.values()){
            m_event.run_states(data.plugin, entity, "ABILITY_PASSIVE", "ABILITY_PASSIVE", states, null, null, ability_holder, true, false);
        }
    }

    public boolean use(String default_plugin, LivingEntity entity, String ref, String id, String event_type, Set<Entity> targets, Set<Block> blocks, HOLDER holder){
        DATA_Ability data = get_ability(ref, default_plugin);
        if (data == null){
            utils.error_message("<white>Ability not found: <yellow>" + ref, null);
            return false;
        }

        List<DATA_Action_State> states = find_states(data, id);
        if (states.isEmpty()){
            utils.error_message("<red>Path: <yellow>" + data.path + "<white> | Ability action not found: <yellow>" + id, null);
            return false;
        }

        String running_key = entity.getUniqueId() + "|" + data.ref() + "|" + id;
        if (!running.add(running_key)) return false;
        try {
            m_event.run_states(data.plugin, entity, event_type, "ABILITY_USE", states, targets, blocks, create_holder(data, entity, holder), true, false);
        } finally {
            running.remove(running_key);
        }
        return true;
    }

    private List<DATA_Action_State> find_states(DATA_Ability data, String id){
        List<List<DATA_Action_State>> groups = new ArrayList<>(data.action_data.action_event.values());
        if (id != null) groups.addAll(data.action_data.action_passive.values());

        List<DATA_Action_State> states = new ArrayList<>();
        for (List<DATA_Action_State> group : groups){
            for (DATA_Action_State state : group){
                if (id != null && !id.equals(state.id)) continue;
                if (!states.contains(state)) states.add(state);
            }
        }
        return states;
    }
}
