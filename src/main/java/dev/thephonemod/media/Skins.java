package dev.thephonemod.media;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.hd.Skin;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Skins {
    private static final long MAX_AGE_MS = 86400000L;
    private static final long RETRY_MS = 600000L;
    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([A-Za-z0-9+/=]+)\"");
    private static final Pattern SKIN = Pattern.compile("\"SKIN\"\\s*:\\s*\\{[^}]*?\"url\"\\s*:\\s*\"(https?://textures\\.minecraft\\.net/texture/[0-9a-f]{20,80})\"");
    private static final Pattern SLIM = Pattern.compile("\"model\"\\s*:\\s*\"slim\"");
    private static volatile Skin mine;
    private static volatile boolean loading;
    private static volatile long failed;

    private Skins() {
    }

    public static Skin mine() {
        Skin s = mine;
        if (s != null) {
            return s;
        }

        if (!loading && System.currentTimeMillis() - failed > RETRY_MS) {
            loading = true;
            UUID id = Compat.myId();
            CompletableFuture.runAsync(() -> {
                try {
                    mine = load(id);
                } catch (Exception e) {
                    ThePhoneMod.LOG.debug("No skin: {}", e.toString());
                }

                if (mine == null) {
                    failed = System.currentTimeMillis();
                }

                loading = false;
            });
        }

        return Skin.plain();
    }

    private static Skin load(UUID id) throws Exception {
        Path dir = Config.dataDir().resolve("avatars").resolve("skins");
        Path wide = dir.resolve(id + ".png");
        Path slim = dir.resolve(id + "-slim.png");
        Path kept = Files.exists(slim) ? slim : wide;
        boolean have = Files.exists(kept);
        if (have && System.currentTimeMillis() - Files.getLastModifiedTime(kept).toMillis() < MAX_AGE_MS) {
            return read(Files.readAllBytes(kept), kept == slim);
        }

        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(Redirect.NEVER).build();
            HttpResponse<String> profile = http.send(
                get("https://sessionserver.mojang.com/session/minecraft/profile/" + id.toString().replace("-", "")), BodyHandlers.ofString()
            );
            Matcher v = VALUE.matcher(profile.body());
            if (profile.statusCode() == 200 && v.find()) {
                String about = new String(Base64.getDecoder().decode(v.group(1)), StandardCharsets.UTF_8);
                Matcher u = SKIN.matcher(about);
                if (u.find()) {
                    boolean thin = SLIM.matcher(about).find();
                    HttpResponse<byte[]> png = http.send(get(u.group(1).replaceFirst("^http://", "https://")), BodyHandlers.ofByteArray());
                    Skin s = png.statusCode() == 200 && png.body().length <= 262144 ? read(png.body(), thin) : null;
                    if (s != null) {
                        Files.createDirectories(dir);
                        Files.deleteIfExists(thin ? wide : slim);
                        Files.write(thin ? slim : wide, png.body());
                        return s;
                    }
                }
            }
        } catch (java.io.IOException e) {
            ThePhoneMod.LOG.debug("Could not fetch the skin: {}", e.toString());
        }

        return have ? read(Files.readAllBytes(kept), kept == slim) : null;
    }

    private static HttpRequest get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8L)).GET().build();
    }

    private static Skin read(byte[] png, boolean slim) throws Exception {
        BufferedImage b = Images.decode(png);
        int w = b.getWidth();
        int h = b.getHeight();
        return w != 64 || h != 64 && h != 32 ? null : new Skin(b.getRGB(0, 0, w, h, null, 0, w), w, h, slim);
    }
}
