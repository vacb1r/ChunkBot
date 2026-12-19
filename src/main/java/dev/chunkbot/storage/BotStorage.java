package dev.chunkbot.storage;

import dev.chunkbot.model.BotProfile;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class BotStorage {

    private final JavaPlugin plugin;
    private final File file;
    private int nextAutoIndex = 1;

    public BotStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bots.yml");
    }

    public Map<String, BotProfile> loadAll() {
        Map<String, BotProfile> loaded = new LinkedHashMap<>();
        if (!file.exists()) {
            return loaded;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        this.nextAutoIndex = Math.max(1, yaml.getInt("next-auto-index", 1));

        ConfigurationSection botsSection = yaml.getConfigurationSection("bots");
        if (botsSection == null) {
            return loaded;
        }

        boolean defTarget = plugin.getConfig().getBoolean("defaults.mob-targetable", true);
        boolean defInvuln = plugin.getConfig().getBoolean("defaults.invulnerable", true);
        boolean defUnpush = plugin.getConfig().getBoolean("defaults.unpushable", true);
        boolean defPickup = plugin.getConfig().getBoolean("defaults.pickup-items", false);
        boolean defSleep = plugin.getConfig().getBoolean("defaults.ignore-sleep", true);
        boolean defSneak = plugin.getConfig().getBoolean("defaults.sneaking", false);
        boolean defInvis = plugin.getConfig().getBoolean("defaults.invisible", false);
        boolean defAttack = plugin.getConfig().getBoolean("defaults.auto-attack", false);
        int defAttackTicks = plugin.getConfig().getInt("defaults.attack-interval-ticks", 24);
        boolean defUse = plugin.getConfig().getBoolean("defaults.auto-use", false);
        int defUseTicks = plugin.getConfig().getInt("defaults.use-interval-ticks", 10);
        boolean defLook = plugin.getConfig().getBoolean("defaults.look-at-players", false);

        for (String key : botsSection.getKeys(false)) {
            ConfigurationSection sec = botsSection.getConfigurationSection(key);
            if (sec == null) {
                continue;
            }
            try {
                String id = key.toLowerCase(Locale.ROOT);
                String name = sec.getString("name", key);
                String uuidRaw = sec.getString("uuid");
                UUID uuid = uuidRaw != null ? UUID.fromString(uuidRaw) : BotProfile.generateBotUuid(id);

                String ownerUuidRaw = sec.getString("owner-uuid");
                UUID ownerUuid = ownerUuidRaw != null && !ownerUuidRaw.isBlank() ? UUID.fromString(ownerUuidRaw) : null;
                String ownerName = sec.getString("owner-name", "Bilinmiyor");

                String worldName = sec.getString("world", "world");
                double x = sec.getDouble("x");
                double y = sec.getDouble("y");
                double z = sec.getDouble("z");
                float yaw = (float) sec.getDouble("yaw");
                float pitch = (float) sec.getDouble("pitch");

                String skinValue = sec.getString("skin-value");
                String skinSignature = sec.getString("skin-signature");
                boolean active = sec.getBoolean("active", false);
                long createdAt = sec.getLong("created-at", System.currentTimeMillis());

                boolean mobTargetable = sec.getBoolean("mob-targetable", defTarget);
                boolean invulnerable = sec.getBoolean("invulnerable", defInvuln);
                boolean unpushable = sec.getBoolean("unpushable", defUnpush);
                boolean pickupItems = sec.getBoolean("pickup-items", defPickup);
                boolean ignoreSleep = sec.getBoolean("ignore-sleep", defSleep);
                boolean sneaking = sec.getBoolean("sneaking", defSneak);
                boolean invisible = sec.getBoolean("invisible", defInvis);

                boolean autoAttack = sec.getBoolean("auto-attack", defAttack);
                int attackTicks = sec.getInt("attack-interval-ticks", defAttackTicks);
                boolean autoUse = sec.getBoolean("auto-use", defUse);
                int useTicks = sec.getInt("use-interval-ticks", defUseTicks);
                boolean lookAtPlayers = sec.getBoolean("look-at-players", defLook);
                long autoOffAt = sec.getLong("auto-off-at", 0L);

                BotProfile profile = new BotProfile(
                        id, name, uuid, ownerUuid, ownerName,
                        worldName, x, y, z, yaw, pitch,
                        skinValue, skinSignature, active, createdAt,
                        mobTargetable, invulnerable, unpushable,
                        pickupItems, ignoreSleep, sneaking, invisible,
                        autoAttack, attackTicks, autoUse, useTicks,
                        lookAtPlayers, autoOffAt
                );

                ConfigurationSection invSec = sec.getConfigurationSection("inventory");
                if (invSec != null) {
                    profile.setMainHand(invSec.getItemStack("main-hand"));
                    profile.setOffHand(invSec.getItemStack("off-hand"));

                    ItemStack[] armor = new ItemStack[4];
                    ConfigurationSection armorSec = invSec.getConfigurationSection("armor");
                    if (armorSec != null) {
                        for (int i = 0; i < 4; i++) {
                            armor[i] = armorSec.getItemStack(String.valueOf(i));
                        }
                    }
                    profile.setArmor(armor);

                    ItemStack[] bag = new ItemStack[27];
                    ConfigurationSection bagSec = invSec.getConfigurationSection("bag");
                    if (bagSec != null) {
                        for (int i = 0; i < 27; i++) {
                            bag[i] = bagSec.getItemStack(String.valueOf(i));
                        }
                    }
                    profile.setBag(bag);
                }

                loaded.put(id, profile);
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Failed to read bot record: " + key, ex);
            }
        }
        return loaded;
    }

    public synchronized void saveAll(Collection<BotProfile> profiles) {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data folder.");
        }

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("next-auto-index", this.nextAutoIndex);

        ConfigurationSection botsSection = yaml.createSection("bots");
        for (BotProfile profile : profiles) {
            ConfigurationSection sec = botsSection.createSection(profile.getId());
            sec.set("name", profile.getName());
            sec.set("uuid", profile.getUuid().toString());
            sec.set("owner-uuid", profile.getOwnerUuid() != null ? profile.getOwnerUuid().toString() : "");
            sec.set("owner-name", profile.getOwnerName());
            sec.set("world", profile.getWorldName());
            sec.set("x", profile.getX());
            sec.set("y", profile.getY());
            sec.set("z", profile.getZ());
            sec.set("yaw", profile.getYaw());
            sec.set("pitch", profile.getPitch());
            sec.set("skin-value", profile.getSkinValue());
            sec.set("skin-signature", profile.getSkinSignature());
            sec.set("active", profile.isActive());
            sec.set("created-at", profile.getCreatedAt());
            sec.set("mob-targetable", profile.isMobTargetable());
            sec.set("invulnerable", profile.isInvulnerable());
            sec.set("unpushable", profile.isUnpushable());
            sec.set("pickup-items", profile.isPickupItems());
            sec.set("ignore-sleep", profile.isIgnoreSleep());
            sec.set("sneaking", profile.isSneaking());
            sec.set("invisible", profile.isInvisible());
            sec.set("auto-attack", profile.isAutoAttack());
            sec.set("attack-interval-ticks", profile.getAttackIntervalTicks());
            sec.set("auto-use", profile.isAutoUse());
            sec.set("use-interval-ticks", profile.getUseIntervalTicks());
            sec.set("look-at-players", profile.isLookAtPlayers());
            sec.set("auto-off-at", profile.getAutoOffAt());

            ConfigurationSection invSec = sec.createSection("inventory");
            if (profile.getMainHand() != null) {
                invSec.set("main-hand", profile.getMainHand());
            }
            if (profile.getOffHand() != null) {
                invSec.set("off-hand", profile.getOffHand());
            }

            ItemStack[] armor = profile.getArmor();
            ConfigurationSection armorSec = invSec.createSection("armor");
            for (int i = 0; i < armor.length; i++) {
                if (armor[i] != null) {
                    armorSec.set(String.valueOf(i), armor[i]);
                }
            }

            ItemStack[] bag = profile.getBag();
            ConfigurationSection bagSec = invSec.createSection("bag");
            for (int i = 0; i < bag.length; i++) {
                if (bag[i] != null) {
                    bagSec.set(String.valueOf(i), bag[i]);
                }
            }
        }

        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save bots.yml.", ex);
        }
    }

    public int getAndIncrementAutoIndex() {
        return nextAutoIndex++;
    }
}
