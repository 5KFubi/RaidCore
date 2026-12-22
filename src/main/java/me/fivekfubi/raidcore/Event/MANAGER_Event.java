package me.fivekfubi.raidcore.Event;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import me.fivekfubi.raidcore.Ability.Data.DATA_Ability;
import me.fivekfubi.raidcore.GUI.Data.GUI_Inventory;
import me.fivekfubi.raidcore.Holder.HOLDER;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_Condition;
import me.fivekfubi.raidcore.Item.Data.Action.DATA_Action_State;
import me.fivekfubi.raidcore.Item.Data.DATA_Item;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.*;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

import static me.fivekfubi.raidcore.EVENT_TYPE.*;
import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Event implements Listener {

    public final Set<UUID> gui_drop_events = new HashSet<>();
    public final Map<UUID, Integer> last_drop_tick = new HashMap<>();

    public boolean sneaking(Entity entity) {
        return entity instanceof Player p ? p.isSneaking() : entity.getPose() == Pose.SNEAKING;
    }
    public boolean sprinting(Entity entity) {
        return entity instanceof Player p && p.isSprinting();
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event){
        Player player = event.getPlayer();
        last_drop_tick.put(player.getUniqueId(), Bukkit.getCurrentTick());

        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_targets.add(event.getItemDrop());

        event_actions.add(DROP_ITEM);
        if (sneak) event_actions.add(SNEAK_DROP_ITEM);
        if (sprint) event_actions.add(SPRINT_DROP_ITEM);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled(), event.getItemDrop().getItemStack()));
    }

    @EventHandler
    public void onPickupItem(EntityPickupItemEvent event) {
        LivingEntity entity = event.getEntity();
        boolean sneak = sneaking(entity);
        boolean sprint = sprinting(entity);

        Set<String> event_actions = new HashSet<>();

        event_actions.add(PICKUP_ITEM);
        if (sneak){
            event_actions.add(SNEAK_PICKUP_ITEM);
        }
        if (sprint){
            event_actions.add(SPRINT_PICKUP_ITEM);
        }

        event.setCancelled(handle_actions(entity, event.getEventName(), event_actions, null, null, event, event.isCancelled()));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event){
        Player player = event.getPlayer();
        UUID player_uuid = player.getUniqueId();

        if (gui_drop_events.remove(player_uuid)){
            return;
        }

        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        // [PHANTOM-DROP GUARD] ---------------------------------------------------------------
        // dropping an item while not aiming at a block makes the client send an arm-swing packet
        // the server also reads it as a LEFT_CLICK_AIR/RIGHT_CLICK_AIR interact for some ungodly reason
        // (unfixed vanilla/CraftBukkit garbage, see SPIGOT-5974). no synchronous check can
        // tell them apart, so we resume to voodoo and hold _AIR actions for 1 tick and re-check drop_events after
        // This is the stupidest thing ever and I'm never touching it again
        //   (and no, using event priority does NOT work because of course it doesn't)
        if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR){
            int interact_tick = Bukkit.getCurrentTick();
            Integer drop_tick = last_drop_tick.get(player_uuid);
            if (drop_tick != null && drop_tick == interact_tick) return;

            Bukkit.getScheduler().runTask(CORE, () -> on_interact_delayed(event, player, player_uuid, sneak, sprint, interact_tick));
            return;
        }

        switch (event.getAction()){
            case LEFT_CLICK_BLOCK -> {
                event_actions.add(LEFT_CLICK);
                event_actions.add(LEFT_CLICK_BLOCK);
                if (sneak){
                    event_actions.add(SNEAK_LEFT_CLICK);
                    event_actions.add(SNEAK_LEFT_CLICK_BLOCK);
                }
                if (sprint){
                    event_actions.add(SPRINT_LEFT_CLICK);
                    event_actions.add(SPRINT_LEFT_CLICK_BLOCK);
                }
            }
            case RIGHT_CLICK_BLOCK -> {
                event_actions.add(RIGHT_CLICK);
                event_actions.add(RIGHT_CLICK_BLOCK);
                if (sneak){
                    event_actions.add(SNEAK_RIGHT_CLICK);
                    event_actions.add(SNEAK_RIGHT_CLICK_BLOCK);
                }
                if (sprint){
                    event_actions.add(SPRINT_RIGHT_CLICK);
                    event_actions.add(SPRINT_RIGHT_CLICK_BLOCK);
                }
            }
            case PHYSICAL -> {
                Block clicked = event.getClickedBlock();
                if (clicked == null) break;

                Material type = clicked.getType();
                if (Tag.PRESSURE_PLATES.isTagged(type)) {
                    event_actions.add(STEP_PRESSURE_PLATE);
                    if (sneak) event_actions.add(SNEAK_STEP_PRESSURE_PLATE);
                    if (sprint) event_actions.add(SPRINT_STEP_PRESSURE_PLATE);
                } else if (type == Material.TRIPWIRE) {
                    event_actions.add(STEP_TRIPWIRE);
                    if (sneak) event_actions.add(SNEAK_STEP_TRIPWIRE);
                    if (sprint) event_actions.add(SPRINT_STEP_TRIPWIRE);
                } else if (type == Material.FARMLAND) {
                    event_actions.add(TRAMPLE_FARMLAND);
                } else {
                    event_actions.add(PHYSICAL);
                }
            }
            default -> {
                // todo: later
            }
        }

        if (event.getClickedBlock() != null) event_blocks.add(event.getClickedBlock());

        boolean interact_cancelled = handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.useItemInHand() == Event.Result.DENY);
        if (interact_cancelled) event.setCancelled(true);
    }

    public void on_interact_delayed(PlayerInteractEvent event, Player player, UUID player_uuid, boolean sneak, boolean sprint, int interact_tick){
        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        Integer drop_tick = last_drop_tick.get(player_uuid);
        if (drop_tick != null && drop_tick == interact_tick) return;

        if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_AIR){
            event_actions.add(LEFT_CLICK);
            event_actions.add(LEFT_CLICK_AIR);
            if (sneak){
                event_actions.add(SNEAK_LEFT_CLICK);
                event_actions.add(SNEAK_LEFT_CLICK_AIR);
            }
            if (sprint){
                event_actions.add(SPRINT_LEFT_CLICK);
                event_actions.add(SPRINT_LEFT_CLICK_AIR);
            }
        } else {
            event_actions.add(RIGHT_CLICK);
            event_actions.add(RIGHT_CLICK_AIR);
            if (sneak){
                event_actions.add(SNEAK_RIGHT_CLICK);
                event_actions.add(SNEAK_RIGHT_CLICK_AIR);
            }
            if (sprint){
                event_actions.add(SPRINT_RIGHT_CLICK);
                event_actions.add(SPRINT_RIGHT_CLICK_AIR);
            }
        }

        handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.useItemInHand() == Event.Result.DENY);
    }
    // precision use
    //@EventHandler
    //public void onInteractAtEntity(PlayerInteractAtEntityEvent event){
    //    Player player = event.getPlayer();
    //    UUID player_uuid = player.getUniqueId();

    //    Set<String> event_actions = new HashSet<>();
    //    event.setCancelled(handle_actions(player, event.getEventName(), event_actions));
    //}
    @EventHandler
    public void onHologramAttack(PrePlayerAttackEntityEvent event){
        Entity target = event.getAttacked();
        if (!m_hologram.is_hitbox(target)) return;

        event.setCancelled(true);
        m_hologram.handle_click(event.getPlayer(), target, true);
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event){
        Player player = event.getPlayer();
        Entity target = event.getRightClicked();
        if (m_hologram.is_hitbox(target)){
            event.setCancelled(true);
            if (event.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) m_hologram.handle_click(player, target, false);
            return;
        }
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_targets.add(target);

        event_actions.add(RIGHT_CLICK);
        event_actions.add(RIGHT_CLICK_ENTITY);
        if (sneak){
            event_actions.add(SNEAK_RIGHT_CLICK);
            event_actions.add(SNEAK_RIGHT_CLICK_ENTITY);
        }
        if (sprint){
            event_actions.add(SPRINT_RIGHT_CLICK);
            event_actions.add(SPRINT_RIGHT_CLICK_ENTITY);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event){
        Player player = event.getPlayer();
        Entity target = event.getRightClicked();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_targets.add(target);

        event_actions.add(ARMOR_STAND_MANIPULATE);
        if (sneak){
            event_actions.add(SNEAK_ARMOR_STAND_MANIPULATE);
        }
        if (sprint){
            event_actions.add(SPRINT_ARMOR_STAND_MANIPULATE);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof LivingEntity player)) return;
        boolean sneak = sneaking(player);
        boolean sprint = sprinting(player);

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(PROJECTILE_LAUNCH);
        if (sneak){
            event_actions.add(SNEAK_PROJECTILE_LAUNCH);
        }
        if (sprint){
            event_actions.add(SPRINT_PROJECTILE_LAUNCH);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity().getShooter() instanceof LivingEntity player)) return;
        //boolean sneak = player.isSneaking();
        //boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(PROJECTILE_HIT);

        Entity hit_entity = event.getHitEntity();
        Block hit_block = event.getHitBlock();

        if (hit_entity != null) {
            event_targets.add(hit_entity);
            event_actions.add(PROJECTILE_HIT_ENTITY);
        }
        if (hit_block != null) {
            event_blocks.add(hit_block);
            event_actions.add(PROJECTILE_HIT_BLOCK);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity player = event.getEntity().getKiller();
        if (player == null && event.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent last) {
            Entity damager = last.getDamager();
            if (damager instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter) damager = shooter;
            if (damager instanceof LivingEntity living) player = living;
        }
        if (player == null) return;

        Entity target = event.getEntity();
        boolean sneak = sneaking(player);
        boolean sprint = sprinting(player);

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_targets.add(target);

        event_actions.add(KILL_ENTITY);
        if (sneak) {
            event_actions.add(SNEAK_KILL_ENTITY);
        }
        if (sprint) {
            event_actions.add(SPRINT_KILL_ENTITY);
        }

        handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled());
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        boolean sneak, sprint;

        if (event instanceof EntityDamageByEntityEvent edbe && !m_stat.is_action_damage(event.getEntity())) {
            Set<String> event_actions = new HashSet<>();
            Set<Entity> event_targets = new HashSet<>();

            if (edbe.getDamager() instanceof LivingEntity player) {
                sneak = sneaking(player);
                sprint = sprinting(player);
                event_targets.add(edbe.getEntity());

                event_actions.add(LEFT_CLICK);
                event_actions.add(LEFT_CLICK_ENTITY);
                event_actions.add(DEAL_DAMAGE);
                if (sneak) {
                    event_actions.add(SNEAK_LEFT_CLICK);
                    event_actions.add(SNEAK_LEFT_CLICK_ENTITY);
                    event_actions.add(SNEAK_DEAL_DAMAGE);
                }
                if (sprint) {
                    event_actions.add(SPRINT_LEFT_CLICK);
                    event_actions.add(SPRINT_LEFT_CLICK_ENTITY);
                    event_actions.add(SPRINT_DEAL_DAMAGE);
                }

                edbe.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, null, event, event.isCancelled()));
            }
            else if (edbe.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity player) {
                sneak = sneaking(player);
                sprint = sprinting(player);
                event_targets.add(edbe.getEntity());

                event_actions.add(PROJECTILE_DAMAGE_ENTITY);
                event_actions.add(DEAL_DAMAGE);
                if (sneak) {
                    event_actions.add(SNEAK_PROJECTILE_DAMAGE_ENTITY);
                    event_actions.add(SNEAK_DEAL_DAMAGE);
                }
                if (sprint) {
                    event_actions.add(SPRINT_PROJECTILE_DAMAGE_ENTITY);
                    event_actions.add(SPRINT_DEAL_DAMAGE);
                }

                edbe.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, null, event, event.isCancelled()));
            }
        }

        if (!(event.getEntity() instanceof LivingEntity player)) return;
        sneak = sneaking(player);
        sprint = sprinting(player);

        Set<String> victim_actions = new HashSet<>();
        Set<Entity> victim_targets = new HashSet<>();

        if (event instanceof EntityDamageByEntityEvent victim_event) {
            Entity attacker = victim_event.getDamager();
            if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
                attacker = shooter;
            }
            victim_targets.add(attacker);
        }

        victim_actions.add(TAKE_DAMAGE);
        if (event.getFinalDamage() >= player.getHealth() && !(player instanceof Player stat_player && m_stat.has_stats(stat_player))){
            victim_actions.add(DEATH);
        }
        if (sneak){
            victim_actions.add(SNEAK_TAKE_DAMAGE);
        }
        if (sprint){
            victim_actions.add(SPRINT_TAKE_DAMAGE);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), victim_actions, victim_targets.isEmpty() ? null : victim_targets, null, event, event.isCancelled()));
    }

    @EventHandler
    public void onSwapOffhand(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        event_actions.add(SWAP_OFFHAND);
        if (sneak) {
            event_actions.add(SNEAK_SWAP_OFFHAND);
        }
        if (sprint) {
            event_actions.add(SPRINT_SWAP_OFFHAND);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event, event.isCancelled()));
    }

    @EventHandler
    public void onBlockDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(block);

        event_actions.add(LEFT_CLICK);
        event_actions.add(LEFT_CLICK_BLOCK);
        if (sneak){
            event_actions.add(SNEAK_LEFT_CLICK);
            event_actions.add(SNEAK_LEFT_CLICK_BLOCK);
        }
        if (sprint){
            event_actions.add(SPRINT_LEFT_CLICK);
            event_actions.add(SPRINT_LEFT_CLICK_BLOCK);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(block);

        event_actions.add(LEFT_CLICK);
        event_actions.add(LEFT_CLICK_BLOCK);
        event_actions.add(BLOCK_BREAK);
        if (sneak){
            event_actions.add(SNEAK_LEFT_CLICK);
            event_actions.add(SNEAK_LEFT_CLICK_BLOCK);
            event_actions.add(SNEAK_BLOCK_BREAK);
        }
        if (sprint){
            event_actions.add(SPRINT_LEFT_CLICK);
            event_actions.add(SPRINT_LEFT_CLICK_BLOCK);
            event_actions.add(SPRINT_BLOCK_BREAK);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onEntityRemove(EntityRemoveEvent event) {
        if (event.getEntity() instanceof Player) return;
        m_cooldown.clear_cooldowns(event.getEntity().getUniqueId());
    }

    public final Map<UUID, double[]> move_last_position = new HashMap<>(); // x, y, z
    public final Map<UUID, float[]> move_last_look = new HashMap<>();      // yaw, pitch

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        if (!has_move_interest(player)) {
            move_last_position.remove(uuid);
            move_last_look.remove(uuid);
            return;
        }
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Location from = event.getFrom();
        Location to = event.getTo();

        double[] last_pos = move_last_position.getOrDefault(uuid, new double[]{from.getX(), from.getY(), from.getZ()});
        float[] last_look_dir = move_last_look.getOrDefault(uuid, new float[]{from.getYaw(), from.getPitch()});

        boolean moved = last_pos[0] != to.getX() || last_pos[1] != to.getY() || last_pos[2] != to.getZ();
        boolean looked = last_look_dir[0] != to.getYaw() || last_look_dir[1] != to.getPitch();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        if (moved) {
            event_actions.add(WALK);
            if (sneak) event_actions.add(SNEAK_WALK);
            if (sprint) event_actions.add(SPRINT_WALK);
        }

        if (looked) {
            event_actions.add(LOOK);
            if (sneak) event_actions.add(SNEAK_LOOK);
            if (sprint) event_actions.add(SPRINT_LOOK);
        }

        if (event_actions.isEmpty()) return;

        boolean cancelled = handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled());
        event.setCancelled(cancelled);

        if (!cancelled) {
            move_last_position.put(uuid, new double[]{to.getX(), to.getY(), to.getZ()});
            move_last_look.put(uuid, new float[]{to.getYaw(), to.getPitch()});
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        move_last_position.remove(uuid);
        move_last_look.remove(uuid);
        last_drop_tick.remove(uuid);
        m_message.clear_player(uuid);
        m_ability.clear_player(uuid);
        m_hologram.remove_owner(uuid);

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(QUIT);

        handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, false);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(JOIN);

        handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, false);
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(RESPAWN);

        handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, false);
    }

    @EventHandler
    public void onPortalEnter(EntityPortalEnterEvent event) {
        if (!(event.getEntity() instanceof LivingEntity player)) return;

        boolean sneak = sneaking(player);
        boolean sprint = sprinting(player);

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        Block portal = event.getLocation().getBlock();
        event_blocks.add(portal);

        event_actions.add(PORTAL_ENTER);
        if (sneak) event_actions.add(SNEAK_PORTAL_ENTER);
        if (sprint) event_actions.add(SPRINT_PORTAL_ENTER);
        switch (portal.getType()) {
            case NETHER_PORTAL -> {
                event_actions.add(NETHER_PORTAL_ENTER);
                if (sneak) event_actions.add(SNEAK_NETHER_PORTAL_ENTER);
                if (sprint) event_actions.add(SPRINT_NETHER_PORTAL_ENTER);
            }
            case END_PORTAL -> {
                event_actions.add(END_PORTAL_ENTER);
                if (sneak) event_actions.add(SNEAK_END_PORTAL_ENTER);
                if (sprint) event_actions.add(SPRINT_END_PORTAL_ENTER);
            }
            case END_GATEWAY -> {
                event_actions.add(END_GATEWAY_ENTER);
                if (sneak) event_actions.add(SNEAK_END_GATEWAY_ENTER);
                if (sprint) event_actions.add(SPRINT_END_GATEWAY_ENTER);
            }
            default -> {
            }
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onPortalLeave(PlayerPortalEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        event_actions.add(PORTAL_LEAVE);
        if (sneak) event_actions.add(SNEAK_PORTAL_LEAVE);
        if (sprint) event_actions.add(SPRINT_PORTAL_LEAVE);
        switch (event.getCause()) {
            case NETHER_PORTAL -> {
                event_actions.add(NETHER_PORTAL_LEAVE);
                if (sneak) event_actions.add(SNEAK_NETHER_PORTAL_LEAVE);
                if (sprint) event_actions.add(SPRINT_NETHER_PORTAL_LEAVE);
            }
            case END_PORTAL -> {
                event_actions.add(END_PORTAL_LEAVE);
                if (sneak) event_actions.add(SNEAK_END_PORTAL_LEAVE);
                if (sprint) event_actions.add(SPRINT_END_PORTAL_LEAVE);
            }
            case END_GATEWAY -> {
                event_actions.add(END_GATEWAY_LEAVE);
                if (sneak) event_actions.add(SNEAK_END_GATEWAY_LEAVE);
                if (sprint) event_actions.add(SPRINT_END_GATEWAY_LEAVE);
            }
            default -> {
            }
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlockPlaced();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(block);

        event_actions.add(RIGHT_CLICK);
        event_actions.add(RIGHT_CLICK_BLOCK);
        event_actions.add(BLOCK_PLACE);
        if (sneak) {
            event_actions.add(SNEAK_RIGHT_CLICK);
            event_actions.add(SNEAK_RIGHT_CLICK_BLOCK);
            event_actions.add(SNEAK_BLOCK_PLACE);
        }
        if (sprint) {
            event_actions.add(SPRINT_RIGHT_CLICK);
            event_actions.add(SPRINT_RIGHT_CLICK_BLOCK);
            event_actions.add(SPRINT_BLOCK_PLACE);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onPlayerJump(PlayerJumpEvent event) {
        Player player = event.getPlayer();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(JUMP);
        if (sneak){
            event_actions.add(SNEAK_JUMP);
        }
        if (sprint){
            event_actions.add(SPRINT_JUMP);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        boolean sneak = event.isSneaking();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(SNEAK);
        if (sneak){
            event_actions.add(SNEAK_TOGGLE_ON);
        }else{
            event_actions.add(SNEAK_TOGGLE_OFF);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onToggleSprint(PlayerToggleSprintEvent event) {
        Player player = event.getPlayer();
        boolean sprint = event.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(SPRINT);
        if (sprint){
            event_actions.add(SPRINT_TOGGLE_ON);
        }else{
            event_actions.add(SPRINT_TOGGLE_OFF);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        switch (event.getState()){
            case FISHING -> event_actions.add(FISH_CAST);
            case BITE -> event_actions.add(FISH_BITE);
            case CAUGHT_FISH -> {
                event_actions.add(FISH_CATCH);
                if (event.getCaught() != null) event_targets.add(event.getCaught());
            }
            case CAUGHT_ENTITY -> {
                event_actions.add(FISH_CATCH_ENTITY);
                if (event.getCaught() != null) event_targets.add(event.getCaught());
            }
            case REEL_IN -> event_actions.add(FISH_REEL_IN);
            case FAILED_ATTEMPT -> event_actions.add(FISH_FAIL);
            case IN_GROUND -> event_actions.add(FISH_GROUND);
            default -> {
                // todo: later
            }
        }

        if (event_actions.isEmpty()) return;

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (!(event.getEntity() instanceof LivingEntity player)) return;
        boolean glide = event.isGliding();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(GLIDE);
        if (glide){
            event_actions.add(GLIDE_TOGGLE_ON);
        }else{
            event_actions.add(GLIDE_TOGGLE_OFF);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onElytraBoost(PlayerElytraBoostEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(ELYTRA_BOOST);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onItemDamage(PlayerItemDamageEvent event) {
        Player player = event.getPlayer();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(ITEM_DAMAGE);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled(), event.getItem()));
    }

    @EventHandler
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(FOOD_LEVEL_CHANGE);
        if (event.getFoodLevel() > player.getFoodLevel()){
            event_actions.add(FOOD_LEVEL_INCREASE);
        }else if (event.getFoodLevel() < player.getFoodLevel()){
            event_actions.add(FOOD_LEVEL_DECREASE);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onConsumeItem(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        boolean sneak = player.isSneaking();
        boolean sprint = player.isSprinting();

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_actions.add(CONSUME_ITEM);
        if (sneak){
            event_actions.add(SNEAK_CONSUME_ITEM);
        }
        if (sprint){
            event_actions.add(SPRINT_CONSUME_ITEM);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled(), event.getItem()));
    }

    @EventHandler
    public void onPotionSplash(PotionSplashEvent event) {
        if (!(event.getEntity().getShooter() instanceof LivingEntity player)) return;
        boolean sneak = sneaking(player);
        boolean sprint = sprinting(player);

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_targets.addAll(event.getAffectedEntities());

        event_actions.add(POTION_SPLASH);
        if (sneak){
            event_actions.add(SNEAK_POTION_SPLASH);
        }
        if (sprint){
            event_actions.add(SPRINT_POTION_SPLASH);
        }

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onBrewInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory() instanceof BrewerInventory brewer)) return;
        Location loc = brewer.getLocation();
        if (loc == null) return;

        Bukkit.getScheduler().runTask(CORE, () -> {
            if (!(loc.getBlock().getState() instanceof BrewingStand stand)) return;
            stand.getPersistentDataContainer().set(new NamespacedKey(CORE, "brew_owner"), PersistentDataType.STRING, player.getUniqueId().toString());
            stand.update();
        });
    }

    @EventHandler
    public void onBrewInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory() instanceof BrewerInventory brewer)) return;
        Location loc = brewer.getLocation();
        if (loc == null) return;

        Bukkit.getScheduler().runTask(CORE, () -> {
            if (!(loc.getBlock().getState() instanceof BrewingStand stand)) return;
            stand.getPersistentDataContainer().set(new NamespacedKey(CORE, "brew_owner"), PersistentDataType.STRING, player.getUniqueId().toString());
            stand.update();
        });
    }

    @EventHandler
    public void onBrew(BrewEvent event) {
        if (!(event.getBlock().getState() instanceof BrewingStand stand)) return;

        String owner = stand.getPersistentDataContainer().get(new NamespacedKey(CORE, "brew_owner"), PersistentDataType.STRING);
        if (owner == null) return;

        Player player = Bukkit.getPlayer(UUID.fromString(owner));
        if (player == null) return;

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBlock());

        event_actions.add(BREW);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event_blocks, event, event.isCancelled()));
    }

    // [HOLD / UNHOLD] --------------------------------------------------------------------------------------------
    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack previous_item = player.getInventory().getItem(event.getPreviousSlot());
        ItemStack new_item = player.getInventory().getItem(event.getNewSlot());
        boolean cancelled = event.isCancelled();

        if (previous_item != null && !previous_item.isEmpty()) {
            Set<String> event_actions = new HashSet<>();
            event_actions.add(UNHOLD_ITEM);
            cancelled = handle_actions(player, event.getEventName(), event_actions, null, null, event, cancelled, previous_item);
        }
        if (!cancelled && new_item != null && !new_item.isEmpty()) {
            Set<String> event_actions = new HashSet<>();
            event_actions.add(HOLD_ITEM);
            cancelled = handle_actions(player, event.getEventName(), event_actions, null, null, event, cancelled, new_item);
        }

        event.setCancelled(cancelled);
    }

    // [EQUIP / UNEQUIP ARMOR] ------------------------------------------------------------------------------------
    @EventHandler
    public void onArmorChange(PlayerArmorChangeEvent event) {
        Player player = event.getPlayer();
        ItemStack old_item = event.getOldItem();
        ItemStack new_item = event.getNewItem();

        if (old_item != null && !old_item.isEmpty()) {
            Set<String> event_actions = new HashSet<>();
            event_actions.add(UNEQUIP_ARMOR);
            handle_actions(player, event.getEventName(), event_actions, null, null, event, false, old_item);
        }
        if (new_item != null && !new_item.isEmpty()) {
            Set<String> event_actions = new HashSet<>();
            event_actions.add(EQUIP_ARMOR);
            handle_actions(player, event.getEventName(), event_actions, null, null, event, false, new_item);
        }
    }

    // [ITEM BREAK / MEND] ----------------------------------------------------------------------------------------
    @EventHandler
    public void onItemBreak(PlayerItemBreakEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(ITEM_BREAK);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, null, event, false, event.getBrokenItem());
    }

    @EventHandler
    public void onItemMend(PlayerItemMendEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getExperienceOrb());
        event_actions.add(ITEM_MEND);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event_targets, null, event, event.isCancelled(), event.getItem()));
    }

    // [CRAFT / ENCHANT / FURNACE] --------------------------------------------------------------------------------
    @EventHandler
    public void onCraftItem(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack result = event.getCurrentItem();
        if (result == null || result.isEmpty()) result = event.getRecipe().getResult();

        Set<String> event_actions = new HashSet<>();
        event_actions.add(CRAFT_ITEM);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, null, null, event, event.isCancelled(), result));
    }

    @EventHandler
    public void onEnchantItem(EnchantItemEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getEnchantBlock());
        event_actions.add(ENCHANT_ITEM);

        event.setCancelled(handle_actions(event.getEnchanter(), event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled(), event.getItem()));
    }

    @EventHandler
    public void onFurnaceExtract(FurnaceExtractEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBlock());
        event_actions.add(FURNACE_EXTRACT);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, event_blocks, event, false, new ItemStack(event.getItemType(), Math.max(1, event.getItemAmount())));
    }

    // [TELEPORT / CHANGE WORLD] ----------------------------------------------------------------------------------
    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(TELEPORT);
        switch (event.getCause()) {
            case ENDER_PEARL -> event_actions.add(ENDER_PEARL_TELEPORT);
            case CONSUMABLE_EFFECT -> event_actions.add(CONSUMABLE_EFFECT_TELEPORT);
            case COMMAND -> event_actions.add(COMMAND_TELEPORT);
            default -> {
            }
        }

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, event.isCancelled()));
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(CHANGE_WORLD);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, false);
    }

    // [HEAL] -----------------------------------------------------------------------------------------------------
    @EventHandler
    public void onRegainHealth(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;

        Set<String> event_actions = new HashSet<>();
        event_actions.add(HEAL);

        event.setCancelled(handle_actions(entity, event.getEventName(), event_actions, event, event.isCancelled()));
    }

    // [EXP / LEVEL] ----------------------------------------------------------------------------------------------
    @EventHandler
    public void onExpChange(PlayerExpChangeEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(EXP_GAIN);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, false);
    }

    @EventHandler
    public void onLevelChange(PlayerLevelChangeEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(LEVEL_CHANGE);
        if (event.getNewLevel() > event.getOldLevel()) {
            event_actions.add(LEVEL_UP);
        } else if (event.getNewLevel() < event.getOldLevel()) {
            event_actions.add(LEVEL_DOWN);
        }

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, false);
    }

    // [INVENTORY OPEN / CLOSE] -----------------------------------------------------------------------------------
    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof GUI_Inventory) return;

        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        Location location = event.getInventory().getLocation();
        if (location != null) event_blocks.add(location.getBlock());
        event_actions.add(INVENTORY_OPEN);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof GUI_Inventory) return;

        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        Location location = event.getInventory().getLocation();
        if (location != null) event_blocks.add(location.getBlock());
        event_actions.add(INVENTORY_CLOSE);

        handle_actions(player, event.getEventName(), event_actions, null, event_blocks, event, false);
    }

    // [VEHICLE / TOTEM / RIPTIDE / BUCKET] -----------------------------------------------------------------------
    @EventHandler
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!(event.getEntered() instanceof LivingEntity entity)) return;

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getVehicle());
        event_actions.add(VEHICLE_ENTER);

        event.setCancelled(handle_actions(entity, event.getEventName(), event_actions, event_targets, event, event.isCancelled()));
    }

    @EventHandler
    public void onVehicleExit(VehicleExitEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getVehicle());
        event_actions.add(VEHICLE_EXIT);

        event.setCancelled(handle_actions(event.getExited(), event.getEventName(), event_actions, event_targets, event, event.isCancelled()));
    }

    @EventHandler
    public void onTotemUse(EntityResurrectEvent event) {
        if (event.isCancelled()) return; // called cancelled when the entity has no totem

        LivingEntity entity = event.getEntity();
        EntityEquipment equipment = entity.getEquipment();
        ItemStack totem = null;
        if (equipment != null) {
            totem = equipment.getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                    ? equipment.getItemInMainHand()
                    : equipment.getItemInOffHand();
        }

        Set<String> event_actions = new HashSet<>();
        event_actions.add(TOTEM_USE);

        event.setCancelled(handle_actions(entity, event.getEventName(), event_actions, null, null, event, false, totem));
    }

    @EventHandler
    public void onRiptide(PlayerRiptideEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(RIPTIDE);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, null, event, false, event.getItem());
    }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBlockClicked());
        event_actions.add(BUCKET_FILL);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled(), event.getPlayer().getInventory().getItem(event.getHand())));
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBlock());
        event_actions.add(BUCKET_EMPTY);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled(), event.getPlayer().getInventory().getItem(event.getHand())));
    }

    // [CHAT / COMMAND / ADVANCEMENT] -----------------------------------------------------------------------------
    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(CHAT);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, event.isCancelled()));
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(COMMAND_USE);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, event.isCancelled()));
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        Set<String> event_actions = new HashSet<>();
        event_actions.add(ADVANCEMENT);

        handle_actions(event.getPlayer(), event.getEventName(), event_actions, event, false);
    }

    // [TRADE / BED / TAME / BREED / SHEAR] -----------------------------------------------------------------------
    @EventHandler
    public void onVillagerTrade(PlayerTradeEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getVillager());
        event_actions.add(VILLAGER_TRADE);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event_targets, null, event, event.isCancelled(), event.getTrade().getResult()));
    }

    @EventHandler
    public void onBedEnter(PlayerBedEnterEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBed());
        event_actions.add(BED_ENTER);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onBedLeave(PlayerBedLeaveEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Block> event_blocks = new HashSet<>();

        event_blocks.add(event.getBed());
        event_actions.add(BED_LEAVE);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, null, event_blocks, event, event.isCancelled()));
    }

    @EventHandler
    public void onTame(EntityTameEvent event) {
        if (!(event.getOwner() instanceof Player player)) return;

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getEntity());
        event_actions.add(TAME);

        event.setCancelled(handle_actions(player, event.getEventName(), event_actions, event_targets, event, event.isCancelled()));
    }

    @EventHandler
    public void onBreed(EntityBreedEvent event) {
        LivingEntity breeder = event.getBreeder();
        if (breeder == null) return;

        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getEntity());
        event_targets.add(event.getMother());
        event_targets.add(event.getFather());
        event_actions.add(BREED);

        event.setCancelled(handle_actions(breeder, event.getEventName(), event_actions, event_targets, null, event, event.isCancelled(), event.getBredWith()));
    }

    @EventHandler
    public void onShear(PlayerShearEntityEvent event) {
        Set<String> event_actions = new HashSet<>();
        Set<Entity> event_targets = new HashSet<>();

        event_targets.add(event.getEntity());
        event_actions.add(SHEAR);

        event.setCancelled(handle_actions(event.getPlayer(), event.getEventName(), event_actions, event_targets, null, event, event.isCancelled(), event.getItem()));
    }

    // [MOVE EARLY EXIT] ------------------------------------------------------------------------------------------
    public static final List<String> MOVE_ACTIONS = List.of(WALK, SNEAK_WALK, SPRINT_WALK, LOOK, SNEAK_LOOK, SPRINT_LOOK);

    public boolean has_move_interest(Player player) {
        if (!registered_listeners.getOrDefault("*", Collections.emptyList()).isEmpty()) return true;
        for (String action : MOVE_ACTIONS) {
            if (!registered_listeners.getOrDefault(action, Collections.emptyList()).isEmpty()) return true;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (!item.hasItemMeta()) return false;

        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer();
        String plugin_name = container.get(NKEY.file_plugin, PersistentDataType.STRING);
        String file_path = container.get(NKEY.file_path, PersistentDataType.STRING);
        if (plugin_name == null || file_path == null) return false;

        DATA_Item item_data = m_item.get_item_data(plugin_name, file_path);
        if (item_data == null) return false;

        for (String action : MOVE_ACTIONS) {
            if (item_data.action_data != null && item_data.action_data.action_event.containsKey(action)) return true;
            if (m_ability.has_event(plugin_name, item_data, action)) return true;
        }
        return false;
    }

    public boolean handle_actions(LivingEntity player, String event_type, Set<String> actions, Event event, boolean was_cancelled){
        return handle_actions(player, event_type, actions, null, null, event, was_cancelled);
    }
    public boolean handle_actions(LivingEntity player, String event_type, Set<String> actions, Set<Entity> targets, Event event, boolean was_cancelled){
        return handle_actions(player, event_type, actions, targets, null, event, was_cancelled);
    }
    public boolean handle_actions(LivingEntity player, String event_type, Set<String> actions, Set<Entity> targets, Set<Block> blocks, Event event, boolean was_cancelled){
        return handle_actions(player, event_type, actions, targets, blocks, event, was_cancelled, null);
    }
    public boolean handle_actions(LivingEntity player, String event_type, Set<String> actions, Set<Entity> targets, Set<Block> blocks, Event event, boolean was_cancelled, ItemStack used_item){
        if (player == null) return was_cancelled;
        if (m_gui.open_guis.containsKey(player)) return was_cancelled;
        UUID player_uuid = player.getUniqueId();

        for (String action_string : actions) {
            boolean on_clump = m_cooldown.on_cooldown(null, player_uuid, NKEY.CLUMP_KEY_EVENT + ":" + action_string);
            if (on_clump){
                continue;
            }
            m_cooldown.add_cooldown(null, player_uuid, NKEY.CLUMP_KEY_EVENT + ":" + action_string, 1);
            notify_listeners(player, event_type, action_string, targets, blocks, event);
        }

        if (event instanceof PlayerInteractEvent interact_event) {
            if (interact_event.useItemInHand() == Event.Result.DENY) was_cancelled = true;
        } else if (event instanceof Cancellable cancellable && cancellable.isCancelled()) {
            was_cancelled = true;
        }

        ItemStack item = used_item;
        if (item == null) {
            EntityEquipment equipment = player.getEquipment();
            if (equipment == null) return was_cancelled;
            item = equipment.getItemInMainHand();
        }
        if (!item.hasItemMeta()) return was_cancelled;

        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer();
        String plugin_name = container.get(NKEY.file_plugin, PersistentDataType.STRING);
        String file_path = container.get(NKEY.file_path, PersistentDataType.STRING);
        if (plugin_name == null || file_path == null) return was_cancelled;

        DATA_Item item_data = m_item.get_item_data(plugin_name, file_path);
        if (item_data == null) return was_cancelled;

        DATA_Action item_actions = item_data.action_data;
        List<DATA_Ability> item_abilities = m_ability.get_item_abilities(plugin_name, item_data);
        if (item_actions == null && item_abilities.isEmpty()) return was_cancelled;

        for (String action_string : actions) {
            boolean has_action = item_actions != null && item_actions.action_event.containsKey(action_string);
            if (!has_action && !m_ability.has_event(plugin_name, item_data, action_string)) continue;

            // [COOLDOWN] ----------------------------------------------------------------------------------------------
            boolean on_clump = m_cooldown.on_cooldown(plugin_name, player_uuid, NKEY.CLUMP_KEY_EVENT + ":" + action_string);
            if (on_clump){
                continue;
            }
            m_cooldown.add_cooldown(plugin_name, player_uuid, NKEY.CLUMP_KEY_EVENT + ":" + action_string, 1);

            int slot = 0;
            Map<String, Object> holder_data = new HashMap<>();
            if (player instanceof Player held_player) {
                slot = held_player.getInventory().getHeldItemSlot();
                holder_data.put(NKEY.player.getKey(), held_player);
            }
            String slot_name = t_inventory.get_slot_name(slot);
            holder_data.put(NKEY.item_slot.getKey(), String.valueOf(slot));
            holder_data.put(NKEY.item_slot_category.getKey(), slot_name);
            HOLDER holder = new HOLDER(holder_data);

            if (has_action) {
                was_cancelled = run_states(plugin_name, player, event_type, action_string, item_actions.action_event.get(action_string), targets, blocks, holder, false, was_cancelled);
            }
            for (DATA_Ability ability : item_abilities) {
                was_cancelled = m_ability.run_event(ability, player, event_type, action_string, targets, blocks, holder, was_cancelled);
            }
        }
        return was_cancelled;
    }

    public boolean run_states(String plugin_name, LivingEntity entity, String event_type, String action, List<DATA_Action_State> states, Set<Entity> targets, Set<Block> blocks, HOLDER base_holder, boolean ability, boolean was_cancelled){
        UUID uuid = entity.getUniqueId();

        for (DATA_Action_State state : states){
            HOLDER holder = base_holder.clone();

            DATA_Action_Condition resolved = utils.resolve_condition(state.conditions, holder);
            if (resolved == null) continue;

            if (state.cancel_events != null
                    && (state.cancel_events.contains("*") || state.cancel_events.contains(action))) {
                was_cancelled = true;
            }

            // [COOLDOWN] ----------------------------------------------------------------------------------------------
            boolean on_cooldown = m_cooldown.on_cooldown(plugin_name, uuid, resolved);
            if (on_cooldown) {
                DATA_Action_Condition cooldown_branch = resolved.cooldown_branch;
                if (cooldown_branch == null) continue;

                // [COOLDOWN] ----------------------------------------------------------------------------------------------
                boolean cd_on_cooldown = m_cooldown.on_cooldown(plugin_name, uuid, cooldown_branch);
                if (cd_on_cooldown){
                    continue;
                }
                m_cooldown.add_cooldown(plugin_name, uuid, cooldown_branch, cooldown_branch.cooldown);

                m_executable.execute(
                        plugin_name,
                        entity,
                        cooldown_branch.self_use,
                        event_type,
                        targets,
                        blocks,
                        cooldown_branch.then,
                        holder
                );
                continue;
            }
            if (!m_transaction.charge(plugin_name, entity, state.transaction, holder)) continue;
            //
            m_cooldown.add_cooldown(plugin_name, uuid, resolved, ability ? m_stat.get_cooldown(entity, resolved.cooldown) : resolved.cooldown);

            m_executable.execute(
                    plugin_name,
                    entity,
                    resolved.self_use,
                    event_type,
                    targets,
                    blocks,
                    resolved.then,
                    holder
            );
        }
        return was_cancelled;
    }


    public interface LISTENER_Action {
        /**
         * Called when a registered action is triggered.
         *
         * @param player      The player who triggered the action.
         * @param event       The Bukkit event that caused this trigger.
         * @param event_type  The Core event name.
         * @param action      The specific action string that matched (e.g. "LEFT_CLICK", "SNEAK_DROP_ITEM").
         * @param targets     Entities involved, may be null.
         * @param blocks      Blocks involved, may be null.
         */
        void on_action_triggered(LivingEntity player, Event event, String event_type, String action, Set<Entity> targets, Set<Block> blocks);
    }
    public final Map<String, List<LISTENER_Action>> registered_listeners = new HashMap<>();

    public void register_event(String action, LISTENER_Action listener) {
        registered_listeners.computeIfAbsent(action, k -> new ArrayList<>()).add(listener);
    }
    public void unregister_event(String action, LISTENER_Action listener) {
        List<LISTENER_Action> listeners = registered_listeners.get(action);
        if (listeners != null) listeners.remove(listener);
    }
    public void notify_listeners(LivingEntity player, String event_type, String action, Set<Entity> targets, Set<Block> blocks, Event event) {
        List<LISTENER_Action> specific = registered_listeners.getOrDefault(action, Collections.emptyList());
        List<LISTENER_Action> wildcard = registered_listeners.getOrDefault("*", Collections.emptyList());

        for (LISTENER_Action listener : specific) listener.on_action_triggered(player, event, event_type, action, targets, blocks);
        for (LISTENER_Action listener : wildcard) listener.on_action_triggered(player, event, event_type, action, targets, blocks);
    }
}
