package me.fivekfubi.raidcore.Stat;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Stat.Data.DATA_Stat_attribute;
import me.fivekfubi.raidcore.Stat.Data.DATA_Stat_damage;
import me.fivekfubi.raidcore.Stat.Data.DATA_Stat_formula;
import me.fivekfubi.raidcore.Stat.Data.DATA_Stat_player;
import me.fivekfubi.raidcore.Stat.Data.DATA_Stat_pool;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static me.fivekfubi.raidcore.EVENT_TYPE.DEATH;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Stat implements Listener {

    public static final String POOL_HEALTH = "health";
    public static final Pattern VARIABLE_PATTERN = Pattern.compile("(?<![\\w.])[a-zA-Z_]\\w*+(?!\\s*\\()");

    public final Map<UUID, DATA_Stat_player> player_cache = new ConcurrentHashMap<>();
    public final Map<String, DATA_Stat_pool> pools = new LinkedHashMap<>();
    public final Map<String, DATA_Stat_damage> damage_types = new LinkedHashMap<>();
    public final Map<EntityDamageEvent.DamageCause, DATA_Stat_damage> damage_causes = new EnumMap<>(EntityDamageEvent.DamageCause.class);
    public final Map<String, DATA_Stat_attribute> attributes = new LinkedHashMap<>();
    public final Set<EntityRegainHealthEvent.RegainReason> heal_reasons = EnumSet.noneOf(EntityRegainHealthEvent.RegainReason.class);

    public long UPDATE_INTERVAL = 20;
    public int HURT_TICKS = 10;
    public boolean ACTION_BAR_ENABLED = true;
    public String ACTION_BAR_FORMAT = "";
    public long ACTION_BAR_PAUSE = 40;

    public DATA_Stat_formula heal_vanilla = null;
    public DATA_Stat_formula heal_actions = null;
    public DATA_Stat_formula ability_cooldown = null;

    public record Damage_context(LivingEntity target, DATA_Stat_damage type, boolean raw) {}
    public Damage_context active_damage = null;


    public void load(){
        for (Player player : Bukkit.getOnlinePlayers()) remove_attributes(player);
        pools.clear();
        damage_types.clear();
        damage_causes.clear();
        attributes.clear();
        heal_reasons.clear();

        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("stats.yml"));
        FileConfiguration config = config_data.config;

        UPDATE_INTERVAL = Math.max(1, config.getLong("settings.update-interval", 20L));
        HURT_TICKS = config.getInt("settings.hurt-ticks", 10);
        ACTION_BAR_ENABLED = config.getBoolean("settings.action-bar.enable", true);
        ACTION_BAR_FORMAT = config.getString("settings.action-bar.format", "");
        ACTION_BAR_PAUSE = config.getLong("settings.action-bar.pause", 40L);

        heal_vanilla = load_formula(config, "healing.vanilla");
        heal_actions = load_formula(config, "healing.actions");
        ability_cooldown = load_formula(config, "abilities.cooldown");

        for (String reason : config.getStringList("healing.reasons")){
            try {
                heal_reasons.add(EntityRegainHealthEvent.RegainReason.valueOf(reason.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                utils.error_message("<red>Path: <yellow>stats.yml<white> | Unknown heal reason: <yellow>" + reason, null);
            }
        }

        load_pools(config.getConfigurationSection("pools"));
        load_damage_types(config.getConfigurationSection("damage-types"));
        load_attributes(config.getConfigurationSection("attributes"));

        functionate();
        for (Player player : Bukkit.getOnlinePlayers()) update_stats(player);
    }

    private void load_pools(ConfigurationSection section){
        if (section != null){
            for (String pool_id : section.getKeys(false)){
                ConfigurationSection pool_section = section.getConfigurationSection(pool_id);
                if (pool_section == null) continue;

                DATA_Stat_pool data = new DATA_Stat_pool();
                data.id = pool_id;
                data.default_max = pool_section.getDouble("default", 0);
                data.absorb = pool_section.getBoolean("absorb", false);
                data.max = load_formula(pool_section, "max");
                data.regen = load_formula(pool_section, "regen");
                data.regen_cooldown = load_formula(pool_section, "regen-cooldown");
                data.respawn = load_formula(pool_section, "respawn");
                pools.put(pool_id, data);
            }
        }

        if (!pools.containsKey(POOL_HEALTH)){
            utils.error_message("<red>Path: <yellow>stats.yml<white> | Missing required 'pools.health' section.", null);
            DATA_Stat_pool data = new DATA_Stat_pool();
            data.id = POOL_HEALTH;
            data.default_max = 20;
            pools.put(POOL_HEALTH, data);
        }
    }

    private void load_damage_types(ConfigurationSection section){
        if (section == null) return;

        for (String type_id : section.getKeys(false)){
            ConfigurationSection type_section = section.getConfigurationSection(type_id);
            if (type_section == null) continue;

            DATA_Stat_damage data = new DATA_Stat_damage();
            data.id = type_id;
            data.source = get_damage_source(type_section.getString("source", "player_attack"), type_id);
            data.dealt = load_formula(type_section, "dealt");
            data.crit_chance = load_formula(type_section, "crit.chance");
            data.crit_damage = load_formula(type_section, "crit.damage");
            data.crit_actions = type_section.getStringList("crit.actions");
            data.dodge_chance = load_formula(type_section, "dodge.chance");
            data.dodge_actions = type_section.getStringList("dodge.actions");
            data.taken = load_formula(type_section, "taken");
            data.heal = load_formula(type_section, "heal");
            data.reflect = load_formula(type_section, "reflect");
            damage_types.put(type_id, data);

            for (String cause : type_section.getStringList("causes")){
                try {
                    damage_causes.put(EntityDamageEvent.DamageCause.valueOf(cause.toUpperCase(Locale.ROOT)), data);
                } catch (IllegalArgumentException e) {
                    utils.error_message("<red>Path: <yellow>stats.yml<white> | Damage type '" + type_id + "' has an unknown cause: <yellow>" + cause, null);
                }
            }
        }
    }

    private void load_attributes(ConfigurationSection section){
        if (section == null) return;

        for (String attribute_id : section.getKeys(false)){
            NamespacedKey attribute_key = NamespacedKey.fromString(attribute_id.toLowerCase(Locale.ROOT));
            Attribute attribute = attribute_key != null ? Registry.ATTRIBUTE.get(attribute_key) : null;
            if (attribute == null){
                utils.error_message("<red>Path: <yellow>stats.yml<white> | Unknown attribute: <yellow>" + attribute_id, null);
                continue;
            }

            DATA_Stat_attribute data = new DATA_Stat_attribute();
            data.attribute = attribute;
            data.key = NKEY.generate("stat_" + attribute_key.getKey());
            data.amount = load_formula(section, attribute_id + ".amount");
            String operation = section.getString(attribute_id + ".operation", "ADD_SCALAR");
            try {
                data.operation = AttributeModifier.Operation.valueOf(operation.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                utils.error_message("<red>Path: <yellow>stats.yml<white> | Attribute '" + attribute_id + "' has an unknown operation: <yellow>" + operation, null);
            }
            attributes.put(attribute_id, data);
        }
    }

    private DamageType get_damage_source(String source, String type_id){
        NamespacedKey key = NamespacedKey.fromString(source.toLowerCase(Locale.ROOT));
        DamageType damage_type = key != null ? RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE).get(key) : null;
        if (damage_type == null){
            utils.error_message("<red>Path: <yellow>stats.yml<white> | Damage type '" + type_id + "' has an unknown source: <yellow>" + source, null);
            return DamageType.PLAYER_ATTACK;
        }
        return damage_type;
    }

    public DATA_Stat_formula load_formula(ConfigurationSection section, String path){
        String expression = section.getString(path, null);
        if (expression == null || expression.isBlank()) return null;

        DATA_Stat_formula data = new DATA_Stat_formula();
        data.expression = expression;

        Matcher matcher = VARIABLE_PATTERN.matcher(expression);
        while (matcher.find()){
            String variable = matcher.group().toLowerCase(Locale.ROOT);
            if (!variable.equals("pi") && !data.variables.contains(variable)) data.variables.add(variable);
        }

        try {
            data.formula = m_eval.compile_math(expression, data.variables);
        } catch (Throwable t) {
            utils.error_message("<red>Path: <yellow>stats.yml<white> | Invalid formula: <yellow>" + expression, t);
            return null;
        }
        return data;
    }

    public double evaluate(DATA_Stat_formula data, DATA_Stat_player player_data, Map<String, Double> variables, double fallback){
        if (data == null) return fallback;

        double[] values = new double[data.variables.size()];
        for (int i = 0; i < values.length; i++){
            String variable = data.variables.get(i);
            Double value = variables != null ? variables.get(variable) : null;
            if (value == null && player_data != null) value = player_data.values.get(variable.replace('_', '-'));
            values[i] = value != null ? value : 0;
        }

        try {
            return data.formula.eval(values);
        } catch (Throwable t) {
            if (!data.failed) utils.error_message("<red>Path: <yellow>stats.yml<white> | Failed to calculate: <yellow>" + data.expression, t);
            data.failed = true;
            return fallback;
        }
    }

    private boolean roll(DATA_Stat_formula data, DATA_Stat_player player_data, double damage){
        double chance = evaluate(data, player_data, Map.of("damage", damage), 0);
        return chance > 0 && RANDOM.nextDouble() * 100 < chance;
    }

    public double resolve_amount(String expression, HOLDER holder){
        String resolved = m_placeholder.replace_placeholders_string(expression, holder != null ? holder : new HOLDER());
        try {
            return m_eval.compile_math(resolved, List.of()).eval(new double[0]);
        } catch (Throwable t) {
            utils.error_message("<white>Invalid amount: <yellow>" + resolved, null);
            return 0;
        }
    }


    public Object functionate_task = null;
    public void functionate(){
        m_scheduler.cancel(functionate_task);

        functionate_task = m_scheduler.run_timer_global(UPDATE_INTERVAL, UPDATE_INTERVAL, () -> {
            for (Map.Entry<UUID, DATA_Stat_player> entry : player_cache.entrySet()){
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player == null){
                    player_cache.remove(entry.getKey());
                    continue;
                }

                DATA_Stat_player data = entry.getValue();
                if (data.dead) continue;
                if (!data.frozen){
                    for (DATA_Stat_pool pool : pools.values()) regen_pool(data, pool);
                }
                sync_health(player, data);
                send_action_bar(player);
            }
        });
    }

    private void regen_pool(DATA_Stat_player data, DATA_Stat_pool pool){
        if (System.currentTimeMillis() < data.regen_until.getOrDefault(pool.id, 0L)) return;

        double max = data.max.getOrDefault(pool.id, 0.0);
        double current = data.current.getOrDefault(pool.id, 0.0);
        if (current >= max) return;

        double amount = evaluate(pool.regen, data, Map.of("max", max, "current", current), 0);
        if (amount > 0) data.current.put(pool.id, Math.min(max, current + amount));
    }

    private void start_regen_cooldown(DATA_Stat_player data, String pool_id){
        DATA_Stat_pool pool = pools.get(pool_id);
        if (pool == null) return;
        double ticks = evaluate(pool.regen_cooldown, data, null, 0);
        if (ticks > 0) data.regen_until.put(pool_id, System.currentTimeMillis() + (long) (ticks * 50));
    }

    public void send_action_bar(Player player){
        if (!ACTION_BAR_ENABLED || ACTION_BAR_FORMAT.isEmpty()) return;
        if (m_message.has_actionbar(player.getUniqueId(), ACTION_BAR_PAUSE)) return;

        HOLDER holder = new HOLDER();
        holder.set(NKEY.player.getKey(), player);
        player.sendActionBar(m_placeholder.replace_placeholders_component(ACTION_BAR_FORMAT, holder));
    }

    private double get_vanilla_max(Player player){
        AttributeInstance max_health = player.getAttribute(Attribute.MAX_HEALTH);
        return max_health != null ? max_health.getValue() : 20.0;
    }

    public void sync_health(Player player, DATA_Stat_player data){
        if (player.isDead()) return;
        double max = data.max.getOrDefault(POOL_HEALTH, 0.0);
        if (max <= 0) return;

        double vanilla_max = get_vanilla_max(player);
        double display = data.current.getOrDefault(POOL_HEALTH, 0.0) / max * vanilla_max;
        player.setHealth(Math.max(0.01, Math.min(display, vanilla_max)));
    }


    public boolean has_stats(Player player){
        return player_cache.containsKey(player.getUniqueId());
    }

    public void set_stats(Player player, String source, Map<String, Double> stats){
        player_cache.computeIfAbsent(player.getUniqueId(), k -> new DATA_Stat_player())
                .sources.put(source, new HashMap<>(stats));
        update_stats(player);
    }

    public void remove_stats(Player player, String source){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null || data.sources.remove(source) == null) return;

        if (data.sources.isEmpty()){
            clear_stats(player);
        }else{
            update_stats(player);
        }
    }

    public void clear_stats(Player player){
        if (player_cache.remove(player.getUniqueId()) == null) return;
        remove_attributes(player);
        if (!player.isDead()) player.setHealth(get_vanilla_max(player));
    }

    public void clear_all(){
        for (Player player : Bukkit.getOnlinePlayers()) clear_stats(player);
        player_cache.clear();
    }

    public void update_stats(Player player){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null) return;

        Map<String, Double> totals = new HashMap<>();
        for (Map<String, Double> stats : data.sources.values()){
            for (Map.Entry<String, Double> entry : stats.entrySet()) totals.merge(entry.getKey(), entry.getValue(), Double::sum);
        }
        data.values.keySet().retainAll(totals.keySet());
        data.values.putAll(totals);

        data.max.keySet().retainAll(pools.keySet());
        data.current.keySet().retainAll(pools.keySet());
        for (DATA_Stat_pool pool : pools.values()){
            double old_max = data.max.getOrDefault(pool.id, 0.0);
            double old_current = data.current.getOrDefault(pool.id, 0.0);

            double max = evaluate(pool.max, data, null, data.values.getOrDefault(pool.id, 0.0));
            if (max <= 0) max = Math.max(0, pool.default_max);
            data.max.put(pool.id, max);
            data.current.put(pool.id, old_max > 0 ? max * (old_current / old_max) : max);
        }

        apply_attributes(player, data);
        sync_health(player, data);
        send_action_bar(player);
    }

    private void apply_attributes(Player player, DATA_Stat_player data){
        for (DATA_Stat_attribute attribute : attributes.values()){
            AttributeInstance instance = player.getAttribute(attribute.attribute);
            if (instance == null) continue;

            instance.removeModifier(attribute.key);
            double amount = evaluate(attribute.amount, data, null, 0);
            if (amount != 0) instance.addTransientModifier(new AttributeModifier(attribute.key, amount, attribute.operation, EquipmentSlotGroup.ANY));
        }
    }

    private void remove_attributes(Player player){
        for (DATA_Stat_attribute attribute : attributes.values()){
            AttributeInstance instance = player.getAttribute(attribute.attribute);
            if (instance != null) instance.removeModifier(attribute.key);
        }
    }


    public double get_stat(Player player, String stat){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        return data != null ? data.values.getOrDefault(stat, 0.0) : 0;
    }

    public double get_current(Player player, String pool_id){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        return data != null ? data.current.getOrDefault(pool_id, 0.0) : 0;
    }

    public double get_max(Player player, String pool_id){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        return data != null ? data.max.getOrDefault(pool_id, 0.0) : 0;
    }

    public void set_current(Player player, String pool_id, double amount){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null || !data.max.containsKey(pool_id)) return;

        data.current.put(pool_id, Math.max(0, Math.min(data.max.get(pool_id), amount)));
        if (pool_id.equals(POOL_HEALTH)) sync_health(player, data);
        send_action_bar(player);
    }

    public void set_frozen(Player player, boolean frozen){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data != null) data.frozen = frozen;
    }

    public boolean add_current(Player player, String pool_id, double amount){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null || data.frozen || data.dead || !pools.containsKey(pool_id)) return false;

        double current = data.current.getOrDefault(pool_id, 0.0);
        double min = pool_id.equals(POOL_HEALTH) ? Math.min(1, current) : 0;
        if (amount < 0){
            amount = Math.max(min - current, amount);
            start_regen_cooldown(data, pool_id);
        }
        set_current(player, pool_id, current + amount);
        return true;
    }

    public boolean heal(Player player, double amount){
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null) return false;
        double max = data.max.getOrDefault(POOL_HEALTH, 0.0);
        return add_current(player, POOL_HEALTH, Math.max(0, evaluate(heal_actions, data, Map.of("amount", amount, "max", max), amount)));
    }

    public long get_cooldown(LivingEntity entity, long ticks){
        DATA_Stat_player data = player_cache.get(entity.getUniqueId());
        if (data == null || ticks <= 0) return ticks;
        return Math.max(0, Math.round(evaluate(ability_cooldown, data, Map.of("ticks", (double) ticks), ticks)));
    }

    public String get_placeholder(String key, Player player){
        if (player == null) return "0";
        for (String pool_id : pools.keySet()){
            if (key.equalsIgnoreCase(pool_id + "-current")) return String.valueOf((int) get_current(player, pool_id));
            if (key.equalsIgnoreCase(pool_id + "-max")) return String.valueOf((int) get_max(player, pool_id));
        }
        return m_variable.format_number(get_stat(player, key.toLowerCase(Locale.ROOT)));
    }


    public boolean is_action_damage(Entity target){
        return active_damage != null && active_damage.target() == target;
    }

    public void deal_damage(LivingEntity attacker, LivingEntity target, String type_id, double amount){
        DATA_Stat_damage type = damage_types.get(type_id);
        if (type == null){
            utils.error_message("<white>Damage type not found: <yellow>" + type_id, null);
            return;
        }
        deal_damage(attacker, target, type, amount, false);
    }

    private void deal_damage(LivingEntity attacker, LivingEntity target, DATA_Stat_damage type, double amount, boolean raw){
        if (amount <= 0 || target.isDead() || !target.isValid()) return;

        DamageSource source = DamageSource.builder(type.source).withCausingEntity(attacker).withDirectEntity(attacker).build();
        Damage_context previous = active_damage;
        int no_damage_ticks = target.getNoDamageTicks();
        double last_damage = target.getLastDamage();

        active_damage = new Damage_context(target, type, raw);
        target.setNoDamageTicks(0);
        try {
            target.damage(amount, source);
        } finally {
            active_damage = previous;
            target.setNoDamageTicks(no_damage_ticks);
            target.setLastDamage(last_damage);
        }
    }

    private LivingEntity get_attacker(EntityDamageEvent event){
        if (!(event instanceof EntityDamageByEntityEvent by_entity)) return null;
        Entity attacker = by_entity.getDamager();
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter) return shooter;
        return attacker instanceof LivingEntity living ? living : null;
    }

    private double get_blocked(EntityDamageEvent event){
        if (event.getDamage() <= 0 || !event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)) return 0;
        return Math.max(0, Math.min(1, -event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) / event.getDamage()));
    }

    private void run_actions(List<String> actions, LivingEntity entity, LivingEntity other, String event_type){
        if (actions.isEmpty()) return;
        HOLDER holder = new HOLDER();
        if (entity instanceof Player player) holder.set(NKEY.player.getKey(), player);
        holder.set(NKEY.target.getKey(), other);
        m_executable.execute(CORE_NAME, entity, true, event_type, other != null ? Set.of(other) : null, null, actions, holder);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event){
        if (!(event.getEntity() instanceof LivingEntity victim)) return;

        LivingEntity attacker = get_attacker(event);
        DATA_Stat_player attacker_data = attacker != null ? player_cache.get(attacker.getUniqueId()) : null;
        DATA_Stat_player victim_data = player_cache.get(victim.getUniqueId());
        if (attacker_data == null && victim_data == null) return;

        boolean from_action = is_action_damage(victim);
        boolean raw = from_action && active_damage.raw();
        DATA_Stat_damage type = from_action ? active_damage.type() : damage_causes.get(event.getCause());
        double damage = event.getDamage();

        double blocked = 0;
        if (victim_data != null){
            long now = System.currentTimeMillis();
            if (victim_data.dead || victim_data.frozen || (!from_action && now < victim_data.hurt_until)){
                event.setCancelled(true);
                return;
            }
            blocked = get_blocked(event);
            if (blocked >= 1) return;
            victim_data.hurt_until = now + HURT_TICKS * 50L;

            if (type != null && !raw && roll(type.dodge_chance, victim_data, damage)){
                event.setCancelled(true);
                run_actions(type.dodge_actions, victim, attacker, "DODGE");
                return;
            }
        }

        if (attacker_data != null && type != null && !raw){
            damage = Math.max(0, evaluate(type.dealt, attacker_data, Map.of("damage", damage), damage));
            if (roll(type.crit_chance, attacker_data, damage)){
                damage = Math.max(0, evaluate(type.crit_damage, attacker_data, Map.of("damage", damage), damage));
                run_actions(type.crit_actions, attacker, victim, "CRIT");
            }
        }

        double reflected = 0;
        if (victim_data != null){
            damage *= 1 - blocked;
            if (type != null && !raw){
                damage = Math.max(0, evaluate(type.taken, victim_data, Map.of("damage", damage), damage));
                reflected = evaluate(type.reflect, victim_data, Map.of("damage", damage), 0);
            }
            if (!take_damage((Player) victim, victim_data, event, attacker, damage)) return;
        }else{
            event.setDamage(damage);
            damage = event.getFinalDamage();
        }

        if (attacker == null || attacker == victim || type == null || raw) return;
        if (attacker_data != null){
            double healed = evaluate(type.heal, attacker_data, Map.of("damage", damage), 0);
            if (healed > 0) add_current((Player) attacker, POOL_HEALTH, healed);
        }
        if (reflected > 0){
            double final_reflected = reflected;
            Bukkit.getScheduler().runTask(CORE, () -> deal_damage(victim, attacker, type, final_reflected, true));
        }
    }

    private boolean take_damage(Player player, DATA_Stat_player data, EntityDamageEvent event, LivingEntity attacker, double damage){
        event.setDamage(0);

        for (DATA_Stat_pool pool : pools.values()){
            if (!pool.absorb || pool.id.equals(POOL_HEALTH)) continue;
            double current = data.current.getOrDefault(pool.id, 0.0);
            if (current <= 0 || damage <= 0) continue;

            double absorbed = Math.min(current, damage);
            data.current.put(pool.id, current - absorbed);
            damage -= absorbed;
            start_regen_cooldown(data, pool.id);
        }

        if (damage > 0){
            double health = Math.max(0, data.current.getOrDefault(POOL_HEALTH, 0.0) - damage);
            if (health <= 0 && notify_death(player, data, event, attacker)) return false;

            data.current.put(POOL_HEALTH, health);
            start_regen_cooldown(data, POOL_HEALTH);

            if (health <= 0){
                data.dead = true;
                event.setDamage(999999999.0);
                return true;
            }
        }

        player.playHurtAnimation(0f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, 1.0f, 1.0f);
        player.setNoDamageTicks(HURT_TICKS);
        sync_health(player, data);
        send_action_bar(player);
        return true;
    }

    private boolean notify_death(Player player, DATA_Stat_player data, EntityDamageEvent event, LivingEntity attacker){
        Set<Entity> attackers = attacker != null ? new HashSet<>(Set.of(attacker)) : null;
        if (m_gui.open_guis.containsKey(player)){
            m_event.notify_listeners(player, event.getEventName(), DEATH, attackers, null, event);
        }else if (m_event.handle_actions(player, event.getEventName(), Set.of(DEATH), attackers, null, event, event.isCancelled())){
            event.setCancelled(true);
        }

        if (player_cache.get(player.getUniqueId()) != data) event.setCancelled(true);
        return event.isCancelled();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRegainHealth(EntityRegainHealthEvent event){
        if (!(event.getEntity() instanceof Player player)) return;
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null) return;

        event.setCancelled(true);
        if (!heal_reasons.contains(event.getRegainReason())) return;

        double max = data.max.getOrDefault(POOL_HEALTH, 0.0);
        double amount = event.getAmount() / get_vanilla_max(player) * max;
        double healed = evaluate(heal_vanilla, data, Map.of("amount", amount, "max", max), amount);
        if (healed > 0) add_current(player, POOL_HEALTH, healed);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemUse(EntityResurrectEvent event){
        if (!(event.getEntity() instanceof Player player)) return;
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null) return;

        data.dead = false;
        data.current.put(POOL_HEALTH, data.max.getOrDefault(POOL_HEALTH, 0.0) / get_vanilla_max(player));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event){
        Player player = event.getPlayer();
        DATA_Stat_player data = player_cache.get(player.getUniqueId());
        if (data == null) return;

        data.dead = false;
        for (DATA_Stat_pool pool : pools.values()){
            double max = data.max.getOrDefault(pool.id, 0.0);
            double respawn = evaluate(pool.respawn, data, Map.of("max", max), max);
            data.current.put(pool.id, Math.max(0, Math.min(max, respawn)));
        }

        Bukkit.getScheduler().runTask(CORE, () -> {
            if (!player.isOnline() || player_cache.get(player.getUniqueId()) != data) return;
            apply_attributes(player, data);
            sync_health(player, data);
            send_action_bar(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event){
        clear_stats(event.getPlayer());
    }
}
