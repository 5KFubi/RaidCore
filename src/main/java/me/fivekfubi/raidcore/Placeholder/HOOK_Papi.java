package me.fivekfubi.raidcore.Placeholder;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.fivekfubi.raidcore.Holder.HOLDER;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Locale;

import static me.fivekfubi.raidcore.RaidCore.*;

public class HOOK_Papi extends PlaceholderExpansion {

    @Override
    public String getIdentifier() {
        return CORE_NAME.toLowerCase(Locale.ROOT);
    }

    @Override
    public String getAuthor() {
        return String.join(", ", CORE.getPluginMeta().getAuthors());
    }

    @Override
    public String getVersion() {
        return CORE.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    public static String parse(Player player, String text) {
        return PlaceholderAPI.setPlaceholders(player, text);
    }

    @Override
    public String onRequest(OfflinePlayer offline_player, String params) {
        String placeholder = "%" + params + "%";
        if (m_placeholder.find_native_handler(placeholder) == null) return null;

        HOLDER holder = new HOLDER();
        Player player = offline_player != null ? offline_player.getPlayer() : null;
        if (player != null) holder.set(NKEY.player.getKey(), player);

        return m_placeholder.replace_placeholders_string(placeholder, holder);
    }
}