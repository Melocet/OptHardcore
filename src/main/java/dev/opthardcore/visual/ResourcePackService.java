package dev.opthardcore.visual;

import dev.opthardcore.HardcorePlugin;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.net.URI;
import java.util.UUID;

/**
 * Per-player resource pack pusher. When a player enters hardcore mode,
 * we ask their client to download + apply a small pack that overrides
 * the heart sprites with hardcore-style ones. When they leave hardcore,
 * we remove the pack so vanilla hearts return.
 *
 * Config keys (all optional - skip if URL is empty):
 *   resource-pack.enabled: true
 *   resource-pack.url: https://splitcraft.net/packs/hardcore-hearts.zip
 *   resource-pack.sha1: 40-char hex
 *   resource-pack.prompt: 'Hardcore hearts texture'
 *   resource-pack.required: false   (true = client must accept or get kicked)
 *
 * The pack UUID is derived from the URL so applying twice with the same
 * URL is idempotent and removing always targets exactly our pack.
 */
public class ResourcePackService {

    private final HardcorePlugin plugin;

    public ResourcePackService(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    public void apply(Player p) {
        if (!plugin.getConfig().getBoolean("resource-pack.enabled", false)) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        if (url == null || url.isEmpty()) {
            plugin.getLogger().fine("resource-pack.url empty - skipping pack apply");
            return;
        }
        if (sha1 == null || sha1.isEmpty()) {
            plugin.getLogger().warning("resource-pack.sha1 empty - Paper will reject the pack. Configure SHA-1.");
            return;
        }

        try {
            UUID id = packUuid(url);
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo()
                    .id(id)
                    .uri(URI.create(url))
                    .hash(sha1)
                    .build();
            ResourcePackRequest req = ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .required(plugin.getConfig().getBoolean("resource-pack.required", false))
                    .prompt(Component.text(
                            plugin.getConfig().getString("resource-pack.prompt", "Hardcore hearts texture")))
                    .replace(false)
                    .build();
            p.sendResourcePacks(req);
        } catch (Exception ex) {
            plugin.getLogger().warning("[resource-pack] apply failed for " + p.getName()
                    + ": " + ex.getMessage());
        }
    }

    public void remove(Player p) {
        if (!plugin.getConfig().getBoolean("resource-pack.enabled", false)) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        if (url == null || url.isEmpty()) return;
        try {
            p.removeResourcePack(packUuid(url));
        } catch (Exception ex) {
            plugin.getLogger().fine("[resource-pack] remove failed for " + p.getName()
                    + " (probably no active pack): " + ex.getMessage());
        }
    }

    private static UUID packUuid(String url) {
        return UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
