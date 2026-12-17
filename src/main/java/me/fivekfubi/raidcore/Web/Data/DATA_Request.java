package me.fivekfubi.raidcore.Web.Data;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DATA_Request {
    public HttpExchange exchange;
    public String method;
    public Map<String, String> params = new HashMap<>(); // ":name" segments
    public Map<String, String> query = new HashMap<>();
    public JsonObject body = new JsonObject();
    public UUID player = null; // null if not logged in
    public String token = null;
    public int status = 200;
}