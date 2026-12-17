package me.fivekfubi.raidcore.Currency;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.fivekfubi.raidcore.Command.Data.DATA_Command;
import me.fivekfubi.raidcore.Command.Data.DATA_Sub_command;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Currency.Data.DATA_Currency;
import me.fivekfubi.raidcore.Holder.HOLDER;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Currency {

    public static final String VARIABLE_PREFIX = "currency:";
    public static final List<String> ADMIN_ACTIONS = List.of("give", "take", "set");

    public final Map<String, Map<String, DATA_Currency>> currencies = new HashMap<>();


    public void load(){
        currencies.clear();

        for (String plugin_name : CORE.registered_plugins.keySet()){
            for (DATA_Config config_data : m_config.get_configs_from_root(plugin_name, "Currencies")){
                if (config_data == null || config_data.config == null) continue;

                String path_string = config_data.string_path();
                ConfigurationSection section = config_data.config.getConfigurationSection("currency");
                if (section == null){
                    utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'currency' section. Skipping file.", null);
                    continue;
                }

                DATA_Currency data = new DATA_Currency();
                data.plugin = plugin_name;
                data.path = path_string;
                data.name = section.getString("name", config_data.file_name);
                data.symbol = section.getString("symbol", "");
                data.default_value = section.getDouble("default", 0);
                data.min = section.getDouble("min", 0);
                data.max = section.getDouble("max", -1);
                data.decimals = Math.max(0, section.getInt("decimals", 0));
                data.format = section.getString("format", data.format);
                data.command_name = section.getString("command.name", "").toLowerCase(Locale.ROOT);
                data.command_aliases = section.getStringList("command.aliases");
                data.command_pay = section.getBoolean("command.pay", false);
                data.insufficient_partial = section.getBoolean("insufficient.partial", false);
                data.insufficient_actions = section.getStringList("insufficient.actions");
                data.overflow_partial = section.getBoolean("overflow.partial", true);
                data.overflow_actions = section.getStringList("overflow.actions");

                currencies.computeIfAbsent(plugin_name, k -> new LinkedHashMap<>()).put(path_string, data);
            }
        }
    }

    public void register_default(){
        CORE.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> register_commands(event.registrar()));
    }

    private void register_commands(Commands registrar){
        for (Map<String, DATA_Currency> plugin_currencies : currencies.values()){
            for (DATA_Currency data : plugin_currencies.values()){
                if (data.command_name.isBlank()) continue;
                String ref = data.ref();

                registrar.register(
                        CORE.getPluginMeta(),
                        data.command_name,
                        null,
                        data.command_aliases,
                        new BasicCommand() {
                            @Override
                            public void execute(@NotNull CommandSourceStack source, String @NotNull [] args) {
                                handle_currency_command(source.getSender(), ref, args);
                            }

                            @Override
                            public Collection<String> suggest(@NotNull CommandSourceStack source, String @NotNull [] args) {
                                return currency_completions(ref, args);
                            }
                        }
                );
            }
        }
    }


    public DATA_Currency get_currency(String ref, String default_plugin){
        if (ref == null) return null;

        int split = ref.indexOf(':');
        String plugin_name = split == -1 ? default_plugin : ref.substring(0, split);
        String path = split == -1 ? ref : ref.substring(split + 1);

        Map<String, DATA_Currency> plugin_currencies = currencies.get(plugin_name);
        return plugin_currencies != null ? plugin_currencies.get(path) : null;
    }

    public double get_balance(DATA_Currency data, UUID uuid){
        return m_variable.get_number(uuid.toString(), VARIABLE_PREFIX + data.ref(), data.default_value);
    }

    private void set_balance(DATA_Currency data, UUID uuid, double amount){
        m_variable.set_variable(uuid.toString(), VARIABLE_PREFIX + data.ref(), m_variable.format_number(round(data, amount)));
    }

    private double round(DATA_Currency data, double amount){
        return BigDecimal.valueOf(amount).setScale(data.decimals, RoundingMode.HALF_UP).doubleValue();
    }

    private double get_max(DATA_Currency data){
        return data.max < 0 ? Double.MAX_VALUE : data.max;
    }

    public String format(DATA_Currency data, double amount){
        return data.format
                .replace("%currency-name%", data.name)
                .replace("%currency-symbol%", data.symbol)
                .replace("%currency-amount%", String.format(Locale.US, "%." + data.decimals + "f", amount));
    }

    private HOLDER create_holder(DATA_Currency data, OfflinePlayer target, double amount){
        HOLDER holder = new HOLDER();
        holder.set("currency-name", data.name);
        holder.set("currency-symbol", data.symbol);
        holder.set("currency-amount", format(data, amount));
        holder.set(NKEY.target_name.getKey(), target.getName());
        if (target instanceof Player player) holder.set(NKEY.player.getKey(), player);
        return holder;
    }

    private void run_actions(DATA_Currency data, OfflinePlayer target, List<String> actions){
        Player player = target.getPlayer();
        if (player == null || actions.isEmpty()) return;
        m_executable.execute(data.plugin, player, true, "CURRENCY", null, null, actions, create_holder(data, player, get_balance(data, player.getUniqueId())));
    }


    public boolean give(DATA_Currency data, OfflinePlayer target, double amount){
        amount = round(data, amount);
        if (!Double.isFinite(amount) || amount <= 0) return false;

        double current = get_balance(data, target.getUniqueId());
        double max = get_max(data);

        if (current + amount > max){
            boolean filled = data.overflow_partial && current < max;
            if (filled) set_balance(data, target.getUniqueId(), max);
            run_actions(data, target, data.overflow_actions);
            return filled;
        }

        set_balance(data, target.getUniqueId(), current + amount);
        return true;
    }

    public boolean take(DATA_Currency data, OfflinePlayer target, double amount){
        amount = round(data, amount);
        if (!Double.isFinite(amount) || amount <= 0) return false;

        double current = get_balance(data, target.getUniqueId());

        if (current - amount < data.min){
            boolean drained = data.insufficient_partial && current > data.min;
            if (drained) set_balance(data, target.getUniqueId(), data.min);
            run_actions(data, target, data.insufficient_actions);
            return drained;
        }

        set_balance(data, target.getUniqueId(), current - amount);
        return true;
    }

    public boolean set(DATA_Currency data, OfflinePlayer target, double amount){
        if (!Double.isFinite(amount)) return false;
        set_balance(data, target.getUniqueId(), Math.max(data.min, Math.min(get_max(data), amount)));
        return true;
    }

    public boolean apply(DATA_Currency data, OfflinePlayer target, String action, double amount){
        return switch (action) {
            case "give" -> give(data, target, amount);
            case "take" -> take(data, target, amount);
            case "set" -> set(data, target, amount);
            default -> false;
        };
    }


    private OfflinePlayer find_player(String name){
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    private Double parse_amount(String input){
        try {
            double amount = Double.parseDouble(input);
            return Double.isFinite(amount) ? amount : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void send(CommandSender sender, String message_id, HOLDER holder){
        DATA_Command command_data = m_command.get_command_data("raidcore");
        DATA_Sub_command sub_command_data = command_data != null ? command_data.sub_commands.get("currency") : null;
        if (sub_command_data == null || sub_command_data.messages == null) return;
        m_command.send_message(sender, sub_command_data.messages.get(message_id), holder);
    }

    // /raidcore currency <give|take|set> <player> <currency> <amount>
    public void handle_admin(CommandSender sender, String[] args){
        HOLDER holder = new HOLDER();
        if (args.length < 5 || !ADMIN_ACTIONS.contains(args[1].toLowerCase(Locale.ROOT))){
            send(sender, "usage", holder);
            return;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        holder.set(NKEY.target_name.getKey(), args[2]);
        holder.set(NKEY.input.getKey(), args[3]);

        OfflinePlayer target = find_player(args[2]);
        if (target == null){
            send(sender, "target-not-found", holder);
            return;
        }

        DATA_Currency data = get_currency(args[3], CORE_NAME);
        if (data == null){
            send(sender, "currency-not-found", holder);
            return;
        }

        Double amount = parse_amount(args[4]);
        if (amount == null){
            holder.set(NKEY.input.getKey(), args[4]);
            send(sender, "invalid-number", holder);
            return;
        }

        boolean done = apply(data, target, action, amount);
        send(sender, done ? "admin-success" : "admin-failed", create_holder(data, target, get_balance(data, target.getUniqueId())));
    }

    public List<String> admin_completions(String[] args){
        List<String> completions = new ArrayList<>();
        switch (args.length) {
            case 2 -> completions.addAll(ADMIN_ACTIONS);
            case 3 -> {
                for (Player online_player : Bukkit.getOnlinePlayers()) completions.add(online_player.getName());
            }
            case 4 -> {
                for (Map<String, DATA_Currency> plugin_currencies : currencies.values()) {
                    for (DATA_Currency data : plugin_currencies.values()) completions.add(data.ref());
                }
            }
            case 5 -> completions.addAll(List.of("1", "10", "100", "<amount>"));
        }
        return completions;
    }

    public void handle_currency_command(CommandSender sender, String ref, String[] args){
        DATA_Currency data = get_currency(ref, CORE_NAME);
        if (data == null) return;

        if (!(sender instanceof Player player)){
            send(sender, "player-only", new HOLDER());
            return;
        }

        if (args.length == 0){
            send(sender, "balance", create_holder(data, player, get_balance(data, player.getUniqueId())));
            return;
        }

        if (!data.command_pay || args.length < 3 || !args[0].equalsIgnoreCase("pay")){
            send(sender, "command-usage", create_holder(data, player, get_balance(data, player.getUniqueId())));
            return;
        }

        HOLDER holder = new HOLDER();
        holder.set(NKEY.target_name.getKey(), args[1]);

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || target == player){
            send(sender, "target-not-found", holder);
            return;
        }

        Double amount = parse_amount(args[2]);
        if (amount != null) amount = round(data, amount);
        if (amount == null || amount <= 0){
            holder.set(NKEY.input.getKey(), args[2]);
            send(sender, "invalid-number", holder);
            return;
        }

        if (get_balance(data, player.getUniqueId()) - amount < data.min){
            run_actions(data, player, data.insufficient_actions);
            return;
        }
        if (get_balance(data, target.getUniqueId()) + amount > get_max(data)){
            send(sender, "pay-full", create_holder(data, target, amount));
            return;
        }

        take(data, player, amount);
        give(data, target, amount);
        send(player, "pay-sent", create_holder(data, target, amount));
        send(target, "pay-received", create_holder(data, player, amount));
    }

    public List<String> currency_completions(String ref, String[] args){
        DATA_Currency data = get_currency(ref, CORE_NAME);
        List<String> completions = new ArrayList<>();
        if (data == null || !data.command_pay) return completions;

        switch (args.length) {
            case 0, 1 -> completions.add("pay");
            case 2 -> {
                for (Player online_player : Bukkit.getOnlinePlayers()) completions.add(online_player.getName());
            }
            case 3 -> completions.addAll(List.of("1", "10", "100", "<amount>"));
        }

        if (args.length > 0){
            String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
            completions.removeIf(c -> !c.startsWith("<") && !c.toLowerCase(Locale.ROOT).startsWith(typed));
        }
        return completions;
    }
}