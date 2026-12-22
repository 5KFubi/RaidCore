package me.fivekfubi.raidcore.GUI;

import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue;
import me.fivekfubi.raidcore.Input.Data.REQUEST_Input;
import me.fivekfubi.raidcore.Input.MANAGER_Input;
import me.fivekfubi.raidcore.Recipe.Data.DATA_Recipe_ingredient;
import me.fivekfubi.raidcore.Recipe.Data.DATA_Recipe_view;
import me.fivekfubi.raidcore.EVENT_TYPE;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.GUI.Data.*;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
import me.fivekfubi.raidcore.Item.Data.DATA_Item;
import me.fivekfubi.raidcore.Music.Data.DATA_Music;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static me.fivekfubi.raidcore.EVENT_TYPE.*;
import static me.fivekfubi.raidcore.GUI.MANAGER_GUI_loader.MAX_HISTORY;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_GUI implements Listener {

    public final Map<Player, GUI_Inventory> open_guis = new HashMap<>();
    public final Set<Player> suppress_history_clear = new HashSet<>();

    public static class GUI_Hook_Context {
        public final String hook;
        public final Player player;
        public final GUI_Inventory g_inventory;
        public final Event event;
        public final Map<String, Object> data;
        public boolean cancelled = false;

        public GUI_Hook_Context(String hook, Player player, GUI_Inventory g_inventory, Event event, Map<String, Object> data) {
            this.hook = hook;
            this.player = player;
            this.g_inventory = g_inventory;
            this.event = event;
            this.data = data;
        }
    }

    @FunctionalInterface
    public interface HANDLER_Gui_Hook {
        void handle(GUI_Hook_Context context);
    }

    public final Map<String, Map<String, List<HANDLER_Gui_Hook>>> GUI_HOOKS = new ConcurrentHashMap<>();

    public void register_hook(String plugin_name, String hook, HANDLER_Gui_Hook handler) {
        GUI_HOOKS.computeIfAbsent(hook.toLowerCase(Locale.ROOT), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(plugin_name, k -> new CopyOnWriteArrayList<>())
                .add(handler);
    }

    public void unregister_hooks(String plugin_name) {
        for (Map<String, List<HANDLER_Gui_Hook>> by_plugin : GUI_HOOKS.values()) {
            by_plugin.remove(plugin_name);
        }
    }

    public GUI_Hook_Context fire_hook(String hook, Player player, GUI_Inventory g_inventory, Event event, Map<String, Object> data) {
        GUI_Hook_Context context = new GUI_Hook_Context(hook, player, g_inventory, event, data == null ? new HashMap<>() : data);
        Map<String, List<HANDLER_Gui_Hook>> by_plugin = GUI_HOOKS.get(hook.toLowerCase(Locale.ROOT));
        if (by_plugin == null) return context;

        for (Map.Entry<String, List<HANDLER_Gui_Hook>> entry : by_plugin.entrySet()) {
            JavaPlugin plugin = CORE.registered_plugins.get(entry.getKey());
            if (plugin == null || !plugin.isEnabled()) {
                by_plugin.remove(entry.getKey());
                continue;
            }
            for (HANDLER_Gui_Hook handler : entry.getValue()) {
                try {
                    handler.handle(context);
                } catch (Throwable t) {
                    utils.error_message("<white>Error in GUI hook <yellow>`" + hook + "`<white> from plugin <yellow>`" + entry.getKey() + "`<red>> " + t, t);
                }
            }
        }

        if (context.cancelled && event instanceof Cancellable cancellable) {
            cancellable.setCancelled(true);
        }
        return context;
    }

    public void register_default(){
        register_item_type("admin-gui-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<String[]> entries = new ArrayList<>(); // {plugin, path}
                    for (Map.Entry<String, Map<String, DATA_GUI>> plugin_entry : m_gui_loader.guis.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            entries.add(new String[]{plugin_entry.getKey(), path});
                        }
                    }
                    entries.sort(Comparator.comparing((String[] e) -> e[0]).thenComparing(e -> e[1]));

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_gui_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    String path = entry[1];
                    DATA_GUI gui = m_gui_loader.guis.get(entry[0]).get(path);

                    String file_name = path.substring(path.lastIndexOf('/') + 1);
                    if (file_name.endsWith(".yml")) file_name = file_name.substring(0, file_name.length() - 4);

                    item_holder.set(NKEY.admin_gui_id.getKey(), file_name);
                    item_holder.set(NKEY.admin_gui_plugin.getKey(), entry[0]);
                    item_holder.set(NKEY.admin_gui_path.getKey(), path);
                    item_holder.set(NKEY.admin_gui_size.getKey(), gui == null ? 0 : gui.size);
                    item_holder.set(NKEY.admin_gui_groups.getKey(), gui == null || gui.item_groups == null ? 0 : gui.item_groups.size());

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("gui-item") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                entry_data.item,
                                entry_data.model_data,
                                entry_data.amount,
                                entry_data.name,
                                entry_data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_item_type("admin-placeholder-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<String[]> entries = new ArrayList<>(); // {name, type, bound}
                    for (String key : m_placeholder.PLACEHOLDER_HANDLERS.keySet()) {
                        String name = key.replace("%", "");
                        entries.add(new String[]{name, "Normal", m_placeholder.is_holder_bound(name) ? "Yes" : "No"});
                    }
                    for (String key : m_placeholder.PREFIX_HANDLERS.keySet()) {
                        entries.add(new String[]{key.replace("%", ""), "Prefix", "No"});
                    }
                    entries.sort(Comparator.comparing((String[] e) -> e[0]));

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_placeholder_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    item_holder.set(NKEY.admin_placeholder_id.getKey(), entry[0]);
                    item_holder.set(NKEY.admin_placeholder_type.getKey(), entry[1]);
                    item_holder.set(NKEY.admin_placeholder_bound.getKey(), entry[2]);

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("placeholder-entry") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                entry_data.item,
                                entry_data.model_data,
                                entry_data.amount,
                                entry_data.name,
                                entry_data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        List<String> admin_event_names = new ArrayList<>();
        for (Field field : EVENT_TYPE.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) continue;
            try {
                admin_event_names.add((String) field.get(null));
            } catch (Throwable ignored) {}
        }
        Collections.sort(admin_event_names);

        register_item_type("admin-item-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<String[]> entries = new ArrayList<>(); // {plugin, path}
                    for (Map.Entry<String, Map<String, DATA_Item>> plugin_entry : m_item.item_cache.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            entries.add(new String[]{plugin_entry.getKey(), path});
                        }
                    }
                    entries.sort(Comparator.comparing((String[] e) -> e[0]).thenComparing(e -> e[1]));

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_item_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    String path = entry[1];
                    DATA_Item item_data = m_item.item_cache.get(entry[0]).get(path);

                    String file_name = path.substring(path.lastIndexOf('/') + 1);
                    if (file_name.endsWith(".yml")) file_name = file_name.substring(0, file_name.length() - 4);

                    item_holder.set(NKEY.admin_item_id.getKey(), file_name);
                    item_holder.set(NKEY.admin_item_plugin.getKey(), entry[0]);
                    item_holder.set(NKEY.admin_item_path.getKey(), path);
                    item_holder.set(NKEY.admin_item_material.getKey(), item_data == null || item_data.original == null ? "none" : item_data.original.getType().name());
                    item_holder.set(NKEY.admin_item_amount.getKey(), item_data == null ? 0 : item_data.item_amount);

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("item-entry") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        ItemStack shown = null;
                        if (item_data != null && item_data.original != null) {
                            try {
                                shown = item_data.create(item_holder);
                                ItemMeta shown_meta = shown.getItemMeta();
                                if (shown_meta != null) {
                                    List<Component> shown_lore = shown_meta.lore() != null ? new ArrayList<>(shown_meta.lore()) : new ArrayList<>();
                                    if (entry_data.lore != null && !entry_data.lore.isEmpty()) {
                                        shown_lore.addAll(m_placeholder.replace_placeholders_list_component(entry_data.lore, item_holder));
                                    }
                                    shown_meta.lore(shown_lore);
                                    shown.setItemMeta(shown_meta);
                                }
                            } catch (Throwable t) {
                                utils.error_message("<red>admin-item-list failed to build item <yellow>" + path + "<red>> " + t, t);
                                shown = null;
                            }
                        }
                        if (shown == null) {
                            shown = update_item_meta(
                                    entry_data.item,
                                    entry_data.model_data,
                                    entry_data.amount,
                                    entry_data.name,
                                    entry_data.lore,
                                    item_holder
                            );
                        }
                        inventory.setItem(slot, shown);
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_item_type("item-browser-recipe", (
                player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder
        ) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size() || gui_index > 8) return false;
            int slot = data.slots.get(gui_index);

            Boolean first_time = g_inventory.first_time.get(group_id);
            boolean render = first_time == null || first_time;

            boolean used = m_recipe.station_mask(browser_station(global_holder))[gui_index];
            DATA_Recipe_ingredient ingredient = null;
            List<DATA_Recipe_view> views = browser_station_views(g_inventory, global_holder);
            if (used && !views.isEmpty()) {
                ingredient = views.get(browser_recipe_index(global_holder, views.size())).cells[gui_index];
            }

            if (render) {
                ItemStack shown;
                if (!used) {
                    shown = browser_variation_item(data, "unused", item_holder);
                } else {
                    shown = browser_ingredient_item(ingredient, data, item_holder);
                    if (shown == null) shown = browser_variation_item(data, "empty", item_holder);
                }
                inventory.setItem(slot, shown);
            }

            browser_ingredient_data(item_holder, ingredient);
            g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
            return true;
        });

        register_item_type("item-browser-tab", (
                player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder
        ) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size() || gui_index >= m_recipe.stations.size()) return false;
            int slot = data.slots.get(gui_index);

            Boolean first_time = g_inventory.first_time.get(group_id);
            boolean render = first_time == null || first_time;

            String station = m_recipe.stations.get(gui_index);
            GUI_Item entry_variation = data.variations != null ? data.variations.get(station) : null;
            GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

            if (render) {
                int count = 0;
                for (DATA_Recipe_view view : browser_views(g_inventory, global_holder)) {
                    if (view.station.equals(station)) count++;
                }

                item_holder.set(PH_RECIPE_COUNT, count);

                ItemStack shown = update_item_meta(entry_data.item, entry_data.model_data, entry_data.amount, entry_data.name, entry_data.lore, item_holder);
                if (station.equals(browser_station(global_holder))) {
                    ItemMeta tab_meta = shown.getItemMeta();
                    if (tab_meta != null) {
                        tab_meta.setEnchantmentGlintOverride(true);
                        shown.setItemMeta(tab_meta);
                    }
                }
                inventory.setItem(slot, shown);
            }

            g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
            return true;
        });

        register_item_type("item-browser-side", (
                player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder
        ) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size()) return false;
            int slot = data.slots.get(gui_index);

            Boolean first_time = g_inventory.first_time.get(group_id);
            boolean render = first_time == null || first_time;

            String station = browser_station(global_holder);
            DATA_Recipe_ingredient side = null;
            List<DATA_Recipe_view> views = browser_station_views(g_inventory, global_holder);
            if (!views.isEmpty()) side = views.get(browser_recipe_index(global_holder, views.size())).side;

            if (render) {
                ItemStack shown;
                if (!m_recipe.station_has_side(station)) {
                    shown = g_inventory.gui_data.empty_slot_item;
                } else {
                    shown = browser_ingredient_item(side, data, item_holder);
                    if (shown == null) shown = browser_variation_item(data, "fuel-" + station, item_holder);
                    if (shown == null) shown = browser_variation_item(data, "empty", item_holder);
                }
                inventory.setItem(slot, shown);
            }

            browser_ingredient_data(item_holder, side);
            g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
            return true;
        });

        register_item_type("item-browser-pager", (
                player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder
        ) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size() || gui_index > 1) return false;
            int slot = data.slots.get(gui_index);

            Boolean first_time = g_inventory.first_time.get(group_id);
            boolean render = first_time == null || first_time;

            List<DATA_Recipe_view> views = browser_station_views(g_inventory, global_holder);
            boolean multiple = views.size() > 1;

            GUI_Item entry_variation = data.variations != null ? data.variations.get(gui_index == 0 ? "previous" : "next") : null;
            GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

            if (render) {
                ItemStack shown = g_inventory.gui_data.empty_slot_item;
                if (multiple) {
                    String page_text = (browser_recipe_index(global_holder, views.size()) + 1) + "/" + views.size();
                    item_holder.set(PH_RECIPE_PAGE, page_text);
                    shown = update_item_meta(entry_data.item, entry_data.model_data, entry_data.amount, entry_data.name, entry_data.lore, item_holder);
                }
                inventory.setItem(slot, shown);
            }

            g_inventory.cache_item(slot, group_id, page_id, multiple ? entry_data : data, item_holder);
            return true;
        });

        register_item_type("item-browser-result", (
                player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder
        ) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size()) return false;
            int slot = data.slots.get(gui_index);

            Boolean first_time = g_inventory.first_time.get(group_id);
            boolean render = first_time == null || first_time;

            if (render) {
                ItemStack shown = null;
                String recipe_plugin = browser_get(global_holder, BROWSER_R_PLUGIN);
                String recipe_path = browser_get(global_holder, BROWSER_R_PATH);
                List<DATA_Recipe_view> views = browser_station_views(g_inventory, global_holder);
                if (views.isEmpty()) {
                    shown = browser_variation_item(data, "none", item_holder);
                } else if (browser_station(global_holder).equals("stonecutter")) {
                    shown = g_inventory.gui_data.empty_slot_item;
                } else {
                    int index = browser_recipe_index(global_holder, views.size());
                    DATA_Recipe_view view = views.get(index);
                    shown = m_recipe.view_result_item(view, recipe_plugin, recipe_path);

                    ItemMeta result_meta = shown == null ? null : shown.getItemMeta();
                    if (result_meta != null) {
                        List<Component> result_lore = result_meta.lore() != null ? new ArrayList<>(result_meta.lore()) : new ArrayList<>();
                        item_holder.set(PH_RECIPE_TYPE, view.role);
                        item_holder.set(PH_RECIPE_STATION, view.station);
                        item_holder.set(PH_RECIPE_INDEX, index + 1);
                        item_holder.set(PH_RECIPE_TOTAL, views.size());
                        result_lore.addAll(m_placeholder.replace_placeholders_list_component(data.lore, item_holder));
                        result_meta.lore(result_lore);
                        shown.setItemMeta(result_meta);
                    }
                }
                inventory.setItem(slot, shown);
            }

            g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
            return true;
        });

        register_item_type("item-browser-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    List<String[]> entries = g_inventory.browser_entries;
                    if (entries == null || (render && gui_index == 0)) {
                        entries = browser_entries(global_holder);
                        g_inventory.browser_entries = entries;
                    }

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_item_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    boolean is_folder = entry[0].equals("folder");
                    DATA_Item item_data = null;
                    if (!is_folder) {
                        Map<String, DATA_Item> plugin_items = m_item.item_cache.get(entry[1]);
                        item_data = plugin_items == null ? null : plugin_items.get(entry[2]);
                    }

                    item_holder.set(NKEY.admin_item_id.getKey(), entry[3]);
                    item_holder.set(NKEY.admin_item_plugin.getKey(), entry[1]);
                    item_holder.set(NKEY.admin_item_path.getKey(), entry[2]);
                    item_holder.set(NKEY.admin_item_material.getKey(), item_data == null || item_data.original == null ? "none" : item_data.original.getType().name());
                    item_holder.set(NKEY.admin_item_amount.getKey(), item_data == null ? 0 : item_data.item_amount);

                    GUI_Item entry_variation = data.variations != null ? data.variations.get(is_folder ? "folder-entry" : "item-entry") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        ItemStack shown = null;
                        if (item_data != null && item_data.original != null) {
                            try {
                                shown = item_data.create(item_holder);
                                ItemMeta shown_meta = shown.getItemMeta();
                                if (shown_meta != null) {
                                    List<Component> shown_lore = shown_meta.lore() != null ? new ArrayList<>(shown_meta.lore()) : new ArrayList<>();
                                    if (entry_data.lore != null && !entry_data.lore.isEmpty()) {
                                        shown_lore.addAll(m_placeholder.replace_placeholders_list_component(entry_data.lore, item_holder));
                                    }
                                    shown_meta.lore(shown_lore);
                                    shown.setItemMeta(shown_meta);
                                }
                            } catch (Throwable t) {
                                utils.error_message("<red>item-browser-list failed to build item <yellow>" + entry[2] + "<red>> " + t, t);
                                shown = null;
                            }
                        }
                        if (shown == null) {
                            shown = update_item_meta(
                                    entry_data.item,
                                    entry_data.model_data,
                                    entry_data.amount,
                                    entry_data.name,
                                    entry_data.lore,
                                    item_holder
                            );
                        }
                        inventory.setItem(slot, shown);
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_item_type("admin-event-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= admin_event_names.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_event_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    item_holder.set(NKEY.admin_event_id.getKey(), admin_event_names.get(placed));

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("event-entry") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                entry_data.item,
                                entry_data.model_data,
                                entry_data.amount,
                                entry_data.name,
                                entry_data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_item_type("admin-dialogue-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<String[]> entries = new ArrayList<>(); // {plugin, path}
                    for (Map.Entry<String, Map<String, DATA_Dialogue>> plugin_entry : m_dialogue_loader.dialogues.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            entries.add(new String[]{plugin_entry.getKey(), path});
                        }
                    }
                    entries.sort(Comparator.comparing((String[] e) -> e[0]).thenComparing(e -> e[1]));

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_dialogue_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    String path = entry[1];

                    String file_name = path.substring(path.lastIndexOf('/') + 1);
                    if (file_name.endsWith(".yml")) file_name = file_name.substring(0, file_name.length() - 4);

                    item_holder.set(NKEY.admin_dialogue_id.getKey(), file_name);
                    item_holder.set(NKEY.admin_dialogue_plugin.getKey(), entry[0]);
                    item_holder.set(NKEY.admin_dialogue_path.getKey(), path);

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("dialogue-item") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                entry_data.item,
                                entry_data.model_data,
                                entry_data.amount,
                                entry_data.name,
                                entry_data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_item_type("admin-particle-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<String[]> entries = new ArrayList<>(); // {plugin, path}
                    for (Map.Entry<String, Map<String, DATA_Particle>> plugin_entry : m_particle.particles.entrySet()) {
                        for (String path : plugin_entry.getValue().keySet()) {
                            entries.add(new String[]{plugin_entry.getKey(), path});
                        }
                    }
                    entries.sort(Comparator.comparing((String[] e) -> e[0]).thenComparing(e -> e[1]));

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= entries.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set(NKEY.admin_particle_id.getKey(), "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    String[] entry = entries.get(placed);
                    String path = entry[1];
                    DATA_Particle particle = m_particle.particles.get(entry[0]).get(path);

                    String file_name = path.substring(path.lastIndexOf('/') + 1);
                    if (file_name.endsWith(".yml")) file_name = file_name.substring(0, file_name.length() - 4);

                    item_holder.set(NKEY.admin_particle_id.getKey(), file_name);
                    item_holder.set(NKEY.admin_particle_plugin.getKey(), entry[0]);
                    item_holder.set(NKEY.admin_particle_path.getKey(), path);
                    item_holder.set(NKEY.admin_particle_layers.getKey(), particle == null ? 0 : particle.layers.size());

                    GUI_Item entry_variation = data.variations != null ? data.variations.get("particle-item") : null;
                    GUI_Item entry_data = entry_variation != null && entry_variation.item != null ? entry_variation : data;

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                entry_data.item,
                                entry_data.model_data,
                                entry_data.amount,
                                entry_data.name,
                                entry_data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, entry_data, item_holder);
                    return true;
                },
                true
        );

        register_slot_type("storage", (player, g_inventory, slot, item) -> m_storage.is_input_slot(g_inventory, slot), true);
        //EXAMPLE m_gui.register_slot_type("sword-slot", (player, g_inventory, slot, item) -> item.getType().name().endsWith("_SWORD"), false);
        register_item_type("storage",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    // extra_data: <id> <uid> [default-slots]
                    if (data.extra_data == null || data.extra_data.isBlank()) return false;
                    String[] args = data.extra_data.trim().split("\\s+");
                    if (args.length < 2) return false;

                    int default_slots = 18;
                    if (args.length > 2) {
                        try {
                            default_slots = Integer.parseInt(args[2]);
                        } catch (NumberFormatException ignored) {}
                    }

                    // an admin viewing someone else's storage passes the owner through the holder
                    Object view_name = global_holder.get_data().get(NKEY.storage_view_name.getKey());
                    Object view_uuid = global_holder.get_data().get(NKEY.storage_view_uuid.getKey());
                    String owner_name = view_name instanceof String s_name ? s_name : player.getName();
                    String owner_uuid = view_uuid instanceof String s_uuid ? s_uuid : player.getUniqueId().toString();

                    String uid = (args[0] + " " + args[1])
                            .replace("%player-name%", owner_name)
                            .replace("%player-uuid%", owner_uuid);

                    DATA_Storage storage = m_storage.get_or_create(uid, default_slots);

                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    MANAGER_Storage.StorageOrderProvider order = m_storage.order_providers.get(uid);
                    Integer mapped = order != null ? order.storage_index_at(uid, storage, placed) : Integer.valueOf(placed);

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (mapped == null) {
                        if (render) inventory.setItem(slot, null);
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        g_inventory.present_item_types.put(slot, "storage");
                        item_holder.set(NKEY.storage_uid.getKey(), uid);
                        item_holder.set(NKEY.storage_index.getKey(), -1);
                        item_holder.set(NKEY.storage_locked.getKey(), true);
                        return true;
                    }

                    int index = mapped;
                    ItemStack stored = storage.get_item(index);

                    MANAGER_Storage.StorageLockProvider lock = m_storage.lock_providers.get(uid);
                    Boolean forced = lock != null ? lock.is_locked(uid, storage, index) : null;
                    boolean usable = forced != null
                            ? !forced
                            : (index < storage.slots || stored != null);

                    if (!usable) {
                        GUI_Item locked_var = data.variations != null ? data.variations.get("locked-item") : null;
                        GUI_Item cached_locked = locked_var != null ? locked_var : data;
                        if (render) {
                            ItemStack placeholder = cached_locked.item;
                            if (placeholder != null) {
                                inventory.setItem(slot, update_item_meta(
                                        placeholder,
                                        cached_locked.model_data,
                                        cached_locked.amount,
                                        cached_locked.name,
                                        cached_locked.lore,
                                        item_holder
                                ));
                            }
                        }
                        g_inventory.cache_item(slot, group_id, page_id, cached_locked, item_holder);
                        g_inventory.present_item_types.put(slot, "storage");
                        item_holder.set(NKEY.storage_uid.getKey(), uid);
                        item_holder.set(NKEY.storage_index.getKey(), index);
                        item_holder.set(NKEY.storage_locked.getKey(), true);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    if (render) {
                        inventory.setItem(slot, stored);
                        g_inventory.storage_snapshot.put(slot, stored == null ? null : stored.clone());
                    }

                    GUI_Item cached = data;
                    if (data.variations != null) {
                        GUI_Item variation = data.variations.get(stored != null ? "occupied-slot" : "empty-slot");
                        if (variation != null && variation.item != null) cached = variation;
                    }
                    g_inventory.cache_item(slot, group_id, page_id, cached, item_holder);
                    g_inventory.present_item_types.put(slot, "storage");
                    item_holder.set(NKEY.storage_uid.getKey(), uid);
                    item_holder.set(NKEY.storage_index.getKey(), index);
                    return true;
                },
                true
        );

        register_item_type("music-list",
                (
                        player,
                        group_id,
                        page_id,
                        data,
                        extra_data,
                        placed,
                        slots_size,
                        inventory,
                        g_inventory,
                        global_holder,
                        item_holder
                ) -> {
                    int gui_index = placed - data.start_index;
                    if (gui_index < 0 || gui_index >= data.slots.size()) return false;
                    int slot = data.slots.get(gui_index);

                    List<DATA_Music> songs = m_music.get_sorted();

                    Boolean first_time = g_inventory.first_time.get(group_id);
                    boolean render = first_time == null || first_time;

                    if (placed >= songs.size()) {
                        if (render) inventory.setItem(slot, null);
                        item_holder.set("music-id", "");
                        g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                        return true;
                    }

                    g_inventory.any_item_handled_this_page.put(group_id, true);

                    DATA_Music music = songs.get(placed);
                    item_holder.set("music-id", music.id);
                    item_holder.set("music-name", music.name);
                    item_holder.set("music-delay", music.delay);
                    item_holder.set("music-steps", music.steps);
                    item_holder.set("music-loop", music.loop);
                    item_holder.set("music-tracks", music.tracks.size());

                    if (render) {
                        inventory.setItem(slot, update_item_meta(
                                data.item,
                                data.model_data,
                                data.amount,
                                data.name,
                                data.lore,
                                item_holder
                        ));
                    }

                    g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
                    return true;
                },
                true
        );
    }

    public void change_page(Player player, String group_id, String direction, boolean by_player){
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        Map<String, Integer> player_pages = g_inventory.player_pages;
        Integer page_number = player_pages.get(group_id);
        if (page_number == null) page_number = 1;

        DATA_GUI gData = g_inventory.gui_data;
        if (gData == null) return;

        Map<String, GUI_Group> groups = gData.item_groups;
        GUI_Group group = groups.get(group_id);
        if (group == null) return;

        g_inventory.first_time.put(group_id, true);

        m_storage.sync_gui(g_inventory);

        Map<Integer, GUI_Page> pages = group.pages;
        int size = pages.size();
        if (group.group_settings != null && group.group_settings.repeat_last_page_auto) {
            size = Integer.MAX_VALUE;
        }

        int new_page = page_number;
        if (direction.equalsIgnoreCase("forward")) {
            new_page = page_number + 1;
            if (new_page > size){
                new_page = size;
            }
        } else if (direction.equalsIgnoreCase("backward")) {
            new_page = page_number - 1;
            if (new_page < 1) new_page = 1;
        }else if (direction.equalsIgnoreCase("random")){
            Random random = new Random();
            new_page = random.nextInt(size) + 1;
            if (new_page > size) new_page = size;
        } else {
            try {
                new_page = Integer.parseInt(direction);
                if (new_page > size) new_page = size;
                if (new_page < 1) new_page = 1;
            }catch (Exception ignored){}
        }
        if (by_player) {
            interrupt_group(group, g_inventory, group_id);
        }

        if (new_page != page_number) release_slots(player, g_inventory, group_id);
        player_pages.put(group_id, new_page);

        Map<String, Object> hook_data = new HashMap<>();
        hook_data.put("group_id", group_id);
        hook_data.put("old_page", page_number);
        hook_data.put("new_page", new_page);
        hook_data.put("by_player", by_player);
        fire_hook("gui-page-change", player, g_inventory, null, hook_data);
    }
    public void interrupt_group(GUI_Group group, GUI_Inventory g_inventory, String group_id){
        if (group != null && g_inventory != null && group_id != null){
            GUI_Group_settings group_settings = group.group_settings;
            if (group_settings != null){
                boolean interact_stop = group_settings.switch_interact_stop;
                if (interact_stop){
                    Map<String, GUI_Task> group_tasks = g_inventory.group_tasks;
                    GUI_Task gTask = group_tasks.get(group_id);
                    if (gTask != null){
                        long interact_timer = group_settings.switch_interact_stop_timer;
                        if (interact_timer > 0){
                            gTask.interrupt_time = interact_timer;
                        }else{
                            gTask.task.cancel();
                        }
                    }
                }
            }
        }
    }

    // ITEM BROWSER ----------------------------------------------------------------------------------------------
    public static final String BROWSER_PATH     = "browser-path";
    public static final String BROWSER_SEARCH   = "browser-search";
    public static final String BROWSER_R_PLUGIN = "browser-recipe-plugin";
    public static final String BROWSER_R_PATH   = "browser-recipe-path";
    public static final String BROWSER_R_INDEX  = "browser-recipe-index";
    public static final String BROWSER_STATION  = "browser-station";
    public static final String PH_RECIPE_COUNT   = "browser-recipe-count";
    public static final String PH_RECIPE_PAGE    = "browser-recipe-page";
    public static final String PH_RECIPE_TYPE    = "browser-recipe-type";
    public static final String PH_RECIPE_STATION = "browser-recipe-station";
    public static final String PH_RECIPE_INDEX   = "browser-recipe-number";
    public static final String PH_RECIPE_TOTAL   = "browser-recipe-total";
    public static final String BROWSER_R_ING_PLUGIN = "browser-ingredient-plugin";
    public static final String BROWSER_R_ING_PATH   = "browser-ingredient-path";

    public String browser_get(HOLDER holder, String key) {
        if (holder == null) return "";
        Object value = holder.get_data().get(key);
        return value == null ? "" : String.valueOf(value);
    }

    // entry = { type (folder | item), plugin, path, name }
    public List<String[]> browser_entries(HOLDER holder) {
        String browse = browser_get(holder, BROWSER_PATH);
        String search = browser_get(holder, BROWSER_SEARCH).toLowerCase(Locale.ROOT);

        String plugin_filter = null;
        String prefix = "";
        if (!browse.isEmpty()) {
            int slash = browse.indexOf('/');
            plugin_filter = slash == -1 ? browse : browse.substring(0, slash);
            prefix = slash == -1 ? "" : browse.substring(slash + 1) + "/";
        }

        List<String[]> folders = new ArrayList<>();
        List<String[]> items = new ArrayList<>();
        Set<String> folder_names = new TreeSet<>();

        for (Map.Entry<String, Map<String, DATA_Item>> plugin_entry : m_item.item_cache.entrySet()) {
            String plugin = plugin_entry.getKey();
            if (plugin_filter != null && !plugin.equals(plugin_filter)) continue;

            if (plugin_filter == null && search.isEmpty()) {
                folders.add(new String[]{"folder", plugin, plugin, plugin});
                continue;
            }

            for (String path : plugin_entry.getValue().keySet()) {
                if (!path.startsWith(prefix)) continue;
                String rest = path.substring(prefix.length());
                int slash = rest.indexOf('/');

                String file_name = path.substring(path.lastIndexOf('/') + 1);
                if (file_name.endsWith(".yml")) file_name = file_name.substring(0, file_name.length() - 4);

                if (!search.isEmpty()) {
                    if (browser_matches(search, plugin_entry.getValue().get(path), path, file_name)) items.add(new String[]{"item", plugin, path, file_name});
                } else if (slash == -1) {
                    items.add(new String[]{"item", plugin, path, file_name});
                } else {
                    folder_names.add(rest.substring(0, slash));
                }
            }
        }

        for (String folder_name : folder_names) {
            folders.add(new String[]{"folder", plugin_filter, plugin_filter + "/" + prefix + folder_name, folder_name});
        }
        folders.sort(Comparator.comparing((String[] e) -> e[3]));
        items.sort(Comparator.comparing((String[] e) -> e[1]).thenComparing(e -> e[2]));

        List<String[]> entries = new ArrayList<>(folders);
        entries.addAll(items);
        return entries;
    }

    public List<DATA_Recipe_view> browser_views(GUI_Inventory g_inventory, HOLDER holder) {
        if (g_inventory.browser_views == null) {
            g_inventory.browser_views = m_recipe.find_views(browser_get(holder, BROWSER_R_PLUGIN), browser_get(holder, BROWSER_R_PATH));
        }
        return g_inventory.browser_views;
    }

    public boolean browser_matches(String search, DATA_Item item_data, String path, String file_name) {
        StringBuilder haystack = new StringBuilder(path).append(' ').append(file_name);
        if (item_data != null) {
            if (item_data.name != null) haystack.append(' ').append(item_data.name.replaceAll("<[^>]*>", ""));
            if (item_data.original != null) haystack.append(' ').append(item_data.original.getType().name());
        }
        String text = haystack.toString().toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
        for (String token : search.replace('_', ' ').replace('-', ' ').trim().split("\\s+")) {
            if (!token.isEmpty() && !text.contains(token)) return false;
        }
        return true;
    }

    public String browser_station(HOLDER holder) {
        String station = browser_get(holder, BROWSER_STATION);
        return station.isEmpty() ? "crafting-table" : station;
    }

    public List<DATA_Recipe_view> browser_station_views(GUI_Inventory g_inventory, HOLDER holder) {
        if (g_inventory.browser_station_views == null) {
            String station = browser_station(holder);
            List<DATA_Recipe_view> list = new ArrayList<>();
            for (DATA_Recipe_view view : browser_views(g_inventory, holder)) {
                if (view.station.equals(station)) list.add(view);
            }
            g_inventory.browser_station_views = list;
        }
        return g_inventory.browser_station_views;
    }

    public void browser_recipe_refresh(GUI_Inventory g_inventory) {
        g_inventory.first_time.put("recipe-tabs", true);
        g_inventory.first_time.put("recipe-grid", true);
        g_inventory.first_time.put("recipe-side", true);
        g_inventory.first_time.put("recipe-pager", true);
        g_inventory.first_time.put("recipe-result", true);
    }

    public void browser_tab(Player player, String station) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        HOLDER holder = g_inventory.holder_data;
        holder.set(BROWSER_STATION, station);
        holder.set(BROWSER_R_INDEX, 0);
        g_inventory.browser_station_views = null;
        browser_recipe_refresh(g_inventory);
    }

    // the "unused" / "empty" / "none" / "fuel-x" style variations of a group item
    public ItemStack browser_variation_item(GUI_Item data, String variation_id, HOLDER item_holder) {
        GUI_Item variation = data.variations != null ? data.variations.get(variation_id) : null;
        if (variation == null || variation.item == null) return null;
        return update_item_meta(variation.item, variation.model_data, variation.amount, variation.name, variation.lore, item_holder);
    }

    public ItemStack browser_ingredient_item(DATA_Recipe_ingredient ingredient, GUI_Item data, HOLDER item_holder) {
        if (ingredient == null || ingredient.air || ingredient.ref == null) return null;

        List<ItemStack> created = m_recipe.create_items(ingredient.ref, 1, new HOLDER());
        if (created.isEmpty()) return null;

        ItemStack shown = created.getFirst();
        shown.setAmount(Math.max(1, Math.min(shown.getMaxStackSize(), ingredient.amount)));

        if (ingredient.ref.plugin_name != null && ingredient.ref.path != null
                && !m_recipe.find_views(ingredient.ref.plugin_name, ingredient.ref.path).isEmpty()) {
            ItemMeta meta = shown.getItemMeta();
            if (meta != null) {
                List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
                lore.addAll(m_placeholder.replace_placeholders_list_component(data.lore, item_holder));
                meta.lore(lore);
                shown.setItemMeta(meta);
            }
        }
        return shown;
    }

    public void browser_ingredient_data(HOLDER item_holder, DATA_Recipe_ingredient ingredient) {
        boolean valid = ingredient != null && !ingredient.air && ingredient.ref != null
                && ingredient.ref.plugin_name != null && ingredient.ref.path != null;
        item_holder.set(BROWSER_R_ING_PLUGIN, valid ? ingredient.ref.plugin_name : "");
        item_holder.set(BROWSER_R_ING_PATH, valid ? ingredient.ref.path : "");
    }

    public void browser_recipe_ingredient(Player player) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        HOLDER holder = g_inventory.holder_data;
        String plugin = browser_get(holder, BROWSER_R_ING_PLUGIN);
        String path = browser_get(holder, BROWSER_R_ING_PATH);
        if (plugin.isEmpty() || path.isEmpty()) return;
        browser_recipe(player, plugin, path);
    }

    public int browser_recipe_index(HOLDER holder, int size) {
        if (size <= 0) return 0;
        try {
            return Math.floorMod(Integer.parseInt(browser_get(holder, BROWSER_R_INDEX)), size);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public void browser_open(Player player, String path) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;
        g_inventory.holder_data.set(BROWSER_PATH, path);
        g_inventory.holder_data.set(BROWSER_SEARCH, "");
        change_page(player, "values", "1", true);
    }

    public void browser_up(Player player) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;
        HOLDER holder = g_inventory.holder_data;

        if (!browser_get(holder, BROWSER_SEARCH).isEmpty()) {
            holder.set(BROWSER_SEARCH, "");
        } else {
            String path = browser_get(holder, BROWSER_PATH);
            int slash = path.lastIndexOf('/');
            holder.set(BROWSER_PATH, slash == -1 ? "" : path.substring(0, slash));
        }
        change_page(player, "values", "1", true);
    }

    public void browser_clear(Player player) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;
        g_inventory.holder_data.set(BROWSER_SEARCH, "");
        change_page(player, "values", "1", true);
    }

    public void browser_search(Player player) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        HOLDER gui_holder = g_inventory.holder_data;
        String gui_plugin = g_inventory.plugin_name;
        String gui_path = g_inventory.file_path;

        suppress_history_clear.add(player);
        m_input.request(REQUEST_Input.of(REQUEST_Input.SOURCE_DIALOGUE)
                .plugin(CORE_NAME)
                .player(player)
                .holder(new HOLDER())
                .dialogue_path("Dialogues/input-text.yml")
                .prefill(Map.of(MANAGER_Input.VALUE_KEY, browser_get(gui_holder, BROWSER_SEARCH)))
                .callback(values -> {
                    if (!values.containsKey(MANAGER_Input.BUTTON_KEY)) return;
                    if ("confirm".equals(values.get(MANAGER_Input.BUTTON_KEY))) {
                        gui_holder.set(BROWSER_SEARCH, String.valueOf(values.getOrDefault(MANAGER_Input.VALUE_KEY, "")).trim());
                    }
                    open(gui_plugin, player, gui_path, gui_holder);
                }));
    }

    public void browser_recipe(Player player, String plugin, String path) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        List<DATA_Recipe_view> found = m_recipe.find_views(plugin, path);
        if (found.isEmpty()) {
            player.sendMessage(mini_message.deserialize("<dark_gray>[<red><b>ITEMS</b><dark_gray>] <gray>No recipe found for <yellow>" + mini_message.escapeTags(path)));
            return;
        }

        HOLDER holder = g_inventory.holder_data;
        holder.set(BROWSER_R_PLUGIN, plugin);
        holder.set(BROWSER_R_PATH, path);
        holder.set(BROWSER_R_INDEX, 0);
        holder.set(BROWSER_STATION, found.getFirst().station);
        g_inventory.browser_views = null;
        g_inventory.browser_station_views = null;
        browser_recipe_refresh(g_inventory);
    }

    public void browser_recipe_step(Player player, int step) {
        GUI_Inventory g_inventory = open_guis.get(player);
        if (g_inventory == null) return;

        HOLDER holder = g_inventory.holder_data;
        List<DATA_Recipe_view> views = browser_station_views(g_inventory, holder);
        if (views.size() < 2) return;

        holder.set(BROWSER_R_INDEX, browser_recipe_index(holder, views.size()) + step);
        browser_recipe_refresh(g_inventory);
    }

    public final Map<Player, Deque<GUI_Inventory>> gui_history = new HashMap<>();

    public void open(
            String plugin_name,
            Player player,
            String path_string,
            HOLDER t_holder_data
    ){
        if (player == null) return;

        DATA_GUI g_data = m_gui_loader.get_gui_data(plugin_name, path_string);
        if (g_data == null) {
            utils.error_message("<white>Failed to open custom GUI: <yellow>" + path_string + "<white> | Invalid 'GUI' data.", null);
            return;
        }
        HOLDER holder = Objects.requireNonNullElseGet(t_holder_data, HOLDER::new);

        Component title = m_placeholder.replace_placeholders_component(g_data.title, holder);
        int size = g_data.size;
        GUI_Inventory g_inventory = new GUI_Inventory(plugin_name, path_string, size, title, g_data);
        g_inventory.holder_data = holder;
        holder.set(NKEY.player.getKey(), player);
        Inventory inventory = g_inventory.getInventory();

        if (run_gui_event(player, g_inventory, "OPEN", g_data.action_data, holder, new HashMap<>()).cancelled()) return;

        long refresh_rate = g_data.refresh_rate;
        long inactivity_timer = g_data.inactivity_timer;
        List<String> inactivity_message = g_data.inactivity_message;

        ItemStack empty_stack = g_data.empty_slot_item;
        List<Integer> used_slots = g_data.used_slots;
        for (int i = 0; i < inventory.getSize(); i++) {
            if (!used_slots.contains(i)){
                inventory.setItem(i, empty_stack);
            }
        }

        String player_name        = player.getName();
        UUID   player_uuid        = player.getUniqueId();
        String player_uuid_string = player_uuid.toString();

        Map<String, Integer>   player_pages = g_inventory.player_pages;
        Map<String, GUI_Task>  group_tasks  = g_inventory.group_tasks;
        Map<String, GUI_Group> groups       = g_data     .item_groups;

        for (String group_id : groups.keySet()){
            player_pages.putIfAbsent(group_id, 1);
            GUI_Group g_group = groups.get(group_id);
            GUI_Group_settings group_settings = g_group.group_settings;

            if (group_settings != null){
                boolean auto = group_settings.switch_enable;
                if (auto){
                    List<String> order = group_settings.switch_order;
                    int order_size = order.size();
                    long delay = group_settings.switch_delay;

                    GUI_Task gTask = new GUI_Task();

                    BukkitTask task = new BukkitRunnable() {
                        int current = 0;

                        @Override
                        public void run() {
                            Bukkit.getScheduler().runTask(CORE, () -> {
                                if (player.getOpenInventory().getTopInventory().equals(inventory)) {
                                    long interrupt_time = gTask.interrupt_time;
                                    long current_time = gTask.current_time;

                                    if (interrupt_time > 0){
                                        gTask.interrupt_time = interrupt_time - 1L;
                                    }else{
                                        boolean run = current_time % delay == 0;
                                        gTask.current_time = current_time + 1L;

                                        if (run){
                                            if (current >= order_size) {
                                                current = 0;
                                            }
                                            change_page(player, group_id, order.get(current), false);
                                            current++;
                                        }
                                    }
                                } else {
                                    cancel();
                                }
                            });
                        }
                    }.runTaskTimer(CORE, 0, 1L);
                    gTask.task = task;
                    group_tasks.put(group_id, gTask);
                }
            }
        }

        //

        new BukkitRunnable() {
            @Override
            public void run() {
                Bukkit.getScheduler().runTask(CORE, () -> {

                    if (player.getOpenInventory().getTopInventory().equals(inventory)) {
                        // INACTIVITY ----------------------------------------------------------------------------------
                        // INACTIVITY ----------------------------------------------------------------------------------
                        if (inactivity_timer != 0) {
                            if (g_inventory.inactivity_timer > inactivity_timer) {
                                Bukkit.getScheduler().runTask(CORE, () -> {
                                    if (inactivity_message != null && !inactivity_message.isEmpty()) {
                                        player.sendMessage(m_placeholder.replace_placeholders_component(inactivity_message, holder));
                                    }
                                    player.closeInventory();
                                });
                                cancel();
                                return;
                            } else {
                                g_inventory.inactivity_timer += refresh_rate;
                            }
                        }

                        // ---------------------------------------------------------------------------------------------
                        // ---------------------------------------------------------------------------------------------

                        Map<String, Boolean> condition_memo = new HashMap<>();

                        if (run_gui_event(player, g_inventory, "REFRESH", g_data.action_data, holder, condition_memo).cancelled()) {
                            if (player.getOpenInventory().getTopInventory().equals(inventory)) {
                                player.closeInventory();
                            }
                            cancel();
                            return;
                        }

                        for (String group_id : groups.keySet()){
                            GUI_Group g_group = groups.get(group_id);
                            GUI_Group_settings group_settings = g_group.group_settings;

                            GUI_Event_result group_result = run_gui_event(player, g_inventory, "REFRESH", g_group.action_data, holder, condition_memo);
                            if (group_result.cancelled()) {
                                hide_group(player, g_inventory, group_id, g_group, empty_stack);
                                continue;
                            }
                            g_inventory.hidden_conditions.remove("group|" + group_id);

                            Map<Integer, GUI_Page> pages = g_group.pages;
                            int requested_page = player_pages.getOrDefault(group_id, 1);
                            int last_real_page = pages.size();

                            GUI_Page g_page;
                            boolean is_synthetic = false;

                            if (requested_page <= last_real_page) {
                                g_page = pages.get(requested_page);
                            } else if (group_settings != null && group_settings.repeat_last_page_auto) {
                                GUI_Page last_page = pages.get(last_real_page);
                                int repeat_index = requested_page - last_real_page;
                                GUI_Page candidate = new GUI_Page();
                                candidate.page_number = requested_page;
                                Map<String, GUI_Item> candidate_items = new HashMap<>();
                                for (Map.Entry<String, GUI_Item> entry : last_page.items.entrySet()) {
                                    GUI_Item original_item = entry.getValue();
                                    GUI_Item copied_item = original_item.clone();
                                    copied_item.start_index = original_item.slots.size() * repeat_index;
                                    candidate_items.put(entry.getKey(), copied_item);
                                }
                                candidate.items = candidate_items;
                                g_page = candidate;
                                is_synthetic = true;
                            } else {
                                player_pages.put(group_id, last_real_page);
                                g_page = pages.get(last_real_page);
                            }

                            g_inventory.any_item_handled_this_page.put(group_id, false);
                            int page_id = g_page.page_number;

                            if (group_settings != null){
                                boolean fill_empty = group_settings.fill_empty;
                                if (fill_empty){
                                    Set<Integer> current_page_slots = new HashSet<>();
                                    for (GUI_Item data : g_page.items.values()) {
                                        current_page_slots.addAll(data.slots);
                                    }
                                    Set<Integer> other_page_slots = new HashSet<>();
                                    for (Map.Entry<Integer, GUI_Page> entry : pages.entrySet()) {
                                        if (entry.getKey().equals(player_pages.getOrDefault(group_id, 1))) continue;
                                        for (GUI_Item data : entry.getValue().items.values()) {
                                            other_page_slots.addAll(data.slots);
                                        }
                                    }
                                    other_page_slots.removeAll(current_page_slots);
                                    for (int slot : other_page_slots) {
                                        inventory.setItem(slot, empty_stack);
                                    }
                                }
                            }

                            Map<String, GUI_Item> items = g_page.items;
                            for (String item_id : items.keySet()){
                                GUI_Item data = items.get(item_id);

                                if (data == null) continue;

                                String item_key = "item|" + group_id + "|" + page_id + "|" + item_id;
                                GUI_Event_result item_result = run_gui_event(player, g_inventory, "REFRESH", data.action_data, holder, condition_memo);
                                if (item_result.cancelled()) {
                                    hide_item(player, g_inventory, group_id, item_key, data, empty_stack);
                                    continue;
                                }
                                if (g_inventory.hidden_conditions.remove(item_key)) {
                                    g_inventory.first_time.put(group_id, true);
                                }
                                String item_variation = item_result.variation() != null ? item_result.variation() : group_result.variation();
                                GUI_Item variation_data = item_variation != null ? data.variations.get(item_variation) : null;

                                int placed = 0;

                                // ITEM TYPE ----------------------------------------------
                                String item_type = data.item_type;
                                int start_index = data.start_index;
                                String extra_data = data.extra_data;
                                placed += start_index;
                                // ----------------------------------------------

                                List<Integer> slots = data.slots;
                                int slots_size = slots.size();
                                boolean gradual_model_data = data.gradual_model_data;
                                boolean gradual_amount = data.gradual_amount;

                                ItemStack original = variation_data != null ? variation_data.item : data.item;
                                int amount = variation_data != null && variation_data.amount > 0 ? variation_data.amount : data.amount;
                                int model_data = variation_data != null && variation_data.model_data > 0 ? variation_data.model_data : data.model_data;
                                String name = variation_data != null && variation_data.name != null && !variation_data.name.isEmpty() ? variation_data.name : data.name;
                                List<String> lore = variation_data != null && variation_data.lore != null && !variation_data.lore.isEmpty() ? variation_data.lore : data.lore;

                                Boolean first_time = g_inventory.first_time.get(group_id);
                                if (first_time == null) first_time = true;

                                // ----------------------------------------------
                                try{
                                    for (int slot : slots){
                                        //HOLDER item_holder_data = new HOLDER();
                                        //item_holder_data.set(NKEY.player.getKey(), player);
                                        //item_holder_data.set(NKEY.player_name.getKey(), player_name);
                                        //item_holder_data.set(NKEY.player_uuid.getKey(), player_uuid_string);
                                        HOLDER item_holder_data = new HOLDER(new HashMap<>(holder.get_data()));
                                        item_holder_data.set(NKEY.player.getKey(), player);
                                        item_holder_data.set(NKEY.player_name.getKey(), player_name);
                                        item_holder_data.set(NKEY.player_uuid.getKey(), player_uuid_string);

                                        HANDLER_Gui handler = get_item_type_handler(item_type);

                                        boolean handled = false;

                                        if (handler != null) {
                                            handled = handler.handle(
                                                    player,
                                                    group_id,
                                                    page_id,
                                                    data,
                                                    extra_data,
                                                    placed,
                                                    slots_size,
                                                    inventory,
                                                    g_inventory,
                                                    holder,
                                                    item_holder_data
                                            );
                                        }

                                        if (handled) {
                                            placed++;
                                            if (!is_self_reporting(item_type)) {
                                                g_inventory.any_item_handled_this_page.put(group_id, true);
                                            }
                                            continue;
                                        }

                                        try{
                                            place_default(
                                                    slot,
                                                    group_id,
                                                    page_id,
                                                    original,
                                                    gradual_model_data,
                                                    gradual_amount,
                                                    model_data,
                                                    amount,
                                                    placed,
                                                    name,
                                                    lore,
                                                    holder,
                                                    data,
                                                    inventory,
                                                    g_inventory,
                                                    item_holder_data
                                            );
                                        }catch (Throwable t){
                                            utils.error_message("<white> Error loading GUI: <yellow>`" + path_string + "` <white>item id: <yellow>`" + item_id + "'<red>> " + t, t);
                                        }
                                    }
                                }catch (Throwable t){
                                    utils.error_message("<white> Error loading GUI: <yellow>`" + path_string + "` <white>item id: <yellow>`" + item_id + "'<red>> " + t, t);
                                }
                            }

                            g_inventory.first_time.put(group_id, false);

                            if (is_synthetic && !g_inventory.any_item_handled_this_page.getOrDefault(group_id, false)) {
                                player_pages.put(group_id, requested_page - 1);
                                g_inventory.first_time.put(group_id, true);
                            }
                        }
                    } else {
                        cancel();
                    }
                });
            }
        }.runTaskTimer(CORE, 0, refresh_rate);

        if (open_guis.containsKey(player)) {
            g_data.play_switch_sound(player);

            if (!going_back.contains(player)) {
                GUI_Inventory previous = open_guis.get(player);
                Deque<GUI_Inventory> history = gui_history.computeIfAbsent(player, k -> new ArrayDeque<>());

                if (history.size() >= MAX_HISTORY) {
                    history.pollLast();
                }
                previous.holder_data = new HOLDER(new HashMap<>(previous.holder_data.get_data()));
                history.push(previous);
            }
        }

        player.openInventory(inventory);
    }
    public record GUI_Event_result(boolean cancelled, String variation) {}
    public final GUI_Event_result EMPTY_EVENT_RESULT = new GUI_Event_result(false, null);

    public GUI_Event_result run_gui_event(Player player, GUI_Inventory g_inventory, String action_string, DATA_Action actions, HOLDER holder, Map<String, Boolean> condition_memo) {
        if (actions == null) return EMPTY_EVENT_RESULT;

        List<DATA_Action_State> states = actions.action_event.get(action_string);
        if (states == null) return EMPTY_EVENT_RESULT;

        String plugin_name = g_inventory.plugin_name;
        UUID player_uuid = player.getUniqueId();
        boolean cancelled = false;
        String variation = null;

        for (DATA_Action_State state : states) {
            DATA_Action_Condition resolved = utils.resolve_condition(state.conditions, holder, condition_memo);
            if (resolved == null) continue;

            if (state.cancel_events != null
                    && (state.cancel_events.contains("*") || state.cancel_events.contains(action_string))) {
                cancelled = true;
            }
            if (resolved.variation != null) variation = m_placeholder.replace_placeholders_string(resolved.variation, holder);

            // [COOLDOWN] ----------------------------------------------------------------------------------------------
            boolean on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, resolved);
            if (on_cooldown) {
                DATA_Action_Condition cooldown_branch = resolved.cooldown_branch;
                if (cooldown_branch == null) continue;

                // [COOLDOWN] ----------------------------------------------------------------------------------------------
                boolean cd_on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, cooldown_branch);
                if (cd_on_cooldown){
                    continue;
                }
                m_cooldown.add_cooldown(plugin_name, player_uuid, cooldown_branch, cooldown_branch.cooldown);

                m_executable.execute(
                        plugin_name,
                        player,
                        cooldown_branch.self_use,
                        action_string,
                        null,
                        null,
                        cooldown_branch.then,
                        holder
                );
                continue;
            }
            if (!m_transaction.charge(plugin_name, player, state.transaction, holder)) continue;
            //
            m_cooldown.add_cooldown(plugin_name, player_uuid, resolved, resolved.cooldown);

            m_executable.execute(
                    plugin_name,
                    player,
                    resolved.self_use,
                    action_string,
                    null,
                    null,
                    resolved.then,
                    holder
            );
        }
        return new GUI_Event_result(cancelled, variation);
    }

    public void clear_slots(GUI_Inventory g_inventory, GUI_Item data, ItemStack empty_stack) {
        for (int slot : data.slots) {
            g_inventory.placed_items.remove(slot);
            g_inventory.present_item_types.remove(slot);
            g_inventory.present_groups.remove(slot);
            g_inventory.present_holder_data.remove(slot);
            g_inventory.getInventory().setItem(slot, empty_stack);
        }
    }

    public void hide_item(Player player, GUI_Inventory g_inventory, String group_id, String state_key, GUI_Item data, ItemStack empty_stack) {
        if (g_inventory.hidden_conditions.add(state_key)) {
            release_slots(player, g_inventory, group_id);
        }
        clear_slots(g_inventory, data, empty_stack);
    }

    public void hide_group(Player player, GUI_Inventory g_inventory, String group_id, GUI_Group g_group, ItemStack empty_stack) {
        if (g_inventory.hidden_conditions.add("group|" + group_id)) {
            release_slots(player, g_inventory, group_id);
        }
        g_inventory.first_time.put(group_id, true);
        for (GUI_Page page : g_group.pages.values()) {
            for (GUI_Item data : page.items.values()) {
                clear_slots(g_inventory, data, empty_stack);
            }
        }
    }

    public final Set<Player> going_back = new HashSet<>();
    public void back_gui(Player player) {
        if (player == null) return;

        Deque<GUI_Inventory> history = gui_history.get(player);
        if (history == null || history.isEmpty()) return;

        GUI_Inventory previous = history.peek();

        going_back.add(player);
        try {
            DATA_GUI g_data = m_gui_loader.get_gui_data(previous.plugin_name, previous.file_path);
            if (g_data == null) {
                history.poll();
                return;
            }
            history.poll();
            open(previous.plugin_name, player, previous.file_path, previous.holder_data);
        } finally {
            going_back.remove(player);
        }
    }

    public void place_default(
            int slot,
            String group_id,
            int page_id,
            ItemStack original,
            boolean gradual_model_data,
            boolean gradual_amount,
            int model_data,
            int amount,
            int placed,
            String name,
            List<String> lore,
            HOLDER holder_data,
            GUI_Item data,
            Inventory inventory,
            GUI_Inventory g_inventory,
            HOLDER item_holder_data
            ){

        if (original == null){
            original = new ItemStack(Material.DEAD_BUSH);
        }

        ItemStack to_place = update_item_meta(
                original,
                gradual_model_data ? model_data + placed : model_data,
                gradual_amount ? amount + placed : amount,
                name,
                lore,
                item_holder_data
        );

        inventory.setItem(slot, to_place);
        g_inventory.cache_item(slot, group_id, page_id, data, item_holder_data);
    }
    public ItemStack update_item_meta(
            ItemStack original,
            int model_data,
            int amount,
            String name,
            List<String> lore,
            HOLDER holder_data
    ) {
        ItemStack item = original.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (model_data > 0) meta.setCustomModelData(model_data);
            if (amount > 0){
                item.setAmount(amount);
            }

            if (name != null){
                meta.displayName(m_placeholder.replace_placeholders_component(name, holder_data));
            }
            if (lore != null){
                meta.lore(m_placeholder.replace_placeholders_list_component(lore, holder_data));
            }

            item.setItemMeta(meta);
        }

        return item;
    }

    @EventHandler
    public void onGUIOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory inventory = event.getInventory();
        InventoryHolder holder = inventory.getHolder();
        if (holder == null) return;

        if (holder instanceof GUI_Inventory g_inventory){
            if (!open_guis.containsKey(player)){
                g_inventory.gui_data.play_open_sound(player);
            }
            open_guis.put(player, g_inventory);
            fire_hook("gui-open", player, g_inventory, event, null);
        }
    }
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Inventory top_inventory = event.getView().getTopInventory();
        if (!(top_inventory.getHolder() instanceof GUI_Inventory g_inventory)) return;
        Player drag_player = (Player) event.getWhoClicked();
        Map<String, Object> drag_data = new HashMap<>();
        drag_data.put("raw_slots", event.getRawSlots());
        if (fire_hook("gui-drag", drag_player, g_inventory, event, drag_data).cancelled) return;
        boolean has_storage = g_inventory.present_item_types.containsValue("storage");
        if (has_storage && m_storage.touches_storage(event, g_inventory)
                && !m_storage.allow(event.getWhoClicked().getUniqueId(), g_inventory)) {
            event.setCancelled(true);
            return;
        }

        Set<Integer> blocked = new HashSet<>();
        for (int raw : event.getRawSlots()) {
            if (raw < top_inventory.getSize() && !can_place(drag_player, g_inventory, raw, event.getOldCursor())) blocked.add(raw);
        }
        if (!blocked.isEmpty()) {
            event.setCancelled(true);
            apply_partial_drag(drag_player, g_inventory, event, blocked);
        }

        if (has_slot_types(g_inventory)) Bukkit.getScheduler().runTaskLater(CORE, () -> sync_slots(drag_player, g_inventory), 1L);
    }

    public void apply_partial_drag(Player player, GUI_Inventory g_inventory, InventoryDragEvent event, Set<Integer> blocked) {
        org.bukkit.inventory.InventoryView view = event.getView();
        ItemStack old_cursor = event.getOldCursor().clone();
        Map<Integer, ItemStack> placed = new HashMap<>();
        Map<Integer, ItemStack> before = new HashMap<>();
        int left = event.getCursor() != null ? event.getCursor().getAmount() : 0;

        for (Map.Entry<Integer, ItemStack> entry : event.getNewItems().entrySet()) {
            int raw = entry.getKey();
            ItemStack current = view.getItem(raw);
            if (blocked.contains(raw)) {
                int current_amount = current == null || current.getType().isAir() ? 0 : current.getAmount();
                left += entry.getValue().getAmount() - current_amount;
            } else {
                placed.put(raw, entry.getValue().clone());
                before.put(raw, current == null ? null : current.clone());
            }
        }
        if (placed.isEmpty()) return;

        int cursor_amount = left;
        Bukkit.getScheduler().runTask(CORE, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != g_inventory) return;
            if (!old_cursor.equals(player.getItemOnCursor())) return;
            for (Map.Entry<Integer, ItemStack> entry : before.entrySet()) {
                if (!Objects.equals(view.getItem(entry.getKey()), entry.getValue())) return;
            }

            placed.forEach(view::setItem);

            ItemStack cursor = old_cursor.clone();
            cursor.setAmount(Math.max(cursor_amount, 1));
            player.setItemOnCursor(cursor_amount > 0 ? cursor : null);
        });
    }

    public void handle_shift_into_gui(Player player, GUI_Inventory g_inventory, InventoryClickEvent event) {
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType().isAir()) return;

        int left = move_into_slots(player, g_inventory, item);
        if (left < item.getAmount()) {
            ItemStack rest = item.clone();
            rest.setAmount(Math.max(left, 1));
            event.setCurrentItem(left > 0 ? rest : null);
            return;
        }

        boolean from_hotbar = event.getSlot() < 9;
        int end = from_hotbar ? 36 : 9;

        for (int slot = from_hotbar ? 9 : 0; slot < end; slot++) {
            ItemStack current = player.getInventory().getItem(slot);
            if (current != null && !current.getType().isAir()) continue;

            player.getInventory().setItem(slot, item.clone());
            event.setCurrentItem(null);
            return;
        }
    }

    @EventHandler
    public void onGUIClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory inventory = event.getInventory();
        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof GUI_Inventory g_inventory)) return;

        fire_hook("gui-close", player, g_inventory, event, null);

        sync_slots(player, g_inventory);
        release_slots(player, g_inventory, null);

        Bukkit.getScheduler().runTaskLater(CORE, () -> {
            InventoryHolder current_holder = player.getOpenInventory().getTopInventory().getHolder();
            if (!(current_holder instanceof GUI_Inventory)) {
                g_inventory.gui_data.play_close_sound(player);
                open_guis.remove(player);
                if (!suppress_history_clear.contains(player)) {
                    gui_history.remove(player);
                    going_back.remove(player);
                }
                suppress_history_clear.remove(player);
            }
        }, 1L);
    }
    
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {

            ClickType click_type = event.getClick();
            if (click_type == ClickType.DROP || click_type == ClickType.CONTROL_DROP){
                m_event.gui_drop_events.add(player.getUniqueId());
            }

            Inventory top_inventory = event.getView().getTopInventory();
            if (top_inventory.getHolder() instanceof GUI_Inventory g_inventory) {

                Map<String, Object> click_data = new HashMap<>();
                click_data.put("clicked_top", event.getClickedInventory() == top_inventory);
                click_data.put("slot", event.getSlot());
                click_data.put("click_type", click_type);
                if (fire_hook("gui-click", player, g_inventory, event, click_data).cancelled) return;

                if (m_storage.touches_storage(event, g_inventory)
                        && !m_storage.allow(player.getUniqueId(), g_inventory)) {
                    event.setCancelled(true);
                    return;
                }

                if (event.getClickedInventory() != top_inventory && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                    event.setCancelled(true);
                    handle_shift_into_gui(player, g_inventory, event);
                    if (has_slot_types(g_inventory)) {
                        Bukkit.getScheduler().runTaskLater(CORE, () -> sync_slots(player, g_inventory), 1L);
                    }
                    return;
                }

                String plugin_name = g_inventory.plugin_name;
                HOLDER holder_data = g_inventory.holder_data;

                boolean is_left  = event.isLeftClick();
                boolean is_right = event.isRightClick();
                boolean is_shift = event.isShiftClick();

                ItemStack cursor_item = event.getCursor();
                ItemStack clicked_item = event.getCurrentItem();
                Map<NamespacedKey, Object> container_data = new HashMap<>();
                int clicked_slot = event.getSlot();
                Map<Integer, HOLDER> present_holder_data = g_inventory.present_holder_data;

                ItemMeta clicked_meta;
                PersistentDataContainer clicked_container;
                if (clicked_item != null){
                    clicked_meta = clicked_item.getItemMeta();
                    if (clicked_meta != null) {
                        clicked_container = clicked_meta.getPersistentDataContainer();
                        container_data = utils.get_container_data(clicked_container);
                    }
                }

                if (present_holder_data.containsKey(clicked_slot)){
                    HOLDER item_holder_data = present_holder_data.get(clicked_slot);

                    Map<String, Object> itemData = item_holder_data.get_data();
                    for (Map.Entry<String, Object> entry : itemData.entrySet()) {
                        holder_data.set(entry.getKey(), entry.getValue());
                    }
                }else if (container_data.containsKey(NKEY.gui_item)){
                    String type = String.valueOf(container_data.get(NKEY.gui_item));
                    HANDLER_Gui_Click handler = get_click_type_handler(type);

                    if (handler != null) {
                        handler.handle(
                                player,
                                g_inventory,
                                holder_data,
                                container_data,
                                clicked_slot
                        );
                    }
                }

                if (has_slot_types(g_inventory)) {
                    Bukkit.getScheduler().runTaskLater(CORE, () -> sync_slots(player, g_inventory), 1L);
                }

                Inventory clicked_inventory = event.getClickedInventory();

                if (clicked_inventory == top_inventory){
                    boolean is_slot_type = get_slot_type_handler(g_inventory.present_item_types.get(clicked_slot)) != null;
                    boolean has_gui_item = container_data.containsKey(NKEY.gui_item);
                    if (is_slot_type && !has_gui_item) {
                        ItemStack incoming = get_incoming_item(player, event);
                        if (incoming != null && !incoming.getType().isAir() && !can_place(player, g_inventory, clicked_slot, incoming)) {
                            event.setCancelled(true);
                        }
                    } else if (!Boolean.FALSE.equals(container_data.get(NKEY.should_cancel))) {
                        event.setCancelled(true);
                    }
                }

                if (clicked_inventory != top_inventory){
                    return;
                }

                String action_type = get_custom_action(click_type, is_left, is_right, is_shift);

                DATA_GUI gData = g_inventory.gui_data;
                if (gData == null) return;

                GUI_Item gItem = g_inventory.get_cached(clicked_slot);
                if (gItem == null) return;

                g_inventory.inactivity_timer = 0;

                List<Integer> item_slots = gItem.slots;
                int item_clicked_index = item_slots.indexOf(clicked_slot);
                holder_data.set(NKEY.gui_item_clicked_index.getKey(), item_clicked_index);
                String item_path = gData.path_string + "|" + gItem.item_id + "|" + action_type;

                Set<String> event_actions = new HashSet<>();

                event_actions.add(action_type);
                handle_actions(plugin_name, player, event.getEventName(), item_path,gItem.action_data, event_actions);
            }
        }
    }

    public boolean handle_actions(String plugin_name, Player player, String event_type, String item_id, DATA_Action item_actions, Set<String> actions){
        boolean should_cancel = false;
        if (player == null) return should_cancel;
        if (item_actions == null) return should_cancel;

        Map<String, List<DATA_Action_State>> action_events = item_actions.action_event;
        if (action_events == null || action_events.isEmpty()) return should_cancel;

        UUID player_uuid = player.getUniqueId();

        for (String action_string : actions) {
            if (!action_events.containsKey(action_string)) continue;

            // [COOLDOWN] ----------------------------------------------------------------------------------------------
            boolean on_clump = m_cooldown.on_cooldown(plugin_name, player_uuid, NKEY.CLUMP_KEY_GUI);
            if (on_clump){
                continue;
            }
            m_cooldown.add_cooldown(plugin_name, player_uuid, NKEY.CLUMP_KEY_GUI, 1);

            for (DATA_Action_State state : action_events.get(action_string)){

                int slot = player.getInventory().getHeldItemSlot();
                String slot_name = t_inventory.get_slot_name(slot);
                HOLDER holder = new HOLDER(Map.of(
                        NKEY.item_slot.getKey(), String.valueOf(slot),
                        NKEY.item_slot_category.getKey(), slot_name,
                        NKEY.player.getKey(), player
                ));

                GUI_Inventory g_inv = open_guis.get(player);
                if (g_inv != null && g_inv.holder_data != null) {
                    for (Map.Entry<String, Object> entry : g_inv.holder_data.get_data().entrySet()) {
                        holder.set(entry.getKey(), entry.getValue());
                    }
                }

                DATA_Action_Condition resolved = utils.resolve_condition(state.conditions, holder);
                if (resolved == null) continue;

                // [COOLDOWN] ----------------------------------------------------------------------------------------------
                boolean on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, resolved);
                if (on_cooldown) {
                    DATA_Action_Condition cooldown_branch = resolved.cooldown_branch;
                    if (cooldown_branch == null) continue;

                    // [COOLDOWN] ----------------------------------------------------------------------------------------------
                    boolean cd_on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, cooldown_branch);
                    if (cd_on_cooldown){
                        continue;
                    }
                    m_cooldown.add_cooldown(plugin_name, player_uuid,cooldown_branch, cooldown_branch.cooldown);

                    m_executable.execute(
                            plugin_name,
                            player,
                            cooldown_branch.self_use,
                            event_type,
                            null,
                            null,
                            cooldown_branch.then,
                            holder
                    );
                    continue;
                }
                //
                m_cooldown.add_cooldown(plugin_name, player_uuid, resolved, resolved.cooldown);

                m_executable.execute(
                        plugin_name,
                        player,
                        resolved.self_use,
                        event_type,
                        null,
                        null,
                        resolved.then,
                        holder
                );
            }
        }
        return should_cancel;
    }

    public String get_custom_action(ClickType clickType, boolean is_left, boolean is_right, boolean is_shift) {
        switch (clickType) {
            case LEFT -> {
                return LEFT_CLICK;
            }
            case RIGHT -> {
                return RIGHT_CLICK;
            }
            case DOUBLE_CLICK -> {
                return DOUBLE_CLICK;
            }
            case MIDDLE -> {
                return MIDDLE_CLICK;
            }
            case SHIFT_LEFT -> {
                return SNEAK_LEFT_CLICK;
            }
            case SHIFT_RIGHT -> {
                return SNEAK_RIGHT_CLICK;
            }
            case DROP -> {
                return DROP_ITEM;
            }
            case CONTROL_DROP -> {
                return SPRINT_DROP_ITEM;
            }
            case SWAP_OFFHAND -> {
                return SWAP_OFFHAND;
            }
            case NUMBER_KEY -> {
                return SWAP_NUMBER_KEY;
            }
            case CREATIVE -> {
                if (is_shift && is_left){
                    return SNEAK_LEFT_CLICK;
                }else if (is_shift && is_right){
                    return SNEAK_RIGHT_CLICK;
                }else if (is_left){
                    return LEFT_CLICK;
                }else if (is_right){
                    return RIGHT_CLICK;
                }else{
                    return CREATIVE_CLICK;
                }
            }
            default -> {
                return UNKNOWN;
            }
        }
    }

    public interface HANDLER_Gui {
        boolean handle(
                Player player,
                String group_id,
                int page_id,
                GUI_Item data,
                String extra_data,
                int placed,
                int slots_size,
                Inventory inventory,
                GUI_Inventory g_inventory,
                HOLDER global_holder,
                HOLDER item_holder
        );
    }

    public final Map<String, HANDLER_Gui> ITEM_TYPE_HANDLERS = new HashMap<>();

    public final Set<String> SELF_REPORTING_ITEM_TYPES = new HashSet<>();

    public void register_item_type(String type, HANDLER_Gui handler) {
        register_item_type(type, handler, false);
    }
    public void register_item_type(String type, HANDLER_Gui handler, boolean self_reporting) {
        String formatted = type.toLowerCase(Locale.ROOT);
        ITEM_TYPE_HANDLERS.put(formatted, handler);
        if (self_reporting) SELF_REPORTING_ITEM_TYPES.add(formatted);
        else SELF_REPORTING_ITEM_TYPES.remove(formatted);
    }
    public boolean is_self_reporting(String type) {
        return SELF_REPORTING_ITEM_TYPES.contains(type.toLowerCase(Locale.ROOT));
    }
    public HANDLER_Gui get_item_type_handler(String type) {
        return ITEM_TYPE_HANDLERS.get(type.toLowerCase(Locale.ROOT));
    }

    public interface HANDLER_Gui_Click {
        void handle(
                Player player,
                GUI_Inventory g_inventory,
                HOLDER global_holder,
                Map<NamespacedKey, Object> container_data,
                int clicked_slot
        );
    }
    public final Map<String, HANDLER_Gui_Click> CLICK_TYPE_HANDLERS = new HashMap<>();
    public void register_click_type(String type, HANDLER_Gui_Click handler) {
        CLICK_TYPE_HANDLERS.put(type.toLowerCase(Locale.ROOT), handler);
    }

    public HANDLER_Gui_Click get_click_type_handler(String type) {
        return CLICK_TYPE_HANDLERS.get(type.toLowerCase(Locale.ROOT));
    }

    public interface HANDLER_Gui_Slot {
        boolean can_accept(Player player, GUI_Inventory g_inventory, int slot, ItemStack item);

        default void on_change(Player player, GUI_Inventory g_inventory, int slot, ItemStack item) {}
    }
    public final Map<String, HANDLER_Gui_Slot> SLOT_TYPE_HANDLERS = new HashMap<>();
    public final Set<String> KEEPING_SLOT_TYPES = new HashSet<>();

    public void register_slot_type(String type, HANDLER_Gui_Slot handler, boolean keeps_items) {
        String formatted = type.toLowerCase(Locale.ROOT);
        SLOT_TYPE_HANDLERS.put(formatted, handler);
        if (keeps_items) KEEPING_SLOT_TYPES.add(formatted);
        else KEEPING_SLOT_TYPES.remove(formatted);

        if (get_item_type_handler(formatted) != null) return;
        register_item_type(formatted, (player, group_id, page_id, data, extra_data, placed, slots_size, inventory, g_inventory, global_holder, item_holder) -> {
            int gui_index = placed - data.start_index;
            if (gui_index < 0 || gui_index >= data.slots.size()) return false;
            int slot = data.slots.get(gui_index);

            if (is_gui_item(inventory.getItem(slot))) inventory.setItem(slot, null);
            g_inventory.cache_item(slot, group_id, page_id, data, item_holder);
            return true;
        }, true);
    }
    public HANDLER_Gui_Slot get_slot_type_handler(String type) {
        return type == null ? null : SLOT_TYPE_HANDLERS.get(type.toLowerCase(Locale.ROOT));
    }

    public boolean has_slot_types(GUI_Inventory g_inventory) {
        return g_inventory.present_item_types.values().stream().anyMatch(type -> get_slot_type_handler(type) != null);
    }

    public boolean is_gui_item(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(NKEY.gui_item);
    }

    public boolean can_place(Player player, GUI_Inventory g_inventory, int slot, ItemStack item) {
        HANDLER_Gui_Slot handler = get_slot_type_handler(g_inventory.present_item_types.get(slot));
        if (handler == null || is_gui_item(g_inventory.getInventory().getItem(slot))) return false;
        return handler.can_accept(player, g_inventory, slot, item);
    }

    public void notify_change(Player player, GUI_Inventory g_inventory, int slot, ItemStack item) {
        HANDLER_Gui_Slot handler = get_slot_type_handler(g_inventory.present_item_types.get(slot));
        if (handler == null) return;
        try {
            handler.on_change(player, g_inventory, slot, item);
        } catch (Throwable t) {
            utils.error_message("<white>Error in GUI slot type at slot <yellow>" + slot, t);
        }
    }

    public void sync_slots(Player player, GUI_Inventory g_inventory) {
        m_storage.sync_gui(g_inventory);

        for (Map.Entry<Integer, String> entry : new ArrayList<>(g_inventory.present_item_types.entrySet())) {
            if (get_slot_type_handler(entry.getValue()) == null) continue;
            int slot = entry.getKey();

            ItemStack current = g_inventory.getInventory().getItem(slot);
            if (is_gui_item(current)) continue;
            if (current != null && current.getType().isAir()) current = null;
            if (Objects.equals(current, g_inventory.slot_snapshot.get(slot))) continue;

            g_inventory.slot_snapshot.put(slot, current == null ? null : current.clone());
            notify_change(player, g_inventory, slot, current);
        }
    }

    public void release_slots(Player player, GUI_Inventory g_inventory, String group_id) {
        for (Map.Entry<Integer, String> entry : new ArrayList<>(g_inventory.present_item_types.entrySet())) {
            if (get_slot_type_handler(entry.getValue()) == null) continue;
            if (KEEPING_SLOT_TYPES.contains(entry.getValue())) continue;
            int slot = entry.getKey();
            if (group_id != null && !group_id.equals(g_inventory.present_groups.get(slot))) continue;

            ItemStack item = g_inventory.getInventory().getItem(slot);
            if (item != null && !item.getType().isAir() && !is_gui_item(item)) {
                g_inventory.getInventory().setItem(slot, null);
                if (player.isDead()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), item);
                } else {
                    player.getInventory().addItem(item).values().forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
                }
                notify_change(player, g_inventory, slot, null);
            }

            g_inventory.slot_snapshot.remove(slot);
            if (group_id != null) g_inventory.present_item_types.remove(slot);
        }
    }

    public void release_all_slots() {
        open_guis.forEach((player, g_inventory) -> {
            if (player.getOpenInventory().getTopInventory().getHolder() == g_inventory) release_slots(player, g_inventory, null);
        });
    }

    public int move_into_slots(Player player, GUI_Inventory g_inventory, ItemStack item) {
        Inventory inventory = g_inventory.getInventory();
        int left = item.getAmount();

        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < inventory.getSize() && left > 0; slot++) {
                if (!can_place(player, g_inventory, slot, item)) continue;

                ItemStack current = inventory.getItem(slot);
                boolean empty = current == null || current.getType().isAir();
                if (pass == 0 && (empty || !current.isSimilar(item))) continue;
                if (pass == 1 && !empty) continue;

                int current_amount = empty ? 0 : current.getAmount();
                int added = Math.min(item.getMaxStackSize() - current_amount, left);
                if (added <= 0) continue;

                ItemStack result = item.clone();
                result.setAmount(current_amount + added);
                inventory.setItem(slot, result);
                left -= added;
            }
        }
        return left;
    }

    public ItemStack get_incoming_item(Player player, InventoryClickEvent event) {
        if (event.getClick() == ClickType.NUMBER_KEY) return player.getInventory().getItem(event.getHotbarButton());
        if (event.getClick() == ClickType.SWAP_OFFHAND) return player.getInventory().getItemInOffHand();
        return event.getCursor();
    }
}