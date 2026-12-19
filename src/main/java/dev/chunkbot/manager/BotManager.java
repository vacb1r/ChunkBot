package dev.chunkbot.manager;

import dev.chunkbot.Lang;
import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.model.BotProfile;
import dev.chunkbot.nms.FakePlayerSpawner;
import dev.chunkbot.nms.FakePlayerSpawner.ActiveBotInstance;
import dev.chunkbot.nms.SkinFetcher;
import dev.chunkbot.nms.SkinFetcher.SkinData;
import dev.chunkbot.storage.BotStorage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BotManager {

    private final ChunkBotPlugin plugin;
    private final BotStorage storage;
    private final FakePlayerSpawner spawner;

    private final Map<String, BotProfile> profilesById = new LinkedHashMap<>();
    private final Map<UUID, BotProfile> profilesByUuid = new ConcurrentHashMap<>();
    private final Map<String, ActiveBotInstance> activeById = new ConcurrentHashMap<>();
    private final Set<UUID> knownBotUuids = ConcurrentHashMap.newKeySet();

    public BotManager(ChunkBotPlugin plugin, BotStorage storage, FakePlayerSpawner spawner) {
        this.plugin = plugin;
        this.storage = storage;
        this.spawner = spawner;
    }

    public record ActionResult(boolean success, String message, BotProfile profile) {
    }

    public void initialize() {
        profilesById.clear();
        profilesByUuid.clear();
        knownBotUuids.clear();

        Map<String, BotProfile> loaded = storage.loadAll();
        for (Map.Entry<String, BotProfile> entry : loaded.entrySet()) {
            BotProfile profile = entry.getValue();
            profilesById.put(entry.getKey(), profile);
            profilesByUuid.put(profile.getUuid(), profile);
            knownBotUuids.add(profile.getUuid());
        }

        boolean restoreActive = plugin.getConfig().getBoolean("lifecycle.restore-active-on-startup", true);
        if (restoreActive) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                int restored = 0;
                long now = System.currentTimeMillis();
                for (BotProfile profile : profilesById.values()) {
                    if (profile.getAutoOffAt() > 0L && now >= profile.getAutoOffAt()) {
                        profile.setAutoOffAt(0L);
                        profile.setActive(false);
                        continue;
                    }
                    if (profile.isActive()) {
                        try {
                            ActiveBotInstance instance = spawner.spawnBot(profile);
                            activeById.put(profile.getId(), instance);
                            restored++;
                        } catch (Exception ex) {
                            profile.setActive(false);
                            plugin.getLogger().warning("Could not restore bot (" + profile.getName() + "): " + ex.getMessage());
                        }
                    }
                }
                if (restored > 0) {
                    plugin.getLogger().info(restored + " bot(s) restored at startup.");
                }
                saveProfiles();
            }, 20L);
        } else {
            for (BotProfile profile : profilesById.values()) {
                profile.setActive(false);
            }
            saveProfiles();
        }

        // Her 1 saniyede bir zamanlayici kontrolu; her 5 saniyede bir TAB [BOT] etiket tazelemesi
        Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int seconds = 0;

            @Override
            public void run() {
                seconds++;
                checkAutoOffTimers();
                if (seconds % 5 == 0) {
                    refreshTabNamesForAllActive();
                }
                if (seconds % 60 == 0) {
                    syncActiveInventoriesToProfiles();
                    saveProfiles();
                }
            }
        }, 20L, 20L);
    }

    private void checkAutoOffTimers() {
        long now = System.currentTimeMillis();
        List<BotProfile> expired = new ArrayList<>();
        for (BotProfile profile : profilesById.values()) {
            if (profile.getAutoOffAt() > 0L && now >= profile.getAutoOffAt()) {
                expired.add(profile);
            }
        }
        if (expired.isEmpty()) {
            return;
        }
        for (BotProfile profile : expired) {
            profile.setAutoOffAt(0L);
            ActiveBotInstance inst = activeById.remove(profile.getId());
            if (inst != null) {
                spawner.despawnBot(inst, profile);
            }
            profile.setActive(false);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!isBotUuid(online.getUniqueId())) {
                    Lang.send(online, true, "timer.expired", profile.getName());
                }
            }
        }
        saveProfiles();
    }

    public void refreshTabNamesForAllActive() {
        for (Map.Entry<String, ActiveBotInstance> entry : activeById.entrySet()) {
            BotProfile profile = profilesById.get(entry.getKey());
            if (profile != null) {
                spawner.broadcastTabDisplayName(entry.getValue().player(), profile);
            }
        }
    }

    public void syncActiveInventoryToProfile(BotProfile profile) {
        if (profile == null) {
            return;
        }
        ActiveBotInstance inst = activeById.get(profile.getId());
        if (inst != null) {
            spawner.saveEquipmentFromPlayer(inst.player(), profile);
        }
    }

    public void pushProfileInventoryToActiveBot(BotProfile profile) {
        if (profile == null) {
            return;
        }
        ActiveBotInstance inst = activeById.get(profile.getId());
        if (inst != null) {
            spawner.loadEquipmentIntoPlayer(inst.player(), profile);
        }
        saveProfiles();
    }

    private void syncActiveInventoriesToProfiles() {
        for (Map.Entry<String, ActiveBotInstance> entry : activeById.entrySet()) {
            BotProfile profile = profilesById.get(entry.getKey());
            if (profile != null) {
                spawner.saveEquipmentFromPlayer(entry.getValue().player(), profile);
            }
        }
    }

    public void shutdownAllForDisable() {
        for (Map.Entry<String, ActiveBotInstance> entry : activeById.entrySet()) {
            BotProfile profile = profilesById.get(entry.getKey());
            knownBotUuids.add(entry.getValue().player().getUUID());
            spawner.despawnBot(entry.getValue(), profile);
        }
        activeById.clear();
        saveProfiles();
    }

    public boolean isBotUuid(UUID uuid) {
        return uuid != null && knownBotUuids.contains(uuid);
    }

    public BotProfile getProfileByUuid(UUID uuid) {
        return uuid != null ? profilesByUuid.get(uuid) : null;
    }

    public boolean isActiveBot(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        for (ActiveBotInstance inst : activeById.values()) {
            if (inst.player().getUUID().equals(uuid)) {
                return true;
            }
        }
        return false;
    }

    public boolean isBotActive(String id) {
        return id != null && activeById.containsKey(id.toLowerCase(Locale.ROOT));
    }

    public Collection<BotProfile> getAllProfiles() {
        return Collections.unmodifiableCollection(profilesById.values());
    }

    public BotProfile getProfile(String nameOrId) {
        if (nameOrId == null) {
            return null;
        }
        BotProfile direct = profilesById.get(nameOrId.toLowerCase(Locale.ROOT));
        if (direct != null) {
            return direct;
        }
        return profilesById.get(sanitizeBotName(nameOrId).toLowerCase(Locale.ROOT));
    }

    public int getActiveCount() {
        return activeById.size();
    }

    public boolean canManage(CommandSender sender, BotProfile profile) {
        if (sender.isOp() || sender.hasPermission("chunkbot.admin")) {
            return true;
        }
        if (plugin.getConfig().getBoolean("permissions.shared-control", true)) {
            return true;
        }
        if (sender instanceof Player player && profile.getOwnerUuid() != null) {
            return profile.getOwnerUuid().equals(player.getUniqueId());
        }
        return false;
    }

    public ActionResult createBot(Player creator, String requestedName, String optionalSkinOwner) {
        boolean bypassLimits = creator.isOp() || creator.hasPermission("chunkbot.admin");

        int maxActive = plugin.getConfig().getInt("limits.max-active-total", -1);
        if (!bypassLimits && maxActive >= 0 && activeById.size() >= maxActive) {
            return new ActionResult(false, Lang.of(creator).t("limit.active", maxActive), null);
        }

        int maxPerPlayer = plugin.getConfig().getInt("limits.max-saved-per-player", -1);
        if (!bypassLimits && maxPerPlayer >= 0) {
            long ownedCount = profilesById.values().stream()
                    .filter(p -> creator.getUniqueId().equals(p.getOwnerUuid()))
                    .count();
            if (ownedCount >= maxPerPlayer) {
                return new ActionResult(false, Lang.of(creator).t("limit.owner", maxPerPlayer), null);
            }
        }

        String finalName;
        if (requestedName == null || requestedName.isBlank()) {
            finalName = generateNextAutoName();
        } else {
            finalName = sanitizeBotName(requestedName);
            if (finalName.length() < 2 || finalName.length() > 16) {
                return new ActionResult(false, Lang.of(creator).t("invalid.name"), null);
            }
        }

        String id = finalName.toLowerCase(Locale.ROOT);
        if (profilesById.containsKey(id)) {
            return new ActionResult(false, Lang.of(creator).t("duplicate", finalName), null);
        }

        Player existingOnline = Bukkit.getPlayerExact(finalName);
        if (existingOnline != null && !isBotUuid(existingOnline.getUniqueId())) {
            return new ActionResult(false, Lang.of(creator).t("online"), null);
        }

        SkinData initialSkin = null;
        String asyncSkinLookupTarget = null;
        if (optionalSkinOwner != null && !optionalSkinOwner.isBlank()) {
            Player onlineSkinTarget = Bukkit.getPlayerExact(optionalSkinOwner);
            if (onlineSkinTarget != null) {
                initialSkin = SkinFetcher.extractFromOnlinePlayer(onlineSkinTarget);
            }
            if (initialSkin == null || !initialSkin.isValid()) {
                asyncSkinLookupTarget = optionalSkinOwner.trim();
            }
        } else {
            initialSkin = SkinFetcher.extractFromOnlinePlayer(creator);
            if (initialSkin == null || !initialSkin.isValid()) {
                asyncSkinLookupTarget = creator.getName();
            }
        }

        Location loc = creator.getLocation();
        UUID botUuid = BotProfile.generateBotUuid(id);
        knownBotUuids.add(botUuid);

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

        BotProfile profile = new BotProfile(
                id,
                finalName,
                botUuid,
                creator.getUniqueId(),
                creator.getName(),
                loc.getWorld().getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                loc.getYaw(),
                loc.getPitch(),
                initialSkin != null ? initialSkin.value() : null,
                initialSkin != null ? initialSkin.signature() : null,
                true,
                System.currentTimeMillis(),
                defTarget,
                defInvuln,
                defUnpush,
                defPickup,
                defSleep,
                defSneak,
                defInvis,
                defAttack,
                defAttackTicks,
                defUse,
                defUseTicks,
                defLook,
                0L
        );

        try {
            ActiveBotInstance instance = spawner.spawnBot(profile);
            profilesById.put(id, profile);
            profilesByUuid.put(botUuid, profile);
            activeById.put(id, instance);
            saveProfiles();
        } catch (Exception ex) {
            knownBotUuids.remove(botUuid);
            plugin.getLogger().severe("Failed to create bot: " + ex.getMessage());
            ex.printStackTrace();
            return new ActionResult(false, Lang.of(creator).t("failed.create"), null);
        }

        if (asyncSkinLookupTarget != null) {
            final String targetSkinName = asyncSkinLookupTarget;
            SkinFetcher.fetchByUsernameAsync(targetSkinName).thenAccept(fetchedSkin -> {
                if (fetchedSkin != null && fetchedSkin.isValid()) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        BotProfile current = profilesByUuid.get(botUuid);
                        if (current == null) {
                            return;
                        }
                        current.setSkin(fetchedSkin.value(), fetchedSkin.signature());
                        saveProfiles();
                        if (activeById.containsKey(current.getId())) {
                            respawnActiveBot(current);
                        }
                    });
                }
            });
        }

        return new ActionResult(true, Lang.of(creator).t("created", finalName), profile);
    }

    public ActionResult activateBot(CommandSender sender, String nameOrId) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("notFound", nameOrId), null);
        }
        if (!canManage(sender, profile)) {
            return new ActionResult(false, Lang.of(sender).t("denied.owner", profile.getOwnerName()), profile);
        }
        if (activeById.containsKey(profile.getId())) {
            return new ActionResult(false, Lang.of(sender).t("already.on", profile.getName()), profile);
        }

        boolean bypassLimits = sender.isOp() || sender.hasPermission("chunkbot.admin");
        int maxActive = plugin.getConfig().getInt("limits.max-active-total", -1);
        if (!bypassLimits && maxActive >= 0 && activeById.size() >= maxActive) {
            return new ActionResult(false, Lang.of(sender).t("limit.active", maxActive), profile);
        }

        Player existingOnline = Bukkit.getPlayerExact(profile.getName());
        if (existingOnline != null && !isBotUuid(existingOnline.getUniqueId())) {
            return new ActionResult(false, Lang.of(sender).t("online"), profile);
        }

        try {
            knownBotUuids.add(profile.getUuid());
            profilesByUuid.put(profile.getUuid(), profile);
            ActiveBotInstance instance = spawner.spawnBot(profile);
            activeById.put(profile.getId(), instance);
            profile.setActive(true);
            saveProfiles();
            return new ActionResult(true, Lang.of(sender).t("started", profile.getName()), profile);
        } catch (Exception ex) {
            plugin.getLogger().severe("Failed to activate bot: " + ex.getMessage());
            return new ActionResult(false, Lang.of(sender).t("failed.start"), profile);
        }
    }

    public ActionResult deactivateBot(CommandSender sender, String nameOrId) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("notFound", nameOrId), null);
        }
        if (!canManage(sender, profile)) {
            return new ActionResult(false, Lang.of(sender).t("denied.owner", profile.getOwnerName()), profile);
        }

        ActiveBotInstance instance = activeById.remove(profile.getId());
        if (instance == null && !profile.isActive()) {
            return new ActionResult(false, Lang.of(sender).t("already.off", profile.getName()), profile);
        }

        if (instance != null) {
            spawner.despawnBot(instance, profile);
        }
        profile.setActive(false);
        profile.setAutoOffAt(0L);
        saveProfiles();
        return new ActionResult(true, Lang.of(sender).t("stopped", profile.getName()), profile);
    }

    public ActionResult toggleBot(CommandSender sender, String nameOrId) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("notFound", nameOrId), null);
        }
        if (isBotActive(profile.getId())) {
            return deactivateBot(sender, profile.getId());
        } else {
            return activateBot(sender, profile.getId());
        }
    }

    public ActionResult renameBot(CommandSender sender, String oldIdOrName, String requestedNewName) {
        BotProfile profile = getProfile(oldIdOrName);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("missing"), null);
        }
        if (!canManage(sender, profile)) {
            return new ActionResult(false, Lang.of(sender).t("denied.edit"), profile);
        }

        String cleanName = sanitizeBotName(requestedNewName);
        if (cleanName.length() < 2 || cleanName.length() > 16) {
            return new ActionResult(false, Lang.of(sender).t("invalid.name"), profile);
        }

        String newId = cleanName.toLowerCase(Locale.ROOT);
        if (!newId.equals(profile.getId()) && profilesById.containsKey(newId)) {
            return new ActionResult(false, Lang.of(sender).t("duplicate", cleanName), profile);
        }

        Player existingOnline = Bukkit.getPlayerExact(cleanName);
        if (existingOnline != null && !isBotUuid(existingOnline.getUniqueId())) {
            return new ActionResult(false, Lang.of(sender).t("online"), profile);
        }

        String oldId = profile.getId();
        boolean wasActive = activeById.containsKey(oldId);
        if (wasActive) {
            ActiveBotInstance oldInst = activeById.remove(oldId);
            if (oldInst != null) {
                spawner.despawnBot(oldInst, profile);
            }
        }

        profilesById.remove(oldId);
        profile.setIdAndName(newId, cleanName);
        profilesById.put(newId, profile);

        if (wasActive) {
            ActiveBotInstance fresh = spawner.spawnBot(profile);
            activeById.put(newId, fresh);
        }
        saveProfiles();
        return new ActionResult(true, Lang.of(sender).t("renamed", cleanName), profile);
    }

    public ActionResult moveBotHere(Player player, String nameOrId) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(player).t("notFound", nameOrId), null);
        }
        if (!canManage(player, profile)) {
            return new ActionResult(false, Lang.of(player).t("denied.owner", profile.getOwnerName()), profile);
        }

        Location loc = player.getLocation();
        profile.setLocation(loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());

        if (activeById.containsKey(profile.getId())) {
            respawnActiveBot(profile);
        }
        saveProfiles();
        return new ActionResult(true, Lang.of(player).t("moved", profile.getName()), profile);
    }

    public ActionResult copyCreatorSkin(Player player, BotProfile profile) {
        if (!canManage(player, profile)) {
            return new ActionResult(false, Lang.of(player).t("denied.edit"), profile);
        }
        SkinData direct = SkinFetcher.extractFromOnlinePlayer(player);
        if (direct != null && direct.isValid()) {
            profile.setSkin(direct.value(), direct.signature());
            saveProfiles();
            if (activeById.containsKey(profile.getId())) {
                respawnActiveBot(profile);
            }
            return new ActionResult(true, Lang.of(player).t("skin.copied", profile.getName()), profile);
        }
        return updateBotSkin(player, profile.getId(), player.getName());
    }

    public ActionResult updateBotSkin(CommandSender sender, String nameOrId, String skinOwnerName) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("notFound", nameOrId), null);
        }
        if (!canManage(sender, profile)) {
            return new ActionResult(false, Lang.of(sender).t("denied.edit"), profile);
        }

        SkinFetcher.fetchByUsernameAsync(skinOwnerName).thenAccept(skinData -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (skinData == null || !skinData.isValid()) {
                    Lang.send(sender, false, "skin.missing", skinOwnerName);
                    return;
                }
                profile.setSkin(skinData.value(), skinData.signature());
                saveProfiles();
                if (activeById.containsKey(profile.getId())) {
                    respawnActiveBot(profile);
                }
                Lang.send(sender, true, "skin.applied", profile.getName(), skinOwnerName);
            });
        });

        return new ActionResult(true, Lang.of(sender).t("skin.loading", skinOwnerName), profile);
    }

    public void applyProfileChangesLive(BotProfile profile) {
        if (profile == null) {
            return;
        }
        ActiveBotInstance active = activeById.get(profile.getId());
        if (active != null) {
            spawner.applyBukkitAttributes(active.player(), profile);
        }
        saveProfiles();
    }

    public ActionResult deleteBot(CommandSender sender, String nameOrId) {
        BotProfile profile = getProfile(nameOrId);
        if (profile == null) {
            return new ActionResult(false, Lang.of(sender).t("notFound", nameOrId), null);
        }
        if (!canManage(sender, profile)) {
            return new ActionResult(false, Lang.of(sender).t("denied.owner", profile.getOwnerName()), profile);
        }

        ActiveBotInstance instance = activeById.remove(profile.getId());
        if (instance != null) {
            spawner.despawnBot(instance, profile);
        }

        // Bot silinirken ustundeki kilic/zirh/esyalari oyuncuya guvenle iade et!
        List<ItemStack> returnedItems = profile.collectAllItemsAndClear();
        if (!returnedItems.isEmpty() && sender instanceof Player player) {
            for (ItemStack item : returnedItems) {
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
                for (ItemStack drop : leftover.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
            Lang.send(player, true, "returned", returnedItems.size());
        }

        profilesById.remove(profile.getId());
        profilesByUuid.remove(profile.getUuid());
        knownBotUuids.remove(profile.getUuid());
        saveProfiles();
        return new ActionResult(true, Lang.of(sender).t("deleted", profile.getName()), profile);
    }

    public int deactivateAll(CommandSender sender) {
        int count = 0;
        for (BotProfile profile : profilesById.values()) {
            if (!canManage(sender, profile)) {
                continue;
            }
            ActiveBotInstance instance = activeById.remove(profile.getId());
            if (instance != null) {
                spawner.despawnBot(instance, profile);
                count++;
            }
            profile.setActive(false);
            profile.setAutoOffAt(0L);
        }
        saveProfiles();
        return count;
    }

    public void deactivateByNameIfBot(String name) {
        BotProfile profile = getProfile(name);
        if (profile != null && activeById.containsKey(profile.getId())) {
            ActiveBotInstance instance = activeById.remove(profile.getId());
            if (instance != null) {
                spawner.despawnBot(instance, profile);
            }
            profile.setActive(false);
            saveProfiles();
        }
    }

    public void refreshActiveBotAttributes() {
        for (Map.Entry<String, ActiveBotInstance> entry : activeById.entrySet()) {
            BotProfile profile = profilesById.get(entry.getKey());
            if (profile != null) {
                spawner.applyBukkitAttributes(entry.getValue().player(), profile);
            }
        }
    }

    private void respawnActiveBot(BotProfile profile) {
        ActiveBotInstance old = activeById.remove(profile.getId());
        if (old != null) {
            spawner.despawnBot(old, profile);
        }
        ActiveBotInstance fresh = spawner.spawnBot(profile);
        activeById.put(profile.getId(), fresh);
    }

    private String generateNextAutoName() {
        String rawPrefix = plugin.getConfig().getString("naming.auto-prefix", "Bot_");
        String cleanPrefix = sanitizeBotName(rawPrefix);
        if (cleanPrefix.isEmpty()) {
            cleanPrefix = "Bot_";
        }
        if (cleanPrefix.length() > 12) {
            cleanPrefix = cleanPrefix.substring(0, 12);
        }

        while (true) {
            int index = storage.getAndIncrementAutoIndex();
            String candidate = cleanPrefix + index;
            if (candidate.length() > 16) {
                candidate = candidate.substring(0, 16);
            }
            if (!profilesById.containsKey(candidate.toLowerCase(Locale.ROOT)) && Bukkit.getPlayerExact(candidate) == null) {
                return candidate;
            }
        }
    }

    public static String sanitizeBotName(String input) {
        if (input == null) {
            return "";
        }
        String normalized = input.trim()
                .replace('ç', 'c').replace('Ç', 'C')
                .replace('ğ', 'g').replace('Ğ', 'G')
                .replace('ı', 'i').replace('İ', 'I')
                .replace('ö', 'o').replace('Ö', 'O')
                .replace('ş', 's').replace('Ş', 'S')
                .replace('ü', 'u').replace('Ü', 'U')
                .replace(' ', '_').replace('-', '_');
        return normalized.replaceAll("[^a-zA-Z0-9_]", "");
    }

    public void saveProfiles() {
        storage.saveAll(profilesById.values());
    }
}
