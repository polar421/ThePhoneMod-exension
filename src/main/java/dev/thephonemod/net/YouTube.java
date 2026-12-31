package dev.thephonemod.net;

import dev.thephonemod.Config;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.thephonemod.ThePhoneMod;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class YouTube {
    private static List<Playlist> playlists;
    private static boolean playlistsLoading;
    public static String playlistsError = "";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Saved saved;

    private YouTube() {
    }

    public static List<Playlist> playlists() {
        if (playlists == null && !playlistsLoading && Google.signedIn()) {
            playlistsLoading = true;
            playlistsError = "";
            Google.api(
                "playlists?part=snippet,contentDetails&mine=true&maxResults=50",
                true,
                r -> {
                    playlistsLoading = false;
                    if (!r.ok()) {
                        playlistsError = why(r);
                        playlists = List.of();
                    } else {
                        List<Playlist> out = new ArrayList<>();

                        for (JsonElement e : Web.arr(r.json(), "items")) {
                            JsonObject o = e.getAsJsonObject();
                            JsonObject sn = Web.obj(o, "snippet");
                            out.add(
                                new Playlist(
                                    Web.str(o, "id", ""),
                                    Web.str(sn, "title", ""),
                                    Web.num(Web.obj(o, "contentDetails"), "itemCount", 0L),
                                    Videos.thumbOf(sn)
                                )
                            );
                        }

                        playlists = out;
                    }
                }
            );
            return null;
        } else {
            return playlists;
        }
    }

    public static void forgetPlaylists() {
        playlists = null;
    }

    public static void addToPlaylist(String playlistId, String vidId, Consumer<String> done) {
        JsonObject bdy = new JsonObject();
        JsonObject sn = new JsonObject();
        JsonObject res = new JsonObject();
        res.addProperty("kind", "youtube#video");
        res.addProperty("videoId", vidId);
        sn.addProperty("playlistId", playlistId);
        sn.add("resourceId", res);
        bdy.add("snippet", sn);
        Google.request("POST", "playlistItems?part=snippet", bdy.toString(), r -> {
            if (r.ok()) {
                forgetPlaylists();
            }

            done.accept(r.ok() ? null : why(r));
        });
    }

    public static void newPlaylist(String heading, String vidId, Consumer<String> done) {
        JsonObject body = new JsonObject();
        JsonObject sn = new JsonObject();
        JsonObject stat = new JsonObject();
        sn.addProperty("title", heading);
        stat.addProperty("privacyStatus", "private");
        body.add("snippet", sn);
        body.add("status", stat);
        Google.request("POST", "playlists?part=snippet,status", body.toString(), r -> {
            if (!r.ok()) {
                done.accept(why(r));
            } else {
                String id = Web.str(r.json(), "id", "");
                forgetPlaylists();
                if (vidId != null && !id.isEmpty()) {
                    addToPlaylist(id, vidId, done);
                } else {
                    done.accept(null);
                }
            }
        });
    }

    public static String why(Web.Reply r) {
        String txt = r.body();
        if (r.status() == 0) {
            return r.error();
        }

        if (!txt.contains("insufficientPermissions") && !txt.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT") && (r.status() != 403 || !txt.contains("scope"))) {
            if (txt.contains("commentsDisabled")) {
                return "Comments are turned off for this video";
            } else if (txt.contains("quotaExceeded")) {
                return "YouTube's daily limit for this relay is used up - try tomorrow";
            } else {
                return r.status() == 401 ? "Sign in to Google again" : r.error();
            }
        } else {
            return "Google didn't give The Phone Mod permission for that";
        }
    }

    private static Path file() {
        return Config.dataDir().resolve("blockcast.json");
    }

    private static Saved saved() {
        if (saved != null) {
            return saved;
        }

        saved = new Saved();

        try {
            Path f = file();
            if (Files.exists(f)) {
                Saved s = (Saved)GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Saved.class);
                if (s != null) {
                    if (s.history != null) {
                        saved.history = s.history;
                    }

                    if (s.later != null) {
                        saved.later = s.later;
                    }
                }
            }
        } catch (Exception e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't read blockcast.json", e);
        }

        saved.history.removeIf(v -> v == null || v.id() == null);
        saved.later.removeIf(v -> v == null || v.id() == null);
        return saved;
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(saved()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't save blockcast.json", e);
        }
    }

    public static void bringIn(Path other) {
        try {
            Saved s = Files.isRegularFile(other) ? GSON.fromJson(Files.readString(other, StandardCharsets.UTF_8), Saved.class) : null;
            if (s != null) {
                addNew(saved().history, s.history, 200);
                addNew(saved().later, s.later, 500);
                save();
            }
        } catch (Exception e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't bring YouTube history over", e);
        }
    }

    private static void addNew(List<Videos.Video> to, List<Videos.Video> from, int most) {
        if (from != null) {
            for (Videos.Video v : from) {
                if (v != null && v.id() != null && to.size() < most && to.stream().noneMatch(o -> o.id().equals(v.id()))) {
                    to.add(v);
                }
            }
        }
    }

    public static List<Videos.Video> history() {
        return saved().history;
    }

    public static List<Videos.Video> later() {
        return saved().later;
    }

    public static void watched(Videos.Video v) {
        if (v != null && !v.id().isEmpty()) {
            List<Videos.Video> h = saved().history;
            h.removeIf(o -> o.id().equals(v.id()));
            h.add(0, v);

            while (h.size() > 200) {
                h.remove(h.size() - 1);
            }

            save();
        }
    }

    public static boolean inLater(String id) {
        for (Videos.Video v : saved().later) {
            if (v.id().equals(id)) {
                return true;
            }
        }

        return false;
    }

    public static boolean toggleLater(Videos.Video v) {
        List<Videos.Video> l = saved().later;
        boolean had = l.removeIf(o -> o.id().equals(v.id()));
        if (!had) {
            l.add(0, v);
        }

        save();
        return !had;
    }

    public static void clearHistory() {
        saved().history.clear();
        save();
    }

    public record Playlist(String id, String title, long count, String thumb) {
    }

    private static final class Saved {
        List<Videos.Video> history = new ArrayList<>();
        List<Videos.Video> later = new ArrayList<>();
    }
}
