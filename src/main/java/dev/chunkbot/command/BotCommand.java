package dev.chunkbot.command;

import dev.chunkbot.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import dev.chunkbot.ChunkBotPlugin;
import dev.chunkbot.gui.BotGuiManager;
import dev.chunkbot.manager.BotManager;
import dev.chunkbot.manager.BotManager.ActionResult;
import dev.chunkbot.model.BotProfile;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class BotCommand implements BasicCommand {

    private static final List<String> TURKISH = List.of(
            "menu", "olustur", "ac", "kapat", "duzenle", "canta", "hedef", "gorunmez", "tasi",
            "skin", "isinlan", "sil", "hepsinikapat", "yenile", "yardim");
    private static final List<String> ENGLISH = List.of(
            "menu", "create", "on", "off", "edit", "bag", "target", "invisible", "move",
            "skin", "tp", "delete", "stopall", "reload", "help");

    private final ChunkBotPlugin plugin;
    private final BotManager botManager;
    private final BotGuiManager guiManager;

    public BotCommand(ChunkBotPlugin plugin, BotManager botManager, BotGuiManager guiManager) {
        this.plugin = plugin;
        this.botManager = botManager;
        this.guiManager = guiManager;
    }

    @Override
    public boolean canUse(CommandSender sender) {
        if (plugin.isOpOnly()) {
            return sender.isOp() || sender.hasPermission("chunkbot.admin");
        }
        return sender.hasPermission("chunkbot.use") || sender.isOp();
    }

    @Override
    public void execute(CommandSourceStack stack, String[] args) {
        CommandSender sender = stack.getSender();
        if (!canUse(sender)) {
            Lang.send(sender, false, "command.deny");
            return;
        }

        // Arguman verilmezse dogrudan Envanter Kontrol Panelini ac!
        if (args.length == 0) {
            if (sender instanceof Player player) {
                guiManager.openMainMenu(player, 0);
            } else {
                sendHelp(sender);
            }
            return;
        }

        String sub = normalizeCommand(args[0]);
        switch (sub) {
            case "menu", "gui", "panel", "liste", "list" -> {
                if (sender instanceof Player player) {
                    guiManager.openMainMenu(player, 0);
                } else {
                    Lang.send(sender, true, "summary", botManager.getAllProfiles().size(), botManager.getActiveCount());
                }
            }
            case "duzenle", "ayar", "ayarlar", "edit" -> {
                if (!(sender instanceof Player player)) {
                    return;
                }
                if (args.length < 2) {
                    guiManager.openMainMenu(player, 0);
                    return;
                }
                BotProfile profile = botManager.getProfile(args[1]);
                if (profile == null) {
                    Lang.send(sender, false, "notFound", args[1]);
                    return;
                }
                guiManager.openEditMenu(player, profile, false);
            }
            case "canta", "ekipman", "envanter", "bag", "inv" -> {
                if (!(sender instanceof Player player)) {
                    return;
                }
                if (args.length < 2) {
                    guiManager.openMainMenu(player, 0);
                    return;
                }
                BotProfile profile = botManager.getProfile(args[1]);
                if (profile == null) {
                    Lang.send(sender, false, "notFound", args[1]);
                    return;
                }
                guiManager.openEquipmentMenu(player, profile);
            }
            case "olustur", "kur", "ekle", "create", "spawn" -> {
                if (!(sender instanceof Player player)) {
                    Lang.send(sender, false, "playersOnly");
                    return;
                }
                String requestedName = args.length >= 2 ? args[1] : null;
                String optionalSkin = args.length >= 3 ? args[2] : null;
                ActionResult result = botManager.createBot(player, requestedName, optionalSkin);
                sendActionResult(player, result);
                if (result.success() && result.profile() != null) {
                    guiManager.openEditMenu(player, result.profile(), false);
                }
            }
            case "ac", "baslat", "aktif", "on", "start", "enable" -> {
                if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "ac" : "on");
                    return;
                }
                sendActionResult(sender, botManager.activateBot(sender, args[1]));
            }
            case "kapat", "durdur", "deaktif", "off", "stop", "disable" -> {
                if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "kapat" : "off");
                    return;
                }
                sendActionResult(sender, botManager.deactivateBot(sender, args[1]));
            }
            case "hedef", "aggro", "target" -> {
                if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "hedef" : "target");
                    return;
                }
                BotProfile profile = botManager.getProfile(args[1]);
                if (profile == null) {
                    Lang.send(sender, false, "notFound", args[1]);
                    return;
                }
                if (!botManager.canManage(sender, profile)) {
                    Lang.send(sender, false, "denied.edit");
                    return;
                }
                profile.setMobTargetable(!profile.isMobTargetable());
                botManager.applyProfileChangesLive(profile);
                Lang.send(sender, true, "target.state", profile.getName(), Lang.of(sender).t(profile.isMobTargetable() ? "on" : "off"));
            }
            case "gorunmez", "gorunmezlik", "invisible", "vanish" -> {
                if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "gorunmez" : "invisible");
                    return;
                }
                BotProfile profile = botManager.getProfile(args[1]);
                if (profile == null) {
                    Lang.send(sender, false, "notFound", args[1]);
                    return;
                }
                if (!botManager.canManage(sender, profile)) {
                    Lang.send(sender, false, "denied.edit");
                    return;
                }
                profile.setInvisible(!profile.isInvisible());
                botManager.applyProfileChangesLive(profile);
                Lang.send(sender, true, "visibility.state", profile.getName(), Lang.of(sender).t(profile.isInvisible() ? "on" : "off"));
            }
            case "tasi", "buraya", "move", "tphere" -> {
                if (!(sender instanceof Player player)) {
                    Lang.send(sender, false, "playersOnly");
                } else if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "tasi" : "move");
                } else {
                    sendActionResult(player, botManager.moveBotHere(player, args[1]));
                }
            }
            case "skin", "gorunum" -> {
                if (args.length >= 3) {
                    sendActionResult(sender, botManager.updateBotSkin(sender, args[1], args[2]));
                } else {
                    Lang.send(sender, false, "skin.usage");
                }
            }
            case "isinlan", "tp", "git" -> {
                if (!(sender instanceof Player player)) {
                    Lang.send(sender, false, "playersOnly");
                } else if (args.length < 2) {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "isinlan" : "tp");
                } else {
                    boolean allowed = player.isOp()
                            || player.hasPermission("chunkbot.admin")
                            || plugin.getConfig().getBoolean("permissions.allow-teleport-for-all", false);
                    if (!allowed) {
                        Lang.send(player, false, "teleport.deny");
                        return;
                    }
                    BotProfile profile = botManager.getProfile(args[1]);
                    if (profile != null) {
                        World world = Bukkit.getWorld(profile.getWorldName());
                        if (world != null) {
                            player.teleport(new Location(world, profile.getX(), profile.getY(), profile.getZ(), profile.getYaw(), profile.getPitch()));
                            Lang.send(player, true, "teleport.done", profile.getName());
                        } else {
                            Lang.send(player, false, "world.missing");
                        }
                    } else {
                        Lang.send(player, false, "notFound", args[1]);
                    }
                }
            }
            case "sil", "kaldir", "remove", "delete" -> {
                if (args.length >= 2) {
                    sendActionResult(sender, botManager.deleteBot(sender, args[1]));
                } else {
                    Lang.send(sender, false, "usage", Lang.of(sender) == Lang.TR ? "sil" : "delete");
                }
            }
            case "hepsinikapat", "tumunukapat", "stopall" -> {
                int count = botManager.deactivateAll(sender);
                Lang.send(sender, true, "all.stopped", count);
            }
            case "yenile", "reload" -> {
                if (!sender.isOp() && !sender.hasPermission("chunkbot.admin")) {
                    Lang.send(sender, false, "reload.deny");
                    return;
                }
                plugin.reloadConfig();
                botManager.refreshActiveBotAttributes();
                Lang.send(sender, true, "reload.done");
            }
            case "yardim", "help" -> sendHelp(sender);
            default -> {
                // Eger dogrudan "/bot BotIsmi" yazildiysa o botun duzenleme penceresini ac!
                if (sender instanceof Player player) {
                    BotProfile direct = botManager.getProfile(args[0]);
                    if (direct != null) {
                        guiManager.openEditMenu(player, direct, false);
                        return;
                    }
                    guiManager.openMainMenu(player, 0);
                } else {
                    sendHelp(sender);
                }
            }
        }
    }

    private static String normalizeCommand(String input) {
        return input.replace('İ','i').toLowerCase(Locale.ROOT)
                .replace('ı','i').replace('ş','s').replace('ç','c')
                .replace('ğ','g').replace('ü','u').replace('ö','o');
    }

    private void sendActionResult(CommandSender sender, ActionResult result) {
        Lang.reply(sender, result.success(), result.message());
    }

    private void sendHelp(CommandSender sender) {
        Lang lang = Lang.of(sender);
        for (String key : List.of("help.title", "help.menu", "help.create", "help.edit", "help.bag", "help.power", "help.move", "help.other")) {
            sender.sendMessage(Component.text(lang.t(key), key.equals("help.title") ? NamedTextColor.AQUA : NamedTextColor.YELLOW));
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack stack, String[] args) {
        CommandSender sender = stack.getSender();
        if (!canUse(sender)) {
            return List.of();
        }

        List<String> commands = Lang.of(sender) == Lang.TR ? TURKISH : ENGLISH;
        if (args.length == 0) {
            return commands;
        }

        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String cmd : commands) {
                if (cmd.startsWith(normalizeCommand(prefix))) {
                    out.add(cmd);
                }
            }
            for (BotProfile p : botManager.getAllProfiles()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(p.getName());
                }
            }
            return out;
        }

        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> suggestions = new ArrayList<>();
            for (BotProfile p : botManager.getAllProfiles()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    suggestions.add(p.getName());
                }
            }
            return suggestions;
        }

        return List.of();
    }
}
