package me.fivekfubi.raidcore.NKey;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Key {
    public final String  CLUMP_KEY_EVENT        =           "clump_key_event"        ;
    public final String  CLUMP_KEY_GUI          =           "clump_key_gui"          ;

    public NamespacedKey file_plugin            = generate( "file_plugin"            );
    public NamespacedKey file_path              = generate( "file_path"              );
    public NamespacedKey session_key            = generate( "session_key"            );
    public NamespacedKey session_value          = generate( SESSION_VALUE            );

    public NamespacedKey item_key               = generate( "item_key"               );
    public NamespacedKey item_name              = generate( "item_name"              );
    public NamespacedKey item_amount            = generate( "item_amount"            );
    public NamespacedKey item_slot              = generate( "item_slot"              );
    public NamespacedKey item_slot_category     = generate( "item_slot_category"     );
    public NamespacedKey item_variant           = generate( "item_variant"           );
    public NamespacedKey item_variant_id        = generate( "item_variant_id"        );
    public NamespacedKey item_stackable         = generate( "item_stackable"         );
    public NamespacedKey item_durability        = generate( "item_durability"        );

    public NamespacedKey player                 = generate( "player"                 );
    public NamespacedKey player_name            = generate( "player_name"            );
    public NamespacedKey player_uuid            = generate( "player_uuid"            );

    public NamespacedKey targets                = generate( "targets"                );
    public NamespacedKey target                 = generate( "target"                 );
    public NamespacedKey target_name            = generate( "target_name"            );
    public NamespacedKey target_uuid            = generate( "target_uuid"            );

    public NamespacedKey eco_price              = generate( "eco_price"              );
    public NamespacedKey price_money            = generate( "price_money"            );
    public NamespacedKey price_items            = generate( "price_items"            );

    public NamespacedKey gui_item               = generate( "gui_item"               );
    public NamespacedKey should_cancel          = generate( "should_cancel"          );
    public NamespacedKey gui_item_id            = generate( "gui_item_id"            );
    public NamespacedKey gui_item_group         = generate( "gui_item_group"         );
    public NamespacedKey gui_item_page          = generate( "gui_item_page"          );
    public NamespacedKey gui_item_clicked_index = generate( "gui_item_clicked_index" );
    public NamespacedKey gui_item_empty_slot    = generate( "gui_item_empty_slot"    );

    public NamespacedKey storage_uid            = generate( "storage_uid"            );
    public NamespacedKey storage_index          = generate( "storage_index"          );
    public NamespacedKey storage_locked         = generate( "storage_locked"         );
    public NamespacedKey storage_view_name      = generate( "storage_view_name"      );
    public NamespacedKey storage_view_uuid      = generate( "storage_view_uuid"      );
    public NamespacedKey storage_id             = generate( "storage_id"             );
    public NamespacedKey storage_count          = generate( "storage_count"          );
    public NamespacedKey storage_slots          = generate( "storage_slots"          );
    public NamespacedKey storage_items          = generate( "storage_items"          );
    public NamespacedKey storage_owner          = generate( "storage_owner"          );
    public NamespacedKey storage_owner_uuid     = generate( "storage_owner_uuid"     );
    public NamespacedKey storage_allowed        = generate( "storage_allowed"        );
    public NamespacedKey storage_viewers        = generate( "storage_viewers"        );
    public NamespacedKey storage_item           = generate( "storage_item"           );
    public NamespacedKey storage_amount         = generate( "storage_amount"         );
    public NamespacedKey input                  = generate( "input"                  );
    public NamespacedKey entry_name             = generate( "entry_name"             );
    public NamespacedKey gui_ref                = generate( "gui_ref"                );
    public NamespacedKey message_plugin         = generate( "message_plugin"         );

    public NamespacedKey admin_gui_id            = generate( "admin_gui_id"            );
    public NamespacedKey admin_gui_plugin        = generate( "admin_gui_plugin"        );
    public NamespacedKey admin_gui_path          = generate( "admin_gui_path"          );
    public NamespacedKey admin_gui_size          = generate( "admin_gui_size"          );
    public NamespacedKey admin_gui_groups        = generate( "admin_gui_groups"        );

    public NamespacedKey admin_placeholder_id    = generate( "admin_placeholder_id"    );
    public NamespacedKey admin_placeholder_type  = generate( "admin_placeholder_type"  );
    public NamespacedKey admin_placeholder_bound = generate( "admin_placeholder_bound" );

    public NamespacedKey admin_item_id           = generate( "admin_item_id"           );
    public NamespacedKey admin_item_plugin       = generate( "admin_item_plugin"       );
    public NamespacedKey admin_item_path         = generate( "admin_item_path"         );
    public NamespacedKey admin_item_material     = generate( "admin_item_material"     );
    public NamespacedKey admin_item_amount       = generate( "admin_item_amount"       );

    public NamespacedKey admin_event_id          = generate( "admin_event_id"          );

    public NamespacedKey admin_dialogue_id       = generate( "admin_dialogue_id"       );
    public NamespacedKey admin_dialogue_plugin   = generate( "admin_dialogue_plugin"   );
    public NamespacedKey admin_dialogue_path     = generate( "admin_dialogue_path"     );

    public NamespacedKey admin_particle_id       = generate( "admin_particle_id"       );
    public NamespacedKey admin_particle_plugin   = generate( "admin_particle_plugin"   );
    public NamespacedKey admin_particle_path     = generate( "admin_particle_path"     );
    public NamespacedKey admin_particle_layers   = generate( "admin_particle_layers"   );

    public NamespacedKey generate(){
        return generate(CORE, UUID.randomUUID().toString());
    }
    public NamespacedKey generate(String key){
        return generate(CORE, key);
    }
    public NamespacedKey generate(JavaPlugin plugin, String key){
        return new NamespacedKey(plugin, key.toLowerCase());
    }

    public final String attribute_item_stackable            = "item.attributes.stackable";
    public final String attribute_item_durability           = "item.attributes.durability";
    public final String attribute_item_on_break_replacement = "item.attributes.on-break-replacement";
    public final String attribute_item_allow_enchant        = "item.attributes.allow-enchant";
    public final String attribute_item_allow_anvil          = "item.attributes.allow-anvil";
    public final String attribute_item_is_currency          = "item.attributes.currency";
}
