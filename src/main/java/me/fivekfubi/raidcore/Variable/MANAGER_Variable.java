package me.fivekfubi.raidcore.Variable;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Variable.Data.DATA_Variable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Variable {
    public static final String GLOBAL_OWNER = "global";

    public ConcurrentHashMap<String, DATA_Variable> variable_cache = new ConcurrentHashMap<>();
    public String default_value = "0";


    public void load(){
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        default_value = config_data.config.getString("variable.default-value", "0");
    }


    public String get_id(String owner, String name){
        return owner + "|" + name.toLowerCase(Locale.ROOT);
    }

    public String get_owner(Entity entity, boolean global){
        if (global) return GLOBAL_OWNER;
        if (entity instanceof Player player) return player.getUniqueId().toString();
        return null;
    }

    private DATA_Variable create_data(String id, String owner, String name, String val){
        DATA_Variable data = new DATA_Variable();
        data.id = id;
        data.owner = owner;
        data.name = name.toLowerCase(Locale.ROOT);
        data.val = val != null ? val : "";
        return data;
    }


    public DATA_Variable get_data(String owner, String name){
        if (owner == null || name == null) return null;
        return variable_cache.get(get_id(owner, name));
    }

    public boolean has_variable(String owner, String name){
        return get_data(owner, name) != null;
    }

    public String get_variable(String owner, String name){
        return get_variable(owner, name, default_value);
    }

    public String get_variable(String owner, String name, String fallback){
        DATA_Variable data = get_data(owner, name);
        return data != null ? data.val : fallback;
    }

    public double get_number(String owner, String name, double fallback){
        DATA_Variable data = get_data(owner, name);
        if (data == null) return fallback;
        try {
            return Double.parseDouble(data.val.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }


    public void set_variable(String owner, String name, String val){
        if (owner == null || name == null || name.isBlank()) return;
        String id = get_id(owner, name);
        variable_cache.put(id, create_data(id, owner, name, val));
    }

    public double add_variable(String owner, String name, double amount, double min, double max, double start){
        if (owner == null || name == null || name.isBlank()) return start;
        String id = get_id(owner, name);
        double[] result = {start};
        variable_cache.compute(id, (key, existing) -> {
            double current = start;
            if (existing != null) {
                try {
                    current = Double.parseDouble(existing.val.trim());
                } catch (NumberFormatException ignored) {}
            }
            result[0] = Math.max(min, Math.min(max, current + amount));
            return create_data(id, owner, name, format_number(result[0]));
        });
        return result[0];
    }

    public boolean remove_variable(String owner, String name){
        if (owner == null || name == null) return false;
        return variable_cache.remove(get_id(owner, name)) != null;
    }

    public int remove_owner(String owner){
        int removed = 0;
        for (DATA_Variable data : variable_cache.values()){
            if (data.owner.equals(owner) && variable_cache.remove(data.id) != null) removed++;
        }
        return removed;
    }


    public String format_number(double number){
        if (Double.isNaN(number) || Double.isInfinite(number)) return "0";
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }
}