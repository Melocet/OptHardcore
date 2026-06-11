package dev.opthardcore.util;

import dev.opthardcore.HardcorePlugin;
import dev.opthardcore.data.HardcoreData;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Writes plugins/MelocetHardcore/stats.json on every state change so the
 * website can read live hardcore data.
 *
 * Format:
 *   {
 *     "generated_at": 1735000000000,
 *     "generated_at_iso": "2026-...",
 *     "active_hardcore": [...],
 *     "memorial": [...]
 *   }
 *
 * Hand-rolled JSON serializer to avoid dragging in a JSON library; the
 * shape is stable and tiny.
 */
public class StatsExporter {

    private final HardcorePlugin plugin;
    private final MemorialService memorial;
    private final File file;

    public StatsExporter(HardcorePlugin plugin, MemorialService memorial) {
        this.plugin = plugin;
        this.memorial = memorial;
        this.file = new File(plugin.getDataFolder(), "stats.json");
    }

    /** Run on the main thread (it reads OfflinePlayer + name caches). */
    public void exportNow() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::doExport);
    }

    private void doExport() {
        StringBuilder sb = new StringBuilder();
        long now = System.currentTimeMillis();
        sb.append("{\n");
        kvLong(sb, "  ", "generated_at", now, true);
        kvStr(sb, "  ", "generated_at_iso", Instant.ofEpochMilli(now).toString(), true);

        sb.append("  \"active_hardcore\": ");
        sb.append(activeJson()).append(",\n");

        sb.append("  \"memorial\": ");
        sb.append(memorialJson(20)).append("\n");

        sb.append("}\n");

        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            try (Writer w = new FileWriter(file)) {
                w.write(sb.toString());
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not write stats.json: " + ex.getMessage());
        }
    }

    /* ----------------------- active section ----------------------- */

    private String activeJson() {
        List<HardcoreData> active = new ArrayList<>();
        for (Map.Entry<java.util.UUID, HardcoreData> e : plugin.dataStore().all().entrySet()) {
            if (e.getValue().isActive()) active.add(e.getValue());
        }
        active.sort(Comparator.comparingInt(HardcoreData::survivedDays).reversed());

        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < active.size(); i++) {
            HardcoreData d = active.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {");
            kvStr(sb, "      ", "uuid", d.player().toString(), true);
            kvStr(sb, "      ", "name", playerName(d.player()), true);
            kvStr(sb, "      ", "tier", d.tier() == null ? "" : d.tier().name(), true);
            kvLong(sb, "      ", "entered_at", d.enteredAtMillis(), true);
            kvInt(sb, "      ", "days_survived", d.survivedDays(), true);
            kvBool(sb, "      ", "pvp_enabled", d.pvpEnabled(), true);
            sb.append("\n      \"modifiers\": [");
            int j = 0;
            for (var m : d.customModifiers()) {
                if (j++ > 0) sb.append(", ");
                sb.append('"').append(escape(m.name())).append('"');
            }
            sb.append("]\n    }");
        }
        if (!active.isEmpty()) sb.append("\n  ");
        sb.append("]");
        return sb.toString();
    }

    /* ----------------------- memorial section ----------------------- */

    private String memorialJson(int limit) {
        List<MemorialService.Entry> deaths = memorial.recent(limit);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < deaths.size(); i++) {
            MemorialService.Entry m = deaths.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {");
            kvStr(sb, "      ", "uuid", m.uuid(), true);
            kvStr(sb, "      ", "name", m.name(), true);
            kvLong(sb, "      ", "died_at", m.diedAt(), true);
            kvStr(sb, "      ", "tier", m.tier(), true);
            kvInt(sb, "      ", "survived_days", m.survivedDays(), true);
            sb.append("\n      \"location\": {");
            kvStr(sb, "        ", "world", m.world(), true);
            kvInt(sb, "        ", "x", m.x(), true);
            kvInt(sb, "        ", "z", m.z(), false);
            sb.append("\n      }\n    }");
        }
        if (!deaths.isEmpty()) sb.append("\n  ");
        sb.append("]");
        return sb.toString();
    }

    /* ----------------------- json helpers ----------------------- */

    private static void kvStr(StringBuilder sb, String indent, String key, String val, boolean trailingComma) {
        sb.append("\n").append(indent).append('"').append(key).append("\": \"").append(escape(val)).append("\"")
                .append(trailingComma ? "," : "");
    }

    private static void kvLong(StringBuilder sb, String indent, String key, long val, boolean trailingComma) {
        sb.append("\n").append(indent).append('"').append(key).append("\": ").append(val)
                .append(trailingComma ? "," : "");
    }

    private static void kvInt(StringBuilder sb, String indent, String key, int val, boolean trailingComma) {
        sb.append("\n").append(indent).append('"').append(key).append("\": ").append(val)
                .append(trailingComma ? "," : "");
    }

    private static void kvBool(StringBuilder sb, String indent, String key, boolean val, boolean trailingComma) {
        sb.append("\n").append(indent).append('"').append(key).append("\": ").append(val)
                .append(trailingComma ? "," : "");
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String playerName(java.util.UUID id) {
        Player on = Bukkit.getPlayer(id);
        if (on != null) return on.getName();
        @SuppressWarnings("deprecation")
        OfflinePlayer off = Bukkit.getOfflinePlayer(id);
        String n = off.getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }
}
