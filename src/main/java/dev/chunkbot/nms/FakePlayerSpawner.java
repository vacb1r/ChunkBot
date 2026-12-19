package dev.chunkbot.nms;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.model.BotProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.util.Set;
import java.util.UUID;

public final class FakePlayerSpawner {

    private static final byte ALL_SKIN_LAYERS = (byte) 0x7F;
    private final ChunkBotPlugin plugin;

    public FakePlayerSpawner(ChunkBotPlugin plugin) {
        this.plugin = plugin;
    }

    public record ActiveBotInstance(FakeServerPlayer player, DummyConnection connection) {
    }

    public ActiveBotInstance spawnBot(BotProfile profile) {
        World bukkitWorld = Bukkit.getWorld(profile.getWorldName());
        if (bukkitWorld == null) {
            throw new IllegalStateException("World not found: " + profile.getWorldName());
        }

        Location targetLoc = new Location(
                bukkitWorld,
                profile.getX(),
                profile.getY(),
                profile.getZ(),
                profile.getYaw(),
                profile.getPitch()
        );
        bukkitWorld.getChunkAt(targetLoc);

        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        ServerLevel level = ((CraftWorld) bukkitWorld).getHandle();
        PlayerList playerList = server.getPlayerList();

        cleanupPlayerDataFiles(profile.getUuid());

        GameProfile gameProfile = createGameProfile(profile);
        int targetViewDistance = Math.max(2, Math.max(playerList.getViewDistance(), playerList.getSimulationDistance()));
        ClientInformation clientInfo = new ClientInformation(
                "tr_tr",
                targetViewDistance,
                ChatVisiblity.FULL,
                true,
                ALL_SKIN_LAYERS,
                HumanoidArm.RIGHT,
                false,
                true,
                ParticleStatus.ALL
        );

        FakeServerPlayer botPlayer = new FakeServerPlayer(
                plugin,
                profile,
                server,
                level,
                gameProfile,
                clientInfo
        );

        botPlayer.snapTo(profile.getX(), profile.getY(), profile.getZ(), profile.getYaw(), profile.getPitch());
        botPlayer.setYHeadRot(profile.getYaw());

        DummyConnection connection = new DummyConnection(server);
        server.getConnection().getConnections().add(connection);

        CommonListenerCookie defaultCookie = CommonListenerCookie.createInitial(gameProfile, false);
        CommonListenerCookie cookie = new CommonListenerCookie(
                gameProfile,
                0,
                clientInfo,
                false,
                "ChunkBot",
                Set.of(),
                defaultCookie.keepAlive()
        );
        playerList.placeNewPlayer(connection, botPlayer, cookie);
        botPlayer.updateOptions(clientInfo);

        if (botPlayer.level() != level) {
            botPlayer.getBukkitEntity().teleport(targetLoc);
        }
        botPlayer.setGameMode(GameType.SURVIVAL);
        botPlayer.snapTo(profile.getX(), profile.getY(), profile.getZ(), profile.getYaw(), profile.getPitch());
        botPlayer.setYHeadRot(profile.getYaw());
        botPlayer.setYBodyRot(profile.getYaw());
        if (botPlayer.connection != null) {
            botPlayer.connection.resetPosition();
        }

        botPlayer.getEntityData().set(Avatar.DATA_PLAYER_MODE_CUSTOMISATION, ALL_SKIN_LAYERS);

        loadEquipmentIntoPlayer(botPlayer, profile);
        applyBukkitAttributes(botPlayer, profile);

        byte headYawByte = (byte) ((int) (profile.getYaw() * 256.0F / 360.0F));
        playerList.broadcastAll(new ClientboundRotateHeadPacket(botPlayer, headYawByte));
        playerList.broadcastAll(ClientboundTeleportEntityPacket.teleport(
                botPlayer.getId(),
                PositionMoveRotation.of(botPlayer),
                Set.of(),
                botPlayer.onGround()
        ));

        return new ActiveBotInstance(botPlayer, connection);
    }

    public void loadEquipmentIntoPlayer(FakeServerPlayer botPlayer, BotProfile profile) {
        PlayerInventory inv = botPlayer.getBukkitEntity().getInventory();
        inv.clear();
        inv.setItemInMainHand(profile.getMainHand());
        inv.setItemInOffHand(profile.getOffHand());
        inv.setArmorContents(profile.getArmor());

        ItemStack[] bag = profile.getBag();
        for (int i = 0; i < Math.min(27, bag.length); i++) {
            inv.setItem(9 + i, bag[i]);
        }
    }

    public void saveEquipmentFromPlayer(FakeServerPlayer botPlayer, BotProfile profile) {
        if (botPlayer == null || profile == null) {
            return;
        }
        PlayerInventory inv = botPlayer.getBukkitEntity().getInventory();
        profile.setMainHand(inv.getItemInMainHand());
        profile.setOffHand(inv.getItemInOffHand());
        profile.setArmor(inv.getArmorContents());

        ItemStack[] bag = new ItemStack[27];
        for (int i = 0; i < 27; i++) {
            ItemStack slotItem = inv.getItem(9 + i);
            // Eger esya toplama acikken hotbar 1..8 slotlarina esya girdiyse cantaya aktar
            bag[i] = slotItem;
        }
        for (int hotbarSlot = 1; hotbarSlot <= 8; hotbarSlot++) {
            ItemStack extra = inv.getItem(hotbarSlot);
            if (extra != null && !extra.getType().isAir()) {
                for (int b = 0; b < 27; b++) {
                    if (bag[b] == null || bag[b].getType().isAir()) {
                        bag[b] = extra;
                        inv.setItem(hotbarSlot, null);
                        break;
                    }
                }
            }
        }
        profile.setBag(bag);
    }

    public void applyBukkitAttributes(FakeServerPlayer botPlayer, BotProfile profile) {
        CraftPlayer craftPlayer = botPlayer.getBukkitEntity();
        botPlayer.fauxSleeping = profile.isIgnoreSleep();
        craftPlayer.setSleepingIgnored(profile.isIgnoreSleep());

        boolean entityInvulnFlag = profile.isInvulnerable() && !profile.isMobTargetable();
        craftPlayer.setInvulnerable(entityInvulnFlag);
        botPlayer.getAbilities().invulnerable = false;

        craftPlayer.setGravity(!profile.isUnpushable());
        craftPlayer.setCollidable(!profile.isUnpushable());
        craftPlayer.setCanPickupItems(profile.isPickupItems());

        botPlayer.setShiftKeyDown(profile.isSneaking());
        botPlayer.setPose(profile.isSneaking() ? Pose.CROUCHING : Pose.STANDING);
        botPlayer.setInvisible(profile.isInvisible());

        if (!profile.isMobTargetable()) {
            for (Entity nearby : craftPlayer.getWorld().getNearbyEntities(craftPlayer.getLocation(), 48.0, 48.0, 48.0)) {
                if (nearby instanceof Mob mob && craftPlayer.equals(mob.getTarget())) {
                    mob.setTarget(null);
                }
            }
        }

        broadcastTabDisplayName(botPlayer, profile);
    }

    public void broadcastTabDisplayName(FakeServerPlayer botPlayer, BotProfile profile) {
        CraftPlayer craftPlayer = botPlayer.getBukkitEntity();
        String tabPrefix = plugin.getConfig().getString("naming.tab-prefix", "<dark_gray>[<aqua>BOT<dark_gray>] <white>");
        Component tabName = MiniMessage.miniMessage().deserialize(tabPrefix + profile.getName());
        craftPlayer.playerListName(tabName);

        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
                botPlayer
        ));
    }

    public void despawnBot(ActiveBotInstance instance, BotProfile profile) {
        if (instance == null) {
            return;
        }
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        FakeServerPlayer botPlayer = instance.player();
        UUID uuid = botPlayer.getUUID();

        if (profile != null) {
            saveEquipmentFromPlayer(botPlayer, profile);
        }

        try {
            if (botPlayer.connection != null) {
                server.getPlayerList().remove(botPlayer);
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("Warning while removing bot (" + botPlayer.getScoreboardName() + "): " + ex.getMessage());
        } finally {
            instance.connection().closeSilently();
            server.getConnection().getConnections().remove(instance.connection());
            cleanupPlayerDataFiles(uuid);
        }
    }

    private GameProfile createGameProfile(BotProfile profile) {
        Multimap<String, Property> properties = LinkedHashMultimap.create();
        if (profile.getSkinValue() != null && !profile.getSkinValue().isBlank()) {
            String sig = profile.getSkinSignature();
            if (sig != null && !sig.isBlank()) {
                properties.put("textures", new Property("textures", profile.getSkinValue(), sig));
            } else {
                properties.put("textures", new Property("textures", profile.getSkinValue()));
            }
        }
        return new GameProfile(profile.getUuid(), profile.getName(), new PropertyMap(properties));
    }

    private void cleanupPlayerDataFiles(UUID uuid) {
        if (Bukkit.getWorlds().isEmpty()) {
            return;
        }
        File mainWorldFolder = Bukkit.getWorlds().getFirst().getWorldFolder();
        File playerDataDir = new File(mainWorldFolder, "playerdata");
        deleteIfExists(new File(playerDataDir, uuid + ".dat"));
        deleteIfExists(new File(playerDataDir, uuid + ".dat_old"));
        deleteIfExists(new File(new File(mainWorldFolder, "stats"), uuid + ".json"));
        deleteIfExists(new File(new File(mainWorldFolder, "advancements"), uuid + ".json"));
    }

    private void deleteIfExists(File file) {
        try {
            if (file.exists()) {
                file.delete();
            }
        } catch (Exception ignored) {
        }
    }
}
