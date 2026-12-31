package dev.thephonemod.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.net.Accounts;
import dev.thephonemod.net.Google;
import dev.thephonemod.net.Web;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class Spotify {
    static final int PORT = 43819;
    static final String REDIRECT = "http://127.0.0.1:" + PORT + "/callback";
    private static final String ACCOUNTS = "https://accounts.spotify.com/";
    private static final String SCOPES = "playlist-read-private playlist-read-collaborative user-read-playback-state user-modify-playback-state user-library-read user-library-modify playlist-modify-private playlist-modify-public";
    private static final String API = "https://api.spotify.com/v1/";
    public static final int MAX_SET = 20;
    private static final String NOT_INVITED = "You're signed in, but Spotify only lets accounts on The Phone Mod's list in. Ask an owner to add your Spotify email. It starts working by itself after that. YouTube and SoundCloud work without it";
    private static final String OWNER = "Spotify paused The Phone Mod's access because the app's owner has no Premium right now";
    private static final String NO_DEVICE = "No active Spotify device. Open Spotify on this computer or your phone, then try again";
    private static final String PREMIUM = "Spotify Premium is required to control playback from here";
    private static final String AGAIN = "Sign in to Spotify again (Account) to allow this";
    private static final String GONE = "Couldn't reach Spotify. Try again in a moment";
    public static String nowUri = "";
    public static String nowImage = "";
    public static String myId = "";
    public static boolean nowExplicit;
    public static final Set<String> disallows = new HashSet<>();
    public static final Set<String> likedIds = Collections.synchronizedSet(new HashSet<>());
    public static final Set<String> explicitIds = Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> likeChecked = Collections.synchronizedSet(new HashSet<>());
    private static boolean hadDevice;
    private static String deviceId = "";
    private static final List<Consumer<String>> asking = new ArrayList<>();
    public static volatile boolean waiting;
    public static String error = "";
    public static final List<Playlist> playlists = new ArrayList<>();
    public static boolean loadingPlaylists;
    public static String nowTitle;
    public static String nowArtist = "";
    public static String device = "";
    public static boolean nowPlaying;
    public static int volume = -1;
    private static long nextPoll;
    private static ServerSocket server;
    public static long progressMs;
    public static long durationMs;
    public static long progressAt;
    public static boolean shuffle;
    public static int repeat;
    public static final String[] TYPES = new String[]{"track", "album", "artist", "playlist"};
    public static final List<Item> results = new ArrayList<>();
    public static boolean searching;
    public static String searchError = "";
    public static String lastQuery = "";
    public static int searchType;
    private static long ask;
    public static Page page;
    private static final ArrayDeque<Page> pages = new ArrayDeque<>();

    private Spotify() {
    }

    public static boolean allowed(String act) {
        return !disallows.contains(act);
    }

    public static boolean canEdit() {
        String scope = Accounts.get("spotify.scope");
        return scope.isEmpty() || scope.contains("user-library-modify");
    }

    public static boolean explicit(String uri) {
        return explicitIds.contains(uri);
    }

    public static boolean liked(String uri) {
        if (uri != null && !uri.isEmpty() && uri.startsWith("spotify:track:")) {
            if (likeChecked.add(uri)) {
                checkLiked(uri);
            }

            return likedIds.contains(uri);
        } else {
            return false;
        }
    }

    private static String idOf(String uri) {
        return uri.substring(uri.lastIndexOf(':') + 1);
    }

    private static void checkLiked(String uri) {
        api("GET", "me/library/contains?uris=" + Web.enc(uri), "", r -> {
            if (r.status() == 404) {
                api("GET", "me/tracks/contains?ids=" + Web.enc(idOf(uri)), "", rr -> markLiked(uri, rr));
            } else {
                markLiked(uri, r);
            }
        });
    }

    private static void markLiked(String uri, Web.Reply r) {
        if (!r.ok()) {
            likeChecked.remove(uri);
        } else {
            String b = r.body().strip();
            if (b.startsWith("[true")) {
                likedIds.add(uri);
            } else {
                likedIds.remove(uri);
            }
        }
    }

    public static void setLiked(String uri, boolean like, Consumer<String> done) {
        if (!canEdit()) {
            done.accept("Sign in to Spotify again (Account) to let The Phone Mod add to your Liked Songs");
        } else {
            String method = like ? "PUT" : "DELETE";
            api(method, "me/library?uris=" + Web.enc(uri), "", r -> {
                if (r.status() == 404) {
                    api(method, "me/tracks?ids=" + Web.enc(idOf(uri)), "", rr -> likeDone(uri, like, rr, done));
                } else {
                    likeDone(uri, like, r, done);
                }
            });
        }
    }

    private static void likeDone(String uri, boolean like, Web.Reply r, Consumer<String> done) {
        if (r.ok()) {
            if (like) {
                likedIds.add(uri);
            } else {
                likedIds.remove(uri);
            }

            done.accept(null);
        } else {
            done.accept(why(r));
        }
    }

    public static List<Playlist> editablePlaylists() {
        List<Playlist> out = new ArrayList<>();

        for (Playlist p : List.copyOf(playlists)) {
            if (!p.uri().equals("liked") && (myId.isEmpty() || p.ownerId().isEmpty() || p.ownerId().equals(myId))) {
                out.add(p);
            }
        }

        return out;
    }

    public static void addToPlaylist(Playlist p, String uri, Consumer<String> done) {
        if (!canEdit()) {
            done.accept("Sign in to Spotify again (Account) to let The Phone Mod add to your playlists");
        } else {
            String body = "{\"uris\":[\"" + uri.replace("\"", "") + "\"]}";
            String id = Web.enc(idOf(p.uri()));
            api(
                "POST",
                "playlists/" + id + "/items",
                body,
                r -> {
                    if (r.status() == 404) {
                        api(
                            "POST",
                            "playlists/" + id + "/tracks",
                            body,
                            rr -> done.accept(rr.ok() ? null : (rr.status() == 403 ? "Spotify won't let you add to " + p.name() : rr.error()))
                        );
                    } else {
                        done.accept(r.ok() ? null : (r.status() == 403 ? "Spotify won't let you add to " + p.name() : r.error()));
                    }
                }
            );
        }
    }

    public static String webLink(String uri) {
        if (uri == null || !uri.startsWith("spotify:")) {
            return "https://open.spotify.com/";
        }

        if (uri.equals("spotify:collection") || uri.equals("liked")) {
            return "https://open.spotify.com/collection/tracks";
        }

        if (uri.startsWith("spotify:search:")) {
            return "https://open.spotify.com/search/" + Web.enc(uri.substring(15)).replace("+", "%20");
        }

        String[] parts = uri.split(":");
        return parts.length < 3 ? "https://open.spotify.com/" : "https://open.spotify.com/" + parts[1] + "/" + Web.enc(parts[parts.length - 1]);
    }

    public static boolean hasApp() {
        return !device.isEmpty() || hadDevice;
    }

    public static void openInSpotify(String uri) {
        Compat.openUrl(hasApp() ? webLink(uri) : "https://www.spotify.com/download/");
    }

    public static boolean offered() {
        return !Google.spotifyClientId.isEmpty();
    }

    public static boolean signedIn() {
        return !Accounts.get("spotify.refresh").isEmpty();
    }

    public static boolean blocked() {
        return signedIn() && (error.equals(NOT_INVITED) || error.equals(OWNER));
    }

    private static void letIn() {
        if (blocked()) {
            error = "";
            loadPlaylists();
        } else if (error.equals(GONE)) {
            error = "";
        }
    }

    public static boolean active() {
        return signedIn() && nowTitle != null;
    }

    public static void signIn() {
        if (!offered()) {
            error = "Spotify isn't set up on this relay";
        } else {
            cancelSignIn();
            error = "";
            byte[] raw = new byte[48];
            new SecureRandom().nextBytes(raw);
            String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            byte[] st = new byte[12];
            new SecureRandom().nextBytes(st);
            String state = Base64.getUrlEncoder().withoutPadding().encodeToString(st);

            String challenge;
            try {
                challenge = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
                server = new ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1"));
                server.setSoTimeout(300000);
            } catch (Exception e) {
                error = "Couldn't get ready for Spotify's sign-in. Something else is using port " + PORT;
                return;
            }

            waiting = true;
            String client = Google.spotifyClientId;
            ServerSocket srv = server;
            Thread t = new Thread(() -> listen(srv, state, verifier, client), "The Phone Mod Spotify sign-in");
            t.setDaemon(true);
            t.start();
            Compat.openUrl(
                ACCOUNTS + "authorize?response_type=code&client_id="
                    + Web.enc(client)
                    + "&scope="
                    + Web.enc(SCOPES)
                    + "&redirect_uri="
                    + Web.enc(REDIRECT)
                    + "&code_challenge_method=S256&code_challenge="
                    + challenge
                    + "&state="
                    + state
            );
        }
    }

    public static void cancelSignIn() {
        waiting = false;

        try {
            if (server != null) {
                server.close();
            }
        } catch (Exception ignored) {
        }

        server = null;
    }

    private static void listen(ServerSocket srv, String st, String verifier, String client) {
        long until = System.currentTimeMillis() + 300000L;

        try {
            while (!srv.isClosed()) {
                try (Socket s = srv.accept()) {
                    s.setSoTimeout(1500);
                    InputStream in = s.getInputStream();
                    StringBuilder line = new StringBuilder();

                    int c;
                    while ((c = in.read()) != -1 && c != 10 && line.length() < 4000) {
                        line.append((char)c);
                    }

                    String[] parts = line.toString().split(" ");
                    String where = parts.length > 1 ? parts[1] : "";
                    if (!where.startsWith("/callback")) {
                        reply(s.getOutputStream(), 404, "Not here.");
                        continue;
                    }

                    Map<String, String> q = query(where);
                    if (!st.equals(q.get("state"))) {
                        reply(s.getOutputStream(), 400, "This is an old sign-in page. Use the newest one, or try again from the phone.");
                        continue;
                    }

                    boolean ok = q.containsKey("code");
                    reply(
                        s.getOutputStream(),
                        200,
                        ok
                            ? "Spotify is connected. You can close this tab and go back to Minecraft."
                            : "Spotify sign-in didn't finish" + (q.containsKey("error") ? " (" + q.get("error") + ")" : "") + ". Try again from the phone."
                    );
                    String code = q.get("code");
                    String err = q.get("error");
                    Minecraft.getInstance().execute(() -> {
                        cancelSignIn();
                        if (ok) {
                            exchange(code, verifier, client);
                        } else {
                            error = err != null && err.contains("denied") ? "Sign-in was cancelled" : "Spotify sign-in didn't finish";
                        }
                    });
                } catch (SocketException | SocketTimeoutException e) {
                    if (srv.isClosed() || System.currentTimeMillis() > until) {
                        throw e;
                    }

                    continue;
                }

                return;
            }
        } catch (Exception e) {
            Minecraft.getInstance().execute(() -> {
                if (waiting && server == srv) {
                    cancelSignIn();
                    error = "Spotify sign-in timed out";
                }
            });
        }
    }

    private static Map<String, String> query(String path) {
        Map<String, String> m = new LinkedHashMap<>();
        int i = path.indexOf('?');
        if (i < 0) {
            return m;
        }

        for (String kv : path.substring(i + 1).split("&")) {
            int e = kv.indexOf('=');
            if (e > 0) {
                m.put(kv.substring(0, e), URLDecoder.decode(kv.substring(e + 1), StandardCharsets.UTF_8));
            }
        }

        return m;
    }

    private static void reply(OutputStream out, int code, String str) throws Exception {
        String html = "<!doctype html><meta charset=utf-8><title>The Phone Mod</title><body style=\"font-family:sans-serif;background:#111;color:#eee;padding:40px\"><h2>The Phone Mod</h2><p>"
            + str.replace("<", "&lt;")
            + "</p>";
        byte[] b = html.getBytes(StandardCharsets.UTF_8);
        out.write(
            ("HTTP/1.1 " + code + " OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII)
        );
        out.write(b);
        out.flush();
    }

    private static void exchange(String code, String verifier, String client) {
        Web.post(
            ACCOUNTS + "api/token",
            "application/x-www-form-urlencoded",
            Web.form(
                Map.of(
                    "grant_type",
                    "authorization_code",
                    "code",
                    code,
                    "redirect_uri",
                    REDIRECT,
                    "client_id",
                    client,
                    "code_verifier",
                    verifier
                )
            ),
            Map.of(),
            r -> {
                if (!r.ok()) {
                    error = r.status() == 0 ? GONE : "Spotify didn't finish the sign-in: " + r.error();
                } else {
                    save(r.json());
                    error = "";
                    ThePhoneMod.ui().toast("Signed in to Spotify");
                    loadPlaylists();
                    nextPoll = 0L;
                }
            }
        );
    }

    private static void save(JsonObject j) {
        Accounts.set("spotify.token", Web.str(j, "access_token", ""));
        String scope = Web.str(j, "scope", "");
        if (!scope.isEmpty()) {
            Accounts.set("spotify.scope", scope);
        }

        String refresh = Web.str(j, "refresh_token", "");
        if (!refresh.isEmpty()) {
            Accounts.set("spotify.refresh", refresh);
        }

        Accounts.set("spotify.expires", String.valueOf(System.currentTimeMillis() + Web.num(j, "expires_in", 3600L) * 1000L - 60000L));
    }

    public static void signOut() {
        Accounts.set("spotify.token", "");
        Accounts.set("spotify.refresh", "");
        Accounts.set("spotify.expires", "");
        Accounts.set("spotify.scope", "");
        likedIds.clear();
        likeChecked.clear();
        myId = "";
        playlists.clear();
        loadingPlaylists = false;
        results.clear();
        lastQuery = "";
        searchError = "";
        closeAllPages();
        nowTitle = null;
        nowPlaying = false;
        device = "";
        deviceId = "";
        hadDevice = false;
        error = "";
    }

    private static void token(Consumer<String> then) {
        String t = Accounts.get("spotify.token");

        long exp;
        try {
            exp = Long.parseLong(Accounts.get("spotify.expires"));
        } catch (NumberFormatException e) {
            exp = 0L;
        }

        if (!t.isEmpty() && System.currentTimeMillis() < exp) {
            then.accept(t);
        } else if (signedIn() && offered()) {
            asking.add(then);
            if (asking.size() == 1) {
                refresh();
            }
        } else {
            then.accept("");
        }
    }

    private static void refresh() {
        String used = Accounts.get("spotify.refresh");
        Web.post(
            ACCOUNTS + "api/token",
            "application/x-www-form-urlencoded",
            Web.form(Map.of("grant_type", "refresh_token", "refresh_token", used, "client_id", Google.spotifyClientId)),
            Map.of(),
            r -> {
                if (used.equals(Accounts.get("spotify.refresh"))) {
                    if (r.ok()) {
                        save(r.json());
                    } else if (r.body().contains("invalid_grant")) {
                        signOut();
                        error = "Your Spotify sign-in expired. Connect again";
                    } else {
                        Accounts.set("spotify.token", "");
                        error = r.body().contains("invalid_client") ? "Spotify doesn't know this relay's app id. Tell whoever runs the relay" : GONE;
                    }
                }

                List<Consumer<String>> all = List.copyOf(asking);
                asking.clear();
                String now = Accounts.get("spotify.token");
                all.forEach(c -> c.accept(now));
            }
        );
    }

    private static String why(Web.Reply r) {
        String b = r.body();
        return switch (r.status()) {
            case 0 -> b.equals("No connection") ? GONE : b;
            case 401 -> AGAIN;
            case 403 -> {
                if (b.contains("owner of the app")) {
                    yield OWNER;
                }

                if (b.contains("registered")) {
                    yield NOT_INVITED;
                }

                if (b.contains("scope")) {
                    yield AGAIN;
                }

                if (b.contains("PREMIUM") || b.contains("remium")) {
                    yield PREMIUM;
                }

                yield b.contains("volume") ? "That device's volume can only be changed on the device itself" : "Spotify doesn't allow that right now";
            }
            case 404 -> b.contains("device") || b.contains("DEVICE") ? NO_DEVICE : r.error();
            case 429 -> "Spotify is getting too many requests. Try again in " + Math.max(1, r.pause()) + " seconds";
            default -> r.error();
        };
    }

    private static void api(String method, String pth, String json, Consumer<Web.Reply> done) {
        api(method, pth, json, done, true);
    }

    private static void api(String method, String pth, String json, Consumer<Web.Reply> done, boolean renew) {
        token(t -> {
            if (t.isEmpty()) {
                done.accept(new Web.Reply(0, error.isEmpty() ? "Not connected to Spotify" : error));
                return;
            }

            Web.request(method, API + pth, json, Map.of("Authorization", "Bearer " + t), r -> {
                if (r.status() == 401 && renew) {
                    if (t.equals(Accounts.get("spotify.token"))) {
                        Accounts.set("spotify.token", "");
                    }

                    api(method, pth, json, done, false);
                    return;
                }

                if (r.status() == 429) {
                    nextPoll = Math.max(nextPoll, System.currentTimeMillis() + Math.max(5, r.pause()) * 1000L);
                }

                done.accept(r);
            });
        });
    }

    public static void loadPlaylists() {
        if (signedIn()) {
            loadingPlaylists = true;
            api(
                "GET",
                "me/playlists?limit=50",
                "",
                r -> {
                    loadingPlaylists = false;
                    if (!r.ok()) {
                        error = why(r);
                    } else {
                        error = "";
                        playlists.clear();
                        playlists.add(new Playlist("liked", "Liked Songs", "You", "", -1));
                        if (myId.isEmpty()) {
                            api("GET", "me", "", me -> {
                                if (me.ok()) {
                                    myId = Web.str(me.json(), "id", "");
                                }
                            });
                        }

                        for (JsonElement e : Web.arr(r.json(), "items")) {
                            if (e.isJsonObject()) {
                                JsonObject o = e.getAsJsonObject();
                                JsonArray imgs = Web.arr(o, "images");
                                String img = !imgs.isEmpty() && imgs.get(0).isJsonObject() ? Web.str(imgs.get(0).getAsJsonObject(), "url", "") : "";
                                playlists.add(
                                    new Playlist(
                                        Web.str(o, "uri", ""),
                                        Web.str(o, "name", ""),
                                        Web.str(Web.obj(o, "owner"), "display_name", ""),
                                        img,
                                        (int)Web.num(Web.obj(o, o.has("items") ? "items" : "tracks"), "total", -1L),
                                        Web.str(Web.obj(o, "owner"), "id", "")
                                    )
                                );
                            }
                        }
                    }
                }
            );
        }
    }

    public static void play(Playlist p) {
        Music.stop();
        if (p.uri().equals("liked")) {
            api("GET", "me/tracks?limit=50", "", r -> {
                if (!r.ok()) {
                    trouble(why(r));
                } else {
                    StringBuilder uris = new StringBuilder("[");

                    for (JsonElement e : Web.arr(r.json(), "items")) {
                        String u = Web.str(Web.obj(e.getAsJsonObject(), "track"), "uri", "");
                        if (!u.isEmpty()) {
                            uris.append(uris.length() > 1 ? "," : "").append('"').append(u).append('"');
                        }
                    }

                    startPlayback("{\"uris\":" + uris + "]}");
                }
            });
        } else {
            startPlayback("{\"context_uri\":\"" + p.uri().replace("\"", "") + "\"}");
        }
    }

    private static void startPlayback(String bdy) {
        order("PUT", "me/player/play", bdy, Spotify::after);
    }

    private static void order(String method, String pth, String bdy, Consumer<Web.Reply> done) {
        api(method, pth, bdy, r -> {
            if (r.status() != 404) {
                done.accept(r);
                return;
            }

            devices((all, bad) -> {
                Device d = best(all);
                if (d == null) {
                    done.accept(bad == null ? r : new Web.Reply(0, bad));
                } else {
                    api(method, pth + (pth.contains("?") ? "&" : "?") + "device_id=" + Web.enc(d.id()), bdy, done);
                }
            });
        });
    }

    public static void devices(BiConsumer<List<Device>, String> done) {
        api("GET", "me/player/devices", "", r -> {
            List<Device> all = new ArrayList<>();

            for (JsonElement e : Web.arr(r.json(), "devices")) {
                JsonObject o = e.getAsJsonObject();
                String id = Web.str(o, "id", "");
                if (!id.isEmpty() && !Web.str(o, "is_restricted", "").equals("true")) {
                    all.add(new Device(id, Web.str(o, "name", "Spotify"), Web.str(o, "type", ""), Web.str(o, "is_active", "").equals("true")));
                }
            }

            hadDevice |= !all.isEmpty();
            done.accept(all, r.ok() ? (all.isEmpty() ? NO_DEVICE : null) : why(r));
        });
    }

    private static Device best(List<Device> all) {
        Device pick = null;

        for (Device d : all) {
            if (d.active()) {
                return d;
            }

            if (pick == null || d.id().equals(deviceId) || d.type().equals("Computer") && !pick.id().equals(deviceId) && !pick.type().equals("Computer")) {
                pick = d;
            }
        }

        return pick;
    }

    public static void playOn(Device d) {
        Music.stop();
        api("PUT", "me/player", "{\"device_ids\":[" + new JsonPrimitive(d.id()) + "],\"play\":true}", r -> {
            if (r.ok()) {
                device = d.name();
                deviceId = d.id();
            }

            after(r);
        });
    }

    private static void after(Web.Reply r) {
        if (r.ok()) {
            error = "";
        } else {
            trouble(why(r));
        }

        nextPoll = Math.max(System.currentTimeMillis() + 800L, r.status() == 429 ? nextPoll : 0L);
    }

    private static void trouble(String what) {
        error = what;
        if (Compat.phoneOpen()) {
            ThePhoneMod.ui().toast(what);
        }
    }

    public static boolean togglePause() {
        boolean pause = nowPlaying;
        progressMs = positionMs();
        progressAt = System.currentTimeMillis();
        nowPlaying = !pause;
        if (pause) {
            api("PUT", "me/player/pause", "", r -> after(r.status() == 404 ? new Web.Reply(204, "") : r));
        } else {
            order("PUT", "me/player/play", "", Spotify::after);
        }

        return pause;
    }

    public static void pauseIfPlaying() {
        if (active() && nowPlaying) {
            togglePause();
        }
    }

    public static void skip(int by) {
        order("POST", by > 0 ? "me/player/next" : "me/player/previous", "", Spotify::after);
    }

    public static long positionMs() {
        long p = progressMs + (nowPlaying ? System.currentTimeMillis() - progressAt : 0L);
        return durationMs > 0L ? Math.min(p, durationMs) : p;
    }

    public static void seek(long ms) {
        progressMs = Math.max(0L, ms);
        progressAt = System.currentTimeMillis();
        api("PUT", "me/player/seek?position_ms=" + progressMs, "", Spotify::after);
    }

    public static void setShuffle(boolean on) {
        shuffle = on;
        api("PUT", "me/player/shuffle?state=" + on, "", Spotify::after);
    }

    public static void setRepeat(int mode) {
        repeat = mode;
        api("PUT", "me/player/repeat?state=" + (mode == 1 ? "context" : (mode == 2 ? "track" : "off")), "", Spotify::after);
    }

    public static int changeVolumeTo(int v) {
        volume = Math.max(0, Math.min(100, v));
        api("PUT", "me/player/volume?volume_percent=" + volume, "", Spotify::after);
        return volume;
    }

    public static float changeVolume(float by) {
        return changeVolumeTo((volume < 0 ? 50 : volume) + Math.round(by * 100.0F)) / 100.0F;
    }

    public static void tick() {
        Music.tick();
        if (signedIn() && System.currentTimeMillis() >= nextPoll) {
            boolean phoneUp = Compat.phoneOpen();
            nextPoll = System.currentTimeMillis() + (phoneUp ? 5000 : 20000);
            api("GET", "me/player", "", r -> {
                if (r.ok()) {
                    letIn();
                }

                if (r.status() != 204 && r.ok()) {
                    JsonObject j = r.json();
                    JsonObject item = Web.obj(j, "item");
                    nowTitle = Web.str(item, "name", null);
                    nowUri = Web.str(item, "uri", "");
                    nowImage = image(item);
                    if (nowImage.isEmpty()) {
                        nowImage = image(Web.obj(item, "show"));
                    }

                    nowExplicit = item.has("explicit") && item.get("explicit").isJsonPrimitive() && item.get("explicit").getAsBoolean();
                    if (nowExplicit && !nowUri.isEmpty()) {
                        explicitIds.add(nowUri);
                    }

                    disallows.clear();
                    JsonObject dis = Web.obj(Web.obj(j, "actions"), "disallows");

                    for (Entry<String, JsonElement> e : dis.entrySet()) {
                        if (e.getValue().isJsonPrimitive() && e.getValue().getAsBoolean()) {
                            disallows.add(e.getKey());
                        }
                    }

                    List<String> artists = new ArrayList<>();

                    for (JsonElement e : Web.arr(item, "artists")) {
                        artists.add(Web.str(e.getAsJsonObject(), "name", ""));
                    }

                    nowArtist = String.join(", ", artists);
                    nowPlaying = j.has("is_playing") && j.get("is_playing").getAsBoolean();
                    JsonObject dev = Web.obj(j, "device");
                    device = Web.str(dev, "name", "");
                    deviceId = Web.str(dev, "id", deviceId);
                    if (!device.isEmpty()) {
                        hadDevice = true;
                        if (error.equals(NO_DEVICE)) {
                            error = "";
                        }
                    }

                    volume = (int)Web.num(dev, "volume_percent", volume);
                    progressMs = Web.num(j, "progress_ms", 0L);
                    durationMs = Web.num(item, "duration_ms", 0L);
                    progressAt = System.currentTimeMillis();
                    shuffle = j.has("shuffle_state") && j.get("shuffle_state").getAsBoolean();
                    String rep = Web.str(j, "repeat_state", "off");
                    repeat = rep.equals("context") ? 1 : (rep.equals("track") ? 2 : 0);
                } else {
                    if (r.status() == 204) {
                        nowTitle = null;
                        nowUri = "";
                        nowImage = "";
                        nowPlaying = false;
                        device = "";
                        disallows.clear();
                    } else if (signedIn()) {
                        error = why(r);
                    }
                }
            });
        }
    }

    public static void search(String q, int typ) {
        long id = ++ask;
        searchType = Math.max(0, Math.min(3, typ));
        lastQuery = q;
        closeAllPages();
        MusicLibrary.searched("sp", q);
        searching = true;
        searchError = "";
        results.clear();
        String t = TYPES[searchType];
        api("GET", "search?type=" + t + "&limit=10&q=" + Web.enc(q), "", r -> {
            if (id == ask) {
                searching = false;
                results.clear();
                if (!r.ok()) {
                    searchError = why(r);
                } else {
                    for (JsonElement e : Web.arr(Web.obj(r.json(), t + "s"), "items")) {
                        if (e.isJsonObject()) {
                            Item it = item(e.getAsJsonObject(), t, "");
                            if (it != null && results.size() < 20) {
                                results.add(it);
                            }
                        }
                    }

                    if (results.isEmpty()) {
                        searchError = "Nothing found";
                    }
                }
            }
        });
    }

    private static String image(JsonObject o) {
        JsonArray imgs = Web.arr(o, "images");
        if (imgs.isEmpty()) {
            imgs = Web.arr(Web.obj(o, "album"), "images");
        }

        if (imgs.isEmpty()) {
            return "";
        }

        JsonElement pick = imgs.get(Math.min(1, imgs.size() - 1));
        return pick.isJsonObject() ? Web.str(pick.getAsJsonObject(), "url", "") : "";
    }

    private static String artists(JsonObject o) {
        List<String> names = new ArrayList<>();

        for (JsonElement e : Web.arr(o, "artists")) {
            if (e.isJsonObject()) {
                names.add(Web.str(e.getAsJsonObject(), "name", ""));
            }
        }

        return String.join(", ", names);
    }

    private static Item item(JsonObject o, String typ, String fallbackImage) {
        String uri = Web.str(o, "uri", "");
        if (uri.isEmpty()) {
            return null;
        }

        if (o.has("explicit") && o.get("explicit").isJsonPrimitive() && o.get("explicit").getAsBoolean()) {
            explicitIds.add(uri);
        }

        String img = image(o);
        if (img.isEmpty()) {
            img = fallbackImage;
        }
        String sub = switch (typ) {
            case "track" -> artists(o);
            case "album" -> "Album · " + artists(o);
            case "artist" -> "Artist";
            default -> "Playlist · " + Web.str(Web.obj(o, "owner"), "display_name", "");
        };
        return new Item(typ, uri, Web.str(o, "name", ""), sub, img);
    }

    public static void open(Item it) {
        if (page != null) {
            pages.push(page);
        }

        Page p = new Page(it);
        page = p;
        p.loading = true;
        String id = it.uri().substring(it.uri().lastIndexOf(':') + 1);
        switch (it.type()) {
            case "album":
                tracks(p, "albums/" + Web.enc(id) + "/tracks?limit=50");
                break;
            case "liked":
                tracks(p, "me/tracks?limit=50");
                break;
            case "playlist":
                api("GET", "playlists/" + Web.enc(id) + "/items?limit=50", "", r -> {
                    if (r.status() == 404) {
                        api("GET", "playlists/" + Web.enc(id) + "/tracks?limit=50", "", rr -> addTracks(p, rr));
                    } else {
                        addTracks(p, r);
                    }
                });
                break;
            case "artist":
                api("GET", "artists/" + Web.enc(id) + "/top-tracks", "", r -> {
                    if (r.status() == 403 || r.status() == 404) {
                        String q = "artist:\"" + it.name().replace("\"", "") + "\"";
                        api("GET", "search?type=track&limit=10&q=" + Web.enc(q), "", rr -> addTracks(p, rr));
                    } else {
                        addTracks(p, r);
                    }
                });
                api("GET", "artists/" + Web.enc(id) + "/albums?include_groups=album,single&limit=10", "", r -> {
                    if (r.ok()) {
                        for (JsonElement e : Web.arr(r.json(), "items")) {
                            if (e.isJsonObject()) {
                                Item a = item(e.getAsJsonObject(), "album", "");
                                if (a != null) {
                                    p.albums.add(a);
                                }
                            }
                        }
                    }
                });
                break;
            default:
                p.loading = false;
                p.error = "Nothing to show";
        }
    }

    public static void closePage() {
        page = pages.isEmpty() ? null : pages.pop();
    }

    public static void closeAllPages() {
        pages.clear();
        page = null;
    }

    public static void loadMore() {
        Page p = page;
        if (p != null && !p.loading && p.more()) {
            p.loading = true;
            String pth = p.next.startsWith(API) ? p.next.substring(API.length()) : p.next;
            p.next = "";
            tracks(p, pth);
        }
    }

    private static void tracks(Page p, String where) {
        api("GET", where, "", r -> addTracks(p, r));
    }

    private static void addTracks(Page p, Web.Reply r) {
        p.loading = false;
        if (!r.ok()) {
            p.error = r.status() == 403 && !r.body().contains("registered") ? "Spotify only shows songs of your own playlists here. You can still play it" : why(r);
        } else {
            JsonObject j = r.json();
            if (j.has("tracks") && j.get("tracks").isJsonObject()) {
                j = Web.obj(j, "tracks");
            }

            JsonArray list = j.has("tracks") && j.get("tracks").isJsonArray() ? Web.arr(j, "tracks") : Web.arr(j, "items");
            String fallback = p.item.type().equals("album") ? p.item.image() : "";

            for (JsonElement e : list) {
                if (e.isJsonObject()) {
                    JsonObject o = e.getAsJsonObject();
                    if (o.has("item") && o.get("item").isJsonObject()) {
                        o = o.getAsJsonObject("item");
                    } else if (o.has("track") && o.get("track").isJsonObject()) {
                        o = o.getAsJsonObject("track");
                    }

                    if ("track".equals(Web.str(o, "type", "track"))) {
                        Item t = item(o, "track", fallback);
                        if (t != null) {
                            p.tracks.add(t);
                        }
                    }
                }
            }

            p.next = Web.str(j, "next", "");
            if (p.tracks.isEmpty() && p.error.isEmpty() && p.next.isEmpty()) {
                p.error = "No songs here";
            }
        }
    }

    public static void playContext(Item it) {
        Music.stop();
        if (it.type().equals("liked")) {
            play(new Playlist("liked", it.name(), "", "", -1));
        } else {
            startPlayback("{\"context_uri\":\"" + it.uri().replace("\"", "") + "\"}");
        }
    }

    public static void playTrack(List<Item> lst, int idx, Item context) {
        if (idx >= 0 && idx < lst.size()) {
            Music.stop();
            String song = lst.get(idx).uri().replace("\"", "");
            if (context == null || !context.type().equals("album") && !context.type().equals("playlist")) {
                List<String> uris = new ArrayList<>();

                for (int i = idx; i < lst.size() && uris.size() < 50; i++) {
                    uris.add(lst.get(i).uri());
                }

                playUris(uris);
            } else {
                startPlayback("{\"context_uri\":\"" + context.uri().replace("\"", "") + "\",\"offset\":{\"uri\":\"" + song + "\"}}");
            }
        }
    }

    public static void playUris(List<String> uris) {
        if (!uris.isEmpty()) {
            Music.stop();
            StringBuilder b = new StringBuilder("{\"uris\":[");

            for (int i = 0; i < uris.size() && i < 50; i++) {
                b.append(i > 0 ? "," : "").append('"').append(uris.get(i).replace("\"", "")).append('"');
            }

            startPlayback(b + "]}");
        }
    }

    public static void addToQueue(String uri, Consumer<String> done) {
        order("POST", "me/player/queue?uri=" + Web.enc(uri), "", r -> {
            after(r);
            done.accept(r.ok() ? null : why(r));
        });
    }

    public record Device(String id, String name, String type, boolean active) {
    }

    public record Item(String type, String uri, String name, String sub, String image) {
    }

    public static final class Page {
        public final Item item;
        public final List<Item> tracks = new ArrayList<>();
        public final List<Item> albums = new ArrayList<>();
        public boolean loading;
        public String error = "";
        String next = "";

        Page(Item i) {
            this.item = i;
        }

        public boolean more() {
            return !this.next.isEmpty();
        }
    }

    public record Playlist(String uri, String name, String owner, String image, int tracks, String ownerId) {
        public Playlist(String uri, String name, String owner, String image, int tracks) {
            this(uri, name, owner, image, tracks, "");
        }
    }
}
