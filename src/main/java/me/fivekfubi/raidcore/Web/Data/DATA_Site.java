package me.fivekfubi.raidcore.Web.Data;

import com.sun.net.httpserver.HttpHandler;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single plugin's web site, registered with RaidCore's MANAGER_Web.
 */
public class DATA_Site {
    public JavaPlugin plugin;
    public String site_name;
    public HttpHandler handler;
    public DATA_Server server;
    public String base_path = "/";
    public volatile String last_seen_host;
    public volatile String external_ip;

    public boolean enabled = true;
    public int port = 8642;
    public String path = "";
    public String public_url = "";
    public String api_path = "api";
    public String frontend = "";
    public String index = "index.html";
    public boolean auth = true;
    public String cors_origin = "*";
    public int code_seconds = 120;
    public int code_bytes = 4;
    public int session_minutes = 1440;
    public int max_body_kb = 256;
    public int threads = 4;
    public String ip_lookup_url = "https://api.ipify.org";
    public int login_limit = 5;
    public int login_limit_seconds = 60;
    public String login_limit_message = "too many requests";
    public String login_limit_ip_header = "";

    public final Map<String, DATA_Route> routes = new ConcurrentHashMap<>();

    public static class Pending_code {
        public UUID claimed_by;
        public long expires_at;
        public String session_token;
        public Pending_code(long expires_at) { this.expires_at = expires_at; }
    }

    public static class Session {
        public UUID player;
        public long expires_at;
        public Session(UUID player, long expires_at) {
            this.player = player;
            this.expires_at = expires_at;
        }
    }

    public final Map<String, Pending_code> pending_codes = new ConcurrentHashMap<>();
    public final Map<String, Session> active_sessions = new ConcurrentHashMap<>();

    public static class Login_attempt {
        public int count;
        public long expires_at;
        public Login_attempt(long expires_at) { this.expires_at = expires_at; }
    }

    public final Map<String, Login_attempt> login_attempts = new ConcurrentHashMap<>();
}