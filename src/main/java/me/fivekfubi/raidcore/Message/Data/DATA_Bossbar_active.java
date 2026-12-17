package me.fivekfubi.raidcore.Message.Data;

import me.fivekfubi.raidcore.Holder.HOLDER;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

public class DATA_Bossbar_active {
    public String id;
    public UUID uuid;
    public BossBar bar;
    public String text = "";
    public String progress = "1";
    public long duration = 0;
    public long refresh = 10;
    public long elapsed = 0;
    public HOLDER holder;
    public BukkitTask task;
    public BukkitTask end_task;
}