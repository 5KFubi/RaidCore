package me.fivekfubi.raidcore.Web.Data;

import com.sun.net.httpserver.HttpServer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;

// One per port, shared by every site on that port
public class DATA_Server {
    public HttpServer server;
    public ThreadPoolExecutor pool;
    public Map<String, DATA_Site> sites = new ConcurrentHashMap<>(); // base path -> site
}