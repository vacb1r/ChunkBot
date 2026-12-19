package dev.chunkbot.listener;

import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.manager.BotManager;
import dev.chunkbot.model.BotProfile;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.craftbukkit.entity.CraftItem;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffectType;

public final class BotProtectionListener implements Listener {

    private final ChunkBotPlugin plugin;
    private final BotManager botManager;

    public BotProtectionListener(ChunkBotPlugin plugin, BotManager botManager) {
        this.plugin = plugin;
        this.botManager = botManager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBotJoin(PlayerJoinEvent event) {
        if (botManager.isBotUuid(event.getPlayer().getUniqueId())) {
            event.joinMessage(null);
        } else {
            // Gercek bir oyuncu sunucuya girdiginde TAB eklentilerinin sonradan ezmesini
            // onlemek icin [BOT] gorunen ad paketini gecikmeli olarak tazele
            plugin.getServer().getScheduler().runTaskLater(plugin, botManager::refreshTabNamesForAllActive, 20L);
            plugin.getServer().getScheduler().runTaskLater(plugin, botManager::refreshTabNamesForAllActive, 60L);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBotQuit(PlayerQuitEvent event) {
        if (botManager.isBotUuid(event.getPlayer().getUniqueId())) {
            event.quitMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobTarget(EntityTargetLivingEntityEvent event) {
        Entity target = event.getTarget();
        if (target == null) {
            return;
        }
        BotProfile profile = botManager.getProfileByUuid(target.getUniqueId());
        if (profile != null && !profile.isMobTargetable()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotDamage(EntityDamageEvent event) {
        BotProfile profile = botManager.getProfileByUuid(event.getEntity().getUniqueId());
        if (profile != null && profile.isInvulnerable()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotPotionEffect(EntityPotionEffectEvent event) {
        // Olumsuz modda Shulker mermisi Levitation (havaya yukselme), zehir vb. efektleri engelle;
        // ANCAK Raid Farm (Ugursuz Sise -> Baskin baslatma) icin Bad Omen / Raid Omen efektlerine izin ver!
        BotProfile profile = botManager.getProfileByUuid(event.getEntity().getUniqueId());
        if (profile != null && profile.isInvulnerable() && event.getNewEffect() != null) {
            PotionEffectType type = event.getNewEffect().getType();
            if (type.equals(PotionEffectType.BAD_OMEN)
                    || type.equals(PotionEffectType.RAID_OMEN)
                    || type.equals(PotionEffectType.TRIAL_OMEN)
                    || type.equals(PotionEffectType.HERO_OF_THE_VILLAGE)) {
                return;
            }
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotKnockback(EntityKnockbackEvent event) {
        BotProfile profile = botManager.getProfileByUuid(event.getEntity().getUniqueId());
        if (profile != null && profile.isUnpushable()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotFoodChange(FoodLevelChangeEvent event) {
        BotProfile profile = botManager.getProfileByUuid(event.getEntity().getUniqueId());
        if (profile != null && profile.isInvulnerable()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotPickupItem(PlayerAttemptPickupItemEvent event) {
        BotProfile profile = botManager.getProfileByUuid(event.getPlayer().getUniqueId());
        if (profile == null) {
            return;
        }
        event.setCancelled(true);
        if (!profile.isPickupItems()) {
            return;
        }

        // Yerden alinan esyalari gizli hotbar (1..8) slotlarina kacirmadan SADECE gorunur
        // Ana El (0), Sol El (40) ve 27 slotluk Cantaya (9..35) yerlestir (Raid Farm filtre uyumu!)
        Item itemEntity = event.getItem();
        if (!itemEntity.isValid() || itemEntity.isDead()) {
            return;
        }
        ItemStack groundStack = itemEntity.getItemStack();
        if (groundStack.getType().isAir() || groundStack.getAmount() <= 0) {
            return;
        }

        Player botPlayer = event.getPlayer();
        PlayerInventory inv = botPlayer.getInventory();
        int remaining = groundStack.getAmount();
        int maxStack = groundStack.getMaxStackSize();

        // 1) Once mevcut ayni esya yiginlarinin uzerine ekle (Sol El -> Ana El -> 27 Slot Canta)
        int[] mergeOrder = buildVisibleSlotOrder(true);
        for (int slot : mergeOrder) {
            if (remaining <= 0) {
                break;
            }
            ItemStack existing = getVisibleSlot(inv, slot);
            if (existing != null && !existing.getType().isAir()
                    && existing.isSimilar(groundStack)
                    && existing.getAmount() < maxStack) {
                int add = Math.min(remaining, maxStack - existing.getAmount());
                existing.setAmount(existing.getAmount() + add);
                setVisibleSlot(inv, slot, existing);
                remaining -= add;
            }
        }

        // 2) Kalan varsa sadece gorunur bos slotlara koy (27 Slot Canta -> Sol El -> Ana El)
        int[] emptyOrder = buildVisibleSlotOrder(false);
        for (int slot : emptyOrder) {
            if (remaining <= 0) {
                break;
            }
            ItemStack existing = getVisibleSlot(inv, slot);
            if (existing == null || existing.getType().isAir()) {
                int put = Math.min(remaining, maxStack);
                ItemStack placed = groundStack.clone();
                placed.setAmount(put);
                setVisibleSlot(inv, slot, placed);
                remaining -= put;
            }
        }

        int picked = groundStack.getAmount() - remaining;
        if (picked > 0) {
            if (botPlayer instanceof CraftPlayer craftBot && itemEntity instanceof CraftItem craftItem) {
                craftBot.getHandle().take(craftItem.getHandle(), picked);
            }
            if (remaining <= 0) {
                itemEntity.remove();
            } else {
                ItemStack leftover = groundStack.clone();
                leftover.setAmount(remaining);
                itemEntity.setItemStack(leftover);
            }
        }
    }

    private static int[] buildVisibleSlotOrder(boolean handsFirst) {
        int[] order = new int[29];
        int idx = 0;
        if (handsFirst) {
            order[idx++] = 40; // Sol El (Ugursuz Sise vb. varsa once oraya tamamla)
            order[idx++] = 0;  // Ana El
            for (int s = 9; s < 36; s++) {
                order[idx++] = s;
            }
        } else {
            for (int s = 9; s < 36; s++) {
                order[idx++] = s;
            }
            order[idx++] = 40; // Canta tamamen filtreyle doluysa bos birakilan Sol Ele al
            order[idx++] = 0;  // En son bos Ana Ele al
        }
        return order;
    }

    private static ItemStack getVisibleSlot(PlayerInventory inv, int slot) {
        if (slot == 0) {
            return inv.getItemInMainHand();
        }
        if (slot == 40) {
            return inv.getItemInOffHand();
        }
        return inv.getItem(slot);
    }

    private static void setVisibleSlot(PlayerInventory inv, int slot, ItemStack item) {
        if (slot == 0) {
            inv.setItemInMainHand(item);
        } else if (slot == 40) {
            inv.setItemInOffHand(item);
        } else {
            inv.setItem(slot, item);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotDeath(PlayerDeathEvent event) {
        // Olumsuzluk kapali birakilip bot oldurulurse ekipmanini dusurup kaybetmeden veya kopyalamadan pasife cek
        BotProfile profile = botManager.getProfileByUuid(event.getPlayer().getUniqueId());
        if (profile != null) {
            event.deathMessage(null);
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
            plugin.getServer().getScheduler().runTask(plugin, () -> botManager.deactivateByNameIfBot(profile.getName()));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBotKick(PlayerKickEvent event) {
        if (botManager.isActiveBot(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRealPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        String joiningName = event.getName();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player existing = plugin.getServer().getPlayerExact(joiningName);
            if (existing != null && botManager.isBotUuid(existing.getUniqueId())) {
                botManager.deactivateByNameIfBot(joiningName);
            }
        });
    }
}
