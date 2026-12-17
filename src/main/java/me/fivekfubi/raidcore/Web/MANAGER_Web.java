package me.fivekfubi.raidcore.Web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Web.Data.DATA_Request;
import me.fivekfubi.raidcore.Web.Data.DATA_Route;
import me.fivekfubi.raidcore.Web.Data.DATA_Server;
import me.fivekfubi.raidcore.Web.Data.DATA_Site;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static me.fivekfubi.raidcore.RaidCore.*;

/**
 * Registry + lifecycle for plugin web sites. Sites on the same port share one server
 * and are separated by their path. Each site is configured in its plugin's
 * config.yml under web.sites.<site_name>.
 */
public class MANAGER_Web {

    public final Map<JavaPlugin, Map<String, DATA_Site>> registered_sites = new LinkedHashMap<>();
    public final Map<Integer, DATA_Server> servers = new HashMap<>();
    public final Map<String, String> content_types = new HashMap<>(Map.ofEntries(
            Map.entry("html", "text/html; charset=utf-8"),
            Map.entry("css", "text/css; charset=utf-8"),
            Map.entry("js", "text/javascript; charset=utf-8"),
            Map.entry("json", "application/json; charset=utf-8"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("ico", "image/x-icon"),
            Map.entry("woff2", "font/woff2")
    ));
    private final Gson gson = new GsonBuilder().create();
    private final SecureRandom random = new SecureRandom();

    /// Raw sites - plugin supplies its own HttpHandler and does everything itself.
    /// Use register_rest_site below unless you specifically need raw control.

    public DATA_Site register_site(JavaPlugin plugin, String site_name, HttpHandler handler) {
        if (plugin == null || site_name == null) return null;

        DATA_Site site = new DATA_Site();
        site.plugin = plugin;
        site.site_name = site_name;
        site.handler = handler;
        load_site_config(site);

        DATA_Site old = registered_sites.computeIfAbsent(plugin, p -> new LinkedHashMap<>()).put(site_name, site);
        stop(old);
        return site;
    }

    private void load_site_config(DATA_Site site) {
        DATA_Config config_data = m_config.get_config_data(site.plugin.getName(), List.of("config.yml"));
        if (config_data == null || config_data.config == null) return;

        FileConfiguration config = config_data.config;
        site.port = config.getInt("web.port", site.port);

        ConfigurationSection section = config.getConfigurationSection("web.sites." + site.site_name);
        if (section == null) return;

        site.enabled = section.getBoolean("enabled", site.enabled);
        site.port = section.getInt("port", site.port);
        site.path = section.getString("path", site.path);
        site.public_url = section.getString("public-url", site.public_url);
        site.api_path = section.getString("api-path", site.api_path);
        site.frontend = section.getString("frontend", site.frontend);
        site.index = section.getString("index", site.index);
        site.auth = section.getBoolean("auth", site.auth);
        site.cors_origin = section.getString("cors-origin", site.cors_origin);
        site.code_seconds = section.getInt("code-seconds", site.code_seconds);
        site.code_bytes = Math.max(1, section.getInt("code-bytes", site.code_bytes));
        site.session_minutes = section.getInt("session-minutes", site.session_minutes);
        site.max_body_kb = section.getInt("max-body-kb", site.max_body_kb);
        site.threads = Math.max(1, section.getInt("threads", site.threads));
        site.ip_lookup_url = section.getString("ip-lookup-url", site.ip_lookup_url);
        site.login_limit = section.getInt("login-limit", site.login_limit);
        site.login_limit_seconds = section.getInt("login-limit-seconds", site.login_limit_seconds);
        site.login_limit_message = section.getString("login-limit-message", site.login_limit_message);
        site.login_limit_ip_header = section.getString("login-limit-ip-header", site.login_limit_ip_header);
    }

    /// REST sites - the plugin only registers routes.
    /// Everything else (CORS, OPTIONS, API parsing, auth, JSON, frontend files, login codes) is handled here.

    public DATA_Site register_rest_site(JavaPlugin plugin, String site_name) {
        DATA_Site site = register_site(plugin, site_name, null);
        if (site == null) return null;

        site.handler = ex -> handle_rest(site, ex);
        register_default_routes(site);
        return site;
    }

    /**
     * path is the part after the api path, e.g. "markers" or "markers/:id/name".
     * Every ":name" segment ends up in request.params.
     */
    public void route(DATA_Site site, String method, String path, DATA_Route.Logic logic) {
        add_route(site, method, path, null, logic);
    }

    public void route(DATA_Site site, String method, String path, boolean auth, DATA_Route.Logic logic) {
        add_route(site, method, path, auth, logic);
    }

    private void add_route(DATA_Site site, String method, String path, Boolean auth, DATA_Route.Logic logic) {
        if (site == null) return;
        String clean = trim_slashes(path);
        String upper = method.toUpperCase(Locale.ROOT);
        site.routes.put(upper + " " + clean, new DATA_Route(upper, clean.split("/"), auth, logic));
    }

    private void register_default_routes(DATA_Site site) {
        route(site, "POST", "auth/start", false, request -> {
            if (is_rate_limited(site, request.exchange)) {
                request.status = 429;
                return error_json(site.login_limit_message);
            }
            request.status = 200;
            return start_login(site);
        });
        route(site, "GET", "auth/status", false, request -> poll_status(site, request.query.get("code")));
        route(site, "POST", "auth/logout", false, request -> {
            if (request.token != null) site.active_sessions.remove(request.token);
            request.status = 200;
            return ok_json();
        });
    }

    /**
     * Called by the owning plugin (typically from an in-game command like /dr web <code>).
     * Returns false if the code is unknown, expired, or already claimed.
     */
    public boolean claim_login_code(DATA_Site site, String code, UUID player_uuid) {
        if (site == null || code == null) return false;
        purge_expired(site);
        DATA_Site.Pending_code pending = site.pending_codes.get(code);
        if (pending == null) return false;

        synchronized (pending) {
            if (pending.claimed_by != null) return false;

            long now = System.currentTimeMillis();
            long expires_at = site.session_minutes <= 0 ? Long.MAX_VALUE : now + site.session_minutes * 60_000L;

            pending.session_token = random_hex(24);
            site.active_sessions.put(pending.session_token, new DATA_Site.Session(player_uuid, expires_at));
            pending.expires_at = now + site.code_seconds * 1000L;
            pending.claimed_by = player_uuid;
        }
        return true;
    }

    private void purge_expired(DATA_Site site) {
        long now = System.currentTimeMillis();
        site.pending_codes.values().removeIf(pending -> pending.expires_at < now);
        site.active_sessions.values().removeIf(session -> session.expires_at < now);
    }

    private String random_hex(int length) {
        byte[] raw = new byte[length];
        random.nextBytes(raw);
        StringBuilder sb = new StringBuilder();
        for (byte b : raw) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /**
     * Marshals task onto the main server thread if not already on it, waiting up to 5s.
     * Any plugin's Logic that touches Bukkit/world/PDC state should wrap that access in this.
     */
    public <T> T sync(JavaPlugin plugin, Callable<T> task) throws Exception {
        if (Bukkit.isPrimaryThread()) return task.call();
        return Bukkit.getScheduler().callSyncMethod(plugin, task).get(5, TimeUnit.SECONDS);
    }

    private void handle_rest(DATA_Site site, HttpExchange ex) {
        try {
            String method = ex.getRequestMethod();

            ex.getResponseHeaders().add("Access-Control-Allow-Origin", site.cors_origin);
            ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Authorization, Content-Type");
            ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, PUT, POST, DELETE, OPTIONS");
            if (method.equals("OPTIONS")) { send(ex, 204, null, null); return; }

            String path = ex.getRequestURI().getPath().substring(site.base_path.length());
            String api = trim_slashes(site.api_path);
            String prefix = api.isEmpty() ? "" : api + "/";

            if (path.startsWith(prefix)) {
                String[] seg = trim_slashes(path.substring(prefix.length())).split("/");
                DATA_Route matched_route = find_route(site, method, seg);
                if (matched_route != null) {
                    run_route(site, ex, matched_route, seg);
                    return;
                }
                if (!api.isEmpty()) { send_json(ex, 404, error_json("not found")); return; }
            }

            send_file(site, ex, path);
        } catch (Exception e) {
            utils.error_message("<white>REST site error (" + site.plugin.getName() + "/" + site.site_name + "): " + e.getMessage(), e);
            try { send_json(ex, 500, error_json("internal error")); } catch (Exception ignored) {}
        }
    }

    private void run_route(DATA_Site site, HttpExchange ex, DATA_Route matched_route, String[] seg) throws Exception {
        DATA_Request request = new DATA_Request();
        request.exchange = ex;
        request.method = matched_route.method;
        request.status = matched_route.method.equals("POST") ? 201 : 200;
        parse_query(ex.getRequestURI().getRawQuery(), request.query);

        for (int i = 0; i < seg.length; i++) {
            String part = matched_route.path_segments[i];
            if (part.startsWith(":")) request.params.put(part.substring(1), seg[i]);
        }

        authenticate(site, ex, request);
        boolean auth = matched_route.auth != null ? matched_route.auth : site.auth;
        if (auth && request.player == null) { send_json(ex, 401, error_json("unauthorized")); return; }

        if (request.method.equals("POST") || request.method.equals("PUT")) {
            int limit = site.max_body_kb * 1024;
            byte[] raw;
            try (InputStream in = ex.getRequestBody()) { raw = in.readNBytes(limit + 1); }
            if (raw.length > limit) { send_json(ex, 413, error_json("body too large")); return; }

            String text = new String(raw, StandardCharsets.UTF_8);
            if (!text.isBlank()) {
                try {
                    request.body = JsonParser.parseString(text).getAsJsonObject();
                } catch (JsonParseException | IllegalStateException e) {
                    send_json(ex, 400, error_json("invalid json"));
                    return;
                }
            }
        }

        JsonElement result = matched_route.logic.run(request);
        if (result == null) { send_json(ex, 404, error_json("not found")); return; }
        send_json(ex, request.status, result);
    }

    private void authenticate(DATA_Site site, HttpExchange ex, DATA_Request request) {
        String header = ex.getRequestHeaders().getFirst("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : request.query.get("token");
        if (token == null) return;

        DATA_Site.Session session = site.active_sessions.get(token);
        if (session == null || session.expires_at < System.currentTimeMillis()) return;

        request.token = token;
        request.player = session.player;
    }

    // Literal segments win over ":name" segments
    private DATA_Route find_route(DATA_Site site, String method, String[] seg) {
        DATA_Route best = null;
        for (DATA_Route r : site.routes.values()) {
            if (!r.method.equals(method) || r.path_segments.length != seg.length) continue;

            boolean matches = true;
            for (int i = 0; i < seg.length; i++) {
                if (!r.path_segments[i].startsWith(":") && !r.path_segments[i].equals(seg[i])) { matches = false; break; }
            }
            if (matches && (best == null || is_more_specific(r, best))) best = r;
        }
        return best;
    }

    private boolean is_more_specific(DATA_Route first, DATA_Route second) {
        for (int i = 0; i < first.path_segments.length; i++) {
            boolean first_param = first.path_segments[i].startsWith(":");
            boolean second_param = second.path_segments[i].startsWith(":");
            if (first_param != second_param) return second_param;
        }
        return false;
    }

    private boolean is_rate_limited(DATA_Site site, HttpExchange ex) {
        if (site.login_limit <= 0) return false;

        String ip = ex.getRemoteAddress().getAddress().getHostAddress();
        if (!site.login_limit_ip_header.isBlank()) {
            String header = ex.getRequestHeaders().getFirst(site.login_limit_ip_header);
            if (header != null) ip = header.substring(header.lastIndexOf(',') + 1).trim();
        }

        long now = System.currentTimeMillis();
        site.login_attempts.values().removeIf(attempt -> attempt.expires_at < now);

        return site.login_attempts.compute(ip, (key, attempt) -> {
            if (attempt == null) attempt = new DATA_Site.Login_attempt(now + site.login_limit_seconds * 1000L);
            attempt.count++;
            return attempt;
        }).count > site.login_limit;
    }

    private JsonObject start_login(DATA_Site site) {
        purge_expired(site);
        String code = random_hex(site.code_bytes);
        site.pending_codes.put(code, new DATA_Site.Pending_code(System.currentTimeMillis() + site.code_seconds * 1000L));

        JsonObject o = ok_json();
        o.addProperty("code", code);
        o.addProperty("expires_in_seconds", site.code_seconds);
        return o;
    }

    private JsonObject poll_status(DATA_Site site, String code) {
        if (code == null) return error_json("code required");
        purge_expired(site);
        DATA_Site.Pending_code pending = site.pending_codes.get(code);
        if (pending == null) return error_json("invalid or expired code");

        synchronized (pending) {
            JsonObject o = ok_json();
            o.addProperty("claimed", pending.claimed_by != null);
            if (pending.claimed_by != null) {
                o.addProperty("session_token", pending.session_token);
                site.pending_codes.remove(code);
            }
            return o;
        }
    }

    private void parse_query(String raw, Map<String, String> into) {
        if (raw == null) return;
        for (String pair : raw.split("&")) {
            int i = pair.indexOf('=');
            if (i < 0) continue;
            into.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
        }
    }

    // Looks in the plugin's data folder first (editable), then inside the jar
    private void send_file(DATA_Site site, HttpExchange ex, String path) throws IOException {
        String folder = trim_slashes(site.frontend);
        if (folder.isEmpty() || folder.equals(".") || folder.contains("..") || path.contains("..")) {
            send_json(ex, 404, error_json("not found"));
            return;
        }
        if (path.isEmpty() || path.endsWith("/")) path += site.index;

        Path root = site.plugin.getDataFolder().toPath().resolve(folder).toAbsolutePath().normalize();
        Path file = root.resolve(path).normalize();
        if (!file.startsWith(root)) { send_json(ex, 404, error_json("not found")); return; }

        byte[] bytes = null;
        if (Files.isRegularFile(file)) {
            bytes = Files.readAllBytes(file);
        } else {
            try (InputStream in = site.plugin.getResource(folder + "/" + path)) {
                if (in != null) bytes = in.readAllBytes();
            }
        }
        if (bytes == null) { send_json(ex, 404, error_json("not found")); return; }

        String extension = path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        send(ex, 200, content_types.getOrDefault(extension, "application/octet-stream"), bytes);
    }

    public JsonObject ok_json() {
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        return o;
    }

    public JsonObject error_json(String message) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", false);
        o.addProperty("error", message);
        return o;
    }

    private void send_json(HttpExchange ex, int status, JsonElement body) throws IOException {
        byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private void send(HttpExchange ex, int status, String content_type, byte[] bytes) throws IOException {
        if (content_type != null) ex.getResponseHeaders().set("Content-Type", content_type);
        ex.sendResponseHeaders(status, bytes == null ? -1 : bytes.length);
        if (bytes == null) { ex.close(); return; }
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private String trim_slashes(String text) {
        return text == null ? "" : text.replaceAll("^/+|/+$", "");
    }

    /// Lifecycle - identical for raw and REST sites.

    public synchronized boolean start(DATA_Site site) {
        if (site == null || site.handler == null || !site.enabled || site.server != null) return false;

        String name = site.plugin.getName() + "/" + site.site_name;
        String custom = site.path.isBlank() ? name.toLowerCase(Locale.ROOT) : trim_slashes(site.path);
        site.base_path = custom.isEmpty() ? "/" : "/" + custom + "/";

        DATA_Server shared = servers.get(site.port);
        if (shared == null) {
            try {
                shared = create_server(site.port, site.threads);
            } catch (IOException e) {
                utils.error_message("<white>Web site '" + name + "' failed to bind port " + site.port + ": " + e.getMessage(), e);
                return false;
            }
            servers.put(site.port, shared);
        }

        if (shared.sites.putIfAbsent(site.base_path, site) != null) {
            utils.error_message("<white>Web site '" + name + "' cannot use " + site.base_path + " on port " + site.port + ", it is already taken.", null);
            return false;
        }
        if (site.threads > shared.pool.getMaximumPoolSize()) {
            shared.pool.setMaximumPoolSize(site.threads);
            shared.pool.setCorePoolSize(site.threads);
        }
        site.server = shared;

        utils.console_message(true, " <dark_gray>[<green>Web<dark_gray>] <white>" + name + " listening on <yellow>" + local_url(site));

        if (!site.ip_lookup_url.isBlank()) {
            Thread resolver = new Thread(() -> {
                site.external_ip = fetch_external_ip(site.ip_lookup_url);
                if (site.external_ip != null) {
                    utils.console_message(true, " <dark_gray>[<green>Web<dark_gray>] <yellow>" + public_url(site));
                }
            }, "raidcore-web-ip-resolve-" + name);
            resolver.setDaemon(true);
            resolver.start();
        }
        return true;
    }

    private DATA_Server create_server(int port, int threads) throws IOException {
        DATA_Server shared = new DATA_Server();
        shared.server = HttpServer.create(new InetSocketAddress(port), 0);
        shared.pool = (ThreadPoolExecutor) Executors.newFixedThreadPool(threads);
        shared.server.setExecutor(shared.pool);
        shared.server.createContext("/", ex -> handle(shared, ex));
        shared.server.start();
        return shared;
    }

    public synchronized void stop(DATA_Site site) {
        if (site == null || site.server == null) return;
        DATA_Server shared = site.server;
        site.server = null;
        shared.sites.remove(site.base_path, site);
        if (!shared.sites.isEmpty()) return;

        shared.server.stop(0);
        shared.pool.shutdownNow();
        servers.remove(site.port);
    }

    public void stop_all(JavaPlugin plugin) {
        Map<String, DATA_Site> plugin_sites = registered_sites.get(plugin);
        if (plugin_sites == null) return;
        for (DATA_Site site : plugin_sites.values()) stop(site);
    }

    public String public_url(DATA_Site site) {
        if (site == null || site.server == null) return null;
        if (!site.public_url.isBlank()) return site.public_url;
        if (site.external_ip != null) return "http://" + site.external_ip + ":" + site.port + site.base_path;
        if (site.last_seen_host != null) return "http://" + site.last_seen_host + site.base_path;
        return null;
    }

    public String local_url(DATA_Site site) {
        if (site == null || site.server == null) return null;
        return "http://localhost:" + site.port + site.base_path;
    }

    private String fetch_external_ip(String url) {
        try {
            java.net.URI uri = java.net.URI.create(url);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) uri.toURL().openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                return reader.readLine().trim();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // Sends each request to the site with the longest matching path
    private void handle(DATA_Server shared, HttpExchange ex) {
        try {
            String path = ex.getRequestURI().getPath();
            DATA_Site site = null;
            for (DATA_Site candidate : shared.sites.values()) {
                String base = candidate.base_path;
                if (!path.startsWith(base) && !(path + "/").equals(base)) continue;
                if (site == null || base.length() > site.base_path.length()) site = candidate;
            }
            if (site == null) { send(ex, 404, null, null); return; }

            // "/name" -> "/name/" so relative frontend links work
            if (!path.startsWith(site.base_path)) {
                ex.getResponseHeaders().set("Location", site.base_path);
                send(ex, 301, null, null);
                return;
            }

            String host_header = ex.getRequestHeaders().getFirst("Host");
            if (host_header != null) site.last_seen_host = host_header;
            site.handler.handle(ex);
        } catch (Exception e) {
            utils.error_message("<white>Web handler error: " + e.getMessage(), e);
            ex.close();
        }
    }
}