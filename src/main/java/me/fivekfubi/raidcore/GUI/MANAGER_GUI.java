package me.fivekfubi.raidcore.GUI;

import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.GUI.Data.*;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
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
                }
        );

        register_item_type("protection-members",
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
                    // String protectionId = global_holder.get("protection_data") != null
                    //         ? ((ProtectionData) globalHolder.get("protection_data")).get_id()
                    //         : null;

                    // List<DATA_Member> members = Records.member.getAllFromProtectionId(protectionId);

                    // // Determine outsiders (online players not in members)
                    // Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
                    // List<Player> outsiders = new ArrayList<>();
                    // List<String> memberUuids = new ArrayList<>();
                    // for (DATA_Member memberData : members) {
                    //     memberUuids.add(memberData.get_player_uuid());
                    // }
                    // for (Player onlinePlayer : onlinePlayers) {
                    //     if (!memberUuids.contains(onlinePlayer.getUniqueId().toString())) {
                    //         outsiders.add(onlinePlayer);
                    //     }
                    // }

                    // // If there are no more outsiders for this slot, fallback to default
                    // if (placed >= outsiders.size()) {
                    //     return false;
                    // }

                    // Player outsider = outsiders.get(placed);
                    // String outsiderName = outsider.getName();
                    // String outsiderUuid = outsider.getUniqueId().toString();
                    // DATA_Member outsiderMemberData = Records.member.getFromProtection(outsiderUuid, (ProtectionData) globalHolder.get("protection_data"));

                    // // Store metadata
                    // item_holder.set(HKEY_TARGET_NAME, outsiderName);
                    // item_holder.set(HKEY_TARGET_UUID, outsiderUuid);
                    // item_holder.set(HKEY_TARGET_MEMBER_DATA, outsiderMemberData);

                    // global_holder.set(HKEY_TARGET_NAME, outsiderName);
                    // global_holder.set(HKEY_TARGET_UUID, outsiderUuid);
                    // global_holder.set(HKEY_TARGET_MEMBER_DATA, outsiderMemberData);

                    // // Get variation for rendering
                    // Map<String, GUI_Item> variations = data.variations;
                    // GUI_Item variation = variations.get("player-item");
                    // if (variation == null) {
                    //     return false;
                    // }

                    // ItemStack to_place = variation.item.clone();
                    // ItemMeta meta = to_place.getItemMeta();
                    // to_place = Records.utils.getHeadUUID(UUID.fromString(outsiderUuid), meta, null);

                    // int variationModelData = variation.model_data;
                    // int variationAmount = variation.amount;
                    // if (variation.gradual_model_data) variationModelData += placed;
                    // if (variation.gradual_amount) variationAmount += placed;

                    // // Update item meta
                    // to_place = Records.item.updateItemMeta(
                    //         to_place,
                    //         variationModelData,
                    //         variationAmount,
                    //         variation.name,
                    //         variation.lore,
                    //         global_holder
                    // );

                    // // Place item in GUI
                    // int slot = data.slots.get(placed);
                    // inventory.setItem(slot, to_place);
                    // g_inventory.cache_item(slot, group_id, page_id, variation, item_holder);

                    // return true; // tell GUI system we handled this item
                    return false;
                }
        );
        register_click_type("protection-members", (
                player,
                g_inventory,
                global_holder,
                container_data,
                clicked_slot
        ) -> {
            // String file_path = (String) container_data.get(FILE_PATH);
            // DATA_Member member = Records.member.getFromFile(file_path);
            // if (member != null) {
            //     item_holder.set(HKEY_TARGET_MEMBER_DATA, member);
            // }

        });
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

                        for (String group_id : groups.keySet()){
                            GUI_Group g_group = groups.get(group_id);
                            GUI_Group_settings group_settings = g_group.group_settings;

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

                                ItemStack original = data.item;
                                int amount = data.amount;
                                int model_data = data.model_data;
                                String name = data.name;
                                List<String> lore = data.lore;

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
                                            if (!"storage".equals(item_type)) {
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
        if (!g_inventory.present_item_types.containsValue("storage")) return;
        if (m_storage.touches_storage(event, g_inventory)
                && !m_storage.allow(event.getWhoClicked().getUniqueId(), g_inventory)) {
            event.setCancelled(true);
            return;
        }
        Bukkit.getScheduler().runTaskLater(CORE, () -> m_storage.sync_gui(g_inventory), 1L);
    }

    @EventHandler
    public void onGUIClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory inventory = event.getInventory();
        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof GUI_Inventory g_inventory)) return;

        fire_hook("gui-close", player, g_inventory, event, null);

        m_storage.sync_gui(g_inventory);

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

                if (g_inventory.present_item_types.containsValue("storage")) {
                    Bukkit.getScheduler().runTaskLater(CORE, () -> m_storage.sync_gui(g_inventory), 1L);
                }

                Inventory clicked_inventory = event.getClickedInventory();

                if (clicked_inventory == top_inventory){
                    boolean slot_is_storage = "storage".equals(g_inventory.present_item_types.get(clicked_slot));
                    boolean has_gui_item = container_data.containsKey(NKEY.gui_item);
                    if (slot_is_storage && !has_gui_item) {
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

    public void register_item_type(String type, HANDLER_Gui handler) {
        String formatted = type.toLowerCase(Locale.ROOT);
        ITEM_TYPE_HANDLERS.put(formatted, handler);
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
}