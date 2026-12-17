package me.fivekfubi.raidcore.Web.Data;

import com.google.gson.JsonElement;

/**
 * A single registered REST endpoint under a site's api path.
 */
public class DATA_Route {
    public String method;          // "GET" | "POST" | "PUT" | "DELETE"
    public String[] path_segments; // e.g. {"markers"} or {"markers", ":id"}
    public Boolean auth;           // null = use the site's "auth" setting
    public Logic logic;

    public DATA_Route(String method, String[] path_segments, Boolean auth, Logic logic) {
        this.method = method;
        this.path_segments = path_segments;
        this.auth = auth;
        this.logic = logic;
    }

    /**
     * Return null to have the site respond 404 "not found".
     * Any other JsonElement is sent with request.status (201 for POST, 200 otherwise).
     */
    @FunctionalInterface
    public interface Logic {
        JsonElement run(DATA_Request request) throws Exception;
    }
}