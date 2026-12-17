package me.fivekfubi.raidcore.Transaction;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Currency.Data.DATA_Currency;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Transaction.Data.DATA_Transaction;
import me.fivekfubi.raidcore.Transaction.Data.DATA_Transaction_cost;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Transaction {

    public static final String COST_MONEY = "MONEY";
    public static final String COST_CURRENCY = "CURRENCY";
    public static final String DEFAULT_FAIL_LINE = "<gray>- <red>%cost-have%<gray>/%cost-needed% %cost-name%";
    public static final List<String> DEFAULT_FAIL_ACTIONS = List.of("[MESSAGE] <red>You're missing:", "[MESSAGE] %transaction-missing%");

    public final Map<String, Map<String, DATA_Transaction>> transactions = new HashMap<>();

    public String default_fail_line = DEFAULT_FAIL_LINE;
    public String default_fail_line_met = "";
    public List<String> default_fail_actions = DEFAULT_FAIL_ACTIONS;

    private record Cost_result(DATA_Transaction_cost cost, DATA_Currency currency, double needed, String have_text, String needed_text, String name, boolean enough){}


    public void load(){
        transactions.clear();

        DATA_Config main_config = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        ConfigurationSection default_fail = main_config != null && main_config.config != null ? main_config.config.getConfigurationSection("transaction.fail") : null;
        default_fail_line = default_fail != null ? default_fail.getString("line", DEFAULT_FAIL_LINE) : DEFAULT_FAIL_LINE;
        default_fail_line_met = default_fail != null ? default_fail.getString("line-met", "") : "";
        List<String> configured_actions = default_fail != null ? default_fail.getStringList("actions") : List.of();
        default_fail_actions = configured_actions.isEmpty() ? DEFAULT_FAIL_ACTIONS : configured_actions;

        for (String plugin_name : CORE.registered_plugins.keySet()){
            for (DATA_Config config_data : m_config.get_configs_from_root(plugin_name, "Transactions")){
                if (config_data == null || config_data.config == null) continue;

                String path_string = config_data.string_path();
                ConfigurationSection section = config_data.config.getConfigurationSection("transaction");
                if (section == null){
                    utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'transaction' section. Skipping file.", null);
                    continue;
                }

                ConfigurationSection costs_section = section.getConfigurationSection("costs");
                if (costs_section == null){
                    utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Missing required 'costs' section. Skipping file.", null);
                    continue;
                }

                DATA_Transaction data = new DATA_Transaction();
                data.plugin = plugin_name;
                data.path = path_string;
                data.success_actions = section.getStringList("success");
                if (section.contains("fail.line")) data.fail_line = section.getString("fail.line");
                if (section.contains("fail.line-met")) data.fail_line_met = section.getString("fail.line-met");
                if (section.contains("fail.actions")) data.fail_actions = section.getStringList("fail.actions");

                for (String cost_id : costs_section.getKeys(false)){
                    ConfigurationSection cost_section = costs_section.getConfigurationSection(cost_id);
                    if (cost_section == null) continue;

                    DATA_Transaction_cost cost = new DATA_Transaction_cost();
                    cost.id = cost_id;
                    cost.type = cost_section.getString("type", "").toUpperCase(Locale.ROOT);
                    cost.path = cost_section.getString("path", null);
                    cost.amount = cost_section.getDouble("amount", 0);
                    cost.name = cost_section.getString("name", null);
                    cost.line = cost_section.getString("line", null);
                    cost.fail_actions = cost_section.getStringList("fail");

                    if (!cost.type.equals(COST_MONEY) && !cost.type.equals(COST_CURRENCY)){
                        utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Cost '" + cost_id + "' has an unknown type. Skipping cost.", null);
                        continue;
                    }
                    if (cost.type.equals(COST_CURRENCY) && (cost.path == null || cost.path.isBlank())){
                        utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Cost '" + cost_id + "' is missing 'path'. Skipping cost.", null);
                        continue;
                    }
                    if (!Double.isFinite(cost.amount) || cost.amount < 0){
                        utils.error_message("<red>Path: <yellow>" + path_string + "<white> | Cost '" + cost_id + "' has an invalid amount. Skipping cost.", null);
                        continue;
                    }

                    data.costs.put(cost_id, cost);
                }

                transactions.computeIfAbsent(plugin_name, k -> new LinkedHashMap<>()).put(path_string, data);
            }
        }
    }

    public DATA_Transaction get_transaction(String ref, String default_plugin){
        if (ref == null) return null;

        int split = ref.indexOf(':');
        String plugin_name = split == -1 ? default_plugin : ref.substring(0, split);
        String path = split == -1 ? ref : ref.substring(split + 1);

        Map<String, DATA_Transaction> plugin_transactions = transactions.get(plugin_name);
        return plugin_transactions != null ? plugin_transactions.get(path) : null;
    }

    public boolean charge(String default_plugin, LivingEntity entity, String ref, HOLDER holder){
        if (ref == null || ref.isBlank()) return true;
        if (!(entity instanceof Player player)) return false;
        if (Bukkit.isPrimaryThread()) return run(default_plugin, player, ref, holder);

        try {
            return Bukkit.getScheduler().callSyncMethod(CORE, () -> run(default_plugin, player, ref, holder)).get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean run(String default_plugin, Player player, String ref, HOLDER holder){
        DATA_Transaction data = get_transaction(ref, default_plugin);
        if (data == null){
            utils.error_message("<white>Transaction not found: <yellow>" + ref, null);
            return false;
        }

        List<Cost_result> results = new ArrayList<>();
        for (DATA_Transaction_cost cost : data.costs.values()){
            Cost_result result = evaluate(data, cost, player);
            if (result == null){
                utils.error_message("<red>Path: <yellow>" + data.path + "<white> | Currency not found: <yellow>" + cost.path, null);
                return false;
            }
            results.add(result);
        }

        HOLDER transaction_holder = holder != null ? holder.clone() : new HOLDER();
        transaction_holder.set(NKEY.player.getKey(), player);

        List<Cost_result> missing = results.stream().filter(result -> !result.enough()).toList();
        if (missing.isEmpty()){
            double withdrawn = 0;
            for (Cost_result result : results){
                if (result.currency() != null || result.cost().amount <= 0) continue;
                if (!m_economy.withdraw(player, result.needed())){
                    if (withdrawn > 0) m_economy.deposit(player, withdrawn);
                    utils.error_message("<red>Path: <yellow>" + data.path + "<white> | Vault refused to withdraw from " + player.getName(), null);
                    return false;
                }
                withdrawn += result.needed();
            }
            for (Cost_result result : results){
                if (result.currency() == null || result.cost().amount <= 0) continue;
                m_currency.take(result.currency(), player, result.needed());
            }
            run_actions(data, player, data.success_actions, transaction_holder);
            return true;
        }

        transaction_holder.set("transaction-missing", build_missing(data, results));

        List<String> actions;
        if (missing.size() == 1 && !missing.get(0).cost().fail_actions.isEmpty()){
            actions = missing.get(0).cost().fail_actions;
        }else{
            actions = data.fail_actions != null ? data.fail_actions : default_fail_actions;
        }
        run_actions(data, player, actions, transaction_holder);
        return false;
    }


    private Cost_result evaluate(DATA_Transaction data, DATA_Transaction_cost cost, Player player){
        if (cost.type.equals(COST_CURRENCY)){
            DATA_Currency currency = m_currency.get_currency(cost.path, data.plugin);
            if (currency == null) return null;

            double needed = round(cost.amount, currency.decimals);
            double have = m_currency.get_balance(currency, player.getUniqueId());
            String name = cost.name != null ? cost.name : currency.name;
            boolean enough = needed <= 0 || have - needed >= currency.min;
            return new Cost_result(cost, currency, needed, format_number(have, currency.decimals), format_number(needed, currency.decimals), name, enough);
        }

        double needed = cost.amount;
        double have = m_economy.get_balance(player);
        String name = cost.name != null ? cost.name : "Money";
        boolean enough = needed <= 0 || have >= needed;
        return new Cost_result(cost, null, needed, m_placeholder.format_money(have), m_placeholder.format_money(needed), name, enough);
    }

    private String build_missing(DATA_Transaction data, List<Cost_result> results){
        String line_template = data.fail_line != null ? data.fail_line : default_fail_line;
        String line_met_template = data.fail_line_met != null ? data.fail_line_met : default_fail_line_met;

        List<String> lines = new ArrayList<>();
        for (Cost_result result : results){
            String template = result.enough() ? line_met_template : (result.cost().line != null ? result.cost().line : line_template);
            if (template == null || template.isEmpty()) continue;

            lines.add(template
                    .replace("%cost-have%", result.have_text())
                    .replace("%cost-needed%", result.needed_text())
                    .replace("%cost-name%", result.name()));
        }
        return String.join("\n", lines);
    }

    private void run_actions(DATA_Transaction data, Player player, List<String> actions, HOLDER holder){
        if (actions == null || actions.isEmpty()) return;
        m_executable.execute(data.plugin, player, true, "TRANSACTION", null, null, actions, holder);
    }

    private double round(double amount, int decimals){
        return BigDecimal.valueOf(amount).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    private String format_number(double amount, int decimals){
        return String.format(Locale.US, "%." + decimals + "f", amount);
    }
}