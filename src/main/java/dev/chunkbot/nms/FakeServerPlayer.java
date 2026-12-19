package dev.chunkbot.nms;

import com.mojang.authlib.GameProfile;
import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.model.BotProfile;
import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.inventory.PlayerInventory;

public final class FakeServerPlayer extends ServerPlayer {

    private final ChunkBotPlugin plugin;
    private final BotProfile botProfile;
    private boolean currentlyTrackingPlayer = false;
    private InteractionHand activeUseHand = null;
    private Item activeUseItem = Items.AIR;

    public FakeServerPlayer(
            ChunkBotPlugin plugin,
            BotProfile botProfile,
            MinecraftServer server,
            ServerLevel level,
            GameProfile profile,
            ClientInformation clientInformation
    ) {
        super(server, level, profile, clientInformation);
        this.plugin = plugin;
        this.botProfile = botProfile;
        this.fauxSleeping = botProfile.isIgnoreSleep();
        this.affectsSpawning = true;
    }

    public BotProfile getBotProfile() {
        return botProfile;
    }

    @Override
    public Component getTabListDisplayName() {
        // Baska hicbir TAB / Essentials / Scoreboard eklentisinin [BOT] etiketini
        // ezememesi icin dogrudan cekirdek metodu kilitliyoruz!
        String tabPrefix = plugin.getConfig().getString("naming.tab-prefix", "<dark_gray>[<aqua>BOT<dark_gray>] <white>");
        net.kyori.adventure.text.Component adv = MiniMessage.miniMessage().deserialize(tabPrefix + botProfile.getName());
        return PaperAdventure.asVanilla(adv);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        if (!botProfile.isMobTargetable()) {
            return false;
        }
        return this.canBeSeenByAnyone();
    }

    @Override
    public double getVisibilityPercent(Entity lookingEntity) {
        if (botProfile.isMobTargetable()) {
            return 1.0D;
        }
        return super.getVisibilityPercent(lookingEntity);
    }

    @Override
    protected void updateInvisibilityStatus() {
        super.updateInvisibilityStatus();
        if (botProfile.isInvisible()) {
            this.setInvisible(true);
        }
    }

    @Override
    public void tick() {
        super.tick();

        // Olumsuzluk aciksa bogulma ve acligi sifirla
        if (botProfile.isInvulnerable()) {
            if (this.getAirSupply() < this.getMaxAirSupply()) {
                this.setAirSupply(this.getMaxAirSupply());
            }
            if (this.getFoodData().getFoodLevel() < 20) {
                this.getFoodData().setFoodLevel(20);
                this.getFoodData().setSaturation(20.0F);
            }
        }

        // Phantom dogmasini engelle
        if (plugin.isPreventPhantoms() && this.tickCount % 200 == 0) {
            this.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }

        // Egilme (Shift) gorunumu
        if (this.isShiftKeyDown() != botProfile.isSneaking()) {
            this.setShiftKeyDown(botProfile.isSneaking());
            this.setPose(botProfile.isSneaking() ? Pose.CROUCHING : Pose.STANDING);
        }

        // Sabit konum modunda koordinat kilidi
        if (botProfile.isUnpushable()) {
            this.setDeltaMovement(Vec3.ZERO);
            double dx = Math.abs(this.getX() - botProfile.getX());
            double dy = Math.abs(this.getY() - botProfile.getY());
            double dz = Math.abs(this.getZ() - botProfile.getZ());
            if (dx > 0.01D || dy > 0.01D || dz > 0.01D) {
                float curYaw = this.getYRot();
                float curPitch = this.getXRot();
                this.snapTo(botProfile.getX(), botProfile.getY(), botProfile.getZ(), curYaw, curPitch);
                this.setYHeadRot(curYaw);
            }
        }

        // 1) Otomatik Sol Tik / Kilic Sallama (Ganimet III, Blaze, XP farmlari)
        if (botProfile.isAutoAttack()) {
            ensureSavedAimDirection();
            int interval = Math.max(4, botProfile.getAttackIntervalTicks());
            if (this.tickCount % interval == 0) {
                performVanillaAttack();
            }
        }

        // 2) Otomatik Sag Tik / Blok Koyma & Esya Kullanma (Raid Ugursuz Sise, Agac farmi, beton, balik vb.)
        if (this.isUsingItem()) {
            // Ugursuz Sise icme / yemek yeme animasyonu devam ediyorsa yarida kesme!
            this.activeUseHand = this.getUsedItemHand();
            ItemStack using = this.getUseItem();
            if (!using.isEmpty()) {
                this.activeUseItem = using.getItem();
            }
        } else if (this.activeUseHand != null) {
            // Icme / kullanma tamamlandiginda el bosaldiysa cantadan yeni Ugursuz Sise / esyayi eline cek
            restockHandFromOwnBagIfDepleted(this.activeUseHand, this.activeUseItem);
            this.activeUseHand = null;
            this.activeUseItem = Items.AIR;
        }

        if (botProfile.isAutoUse() && !this.isUsingItem()) {
            ensureSavedAimDirection();
            int interval = Math.max(2, botProfile.getUseIntervalTicks());
            if (this.tickCount % interval == 0) {
                performVanillaRightClick();
            }
        }

        // 3) Dogal Kafa Takibi (Saldiri ve sag tik kapaliyken yakindaki arkadasa bakar)
        if (botProfile.isLookAtPlayers() && !botProfile.isAutoAttack() && !botProfile.isAutoUse()) {
            if (this.tickCount % 2 == 0) {
                performHeadTracking();
            }
        } else if (this.currentlyTrackingPlayer) {
            this.currentlyTrackingPlayer = false;
            applyAndBroadcastRotation(botProfile.getYaw(), botProfile.getPitch());
        }
    }

    private void ensureSavedAimDirection() {
        if (this.currentlyTrackingPlayer
                || Math.abs(Mth.wrapDegrees(this.getYRot() - botProfile.getYaw())) > 0.5F
                || Math.abs(this.getXRot() - botProfile.getPitch()) > 0.5F) {
            this.currentlyTrackingPlayer = false;
            applyAndBroadcastRotation(botProfile.getYaw(), botProfile.getPitch());
        }
    }

    private void performVanillaAttack() {
        double reach = 3.2D;
        Vec3 eyePos = this.getEyePosition();
        Vec3 lookVec = this.calculateViewVector(this.getXRot(), this.getYRot());
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = this.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        // Once baktigi cizgide blok engel var mi kontrol et
        BlockHitResult blockHit = this.level().clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
        ));
        double maxDistSq = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceToSqr(eyePos)
                : reach * reach;

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                this,
                eyePos,
                endPos,
                searchBox,
                e -> !e.isSpectator() && e.isPickable() && e != this,
                maxDistSq
        );

        if (entityHit != null) {
            this.attack(entityHit.getEntity());
        }
        this.swing(InteractionHand.MAIN_HAND, true);
        this.resetAttackStrengthTicker();
    }

    private void performVanillaRightClick() {
        if (this.isUsingItem() || this.isSpectator() || !this.isAlive()) {
            return;
        }
        double reach = 4.5D;
        Vec3 eyePos = this.getEyePosition();
        Vec3 lookVec = this.calculateViewVector(this.getXRot(), this.getYRot());
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = this.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        BlockHitResult blockHit = this.level().clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this
        ));
        double maxEntityDistSq = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceToSqr(eyePos)
                : reach * reach;

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                this,
                eyePos,
                endPos,
                searchBox,
                e -> !e.isSpectator() && e.isPickable() && e != this,
                maxEntityDistSq
        );

        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack heldBefore = this.getItemInHand(hand);
            Item itemTypeBefore = heldBefore.isEmpty() ? Items.AIR : heldBefore.getItem();

            if (entityHit != null) {
                InteractionResult entityRes = this.interactOn(entityHit.getEntity(), hand, entityHit.getLocation());
                if (entityRes.consumesAction()) {
                    this.swing(hand, true);
                    restockHandFromOwnBagIfDepleted(hand, itemTypeBefore);
                    return;
                }
            }

            if (blockHit.getType() == HitResult.Type.BLOCK) {
                InteractionResult blockRes = this.gameMode.useItemOn(this, this.level(), heldBefore, hand, blockHit);
                if (blockRes.consumesAction()) {
                    this.swing(hand, true);
                    restockHandFromOwnBagIfDepleted(hand, itemTypeBefore);
                    return;
                }
            }

            if (!heldBefore.isEmpty()) {
                InteractionResult itemRes = this.gameMode.useItem(this, this.level(), heldBefore, hand);
                if (itemRes.consumesAction()) {
                    this.swing(hand, true);
                    restockHandFromOwnBagIfDepleted(hand, itemTypeBefore);
                    return;
                }
            }
        }
    }

    private void restockHandFromOwnBagIfDepleted(InteractionHand hand, Item previousItem) {
        if (previousItem == Items.AIR || !this.getItemInHand(hand).isEmpty()) {
            return;
        }
        // Kendi 27 slotluk ic envanterinde ayni blok/fidan varsa eline cek (100% Vanilla, esya uretmez)
        PlayerInventory bukkitInv = this.getBukkitEntity().getInventory();
        for (int slot = 9; slot < 36; slot++) {
            org.bukkit.inventory.ItemStack candidate = bukkitInv.getItem(slot);
            if (candidate != null && !candidate.getType().isAir()) {
                ItemStack nmsCandidate = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(candidate);
                if (nmsCandidate.is(previousItem)) {
                    if (hand == InteractionHand.MAIN_HAND) {
                        bukkitInv.setItemInMainHand(candidate.clone());
                    } else {
                        bukkitInv.setItemInOffHand(candidate.clone());
                    }
                    bukkitInv.setItem(slot, null);
                    return;
                }
            }
        }
    }

    private void performHeadTracking() {
        ServerPlayer nearest = null;
        double bestDistSq = 64.0D; // 8 blok yaricap
        for (ServerPlayer other : this.level().players()) {
            if (other == this || other.isSpectator() || other.isInvisible()) {
                continue;
            }
            if (plugin.getBotManager().isBotUuid(other.getUUID())) {
                continue;
            }
            double distSq = this.distanceToSqr(other);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                nearest = other;
            }
        }

        if (nearest != null) {
            Vec3 myEyes = this.getEyePosition();
            Vec3 targetEyes = nearest.getEyePosition();
            double dx = targetEyes.x - myEyes.x;
            double dy = targetEyes.y - myEyes.y;
            double dz = targetEyes.z - myEyes.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);

            float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
            float targetPitch = (float) (-(Mth.atan2(dy, horiz) * (180.0D / Math.PI)));

            this.currentlyTrackingPlayer = true;
            applyAndBroadcastRotation(targetYaw, targetPitch);
        } else if (this.currentlyTrackingPlayer) {
            this.currentlyTrackingPlayer = false;
            applyAndBroadcastRotation(botProfile.getYaw(), botProfile.getPitch());
        }
    }

    private void applyAndBroadcastRotation(float yaw, float pitch) {
        this.setRot(yaw, pitch);
        this.setYHeadRot(yaw);
        this.setYBodyRot(yaw);

        byte yawByte = (byte) ((int) (yaw * 256.0F / 360.0F));
        byte pitchByte = (byte) ((int) (pitch * 256.0F / 360.0F));
        this.level().getServer().getPlayerList().broadcastAll(new ClientboundRotateHeadPacket(this, yawByte));
        this.level().getServer().getPlayerList().broadcastAll(new ClientboundMoveEntityPacket.Rot(this.getId(), yawByte, pitchByte, this.onGround()));
    }

    @Override
    public boolean isPushable() {
        return !botProfile.isUnpushable() && super.isPushable();
    }

    @Override
    protected void pushEntities() {
        if (!botProfile.isUnpushable()) {
            super.pushEntities();
        }
    }

    @Override
    public void push(double x, double y, double z) {
        if (!botProfile.isUnpushable()) {
            super.push(x, y, z);
        }
    }

    @Override
    public boolean isAffectedByFluids() {
        return !botProfile.isUnpushable() && super.isAffectedByFluids();
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        if (botProfile.isInvulnerable()) {
            return true;
        }
        return super.isInvulnerableTo(level, source);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (botProfile.isInvulnerable()) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }
}
