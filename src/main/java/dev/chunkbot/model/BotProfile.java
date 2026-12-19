package dev.chunkbot.model;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class BotProfile {

    private String id;
    private String name;
    private final UUID uuid;
    private UUID ownerUuid;
    private String ownerName;
    private String worldName;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private String skinValue;
    private String skinSignature;
    private boolean active;
    private final long createdAt;

    // Bot basina kisisel koruma ve gorunum ayarlari
    private boolean mobTargetable;
    private boolean invulnerable;
    private boolean unpushable;
    private boolean pickupItems;
    private boolean ignoreSleep;
    private boolean sneaking;
    private boolean invisible;

    // Vanilla aksiyon, kafa takibi ve zamanlayici ayarlari
    private boolean autoAttack;
    private int attackIntervalTicks;
    private boolean autoUse;
    private int useIntervalTicks;
    private boolean lookAtPlayers;
    private long autoOffAt;

    // Kalici ekipman ve 27 slotluk canta
    private ItemStack mainHand;
    private ItemStack offHand;
    private ItemStack[] armor = new ItemStack[4]; // 0=boots, 1=leggings, 2=chestplate, 3=helmet
    private ItemStack[] bag = new ItemStack[27];

    public BotProfile(
            String id,
            String name,
            UUID uuid,
            UUID ownerUuid,
            String ownerName,
            String worldName,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            String skinValue,
            String skinSignature,
            boolean active,
            long createdAt,
            boolean mobTargetable,
            boolean invulnerable,
            boolean unpushable,
            boolean pickupItems,
            boolean ignoreSleep,
            boolean sneaking,
            boolean invisible,
            boolean autoAttack,
            int attackIntervalTicks,
            boolean autoUse,
            int useIntervalTicks,
            boolean lookAtPlayers,
            long autoOffAt
    ) {
        this.id = id.toLowerCase(Locale.ROOT);
        this.name = name;
        this.uuid = uuid != null ? uuid : generateBotUuid(this.id);
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.skinValue = skinValue;
        this.skinSignature = skinSignature;
        this.active = active;
        this.createdAt = createdAt;
        this.mobTargetable = mobTargetable;
        this.invulnerable = invulnerable;
        this.unpushable = unpushable;
        this.pickupItems = pickupItems;
        this.ignoreSleep = ignoreSleep;
        this.sneaking = sneaking;
        this.invisible = invisible;
        this.autoAttack = autoAttack;
        this.attackIntervalTicks = attackIntervalTicks > 0 ? attackIntervalTicks : 24;
        this.autoUse = autoUse;
        this.useIntervalTicks = useIntervalTicks > 0 ? useIntervalTicks : 10;
        this.lookAtPlayers = lookAtPlayers;
        this.autoOffAt = Math.max(0L, autoOffAt);
    }

    public static UUID generateBotUuid(String id) {
        return UUID.nameUUIDFromBytes(("ChunkBotNPC:" + id.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
    }

    public String getId() {
        return id;
    }

    public void setIdAndName(String newId, String newName) {
        this.id = newId.toLowerCase(Locale.ROOT);
        this.name = newName;
    }

    public String getName() {
        return name;
    }

    public UUID getUuid() {
        return uuid;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getWorldName() {
        return worldName;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public void setLocation(String worldName, double x, double y, double z, float yaw, float pitch) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public String getSkinValue() {
        return skinValue;
    }

    public String getSkinSignature() {
        return skinSignature;
    }

    public void setSkin(String skinValue, String skinSignature) {
        this.skinValue = skinValue;
        this.skinSignature = skinSignature;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public boolean isMobTargetable() {
        return mobTargetable;
    }

    public void setMobTargetable(boolean mobTargetable) {
        this.mobTargetable = mobTargetable;
    }

    public boolean isInvulnerable() {
        return invulnerable;
    }

    public void setInvulnerable(boolean invulnerable) {
        this.invulnerable = invulnerable;
    }

    public boolean isUnpushable() {
        return unpushable;
    }

    public void setUnpushable(boolean unpushable) {
        this.unpushable = unpushable;
    }

    public boolean isPickupItems() {
        return pickupItems;
    }

    public void setPickupItems(boolean pickupItems) {
        this.pickupItems = pickupItems;
    }

    public boolean isIgnoreSleep() {
        return ignoreSleep;
    }

    public void setIgnoreSleep(boolean ignoreSleep) {
        this.ignoreSleep = ignoreSleep;
    }

    public boolean isSneaking() {
        return sneaking;
    }

    public void setSneaking(boolean sneaking) {
        this.sneaking = sneaking;
    }

    public boolean isInvisible() {
        return invisible;
    }

    public void setInvisible(boolean invisible) {
        this.invisible = invisible;
    }

    public boolean isAutoAttack() {
        return autoAttack;
    }

    public void setAutoAttack(boolean autoAttack) {
        this.autoAttack = autoAttack;
    }

    public int getAttackIntervalTicks() {
        return attackIntervalTicks;
    }

    public void setAttackIntervalTicks(int attackIntervalTicks) {
        this.attackIntervalTicks = Math.max(4, attackIntervalTicks);
    }

    public boolean isAutoUse() {
        return autoUse;
    }

    public void setAutoUse(boolean autoUse) {
        this.autoUse = autoUse;
    }

    public int getUseIntervalTicks() {
        return useIntervalTicks;
    }

    public void setUseIntervalTicks(int useIntervalTicks) {
        this.useIntervalTicks = Math.max(2, useIntervalTicks);
    }

    public boolean isLookAtPlayers() {
        return lookAtPlayers;
    }

    public void setLookAtPlayers(boolean lookAtPlayers) {
        this.lookAtPlayers = lookAtPlayers;
    }

    public long getAutoOffAt() {
        return autoOffAt;
    }

    public void setAutoOffAt(long autoOffAt) {
        this.autoOffAt = Math.max(0L, autoOffAt);
    }

    public ItemStack getMainHand() {
        return cloneOrNull(mainHand);
    }

    public void setMainHand(ItemStack mainHand) {
        this.mainHand = normalizeItem(mainHand);
    }

    public ItemStack getOffHand() {
        return cloneOrNull(offHand);
    }

    public void setOffHand(ItemStack offHand) {
        this.offHand = normalizeItem(offHand);
    }

    public ItemStack[] getArmor() {
        ItemStack[] copy = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            copy[i] = cloneOrNull(armor[i]);
        }
        return copy;
    }

    public void setArmor(ItemStack[] newArmor) {
        this.armor = new ItemStack[4];
        if (newArmor != null) {
            for (int i = 0; i < Math.min(4, newArmor.length); i++) {
                this.armor[i] = normalizeItem(newArmor[i]);
            }
        }
    }

    public ItemStack[] getBag() {
        ItemStack[] copy = new ItemStack[27];
        for (int i = 0; i < 27; i++) {
            copy[i] = cloneOrNull(bag[i]);
        }
        return copy;
    }

    public void setBag(ItemStack[] newBag) {
        this.bag = new ItemStack[27];
        if (newBag != null) {
            for (int i = 0; i < Math.min(27, newBag.length); i++) {
                this.bag[i] = normalizeItem(newBag[i]);
            }
        }
    }

    public List<ItemStack> collectAllItemsAndClear() {
        List<ItemStack> collected = new ArrayList<>();
        if (isNonEmpty(mainHand)) {
            collected.add(mainHand.clone());
            mainHand = null;
        }
        if (isNonEmpty(offHand)) {
            collected.add(offHand.clone());
            offHand = null;
        }
        for (int i = 0; i < armor.length; i++) {
            if (isNonEmpty(armor[i])) {
                collected.add(armor[i].clone());
                armor[i] = null;
            }
        }
        for (int i = 0; i < bag.length; i++) {
            if (isNonEmpty(bag[i])) {
                collected.add(bag[i].clone());
                bag[i] = null;
            }
        }
        return collected;
    }

    public int countStoredStacks() {
        int count = 0;
        if (isNonEmpty(mainHand)) count++;
        if (isNonEmpty(offHand)) count++;
        for (ItemStack a : armor) if (isNonEmpty(a)) count++;
        for (ItemStack b : bag) if (isNonEmpty(b)) count++;
        return count;
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.getType() != Material.AIR && stack.getAmount() > 0;
    }

    private static ItemStack normalizeItem(ItemStack stack) {
        return isNonEmpty(stack) ? stack.clone() : null;
    }

    private static ItemStack cloneOrNull(ItemStack stack) {
        return isNonEmpty(stack) ? stack.clone() : null;
    }
}
