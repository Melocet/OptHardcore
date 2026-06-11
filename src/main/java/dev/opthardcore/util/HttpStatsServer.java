package dev.opthardcore.util;

import dev.opthardcore.HardcorePlugin;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Tiny embedded JSON-over-HTTP server that exposes stats.json for the
 * SplitCraft website. Uses the JDK's built-in {@link HttpServer} so no
 * extra dependencies are needed.
 *
 * Endpoints:
 *   GET /hardcore/stats   - the latest stats.json content (cache-busted)
 *
 * Config keys:
 *   http.enabled (default true)
 *   http.port    (default 8081)
 *   http.bind    (default 0.0.0.0)
 *
 * The MC host's firewall must allow the chosen port. The website does its
 * own 60s caching on top of this so request volume is trivial.
 */
public class HttpStatsServer {

    private final HardcorePlugin plugin;
    private HttpServer server;

    public HttpStatsServer(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("http.enabled", true)) {
            plugin.getLogger().info("[http] disabled in config (http.enabled=false)");
            return;
        }
        int port = plugin.getConfig().getInt("http.port", 8081);
        String bind = plugin.getConfig().getString("http.bind", "0.0.0.0");
        try {
            server = HttpServer.create(new InetSocketAddress(bind, port), 0);
            server.createContext("/hardcore/stats", ex -> {
                if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
                    ex.sendResponseHeaders(405, -1);
                    ex.close();
                    return;
                }
                byte[] body = readStatsJson();
                ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
                ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
                ex.getResponseHeaders().add("Cache-Control", "public, max-age=15");
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(body); }
            });
            server.createContext("/hardcore/health", ex -> {
                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(body); }
            });
            // Use a single daemon thread - request volume is tiny.
            server.setExecutor(java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "MelocetHardcore-HTTP");
                t.setDaemon(true);
                return t;
            }));
            server.start();
            plugin.getLogger().info("[http] serving stats.json on " + bind + ":" + port + "/hardcore/stats");
        } catch (IOException ex) {
            plugin.getLogger().warning("[http] could not bind " + bind + ":" + port + ": " + ex.getMessage());
            server = null;
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
            plugin.getLogger().info("[http] stopped");
        }
    }

    private byte[] readStatsJson() {
        try {
            java.io.File f = new java.io.File(plugin.getDataFolder(), "stats.json");
            if (!f.exists()) return "{\"active_hardcore\":[],\"memorial\":[]}".getBytes(StandardCharsets.UTF_8);
            return Files.readAllBytes(f.toPath());
        } catch (IOException ex) {
            return ("{\"error\":\"" + ex.getMessage().replace('"', '\'') + "\"}").getBytes(StandardCharsets.UTF_8);
        }
    }
}
