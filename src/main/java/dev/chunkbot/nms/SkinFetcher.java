package dev.chunkbot.nms;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public final class SkinFetcher {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private SkinFetcher() {
    }

    public record SkinData(String value, String signature) {
        public boolean isValid() {
            return value != null && !value.isBlank();
        }
    }

    public static SkinData extractFromOnlinePlayer(Player player) {
        if (player == null) {
            return null;
        }
        PlayerProfile profile = player.getPlayerProfile();
        for (ProfileProperty property : profile.getProperties()) {
            if ("textures".equalsIgnoreCase(property.getName()) && property.getValue() != null && !property.getValue().isBlank()) {
                return new SkinData(property.getValue(), property.getSignature());
            }
        }
        return null;
    }

    public static CompletableFuture<SkinData> fetchByUsernameAsync(String username) {
        if (username == null || username.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }

        // Oncelikle sunucuda aktif olan o isimde bir oyuncu varsa dogrudan kopyala
        Player online = Bukkit.getPlayerExact(username);
        if (online != null) {
            SkinData onlineSkin = extractFromOnlinePlayer(online);
            if (onlineSkin != null && onlineSkin.isValid()) {
                return CompletableFuture.completedFuture(onlineSkin);
            }
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                String encoded = URLEncoder.encode(username.trim(), StandardCharsets.UTF_8);
                HttpRequest uuidReq = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + encoded))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();

                HttpResponse<String> uuidRes = HTTP_CLIENT.send(uuidReq, HttpResponse.BodyHandlers.ofString());
                if (uuidRes.statusCode() != 200 || uuidRes.body() == null) {
                    return null;
                }

                JsonObject uuidJson = JsonParser.parseString(uuidRes.body()).getAsJsonObject();
                if (!uuidJson.has("id")) {
                    return null;
                }
                String mojangId = uuidJson.get("id").getAsString();

                HttpRequest profileReq = HttpRequest.newBuilder()
                        .uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + mojangId + "?unsigned=false"))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();

                HttpResponse<String> profileRes = HTTP_CLIENT.send(profileReq, HttpResponse.BodyHandlers.ofString());
                if (profileRes.statusCode() != 200 || profileRes.body() == null) {
                    return null;
                }

                JsonObject profileJson = JsonParser.parseString(profileRes.body()).getAsJsonObject();
                JsonArray properties = profileJson.getAsJsonArray("properties");
                if (properties == null) {
                    return null;
                }

                for (JsonElement element : properties) {
                    JsonObject prop = element.getAsJsonObject();
                    if (prop.has("name") && "textures".equalsIgnoreCase(prop.get("name").getAsString())) {
                        String value = prop.has("value") ? prop.get("value").getAsString() : null;
                        String sig = prop.has("signature") && !prop.get("signature").isJsonNull()
                                ? prop.get("signature").getAsString()
                                : null;
                        if (value != null && !value.isBlank()) {
                            return new SkinData(value, sig);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            return null;
        });
    }
}
