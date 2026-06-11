package dev.opthardcore;

import dev.opthardcore.backup.BackupHandler;
import dev.opthardcore.backup.BackupService;
import dev.opthardcore.backup.handlers.ChestHandler;
import dev.opthardcore.backup.handlers.ClaimsHandler;
import dev.opthardcore.backup.handlers.EarnHandler;
import dev.opthardcore.backup.handlers.EconomyHandler;
import dev.opthardcore.backup.handlers.EssentialsHandler;
import dev.opthardcore.backup.handlers.InventoryHandler;
import dev.opthardcore.backup.handlers.PetsHandler;
import dev.opthardcore.backup.handlers.ShopsHandler;
import dev.opthardcore.backup.handlers.SpawnHandler;
import dev.opthardcore.ban.BanService;
import dev.opthardcore.commands.HardcoreAdminCommand;
import dev.opthardcore.commands.HardcoreCommand;
import dev.opthardcore.data.DataStore;
import dev.opthardcore.gui.HardcoreGuiListener;
import dev.opthardcore.listeners.DeathListener;
import dev.opthardcore.listeners.HardcorePvpListener;
import dev.opthardcore.listeners.NameTagJoinListener;
import dev.opthardcore.listeners.TierCommandListener;
import dev.opthardcore.listeners.TierEffectsListener;
import dev.opthardcore.listeners.TierInventoryListener;
import dev.opthardcore.util.BroadcastService;
import dev.opthardcore.util.HttpStatsServer;
import dev.opthardcore.util.InactivityService;
import dev.opthardcore.util.MemorialService;
import dev.opthardcore.util.StatsExporter;
import dev.opthardcore.visual.HardcorePlaceholders;
import dev.opthardcore.visual.NameTagService;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class HardcorePlugin extends JavaPlugin {

    private DataStore dataStore;
    private HardcoreManager hardcoreManager;
    private TierEnforcement tierEnforcement;
    private BackupService backupService;
    private BroadcastService broadcastService;
    private MemorialService memorialService;
    private StatsExporter statsExporter;
    private HardcoreApi hardcoreApi;
    private NameTagService nameTagService;
    private dev.opthardcore.visual.HardcoreClientVisuals clientVisuals;
    private dev.opthardcore.visual.LuckPermsIntegration luckPerms;
    private dev.opthardcore.visual.ResourcePackService resourcePackService;
    private dev.opthardcore.visual.HardcoreHeartsInjector heartsInjector;
    private dev.opthardcore.visual.DifficultySpoofer difficultySpoofer;
    private TierEffectsListener tierEffects;
    private HttpStatsServer httpServer;
    private InactivityService inactivityService;
    private BanService banService;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        dataStore = new DataStore(this);
        dataStore.load();

        hardcoreManager = new HardcoreManager(this, dataStore);
        tierEnforcement = new TierEnforcement(this);
        memorialService = new MemorialService(this);
        statsExporter = new StatsExporter(this, memorialService);
        hardcoreApi = new HardcoreApi(this);
        nameTagService = new NameTagService(this);
        clientVisuals = new dev.opthardcore.visual.HardcoreClientVisuals(this);
        luckPerms = new dev.opthardcore.visual.LuckPermsIntegration(this);
        resourcePackService = new dev.opthardcore.visual.ResourcePackService(this);
        heartsInjector = new dev.opthardcore.visual.HardcoreHeartsInjector(this);
        difficultySpoofer = new dev.opthardcore.visual.DifficultySpoofer(this);
        banService = new BanService(this);

        // Backup chain. Each handler self-detects its dependency via
        // isAvailable() — missing plugins → handler skipped, no errors.
        double postWipe = getConfig().getDouble("post-wipe-balance", 100.0);
        List<BackupHandler> handlers = new ArrayList<>();
        handlers.add(new InventoryHandler(getLogger()));
        handlers.add(new EconomyHandler(getLogger(), postWipe));
        handlers.add(new EssentialsHandler(getLogger()));
        handlers.add(new ClaimsHandler(getLogger()));
        handlers.add(new ChestHandler(getLogger()));
        handlers.add(new ShopsHandler(getLogger()));
        handlers.add(new PetsHandler(getLogger()));
        handlers.add(new EarnHandler(getLogger()));
        handlers.add(new SpawnHandler(getLogger()));
        backupService = new BackupService(this, Collections.unmodifiableList(handlers));

        broadcastService = new BroadcastService(this);

        // Listeners
        var pm = getServer().getPluginManager();
        pm.registerEvents(new HardcoreGuiListener(this), this);
        pm.registerEvents(new DeathListener(this), this);
        pm.registerEvents(new TierCommandListener(this), this);
        pm.registerEvents(new TierInventoryListener(this), this);
        pm.registerEvents(new HardcorePvpListener(this), this);
        pm.registerEvents(new NameTagJoinListener(this), this);
        pm.registerEvents(new dev.opthardcore.listeners.WorldCommandBlocker(this), this);
        tierEffects = new TierEffectsListener(this);
        pm.registerEvents(tierEffects, this);

        if (getConfig().getBoolean("http.enabled", true)) {
            httpServer = new HttpStatsServer(this);
            httpServer.start();
        }

        if (heartsInjector.isReady()) {
            pm.registerEvents(heartsInjector, this);
            getLogger().info("Hardcore-hearts NMS injector ready (per-player; relog required after /hardcore).");
        }

        nameTagService.applyAll();

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new HardcorePlaceholders(this).register();
            getLogger().info("Registered PlaceholderAPI expansion (use %hardcore_status% etc.).");
        }

        // Commands
        Objects.requireNonNull(getCommand("hardcore")).setExecutor(new HardcoreCommand(this));
        var admin = new HardcoreAdminCommand(this);
        Objects.requireNonNull(getCommand("hardcoreadmin")).setExecutor(admin);
        Objects.requireNonNull(getCommand("hardcoreadmin")).setTabCompleter(admin);

        // Periodic stats.json export every 5 minutes (also fired on every
        // state change via HardcoreManager / DeathListener).
        long periodTicks = 5L * 60L * 20L;
        Bukkit.getScheduler().runTaskTimer(this, statsExporter::exportNow, 100L, periodTicks);
        Bukkit.getScheduler().runTaskLater(this, statsExporter::exportNow, 60L);

        // Inactivity sweep: abandon hardcore mode for players who haven't
        // logged in for N days. First pass 60s after enable; repeats every
        // `inactivity-check-hours` hours.
        inactivityService = new InactivityService(this);
        if (inactivityService.enabled()) {
            long checkHours = Math.max(1L, getConfig().getLong("inactivity-check-hours", 6L));
            long checkTicks = checkHours * 3600L * 20L;
            Bukkit.getScheduler().runTaskLater(this,
                    () -> {
                        int n = inactivityService.sweep();
                        if (n > 0) getLogger().info("[inactivity] initial sweep abandoned " + n + " player(s)");
                    }, 20L * 60L);
            Bukkit.getScheduler().runTaskTimer(this,
                    () -> {
                        int n = inactivityService.sweep();
                        if (n > 0) getLogger().info("[inactivity] periodic sweep abandoned " + n + " player(s)");
                    }, checkTicks, checkTicks);
            getLogger().info("[inactivity] enabled (threshold=" + inactivityService.thresholdDays()
                    + "d, sweep every " + checkHours + "h)");
        }

        int active = 0;
        for (BackupHandler h : handlers) {
            boolean ok = h.isAvailable();
            getLogger().info("[handler] " + h.id() + ": " + (ok ? "active" : "skipped"));
            if (ok) active++;
        }

        getLogger().info("OptHardcore v" + getDescription().getVersion()
                + " enabled (" + active + "/" + handlers.size() + " backup handlers active, ban backend: "
                + banService.activeBackendName() + ").");
    }

    @Override
    public void onDisable() {
        if (httpServer != null) httpServer.stop();
        if (statsExporter != null) statsExporter.exportNow();
        if (dataStore != null) dataStore.save();
        getLogger().info("OptHardcore disabled.");
    }

    public DataStore dataStore() { return dataStore; }
    public HardcoreManager hardcoreManager() { return hardcoreManager; }
    public TierEnforcement tierEnforcement() { return tierEnforcement; }
    public BackupService backupService() { return backupService; }
    public BroadcastService broadcastService() { return broadcastService; }
    public MemorialService memorialService() { return memorialService; }
    public StatsExporter statsExporter() { return statsExporter; }
    public HardcoreApi hardcoreApi() { return hardcoreApi; }
    public NameTagService nameTagService() { return nameTagService; }
    public dev.opthardcore.visual.HardcoreClientVisuals clientVisuals() { return clientVisuals; }
    public dev.opthardcore.visual.LuckPermsIntegration luckPerms() { return luckPerms; }
    public dev.opthardcore.visual.ResourcePackService resourcePackService() { return resourcePackService; }
    public dev.opthardcore.visual.HardcoreHeartsInjector heartsInjector() { return heartsInjector; }
    public dev.opthardcore.visual.DifficultySpoofer difficultySpoofer() { return difficultySpoofer; }
    public TierEffectsListener tierEffects() { return tierEffects; }
    public InactivityService inactivityService() { return inactivityService; }
    public BanService banService() { return banService; }
}
