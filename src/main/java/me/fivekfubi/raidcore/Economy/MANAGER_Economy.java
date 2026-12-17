package me.fivekfubi.raidcore.Economy;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Map;
import java.util.UUID;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Economy {

    public Economy vault_economy = null;
    public boolean has_vault(){
        return vault_economy != null;
    }

    public void load() {
        if (vault_economy == null){
            if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
                utils.error_message("<white>Vault not found! <dark_gray>Vault is required for the plugin's economy features to run.", null);
                return;
            }

            RegisteredServiceProvider<Economy> rsp = CORE.getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp == null) {
                utils.error_message("<white>Economy provider not found! Make sure Vault and an economy plugin are installed, disabling...", null);
                return;
            }
            vault_economy = rsp.getProvider();
        }
    }

    public void deposit(Player player, double amount) {
        if (vault_economy != null) vault_economy.depositPlayer(player, amount);
    }
    public boolean withdraw(Player player, double amount) {
        return vault_economy != null && vault_economy.withdrawPlayer(player, amount).transactionSuccess();
    }
    public void withdraw_items(Player player, Map<String, Integer> item_price) {
        Inventory inv = player.getInventory();

        for (Map.Entry<String, Integer> entry : item_price.entrySet()) {
            String currency_path = entry.getKey();
            int to_remove = entry.getValue();

            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack current = inv.getItem(i);

                if (current == null) continue;
                ItemMeta meta = current.getItemMeta();
                if (meta == null) continue;
                PersistentDataContainer container = meta.getPersistentDataContainer();
                Map<NamespacedKey, Object> container_data = utils.get_container_data(container);
                String item_path = (String) container_data.get(NKEY.file_path);
                if (item_path == null || !item_path.equals(currency_path)) continue;

                int amount = current.getAmount();

                if (amount <= to_remove) {
                    inv.clear(i);
                    to_remove -= amount;
                } else {
                    current.setAmount(amount - to_remove);
                    inv.setItem(i, current);
                    to_remove = 0;
                }

                if (to_remove <= 0) break;
            }
        }
    }


    public double get_balance(Player player) {
        if (player == null) return 0;
        if (vault_economy == null) return 0;
        return vault_economy.getBalance(player);
    }

    public int get_items_balance(Player player, String file_path) {
        Inventory inv = player.getInventory();
        int total = 0;

        for (ItemStack current : inv.getContents()) {
            if (current == null) continue;
            ItemMeta meta = current.getItemMeta();
            if (meta == null) continue;
            PersistentDataContainer container = meta.getPersistentDataContainer();
            Map<NamespacedKey, Object> container_data = utils.get_container_data(container);
            String item_path = (String) container_data.get(NKEY.file_path);
            if (item_path == null || !item_path.equals(file_path)) continue;
            total += current.getAmount();
        }

        return total;
    }


    public double calculate_price(
            double price_per,
            double multiplier,
            double modifier,
            boolean scale,
            int current_amount,
            int target_amount,
            UUID player_uuid
    ) {
        double total_cost = 0;

        double discount = m_discount.get_discount(player_uuid.toString());

        if (!scale){
            total_cost = price_per * (target_amount - current_amount);
        }else{
            boolean do_scaling = multiplier != 1 || modifier > 0;

            if (do_scaling){
                for (int level = 1; level <= target_amount; level++) {
                    total_cost += (int) (price_per * Math.pow(multiplier, level - 1));
                }

                if (current_amount > 0) {
                    double previous_cost = 0;
                    for (int level = 1; level <= current_amount; level++) {
                        previous_cost += (int) (price_per * Math.pow(multiplier, level - 1));
                    }
                    total_cost -= previous_cost;
                }
            }else{
                total_cost = (price_per * target_amount) * multiplier;
            }
            total_cost += modifier;
        }

        total_cost *= (1 - discount / 100);

        return total_cost;
    }
}