package me.fivekfubi.raidcore.Dialogue.Data;

import net.kyori.adventure.sound.Sound;
import org.bukkit.entity.Player;

import java.util.List;

public class DATA_Dialogue {
    public String path_string;
    public String title;
    public String external_title;
    public String placeholder_name;
    public List<String> body;
    public String body_item;
    public String type;
    public String after_action;
    public boolean can_close_escape = true;
    public int columns = 1;
    public Sound sound_dialogue_open = null;
    public Sound sound_dialogue_close = null;
    public Sound sound_dialogue_switch = null;
    public DATA_Dialogue_Button exit_button;
    public List<DATA_Dialogue_Input> inputs;
    public List<DATA_Dialogue_Button> buttons;
    public List<DATA_Dialogue_Button> dynamic_buttons;

    public void play_open_sound(Player player){
        if (player != null && sound_dialogue_open != null) player.playSound(sound_dialogue_open);
    }
    public void play_switch_sound(Player player){
        if (player != null && sound_dialogue_switch != null) player.playSound(sound_dialogue_switch);
    }
    public void play_close_sound(Player player){
        if (player != null && sound_dialogue_close != null) player.playSound(sound_dialogue_close);
    }
}