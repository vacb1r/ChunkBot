package dev.chunkbot;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/** Choose a language for each recipient. Do not cache a player's client settings. */
public enum Lang {
    EN(Locale.ENGLISH), TR(Locale.forLanguageTag("tr"));

    private final Locale locale;
    private final Properties messages = new Properties();

    Lang(Locale locale) {
        this.locale = locale;
        String file = "/lang/" + locale.getLanguage() + ".properties";
        try (var stream = Objects.requireNonNull(Lang.class.getResourceAsStream(file), file);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            messages.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + file, e);
        }
    }

    public static Lang of(CommandSender recipient) {
        return recipient instanceof Player player && "tr".equals(player.locale().getLanguage()) ? TR : EN;
    }

    public String t(String key, Object... args) {
        String pattern = Objects.requireNonNull(messages.getProperty(key), key);
        return args.length == 0 ? pattern : String.format(locale, pattern, args);
    }

    // Use literal components so names and chat input cannot introduce formatting tags.
    public static void reply(CommandSender recipient, boolean success, String message) {
        var prefix = Component.text("[ChunkBot] ", success ? NamedTextColor.AQUA : NamedTextColor.RED);
        recipient.sendMessage(prefix.append(Component.text(message, success ? NamedTextColor.GREEN : NamedTextColor.GRAY)));
    }

    public static void send(CommandSender recipient, boolean success, String key, Object... args) {
        reply(recipient, success, of(recipient).t(key, args));
    }
}
