package dev.chunkbot.gui;

import dev.chunkbot.Lang;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.manager.BotManager;
import dev.chunkbot.manager.BotManager.ActionResult;
import dev.chunkbot.model.BotProfile;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BotGuiManager implements Listener {

    private static final int BOTS_PER_PAGE = 36;

    // Ekipman penceresindeki serbest (oyuncunun esya koyabilecegi) slot sabitleri
    private static final int SLOT_EQ_MAIN_HAND = 10;
    private static final int SLOT_EQ_OFF_HAND = 11;
    private static final int SLOT_EQ_HELMET = 13;
    private static final int SLOT_EQ_CHESTPLATE = 14;
    private static final int SLOT_EQ_LEGGINGS = 15;
    private static final int SLOT_EQ_BOOTS = 16;
    private static final int SLOT_EQ_BAG_START = 18;
    private static final int SLOT_EQ_BAG_END = 44; // 18..44 = 27 slot

    private final ChunkBotPlugin plugin;
    private final BotManager botManager;
    private final NamespacedKey guiLockKey;
    private final Map<UUID, PendingChatPrompt> chatPrompts = new ConcurrentHashMap<>();

    public BotGuiManager(ChunkBotPlugin plugin, BotManager botManager) {
        this.plugin = plugin;
        this.botManager = botManager;
        this.guiLockKey = new NamespacedKey(plugin, "gui_locked_item");
    }

    private enum PromptType {
        CREATE_NAMED,
        RENAME_BOT,
        CHANGE_SKIN
    }

    private record PendingChatPrompt(PromptType type, String targetBotId, long expiresAt) {
    }

    public static final class MainMenuHolder implements InventoryHolder {
        private final int page;
        private final List<String> slotBotIds = new ArrayList<>();
        private Inventory inventory;

        public MainMenuHolder(int page) {
            this.page = page;
        }

        public int getPage() {
            return page;
        }

        public List<String> getSlotBotIds() {
            return slotBotIds;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static final class EditMenuHolder implements InventoryHolder {
        private final String botId;
        private final boolean confirmDelete;
        private Inventory inventory;

        public EditMenuHolder(String botId, boolean confirmDelete) {
            this.botId = botId;
            this.confirmDelete = confirmDelete;
        }

        public String getBotId() {
            return botId;
        }

        public boolean isConfirmDelete() {
            return confirmDelete;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static final class EquipmentMenuHolder implements InventoryHolder {
        private final String botId;
        private Inventory inventory;
        private boolean saved = false;

        public EquipmentMenuHolder(String botId) {
            this.botId = botId;
        }

        public String getBotId() {
            return botId;
        }

        public boolean isSaved() {
            return saved;
        }

        public void markSaved() {
            this.saved = true;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void closeAllOpenMenus() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            InventoryHolder holder = online.getOpenInventory().getTopInventory().getHolder();
            if (holder instanceof EquipmentMenuHolder eqHolder) {
                saveFromEquipmentGui(eqHolder);
                online.closeInventory();
            } else if (holder instanceof MainMenuHolder || holder instanceof EditMenuHolder) {
                online.closeInventory();
            }
        }
    }

    public void openMainMenu(Player player, int requestedPage) {
        Lang lang = Lang.of(player);
        List<BotProfile> allBots = new ArrayList<>(botManager.getAllProfiles());
        int maxPage = Math.max(0, (allBots.size() - 1) / BOTS_PER_PAGE);
        int page = Math.max(0, Math.min(requestedPage, maxPage));

        MainMenuHolder holder = new MainMenuHolder(page);
        Component title = Component.text(lang.t("menu.title"), NamedTextColor.DARK_AQUA, TextDecoration.BOLD);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        ItemStack border = makeLockedItem(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of());
        for (int i = 0; i < 9; i++) {
            inv.setItem(i, border);
        }
        for (int i = 45; i < 54; i++) {
            inv.setItem(i, border);
        }

        // Slot 2: Yeni Bot Olustur
        inv.setItem(2, makeLockedItem(
                Material.EMERALD_BLOCK,
                text(lang.t("create.title"), NamedTextColor.GREEN, true),
                List.of(
                        text(lang.t("create.here"), NamedTextColor.GRAY, false),
                        text(lang.t("create.look"), NamedTextColor.GRAY, false),
                        Component.empty(),
                        text(lang.t("create.auto"), NamedTextColor.YELLOW, false),
                        text(lang.t("create.named"), NamedTextColor.AQUA, false)
                )
        ));

        // Slot 4: Ozet Bilgi
        int maxActive = plugin.getConfig().getInt("limits.max-active-total", -1);
        String maxText = maxActive >= 0 ? String.valueOf(maxActive) : lang.t("limit.none");
        inv.setItem(4, makeLockedItem(
                Material.NETHER_STAR,
                text(lang.t("summary.title"), NamedTextColor.AQUA, true),
                List.of(
                        text(lang.t("summary.active") + ": ", NamedTextColor.GRAY, false)
                                .append(text(botManager.getActiveCount() + " / " + maxText, NamedTextColor.GREEN, true)),
                        text(lang.t("summary.saved") + ": ", NamedTextColor.GRAY, false)
                                .append(text(String.valueOf(allBots.size()), NamedTextColor.WHITE, true)),
                        Component.empty(),
                        text(lang.t("summary.hint"), NamedTextColor.DARK_GRAY, false),
                        text(lang.t("summary.hint2"), NamedTextColor.DARK_GRAY, false)
                )
        ));

        // Slot 6: Hepsini Kapat
        inv.setItem(6, makeLockedItem(
                Material.REDSTONE_BLOCK,
                text(lang.t("all.title"), NamedTextColor.RED, true),
                List.of(
                        text(lang.t("all.stop"), NamedTextColor.GRAY, false),
                        text(lang.t("all.stop2"), NamedTextColor.GRAY, false),
                        text(lang.t("all.keep"), NamedTextColor.DARK_GRAY, false),
                        Component.empty(),
                        text(lang.t("all.click"), NamedTextColor.RED, false)
                )
        ));

        int startIndex = page * BOTS_PER_PAGE;
        int endIndex = Math.min(allBots.size(), startIndex + BOTS_PER_PAGE);
        for (int i = startIndex; i < endIndex; i++) {
            BotProfile profile = allBots.get(i);
            int slot = 9 + (i - startIndex);
            holder.getSlotBotIds().add(profile.getId());
            inv.setItem(slot, createBotHeadCard(lang, profile, true));
        }

        if (page > 0) {
            inv.setItem(45, makeLockedItem(
                    Material.ARROW,
                    text(lang.t("page.previous"), NamedTextColor.YELLOW, true),
                    List.of(text(lang.t("page.number") + " " + page, NamedTextColor.GRAY, false))
            ));
        }

        inv.setItem(49, makeLockedItem(
                Material.BARRIER,
                text(lang.t("menu.close"), NamedTextColor.RED, true),
                List.of()
        ));

        if (page < maxPage) {
            inv.setItem(53, makeLockedItem(
                    Material.ARROW,
                    text(lang.t("page.next"), NamedTextColor.YELLOW, true),
                    List.of(text(lang.t("page.number") + " " + (page + 2), NamedTextColor.GRAY, false))
            ));
        }

        player.openInventory(inv);
    }

    public void openEditMenu(Player player, BotProfile profile, boolean confirmDelete) {
        Lang lang = Lang.of(player);
        if (profile == null) {
            openMainMenu(player, 0);
            return;
        }

        botManager.syncActiveInventoryToProfile(profile);

        EditMenuHolder holder = new EditMenuHolder(profile.getId(), confirmDelete);
        Component title = Component.text(lang.t("edit.title") + ": " + profile.getName(), NamedTextColor.DARK_AQUA, TextDecoration.BOLD);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        ItemStack bg = makeLockedItem(Material.BLACK_STAINED_GLASS_PANE, Component.empty(), List.of());
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, bg);
        }

        boolean active = botManager.isBotActive(profile.getId());

        // Slot 4: Bot bilgi kafasi
        inv.setItem(4, createBotHeadCard(lang, profile, false));

        // === SATIR 2 (10..16): YONETIM, EKIPMAN & ZAMANLAYICI ===

        // Slot 10: Ac / Kapat
        inv.setItem(10, makeLockedItem(
                active ? Material.LIME_DYE : Material.GRAY_DYE,
                text(lang.t("state") + ": " + (active ? lang.t("state.running") : lang.t("state.stopped")), active ? NamedTextColor.GREEN : NamedTextColor.GRAY, true),
                List.of(
                        text(active ? lang.t("state.running1") : lang.t("state.stopped1"), NamedTextColor.GRAY, false),
                        text(active ? lang.t("state.running2") : lang.t("state.stopped2"), NamedTextColor.GRAY, false),
                        Component.empty(),
                        text(active ? lang.t("state.stop") : lang.t("state.start"), active ? NamedTextColor.RED : NamedTextColor.GREEN, true)
                )
        ));

        // Slot 11: Ekipman & Canta (Yeni!)
        int storedStacks = profile.countStoredStacks();
        inv.setItem(11, makeLockedItem(
                Material.CHEST,
                text(lang.t("gear.title") + " (" + storedStacks + lang.t("gear.slots"), NamedTextColor.GOLD, true),
                List.of(
                        text(lang.t("gear.items"), NamedTextColor.GRAY, false),
                        text(lang.t("gear.items2"), NamedTextColor.GRAY, false),
                        text(lang.t("gear.refill"), NamedTextColor.GRAY, false),
                        text(lang.t("gear.refill2"), NamedTextColor.AQUA, false),
                        Component.empty(),
                        text(lang.t("gear.open"), NamedTextColor.YELLOW, true)
                )
        ));

        // Slot 12: Zamanlayici / Otomatik Kapatma (Yeni!)
        String timerStatus = formatRemainingTimer(lang, profile.getAutoOffAt());
        boolean hasTimer = profile.getAutoOffAt() > System.currentTimeMillis();
        inv.setItem(12, makeLockedItem(
                Material.CLOCK,
                text(lang.t("timer") + ": " + timerStatus, hasTimer ? NamedTextColor.AQUA : NamedTextColor.YELLOW, true),
                List.of(
                        text(lang.t("timer.auto"), NamedTextColor.GRAY, false),
                        text(lang.t("timer.auto2"), NamedTextColor.GRAY, false),
                        text(lang.t("timer.hint"), NamedTextColor.DARK_GRAY, false),
                        Component.empty(),
                        text(lang.t("timer.steps"), NamedTextColor.GRAY, false),
                        text(lang.t("timer.change"), NamedTextColor.YELLOW, false),
                        text(lang.t("timer.clear"), NamedTextColor.AQUA, false)
                )
        ));

        // Slot 13: Konumu Buraya Tasi
        inv.setItem(13, makeLockedItem(
                Material.ENDER_PEARL,
                text(lang.t("move.title"), NamedTextColor.AQUA, true),
                List.of(
                        text(lang.t("move.location"), NamedTextColor.GRAY, false),
                        text(lang.t("move.direction"), NamedTextColor.GRAY, false),
                        text(lang.t("move.hint"), NamedTextColor.DARK_GRAY, false),
                        Component.empty(),
                        text(lang.t("move.click"), NamedTextColor.YELLOW, false)
                )
        ));

        // Slot 14: Isim Degistir
        inv.setItem(14, makeLockedItem(
                Material.NAME_TAG,
                text(lang.t("rename.title"), NamedTextColor.GOLD, true),
                List.of(
                        text(lang.t("rename.current") + ": ", NamedTextColor.GRAY, false).append(text(profile.getName(), NamedTextColor.WHITE, true)),
                        text(lang.t("rename.chat"), NamedTextColor.GRAY, false),
                        text(lang.t("rename.chat2"), NamedTextColor.GRAY, false),
                        Component.empty(),
                        text(lang.t("rename.click"), NamedTextColor.YELLOW, false)
                )
        ));

        // Slot 15: Skin Degistir
        inv.setItem(15, makeLockedItem(
                Material.ARMOR_STAND,
                text(lang.t("skin.title"), NamedTextColor.LIGHT_PURPLE, true),
                List.of(
                        text(lang.t("skin.info"), NamedTextColor.GRAY, false),
                        Component.empty(),
                        text(lang.t("skin.mine"), NamedTextColor.GREEN, false),
                        text(lang.t("skin.other"), NamedTextColor.AQUA, false)
                )
        ));

        // Slot 16: Yanina Isinlan
        boolean canTp = player.isOp()
                || player.hasPermission("chunkbot.admin")
                || plugin.getConfig().getBoolean("permissions.allow-teleport-for-all", false);
        inv.setItem(16, makeLockedItem(
                canTp ? Material.COMPASS : Material.BARRIER,
                text(lang.t("teleport.title"), canTp ? NamedTextColor.AQUA : NamedTextColor.RED, true),
                canTp
                        ? List.of(
                        text(lang.t("teleport.world"), NamedTextColor.GRAY, false),
                        text(lang.t("teleport.coords"), NamedTextColor.GRAY, false),
                        Component.empty(),
                        text(lang.t("teleport.click"), NamedTextColor.YELLOW, false))
                        : List.of(text(lang.t("teleport.locked"), NamedTextColor.RED, false))
        ));

        // === SATIR 3 & 4 (19..25 / 28..34): 7 KORUMA VE GORUNUM SALTERI ===
        placeToggleOption(lang, inv, 19, 28, Material.TARGET,
                lang.t("target.title"),
                profile.isMobTargetable(),
                List.of(
                        lang.t("target.mobs"),
                        lang.t("target.attack"),
                        lang.t("target.attack2"),
                        lang.t("target.hint")
                ),
                null);

        placeToggleOption(lang, inv, 20, 29, Material.TOTEM_OF_UNDYING,
                lang.t("protect.title"),
                profile.isInvulnerable(),
                List.of(
                        lang.t("protect.damage"),
                        lang.t("protect.levitation"),
                        lang.t("protect.raid"),
                        lang.t("protect.raid2")
                ),
                null);

        placeToggleOption(lang, inv, 21, 30, Material.ANVIL,
                lang.t("lock.title"),
                profile.isUnpushable(),
                List.of(
                        lang.t("lock.water"),
                        lang.t("lock.push"),
                        lang.t("lock.gravity"),
                        lang.t("lock.boat")
                ),
                null);

        placeToggleOption(lang, inv, 22, 31, Material.GLASS,
                lang.t("invisible.title"),
                profile.isInvisible(),
                List.of(
                        lang.t("invisible.body"),
                        lang.t("invisible.name"),
                        lang.t("invisible.tab"),
                        lang.t("invisible.chunks")
                ),
                null);

        placeToggleOption(lang, inv, 23, 32, Material.LEATHER_BOOTS,
                lang.t("sneak.title"),
                profile.isSneaking(),
                List.of(
                        lang.t("sneak.shift"),
                        lang.t("sneak.shift2")
                ),
                null);

        placeToggleOption(lang, inv, 24, 33, Material.HOPPER,
                lang.t("pickup.title"),
                profile.isPickupItems(),
                List.of(
                        lang.t("pickup.off"),
                        lang.t("pickup.hoppers"),
                        lang.t("pickup.on")
                ),
                null);

        placeToggleOption(lang, inv, 25, 34, Material.RED_BED,
                lang.t("sleep.title"),
                profile.isIgnoreSleep(),
                List.of(
                        lang.t("sleep.ignore"),
                        lang.t("sleep.skip")
                ),
                null);

        // === SATIR 5 & 6 (38, 40, 42 / 47, 49, 51): 3 YENI VANILLA AKSIYON & AI SALTERI ===
        String attackSpeedLabel = formatAttackSpeed(lang, profile.getAttackIntervalTicks());
        placeToggleOption(lang, inv, 38, 47, Material.DIAMOND_SWORD,
                lang.t("attack.title"),
                profile.isAutoAttack(),
                List.of(
                        lang.t("attack.mobs"),
                        lang.t("attack.sword"),
                        lang.t("attack.looting"),
                        lang.t("attack.speed") + ": " + attackSpeedLabel
                ),
                lang.t("attack.change"));

        String useSpeedLabel = formatUseSpeed(lang, profile.getUseIntervalTicks());
        placeToggleOption(lang, inv, 40, 49, Material.LEVER,
                lang.t("use.title"),
                profile.isAutoUse(),
                List.of(
                        lang.t("use.hint"),
                        lang.t("use.items"),
                        lang.t("use.blocks"),
                        lang.t("use.hands"),
                        lang.t("use.refill"),
                        lang.t("use.speed") + ": " + useSpeedLabel
                ),
                lang.t("use.change"));

        placeToggleOption(lang, inv, 42, 51, Material.ENDER_EYE,
                lang.t("look.title"),
                profile.isLookAtPlayers(),
                List.of(
                        lang.t("look.radius"),
                        lang.t("look.face"),
                        lang.t("look.pause"),
                        lang.t("look.aim")
                ),
                null);

        // Slot 45: Geri Don
        inv.setItem(45, makeLockedItem(
                Material.ARROW,
                text(lang.t("back"), NamedTextColor.YELLOW, true),
                List.of(text(lang.t("back.hint"), NamedTextColor.GRAY, false))
        ));

        // Slot 53: Silme Butonu (Cift Asamali Onay)
        if (!confirmDelete) {
            inv.setItem(53, makeLockedItem(
                    Material.BARRIER,
                    text(lang.t("delete.title"), NamedTextColor.RED, true),
                    List.of(
                            text(lang.t("delete.stop"), NamedTextColor.GRAY, false),
                            text(lang.t("delete.gear"), NamedTextColor.GREEN, false),
                            Component.empty(),
                            text(lang.t("delete.confirm"), NamedTextColor.RED, false)
                    )
            ));
        } else {
            inv.setItem(53, makeLockedItem(
                    Material.TNT,
                    text(lang.t("delete.warning"), NamedTextColor.DARK_RED, true),
                    List.of(
                            text(lang.t("delete.undo"), NamedTextColor.RED, true),
                            text(lang.t("delete.return"), NamedTextColor.GRAY, false),
                            Component.empty(),
                            text(lang.t("delete.accept"), NamedTextColor.YELLOW, true)
                    )
            ));
        }

        player.openInventory(inv);
    }

    public void openEquipmentMenu(Player player, BotProfile profile) {
        Lang lang = Lang.of(player);
        if (profile == null) {
            openMainMenu(player, 0);
            return;
        }
        if (!botManager.canManage(player, profile)) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
            Lang.send(player, false, "equip.deny");
            return;
        }

        // Ayni anda iki oyuncunun ayni bot cantasini duzenlemesini engelle (esya kopyalama korumasi)
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(player)) {
                continue;
            }
            InventoryHolder topHolder = other.getOpenInventory().getTopInventory().getHolder();
            if (topHolder instanceof EquipmentMenuHolder openEq && openEq.getBotId().equals(profile.getId())) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
                Lang.send(player, false, "equip.busy", other.getName());
                return;
            }
        }

        // Canli botun elindeki kilic yipranmasini veya topladigi esyalari once profile cek
        botManager.syncActiveInventoryToProfile(profile);

        EquipmentMenuHolder holder = new EquipmentMenuHolder(profile.getId());
        Component title = Component.text(lang.t("bag.title") + ": " + profile.getName(), NamedTextColor.DARK_AQUA, TextDecoration.BOLD);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        ItemStack darkGlass = makeLockedItem(Material.BLACK_STAINED_GLASS_PANE, Component.empty(), List.of());
        ItemStack grayGlass = makeLockedItem(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of());

        for (int i = 0; i < 9; i++) {
            inv.setItem(i, darkGlass);
        }
        for (int i = 9; i < 18; i++) {
            inv.setItem(i, grayGlass);
        }
        for (int i = 45; i < 54; i++) {
            inv.setItem(i, darkGlass);
        }

        // Ust Bilgi Etiketleri (Satir 1)
        inv.setItem(0, makeLockedItem(
                Material.ARROW,
                text(lang.t("bag.back"), NamedTextColor.YELLOW, true),
                List.of(text(lang.t("bag.backHint"), NamedTextColor.GRAY, false))
        ));

        inv.setItem(1, makeLockedItem(
                Material.YELLOW_STAINED_GLASS_PANE,
                text(lang.t("bag.main"), NamedTextColor.YELLOW, true),
                List.of(text(lang.t("bag.mainHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(2, makeLockedItem(
                Material.ORANGE_STAINED_GLASS_PANE,
                text(lang.t("bag.off"), NamedTextColor.GOLD, true),
                List.of(text(lang.t("bag.offHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(4, makeLockedItem(
                Material.CYAN_STAINED_GLASS_PANE,
                text(lang.t("bag.helmet"), NamedTextColor.AQUA, true),
                List.of(text(lang.t("bag.helmetHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(5, makeLockedItem(
                Material.CYAN_STAINED_GLASS_PANE,
                text(lang.t("bag.chest"), NamedTextColor.AQUA, true),
                List.of(text(lang.t("bag.chestHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(6, makeLockedItem(
                Material.CYAN_STAINED_GLASS_PANE,
                text(lang.t("bag.legs"), NamedTextColor.AQUA, true),
                List.of(text(lang.t("bag.legsHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(7, makeLockedItem(
                Material.CYAN_STAINED_GLASS_PANE,
                text(lang.t("bag.feet"), NamedTextColor.AQUA, true),
                List.of(text(lang.t("bag.feetHint"), NamedTextColor.GRAY, false))
        ));
        inv.setItem(8, makeLockedItem(
                Material.BOOK,
                text(lang.t("bag.info"), NamedTextColor.GREEN, true),
                List.of(
                        text(lang.t("bag.slots"), NamedTextColor.GRAY, false),
                        text(lang.t("bag.refill"), NamedTextColor.GRAY, false),
                        text(lang.t("bag.reserve"), NamedTextColor.GRAY, false),
                        text(lang.t("bag.filter"), NamedTextColor.YELLOW, false),
                        text(lang.t("bag.dirt"), NamedTextColor.YELLOW, false),
                        text(lang.t("bag.only"), NamedTextColor.YELLOW, false),
                        text(lang.t("bag.auto"), NamedTextColor.AQUA, false)
                )
        ));

        // Alt kaydet butonu (Slot 49)
        inv.setItem(49, makeLockedItem(
                Material.EMERALD,
                text(lang.t("bag.save"), NamedTextColor.GREEN, true),
                List.of(text(lang.t("bag.saveHint"), NamedTextColor.GRAY, false))
        ));

        // Serbest ekipman slotlarini doldur (10, 11, 13..16) ve 27 slotluk cantayi yerlestir (18..44)
        inv.setItem(SLOT_EQ_MAIN_HAND, profile.getMainHand());
        inv.setItem(SLOT_EQ_OFF_HAND, profile.getOffHand());

        ItemStack[] armor = profile.getArmor(); // 0=boots, 1=leggings, 2=chestplate, 3=helmet
        inv.setItem(SLOT_EQ_HELMET, armor[3]);
        inv.setItem(SLOT_EQ_CHESTPLATE, armor[2]);
        inv.setItem(SLOT_EQ_LEGGINGS, armor[1]);
        inv.setItem(SLOT_EQ_BOOTS, armor[0]);

        ItemStack[] bag = profile.getBag();
        for (int i = 0; i < 27; i++) {
            inv.setItem(SLOT_EQ_BAG_START + i, bag[i]);
        }

        player.openInventory(inv);
    }

    private void saveFromEquipmentGui(EquipmentMenuHolder holder) {
        if (holder == null || holder.isSaved()) {
            return;
        }
        holder.markSaved();

        BotProfile profile = botManager.getProfile(holder.getBotId());
        if (profile == null) {
            return;
        }

        Inventory inv = holder.getInventory();
        if (inv == null) {
            return;
        }

        profile.setMainHand(sanitizeUserItem(inv.getItem(SLOT_EQ_MAIN_HAND)));
        profile.setOffHand(sanitizeUserItem(inv.getItem(SLOT_EQ_OFF_HAND)));

        ItemStack[] armor = new ItemStack[4];
        armor[3] = sanitizeUserItem(inv.getItem(SLOT_EQ_HELMET));
        armor[2] = sanitizeUserItem(inv.getItem(SLOT_EQ_CHESTPLATE));
        armor[1] = sanitizeUserItem(inv.getItem(SLOT_EQ_LEGGINGS));
        armor[0] = sanitizeUserItem(inv.getItem(SLOT_EQ_BOOTS));
        profile.setArmor(armor);

        ItemStack[] bag = new ItemStack[27];
        for (int i = 0; i < 27; i++) {
            bag[i] = sanitizeUserItem(inv.getItem(SLOT_EQ_BAG_START + i));
        }
        profile.setBag(bag);

        botManager.pushProfileInventoryToActiveBot(profile);
    }

    private ItemStack sanitizeUserItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null && meta.getPersistentDataContainer().has(guiLockKey, PersistentDataType.BYTE)) {
            return null;
        }
        return stack.clone();
    }

    private static boolean isUnlockedEquipmentSlot(int rawSlot) {
        return rawSlot == SLOT_EQ_MAIN_HAND
                || rawSlot == SLOT_EQ_OFF_HAND
                || (rawSlot >= SLOT_EQ_HELMET && rawSlot <= SLOT_EQ_BOOTS)
                || (rawSlot >= SLOT_EQ_BAG_START && rawSlot <= SLOT_EQ_BAG_END);
    }

    private void placeToggleOption(Lang lang,
            Inventory inv,
            int iconSlot,
            int glassSlot,
            Material iconMat,
            String title,
            boolean state,
            List<String> descLines,
            String extraRightClickHint
    ) {
        List<Component> lore = new ArrayList<>();
        lore.add(text(lang.t("state") + ": ", NamedTextColor.GRAY, false)
                .append(text(state ? lang.t("on") : lang.t("off"), state ? NamedTextColor.GREEN : NamedTextColor.RED, true)));
        lore.add(Component.empty());
        for (String line : descLines) {
            lore.add(text(line, NamedTextColor.GRAY, false));
        }
        lore.add(Component.empty());
        lore.add(text(lang.t("toggle.left") + " " + (state ? lang.t("toggle.disable") : lang.t("toggle.enable")), NamedTextColor.YELLOW, false));
        if (extraRightClickHint != null) {
            lore.add(text(extraRightClickHint, NamedTextColor.AQUA, false));
        }

        List<Component> glassLore = new ArrayList<>();
        glassLore.add(text(lang.t("toggle.left") + " " + (state ? lang.t("toggle.disable") : lang.t("toggle.enable")), NamedTextColor.YELLOW, false));
        if (extraRightClickHint != null) {
            glassLore.add(text(extraRightClickHint, NamedTextColor.AQUA, false));
        }

        inv.setItem(iconSlot, makeLockedItem(iconMat, text(title, state ? NamedTextColor.GREEN : NamedTextColor.RED, true), lore));
        inv.setItem(glassSlot, makeLockedItem(
                state ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                text(title + ": " + (state ? lang.t("on") : lang.t("off")), state ? NamedTextColor.GREEN : NamedTextColor.RED, true),
                glassLore
        ));
    }

    private ItemStack createBotHeadCard(Lang lang, BotProfile profile, boolean inMainList) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(guiLockKey, PersistentDataType.BYTE, (byte) 1);
            if (profile.getSkinValue() != null && !profile.getSkinValue().isBlank()) {
                try {
                    PlayerProfile skinProfile = Bukkit.createProfile(profile.getUuid(), profile.getName());
                    if (profile.getSkinSignature() != null && !profile.getSkinSignature().isBlank()) {
                        skinProfile.setProperty(new ProfileProperty("textures", profile.getSkinValue(), profile.getSkinSignature()));
                    } else {
                        skinProfile.setProperty(new ProfileProperty("textures", profile.getSkinValue()));
                    }
                    meta.setPlayerProfile(skinProfile);
                } catch (Exception ignored) {
                }
            }

            boolean active = botManager.isBotActive(profile.getId());
            meta.displayName(text(
                    (active ? "● " : "○ ") + profile.getName() + (active ? " " + lang.t("card.active") : " " + lang.t("card.inactive")),
                    active ? NamedTextColor.GREEN : NamedTextColor.GRAY,
                    true
            ));

            String coords = String.format(Locale.US, "%s (%d, %d, %d)",
                    formatWorldName(lang, profile.getWorldName()),
                    (int) Math.floor(profile.getX()),
                    (int) Math.floor(profile.getY()),
                    (int) Math.floor(profile.getZ()));

            List<Component> lore = new ArrayList<>();
            lore.add(text(lang.t("card.owner") + ": ", NamedTextColor.GRAY, false).append(text(profile.getOwnerName(), NamedTextColor.WHITE, false)));
            lore.add(text(lang.t("card.location") + ": ", NamedTextColor.GRAY, false).append(text(coords, NamedTextColor.AQUA, false)));
            lore.add(text(lang.t("timer") + ": ", NamedTextColor.GRAY, false)
                    .append(text(formatRemainingTimer(lang, profile.getAutoOffAt()),
                            profile.getAutoOffAt() > System.currentTimeMillis() ? NamedTextColor.YELLOW : NamedTextColor.DARK_GRAY, false)));
            lore.add(text(lang.t("card.items") + ": ", NamedTextColor.GRAY, false)
                    .append(text(profile.countStoredStacks() + " " + lang.t("card.filled"), NamedTextColor.GOLD, false)));
            lore.add(Component.empty());
            lore.add(formatFlagLine(lang, lang.t("card.target"), profile.isMobTargetable()));
            lore.add(formatFlagLine(lang, lang.t("card.protection"), profile.isInvulnerable()));
            lore.add(formatFlagLine(lang, lang.t("card.lock"), profile.isUnpushable()));
            lore.add(formatFlagLine(lang, lang.t("card.invisible"), profile.isInvisible()));
            lore.add(formatFlagLine(lang, lang.t("card.attack"), profile.isAutoAttack()));
            lore.add(formatFlagLine(lang, lang.t("card.use"), profile.isAutoUse()));
            lore.add(formatFlagLine(lang, lang.t("card.look"), profile.isLookAtPlayers()));

            if (inMainList) {
                lore.add(Component.empty());
                lore.add(text(lang.t("card.edit"), NamedTextColor.YELLOW, true));
                lore.add(text(lang.t("card.toggle"), NamedTextColor.AQUA, false));
            }

            meta.lore(lore);
            head.setItemMeta(meta);
        }
        return head;
    }

    private Component formatFlagLine(Lang lang, String label, boolean value) {
        return text("▸ " + label + ": ", NamedTextColor.GRAY, false)
                .append(text(value ? lang.t("on") : lang.t("off"), value ? NamedTextColor.GREEN : NamedTextColor.RED, false));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (holder == null) {
            return;
        }

        if (holder instanceof EquipmentMenuHolder eqHolder) {
            handleEquipmentMenuClick(event, top, eqHolder);
            return;
        }

        if (!(holder instanceof MainMenuHolder) && !(holder instanceof EditMenuHolder)) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(top)) {
            return;
        }

        int slot = event.getSlot();
        ClickType click = event.getClick();

        if (holder instanceof MainMenuHolder mainHolder) {
            handleMainMenuClick(player, mainHolder, slot, click);
        } else if (holder instanceof EditMenuHolder editHolder) {
            handleEditMenuClick(player, editHolder, slot, click);
        }
    }

    private void handleEquipmentMenuClick(InventoryClickEvent event, Inventory top, EquipmentMenuHolder eqHolder) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        // Cift tikla GUI cerceve camlarini toplama ihtimalini tamamen kapat
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }

        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) {
            return;
        }

        // Ust envanter (54 slotluk bot ekipman menusu)
        if (rawSlot < top.getSize()) {
            if (!isUnlockedEquipmentSlot(rawSlot)) {
                event.setCancelled(true);
                if (rawSlot == 0 || rawSlot == 49) {
                    saveFromEquipmentGui(eqHolder);
                    player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 0.8F, 1.1F);
                    openEditMenu(player, botManager.getProfile(eqHolder.getBotId()), false);
                }
            }
            return;
        }

        // Oyuncunun kendi alt envanterinden Shift-Tik ile gonderim yapiyorsa:
        // Kilitli tum slotlar ozel NBT/PDC tasiyan camlarla dolu oldugu icin sadece serbest bos/eslesen slotlara gider.
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (holder instanceof MainMenuHolder || holder instanceof EditMenuHolder) {
            event.setCancelled(true);
            return;
        }
        if (holder instanceof EquipmentMenuHolder) {
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < top.getSize() && !isUnlockedEquipmentSlot(rawSlot)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof EquipmentMenuHolder eqHolder) {
            saveFromEquipmentGui(eqHolder);
        }
    }

    private void handleMainMenuClick(Player player, MainMenuHolder holder, int slot, ClickType click) {
        Lang lang = Lang.of(player);
        if (slot == 2) {
            if (click.isRightClick()) {
                startChatPrompt(player, PromptType.CREATE_NAMED, null,
                        lang.t("prompt.create"));
            } else {
                ActionResult res = botManager.createBot(player, null, null);
                sendFeedback(player, res);
                if (res.success() && res.profile() != null) {
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F, 1.2F);
                    openEditMenu(player, res.profile(), false);
                } else {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
                }
            }
            return;
        }

        if (slot == 6) {
            int count = botManager.deactivateAll(player);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 0.9F);
            Lang.send(player, true, "all.stopped", count);
            openMainMenu(player, holder.getPage());
            return;
        }

        if (slot == 45 && holder.getPage() > 0) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.1F);
            openMainMenu(player, holder.getPage() - 1);
            return;
        }

        if (slot == 49) {
            player.closeInventory();
            return;
        }

        if (slot == 53) {
            int total = botManager.getAllProfiles().size();
            int maxPage = Math.max(0, (total - 1) / BOTS_PER_PAGE);
            if (holder.getPage() < maxPage) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.1F);
                openMainMenu(player, holder.getPage() + 1);
            }
            return;
        }

        if (slot >= 9 && slot < 45) {
            int idx = slot - 9;
            if (idx < holder.getSlotBotIds().size()) {
                String botId = holder.getSlotBotIds().get(idx);
                BotProfile profile = botManager.getProfile(botId);
                if (profile == null) {
                    openMainMenu(player, holder.getPage());
                    return;
                }
                if (click.isRightClick()) {
                    ActionResult res = botManager.toggleBot(player, profile.getId());
                    sendFeedback(player, res);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.2F);
                    openMainMenu(player, holder.getPage());
                } else {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.2F);
                    openEditMenu(player, profile, false);
                }
            }
        }
    }

    private void handleEditMenuClick(Player player, EditMenuHolder holder, int slot, ClickType click) {
        Lang lang = Lang.of(player);
        BotProfile profile = botManager.getProfile(holder.getBotId());
        if (profile == null) {
            Lang.send(player, false, "missing");
            openMainMenu(player, 0);
            return;
        }

        if (slot == 45) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.0F);
            openMainMenu(player, 0);
            return;
        }

        if (!botManager.canManage(player, profile)) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
            Lang.send(player, false, "denied.owner", profile.getOwnerName());
            return;
        }

        switch (slot) {
            case 10 -> {
                ActionResult res = botManager.toggleBot(player, profile.getId());
                sendFeedback(player, res);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.2F);
                openEditMenu(player, profile, false);
            }
            case 11 -> {
                player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7F, 1.1F);
                openEquipmentMenu(player, profile);
            }
            case 12 -> {
                cycleAutoOffTimer(profile, click.isRightClick());
                botManager.saveProfiles();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.25F);
                openEditMenu(player, profile, false);
            }
            case 13 -> {
                ActionResult res = botManager.moveBotHere(player, profile.getId());
                sendFeedback(player, res);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8F, 1.1F);
                openEditMenu(player, profile, false);
            }
            case 14 -> startChatPrompt(player, PromptType.RENAME_BOT, profile.getId(),
                    lang.t("prompt.rename", profile.getName()));
            case 15 -> {
                if (click.isRightClick()) {
                    startChatPrompt(player, PromptType.CHANGE_SKIN, profile.getId(),
                            lang.t("prompt.skin"));
                } else {
                    ActionResult res = botManager.copyCreatorSkin(player, profile);
                    sendFeedback(player, res);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.2F);
                    openEditMenu(player, profile, false);
                }
            }
            case 16 -> {
                boolean canTp = player.isOp()
                        || player.hasPermission("chunkbot.admin")
                        || plugin.getConfig().getBoolean("permissions.allow-teleport-for-all", false);
                if (!canTp) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
                    Lang.send(player, false, "teleport.deny");
                    return;
                }
                World world = Bukkit.getWorld(profile.getWorldName());
                if (world != null) {
                    player.closeInventory();
                    player.teleport(new Location(world, profile.getX(), profile.getY(), profile.getZ(), profile.getYaw(), profile.getPitch()));
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8F, 1.0F);
                    Lang.send(player, true, "teleport.done", profile.getName());
                }
            }
            case 19, 28 -> {
                profile.setMobTargetable(!profile.isMobTargetable());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isMobTargetable());
                openEditMenu(player, profile, false);
            }
            case 20, 29 -> {
                profile.setInvulnerable(!profile.isInvulnerable());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isInvulnerable());
                openEditMenu(player, profile, false);
            }
            case 21, 30 -> {
                profile.setUnpushable(!profile.isUnpushable());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isUnpushable());
                openEditMenu(player, profile, false);
            }
            case 22, 31 -> {
                profile.setInvisible(!profile.isInvisible());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isInvisible());
                openEditMenu(player, profile, false);
            }
            case 23, 32 -> {
                profile.setSneaking(!profile.isSneaking());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isSneaking());
                openEditMenu(player, profile, false);
            }
            case 24, 33 -> {
                profile.setPickupItems(!profile.isPickupItems());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isPickupItems());
                openEditMenu(player, profile, false);
            }
            case 25, 34 -> {
                profile.setIgnoreSleep(!profile.isIgnoreSleep());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isIgnoreSleep());
                openEditMenu(player, profile, false);
            }
            case 38, 47 -> {
                if (click.isRightClick()) {
                    int nextTicks = switch (profile.getAttackIntervalTicks()) {
                        case 24 -> 13;
                        case 13 -> 40;
                        default -> 24;
                    };
                    profile.setAttackIntervalTicks(nextTicks);
                    botManager.saveProfiles();
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.4F);
                } else {
                    profile.setAutoAttack(!profile.isAutoAttack());
                    botManager.applyProfileChangesLive(profile);
                    playToggleSound(player, profile.isAutoAttack());
                }
                openEditMenu(player, profile, false);
            }
            case 40, 49 -> {
                if (click.isRightClick()) {
                    int nextTicks = switch (profile.getUseIntervalTicks()) {
                        case 10 -> 4;
                        case 4 -> 20;
                        default -> 10;
                    };
                    profile.setUseIntervalTicks(nextTicks);
                    botManager.saveProfiles();
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.4F);
                } else {
                    profile.setAutoUse(!profile.isAutoUse());
                    botManager.applyProfileChangesLive(profile);
                    playToggleSound(player, profile.isAutoUse());
                }
                openEditMenu(player, profile, false);
            }
            case 42, 51 -> {
                profile.setLookAtPlayers(!profile.isLookAtPlayers());
                botManager.applyProfileChangesLive(profile);
                playToggleSound(player, profile.isLookAtPlayers());
                openEditMenu(player, profile, false);
            }
            case 53 -> {
                if (!holder.isConfirmDelete()) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8F, 0.7F);
                    openEditMenu(player, profile, true);
                } else {
                    ActionResult res = botManager.deleteBot(player, profile.getId());
                    sendFeedback(player, res);
                    player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5F, 1.2F);
                    openMainMenu(player, 0);
                }
            }
        }
    }

    private static void cycleAutoOffTimer(BotProfile profile, boolean resetToUnlimited) {
        if (resetToUnlimited) {
            profile.setAutoOffAt(0L);
            return;
        }
        long now = System.currentTimeMillis();
        long rem = profile.getAutoOffAt() - now;
        long nextDurationMs;
        if (rem <= 0L) {
            nextDurationMs = 30L * 60_000L; // 30 Dk
        } else if (rem <= 30L * 60_000L) {
            nextDurationMs = 60L * 60_000L; // 1 Saat
        } else if (rem <= 60L * 60_000L) {
            nextDurationMs = 120L * 60_000L; // 2 Saat
        } else if (rem <= 120L * 60_000L) {
            nextDurationMs = 240L * 60_000L; // 4 Saat
        } else if (rem <= 240L * 60_000L) {
            nextDurationMs = 480L * 60_000L; // 8 Saat
        } else {
            profile.setAutoOffAt(0L); // Suresiz
            return;
        }
        profile.setAutoOffAt(now + nextDurationMs);
    }

    private static String formatRemainingTimer(Lang lang, long autoOffAt) {
        long now = System.currentTimeMillis();
        if (autoOffAt <= 0L || autoOffAt <= now) {
            return lang.t("timer.unlimited");
        }
        long totalSec = (autoOffAt - now + 999L) / 1000L;
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0) {
            return lang.t("timer.hours", hours, mins);
        }
        if (mins > 0) {
            return lang.t("timer.minutes", mins, secs);
        }
        return lang.t("timer.seconds", secs);
    }

    private static String formatAttackSpeed(Lang lang, int ticks) {
        return switch (ticks) {
            case 13 -> lang.t("speed.rapid");
            case 24 -> lang.t("speed.sword");
            case 40 -> lang.t("speed.slow");
            default -> lang.t("speed.custom", ticks / 20.0, ticks);
        };
    }

    private static String formatUseSpeed(Lang lang, int ticks) {
        return switch (ticks) {
            case 4 -> lang.t("speed.fast");
            case 10 -> lang.t("speed.normal");
            case 20 -> lang.t("speed.useSlow");
            default -> lang.t("speed.custom", ticks / 20.0, ticks);
        };
    }

    private void startChatPrompt(Player player, PromptType type, String targetBotId, String promptMsg) {
        player.closeInventory();
        chatPrompts.put(player.getUniqueId(), new PendingChatPrompt(type, targetBotId, System.currentTimeMillis() + 45_000L));
        player.sendMessage(Component.text("[ChunkBot] ", NamedTextColor.AQUA).append(Component.text(promptMsg, NamedTextColor.YELLOW)));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerChatPrompt(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PendingChatPrompt prompt = chatPrompts.remove(player.getUniqueId());
        if (prompt == null) {
            return;
        }
        if (System.currentTimeMillis() > prompt.expiresAt()) {
            return;
        }

        event.setCancelled(true);
        String input = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (input.equalsIgnoreCase("iptal") || input.equalsIgnoreCase("cancel")) {
                Lang.send(player, true, "cancelled");
                if (prompt.targetBotId() != null) {
                    openEditMenu(player, botManager.getProfile(prompt.targetBotId()), false);
                } else {
                    openMainMenu(player, 0);
                }
                return;
            }

            switch (prompt.type()) {
                case CREATE_NAMED -> {
                    ActionResult res = botManager.createBot(player, input, null);
                    sendFeedback(player, res);
                    if (res.success() && res.profile() != null) {
                        openEditMenu(player, res.profile(), false);
                    } else {
                        openMainMenu(player, 0);
                    }
                }
                case RENAME_BOT -> {
                    ActionResult res = botManager.renameBot(player, prompt.targetBotId(), input);
                    sendFeedback(player, res);
                    BotProfile target = res.profile() != null ? res.profile() : botManager.getProfile(prompt.targetBotId());
                    openEditMenu(player, target, false);
                }
                case CHANGE_SKIN -> {
                    ActionResult res = botManager.updateBotSkin(player, prompt.targetBotId(), input);
                    sendFeedback(player, res);
                    openEditMenu(player, botManager.getProfile(prompt.targetBotId()), false);
                }
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        chatPrompts.remove(event.getPlayer().getUniqueId());
    }

    private void playToggleSound(Player player, boolean newState) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, newState ? 1.3F : 0.85F);
    }

    private void sendFeedback(Player player, ActionResult result) {
        Lang.reply(player, result.success(), result.message());
    }

    private ItemStack makeLockedItem(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            meta.getPersistentDataContainer().set(guiLockKey, PersistentDataType.BYTE, (byte) 1);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static Component text(String content, NamedTextColor color, boolean bold) {
        Component comp = Component.text(content, color).decoration(TextDecoration.ITALIC, false);
        if (bold) {
            comp = comp.decorate(TextDecoration.BOLD);
        }
        return comp;
    }

    private static String formatWorldName(Lang lang, String raw) {
        if (raw == null) {
            return lang.t("world.overworld");
        }
        return switch (raw) {
            case "world" -> lang.t("world.overworld");
            case "world_nether" -> lang.t("world.nether");
            case "world_the_end" -> lang.t("world.end");
            default -> raw;
        };
    }
}
