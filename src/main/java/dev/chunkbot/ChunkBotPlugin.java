package dev.chunkbot;

import dev.chunkbot.command.BotCommand;
import dev.chunkbot.gui.BotGuiManager;
import dev.chunkbot.listener.BotProtectionListener;
import dev.chunkbot.manager.BotManager;
import dev.chunkbot.nms.FakePlayerSpawner;
import dev.chunkbot.storage.BotStorage;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class ChunkBotPlugin extends JavaPlugin {

    private BotManager botManager;
    private BotGuiManager guiManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateLegacyConfig();

        BotStorage storage = new BotStorage(this);
        FakePlayerSpawner spawner = new FakePlayerSpawner(this);
        this.botManager = new BotManager(this, storage, spawner);
        this.guiManager = new BotGuiManager(this, this.botManager);

        getServer().getPluginManager().registerEvents(new BotProtectionListener(this, this.botManager), this);
        getServer().getPluginManager().registerEvents(this.guiManager, this);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            BotCommand botCommand = new BotCommand(this, this.botManager, this.guiManager);
            event.registrar().register(
                    "bot",
                    "Manage AFK bots / AFK botlarını yönet",
                    List.of("chunkbot", "afknpc", "npcbot"),
                    botCommand
            );
        });

        this.botManager.initialize();
        getLogger().info("ChunkBot v" + getPluginMeta().getVersion() + " enabled (Paper 26.2, EN/TR)");
    }

    @Override
    public void onDisable() {
        if (this.guiManager != null) {
            this.guiManager.closeAllOpenMenus();
        }
        if (this.botManager != null) {
            this.botManager.shutdownAllForDisable();
        }
        getLogger().info("ChunkBot disabled.");
    }

    private void migrateLegacyConfig() {
        int version = getConfig().getInt("config-version", 1);
        if (version < 2) {
            if (getConfig().getInt("limits.max-active-total", 10) == 10) {
                getConfig().set("limits.max-active-total", -1);
            }
            if (getConfig().getInt("limits.max-saved-per-player", 5) == 5) {
                getConfig().set("limits.max-saved-per-player", -1);
            }
            if (!getConfig().contains("defaults.auto-attack")) {
                getConfig().set("defaults.auto-attack", false);
            }
            if (!getConfig().contains("defaults.attack-interval-ticks")) {
                getConfig().set("defaults.attack-interval-ticks", 24);
            }
            if (!getConfig().contains("defaults.auto-use")) {
                getConfig().set("defaults.auto-use", false);
            }
            if (!getConfig().contains("defaults.use-interval-ticks")) {
                getConfig().set("defaults.use-interval-ticks", 10);
            }
            if (!getConfig().contains("defaults.look-at-players")) {
                getConfig().set("defaults.look-at-players", false);
            }
            getConfig().set("config-version", 2);
            saveConfig();
            getLogger().info("Migrated legacy config.yml to version 2. Check bot limits (-1 means unlimited).");
        }
    }

    public BotManager getBotManager() {
        return botManager;
    }

    public boolean isOpOnly() {
        return getConfig().getBoolean("permissions.op-only", false);
    }

    public boolean isPreventPhantoms() {
        return getConfig().getBoolean("protection.prevent-phantoms", true);
    }
}
