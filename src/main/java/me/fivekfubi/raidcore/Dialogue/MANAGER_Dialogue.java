package me.fivekfubi.raidcore.Dialogue;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue_Button;
import me.fivekfubi.raidcore.Dialogue.Data.DATA_Dialogue_Input;
import me.fivekfubi.raidcore.Dialogue.Data.Dialogue_Hook_Context;
import me.fivekfubi.raidcore.EVENT_TYPE;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Input.MANAGER_Input;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.intellij.lang.annotations.Subst;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static me.fivekfubi.raidcore.GUI.MANAGER_GUI_loader.MAX_HISTORY;
import static me.fivekfubi.raidcore.RaidCore.*;

@SuppressWarnings("UnstableApiUsage")
public class MANAGER_Dialogue implements Listener {

    public final Map<UUID, Map<String, Object[]>> pending = new HashMap<>();

    public record Dialogue_Entry(String plugin_name, String path_string, HOLDER holder, Map<String, Object> prefill) {}

    public final Map<UUID, Dialogue_Entry> open_dialogues = new HashMap<>();
    public final Map<UUID, Deque<Dialogue_Entry>> dialogue_history = new HashMap<>();
    public final Set<UUID> going_back = new HashSet<>();

    public interface HANDLER_Dialogue_Dynamic {
        void handle(
                String plugin_name,
                Player player,
                String path_string,
                DATA_Dialogue_Button template,
                List<ActionButton> action_buttons,
                Map<String, Object[]> player_keys,
                HOLDER global_holder
        );
    }

    public final Map<String, HANDLER_Dialogue_Dynamic> DYNAMIC_HANDLERS = new HashMap<>();

    public void register_default() {
        register_dynamic("random-entries", (plugin_name, player, path_string, template, action_buttons, player_keys, global_holder) -> {
            int amount = java.util.concurrent.ThreadLocalRandom.current().nextInt(10, 51);
            for (int placed = 0; placed < amount; placed++) {
                HOLDER item_holder = new HOLDER(new HashMap<>(global_holder.get_data()));
                item_holder.set(NKEY.entry_name.getKey(), "Entry " + (placed + 1));

                DATA_Dialogue_Button button = template.copy(template.id + "_" + placed);

                action_buttons.add(build_action_button(plugin_name, path_string, button, player_keys, item_holder));
            }
        });

        register_dynamic("online-players", (plugin_name, player, path_string, template, action_buttons, player_keys, global_holder) -> {     int placed = 0;
            for (Player online : Bukkit.getOnlinePlayers()) {
                HOLDER item_holder = new HOLDER(new HashMap<>(global_holder.get_data()));
                item_holder.set(NKEY.entry_name.getKey(), online.getName());

                DATA_Dialogue_Button button = template.copy(template.id + "_" + placed);

                action_buttons.add(build_action_button(plugin_name, path_string, button, player_keys, item_holder));
                placed++;
            }
        });
    }

    private String[] cell(String id, String path, Object... replace){
        return new String[]{id, m_music.text(path + ".label", replace), m_music.text_or_null(path + ".tooltip", replace)};
    }

    private String[] row(String[] left, String[] right){
        return new String[]{left[0], left[1], left[2], right[0], right[1], right[2]};
    }

    public void register_dynamic(String type, HANDLER_Dialogue_Dynamic handler) {
        DYNAMIC_HANDLERS.put(type.toLowerCase(Locale.ROOT), handler);
    }

    public HANDLER_Dialogue_Dynamic get_dynamic_handler(String type) {
        if (type == null) return null;
        return DYNAMIC_HANDLERS.get(type.toLowerCase(Locale.ROOT));
    }

    public void open(String plugin_name, Player player, String path_string, HOLDER holder) {
        open(plugin_name, player, path_string, null, holder);
    }
    public void open(String plugin_name, Player player, String path_string, Map<String, Object> prefill, HOLDER holder) {
        DATA_Dialogue data = m_dialogue_loader.get_dialogue_data(plugin_name, path_string);
        if (data == null) {
            utils.error_message("<white>Failed to open dialogue: <yellow>" + path_string, null);
            return;
        }

        if (holder == null) holder = new HOLDER();
        holder.set(NKEY.player.getKey(), player);

        Dialogue_Hook_Context open_context = fire_hook(EVENT_TYPE.DIALOG_OPEN, player, plugin_name, data.path_string, null, null);
        if (open_context.cancelled) return;

        UUID uuid = player.getUniqueId();

        Dialogue_Entry previous = open_dialogues.get(uuid);
        boolean same = previous != null
                && previous.plugin_name().equals(plugin_name)
                && previous.path_string().equals(data.path_string);

        if (previous == null) {
            data.play_open_sound(player);
        } else if (!same) {
            data.play_switch_sound(player);

            if (!going_back.contains(uuid)) {
                Deque<Dialogue_Entry> history = dialogue_history.computeIfAbsent(uuid, k -> new ArrayDeque<>());
                if (history.size() >= MAX_HISTORY) history.pollLast();
                history.push(new Dialogue_Entry(
                        previous.plugin_name(),
                        previous.path_string(),
                        new HOLDER(new HashMap<>(previous.holder().get_data())),
                        previous.prefill()
                ));
            }
        }
        open_dialogues.put(uuid, new Dialogue_Entry(plugin_name, data.path_string, holder, prefill));

        Map<String, Object[]> player_keys = new HashMap<>();
        pending.put(uuid, player_keys);

        List<ActionButton> action_buttons = new ArrayList<>();
        for (DATA_Dialogue_Button btn : data.buttons) {
            ActionButton ab = build_action_button(plugin_name, data.path_string, btn, player_keys, holder);
            action_buttons.add(ab);
        }

        if (data.dynamic_buttons != null) {
            for (DATA_Dialogue_Button dyn : data.dynamic_buttons) {
                HANDLER_Dialogue_Dynamic handler = get_dynamic_handler(dyn.type);
                if (handler == null) continue;

                handler.handle(plugin_name, player, data.path_string, dyn, action_buttons, player_keys, holder);
            }
        }

        ActionButton exit_action_button = null;
        if (data.exit_button != null) {
            exit_action_button = build_action_button(plugin_name, data.path_string, data.exit_button, player_keys, holder);
        }

        DialogBase.Builder base_builder = DialogBase.builder(
                m_placeholder.replace_placeholders_component(data.title, holder)
        ).canCloseWithEscape(data.can_close_escape);

        if (data.external_title != null) {
            base_builder.externalTitle(m_placeholder.replace_placeholders_component(data.external_title, holder));
        }

        if (data.after_action != null) {
            DialogBase.DialogAfterAction after = switch (data.after_action) {
                case "none" -> DialogBase.DialogAfterAction.NONE;
                default     -> DialogBase.DialogAfterAction.CLOSE;
            };
            base_builder.afterAction(after);
            if (after == DialogBase.DialogAfterAction.NONE) base_builder.pause(false);
        }

        List<DialogBody> body_parts = new ArrayList<>();
        if (data.body != null) {
            for (String line : data.body) {
                body_parts.add(DialogBody.plainMessage(m_placeholder.replace_placeholders_component(line, holder)));
            }
        }
        if (data.body_item != null) {
            try {
                Material mat = Material.valueOf(data.body_item.toUpperCase());
                body_parts.add(DialogBody.item(new ItemStack(mat)).build());
            } catch (Exception ignored) {}
        }
        if (!body_parts.isEmpty()) base_builder.body(body_parts);

        if (data.inputs != null && !data.inputs.isEmpty()) {
            List<DialogInput> dialog_inputs = new ArrayList<>();
            for (DATA_Dialogue_Input inp : data.inputs) {
                DialogInput di = build_input(inp, prefill, holder);
                if (di != null) dialog_inputs.add(di);
            }
            if (!dialog_inputs.isEmpty()) base_builder.inputs(dialog_inputs);
        }

        DialogBase base = base_builder.build();

        DialogType dialog_type = switch (data.type) {
            case "notice" -> action_buttons.isEmpty()
                    ? DialogType.notice()
                    : DialogType.notice(action_buttons.get(0));
            case "confirmation" -> {
                ActionButton yes = !action_buttons.isEmpty()
                        ? action_buttons.get(0)
                        : ActionButton.builder(Component.text("OK")).build();
                ActionButton no = action_buttons.size() > 1
                        ? action_buttons.get(1)
                        : ActionButton.builder(Component.text("Cancel")).build();
                yield DialogType.confirmation(yes, no);
            }
            default -> action_buttons.isEmpty()
                    ? (exit_action_button != null ? DialogType.notice(exit_action_button) : DialogType.notice())
                    : DialogType.multiAction(action_buttons, exit_action_button, data.columns);
        };

        Dialog dialog = Dialog.create(factory ->
                factory.empty()
                        .base(base)
                        .type(dialog_type)
        );

        player.showDialog(dialog);
    }

    public ActionButton build_action_button(
            String plugin_name,
            String path_string,
            DATA_Dialogue_Button btn,
            Map<String, Object[]> player_keys,
            HOLDER holder
    ) {
        String map_key = build_key_string(plugin_name, path_string, btn.id);
        player_keys.put(map_key, new Object[]{ plugin_name, path_string, btn.id, holder, btn });

        Component label   = m_placeholder.replace_placeholders_component(btn.label, holder);
        if (btn.icon != null && !btn.icon.isBlank()) {
            try {
                String icon_path = m_placeholder.replace_placeholders_string(btn.icon, holder).trim();
                String atlas_string = null;

                int separator = icon_path.indexOf('|');
                if (separator != -1) {
                    atlas_string = icon_path.substring(0, separator).trim();
                    icon_path    = icon_path.substring(separator + 1).trim();
                }
                if (atlas_string == null) {
                    atlas_string = icon_path.contains("item/") ? "minecraft:items" : "minecraft:blocks";
                }

                Component icon_component = Component.object(
                        net.kyori.adventure.text.object.ObjectContents.sprite(Key.key(atlas_string), Key.key(icon_path))
                );
                label = icon_component.append(Component.space()).append(label);
            } catch (Exception e) {
                utils.error_message("<red>Invalid dialogue icon: " + btn.icon, e);
            }
        }
        Component tooltip = btn.tooltip != null
                ? m_placeholder.replace_placeholders_component(btn.tooltip, holder)
                : null;

        @Subst("plugin") String namespace = CORE.getName().toLowerCase();
        @Subst("plugin_path_button") String value = map_key.replace("/", "_");
        Key action_key = Key.key(namespace, value);

        ActionButton.Builder ab = ActionButton.builder(label)
                .width(btn.width)
                .action(DialogAction.customClick(action_key, null));
        if (tooltip != null) ab.tooltip(tooltip);
        return ab.build();
    }

    private DialogInput build_input(DATA_Dialogue_Input inp, Map<String, Object> prefill, HOLDER holder) {
        try {
            Component label = m_placeholder.replace_placeholders_component(inp.label, holder);
            Object override = prefill != null ? prefill.get(inp.key) : null;

            return switch (inp.type) {
                case "bool" -> {
                    boolean initial = override instanceof Boolean b ? b : false;
                    yield DialogInput.bool(inp.key, label).initial(initial).build();
                }
                case "single_option" -> {
                    if (inp.options == null || inp.options.isEmpty()) yield null;
                    String selected = override instanceof String s ? s : null;
                    List<SingleOptionDialogInput.OptionEntry> opts = new ArrayList<>();
                    for (String opt : inp.options) {
                        boolean is_selected = opt.equals(selected);
                        opts.add(SingleOptionDialogInput.OptionEntry.create(opt, m_placeholder.replace_placeholders_component(opt, holder), is_selected));
                    }
                    yield DialogInput.singleOption(inp.key, label, opts).build();
                }
                case "text" -> {
                    TextDialogInput.MultilineOptions ml = inp.multiline
                            ? TextDialogInput.MultilineOptions.create(inp.multiline_lines, inp.multiline_height)
                            : null;
                    String initial = override instanceof String s ? s : inp.text_initial;
                    yield DialogInput.text(
                            inp.key,
                            inp.width,
                            label,
                            inp.label_visible,
                            initial,
                            inp.max_length,
                            ml
                    );
                }
                case "number_range" -> {
                    float initial = override instanceof Number n ? n.floatValue() : inp.initial;
                    var builder = DialogInput.numberRange(inp.key, label, inp.min, inp.max)
                            .step(inp.step)
                            .initial(initial)
                            .width(inp.width);
                    if (inp.label_format != null) builder.labelFormat(inp.label_format);
                    yield builder.build();
                }
                default -> null;
            };
        } catch (Exception e) {
            utils.error_message("<red>Failed to build dialog input: " + inp.key, e);
            return null;
        }
    }

    public void close(Player player) {
        player.closeDialog();
        pending.remove(player.getUniqueId());
        clear_open(player);
    }

    private void clear_open(Player player) {
        UUID uuid = player.getUniqueId();
        Dialogue_Entry entry = open_dialogues.remove(uuid);
        dialogue_history.remove(uuid);
        going_back.remove(uuid);
        if (entry == null) return;

        fire_hook(EVENT_TYPE.DIALOG_CLOSE, player, entry.plugin_name(), entry.path_string(), null, null);

        DATA_Dialogue data = m_dialogue_loader.get_dialogue_data(entry.plugin_name(), entry.path_string());
        if (data != null) data.play_close_sound(player);
    }

    @EventHandler
    public void onDialogClick(PlayerCustomClickEvent event) {
        if (!(event.getCommonConnection() instanceof PlayerGameConnection conn)) return;
        Player player = conn.getPlayer();
        UUID uuid = player.getUniqueId();

        Map<String, Object[]> player_keys = pending.get(uuid);
        if (player_keys == null) return;

        Object[] entry = null;
        for (Map.Entry<String, Object[]> e : player_keys.entrySet()) {
            if (event.getIdentifier().value().equals(e.getKey().replace("/", "_"))) {
                entry = e.getValue();
                break;
            }
        }
        if (entry == null) return;

        String plugin_name = (String) entry[0];
        String path_string = (String) entry[1];
        String button_id   = (String) entry[2];
        HOLDER holder      = (HOLDER) entry[3];

        DATA_Dialogue data = m_dialogue_loader.get_dialogue_data(plugin_name, path_string);
        if (data == null) {
            pending.remove(uuid);
            return;
        }
        if (!"none".equals(data.after_action)) {
            pending.remove(uuid);

            Dialogue_Entry opened = open_dialogues.get(uuid);
            Bukkit.getScheduler().runTaskLater(CORE, () -> {
                if (open_dialogues.get(uuid) == opened) clear_open(player);
            }, 1L);
        }

        DialogResponseView response_view = event.getDialogResponseView();
        Map<String, Object> collected = new HashMap<>();

        if (response_view != null && data.inputs != null) {
            for (DATA_Dialogue_Input inp : data.inputs) {
                try {
                    switch (inp.type) {
                        case "bool"          -> collected.put(inp.key, response_view.getBoolean(inp.key));
                        case "text"          -> collected.put(inp.key, response_view.getText(inp.key));
                        case "single_option" -> collected.put(inp.key, response_view.getText(inp.key));
                        case "number_range"  -> collected.put(inp.key, response_view.getFloat(inp.key));
                    }
                } catch (Exception ignored) {}
            }
            collected.forEach((k, v) -> holder.set("input-" + k, v));
        }

        Map<String, Object> hook_data = new HashMap<>(collected);
        hook_data.put(MANAGER_Input.BUTTON_KEY, button_id);
        Dialogue_Hook_Context click_context = fire_hook(EVENT_TYPE.DIALOG_CLICK, player, plugin_name, path_string, event, hook_data);
        if (click_context.cancelled) return;

        if (m_input.pending_dialogues.get(uuid) == data) {
            if (MANAGER_Input.EXIT_BUTTON.equals(button_id)) {
                Dialogue_Entry opened_entry = open_dialogues.get(uuid);
                Map<String, Object> prefill = opened_entry != null ? opened_entry.prefill() : null;
                Map<String, Object> original = new HashMap<>();
                if (data.inputs != null) {
                    for (DATA_Dialogue_Input inp : data.inputs) {
                        Object override = prefill != null ? prefill.get(inp.key) : null;
                        switch (inp.type) {
                            case "bool"          -> original.put(inp.key, override instanceof Boolean b ? b : false);
                            case "text"          -> original.put(inp.key, override instanceof String s ? s : inp.text_initial);
                            case "single_option" -> { if (override instanceof String s) original.put(inp.key, s); }
                            case "number_range"  -> original.put(inp.key, override instanceof Number n ? n.floatValue() : inp.initial);
                        }
                    }
                }
                original.put(MANAGER_Input.BUTTON_KEY, button_id);
                m_input.submit(player, original);
            } else {
                Map<String, Object> submitted = new HashMap<>(collected);
                submitted.put(MANAGER_Input.BUTTON_KEY, button_id);
                m_input.submit(player, submitted);
            }
        }

        DATA_Dialogue_Button clicked = (DATA_Dialogue_Button) entry[4];
        if (clicked == null || clicked.action_data == null) return;

        handle_actions(plugin_name, player, EVENT_TYPE.DIALOG_CLICK, clicked.action_data, Set.of(EVENT_TYPE.LEFT_CLICK), holder);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pending.remove(uuid);
        open_dialogues.remove(uuid);
        dialogue_history.remove(uuid);
        going_back.remove(uuid);
    }

    public void back_dialogue(Player player) {
        if (player == null) return;

        UUID uuid = player.getUniqueId();
        Deque<Dialogue_Entry> history = dialogue_history.get(uuid);
        if (history == null || history.isEmpty()) return;

        Dialogue_Entry previous = history.poll();

        going_back.add(uuid);
        try {
            open(previous.plugin_name(), player, previous.path_string(), previous.prefill(), previous.holder());
        } finally {
            going_back.remove(uuid);
        }
    }

    public interface HANDLER_Dialogue_Hook {
        void handle(Dialogue_Hook_Context context);
    }

    public final Map<String, Map<String, List<HANDLER_Dialogue_Hook>>> DIALOGUE_HOOKS = new ConcurrentHashMap<>();

    public void register_hook(String plugin_name, String hook, HANDLER_Dialogue_Hook handler) {
        DIALOGUE_HOOKS.computeIfAbsent(hook.toLowerCase(Locale.ROOT), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(plugin_name, k -> new CopyOnWriteArrayList<>())
                .add(handler);
    }

    public void unregister_hooks(String plugin_name) {
        for (Map<String, List<HANDLER_Dialogue_Hook>> by_plugin : DIALOGUE_HOOKS.values()) {
            by_plugin.remove(plugin_name);
        }
    }

    public Dialogue_Hook_Context fire_hook(String hook, Player player, String plugin_name, String path_string, Event event, Map<String, Object> data) {
        Dialogue_Hook_Context context = new Dialogue_Hook_Context(hook, player, plugin_name, path_string, event, data == null ? new HashMap<>() : data);
        Map<String, List<HANDLER_Dialogue_Hook>> by_plugin = DIALOGUE_HOOKS.get(hook.toLowerCase(Locale.ROOT));
        if (by_plugin == null) return context;

        for (Map.Entry<String, List<HANDLER_Dialogue_Hook>> entry : by_plugin.entrySet()) {
            JavaPlugin plugin = CORE.registered_plugins.get(entry.getKey());
            if (plugin == null || !plugin.isEnabled()) {
                by_plugin.remove(entry.getKey());
                continue;
            }
            for (HANDLER_Dialogue_Hook handler : entry.getValue()) {
                try {
                    handler.handle(context);
                } catch (Throwable t) {
                    utils.error_message("<white>Error in dialogue hook <yellow>`" + hook + "`<white> from plugin <yellow>`" + entry.getKey() + "`<red>> " + t, t);
                }
            }
        }
        return context;
    }

    public void handle_actions(String plugin_name, Player player, String event_type, DATA_Action button_actions, Set<String> actions, HOLDER dialogue_holder){
        if (player == null) return;
        if (button_actions == null) return;

        Map<String, List<DATA_Action_State>> action_events = button_actions.action_event;
        if (action_events == null || action_events.isEmpty()) return;

        UUID player_uuid = player.getUniqueId();

        for (String action_string : actions) {
            if (!action_events.containsKey(action_string)) continue;

            for (DATA_Action_State state : action_events.get(action_string)){

                int slot = player.getInventory().getHeldItemSlot();
                String slot_name = t_inventory.get_slot_name(slot);
                HOLDER holder = new HOLDER(Map.of(
                        NKEY.item_slot.getKey(), String.valueOf(slot),
                        NKEY.item_slot_category.getKey(), slot_name,
                        NKEY.player.getKey(), player
                ));
                if (dialogue_holder != null) {
                    for (Map.Entry<String, Object> entry : dialogue_holder.get_data().entrySet()) {
                        holder.set(entry.getKey(), entry.getValue());
                    }
                }

                DATA_Action_Condition resolved = utils.resolve_condition(state.conditions, holder);
                if (resolved == null) continue;

                boolean on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, resolved);
                if (on_cooldown) {
                    DATA_Action_Condition cooldown_branch = resolved.cooldown_branch;
                    if (cooldown_branch == null) continue;

                    boolean cd_on_cooldown = m_cooldown.on_cooldown(plugin_name, player_uuid, cooldown_branch);
                    if (cd_on_cooldown) continue;
                    m_cooldown.add_cooldown(plugin_name, player_uuid, cooldown_branch, cooldown_branch.cooldown);

                    m_executable.execute(plugin_name, player, cooldown_branch.self_use, event_type, null, null, cooldown_branch.then, holder);
                    continue;
                }
                if (!m_transaction.charge(plugin_name, player, state.transaction, holder)) continue;
                m_cooldown.add_cooldown(plugin_name, player_uuid, resolved, resolved.cooldown);

                m_executable.execute(plugin_name, player, resolved.self_use, event_type, null, null, resolved.then, holder);
            }
        }
    }

    private String build_key_string(String plugin_name, String path_string, String button_id) {
        return (plugin_name + "/" + path_string + "/" + button_id).toLowerCase(Locale.ROOT);
    }
}