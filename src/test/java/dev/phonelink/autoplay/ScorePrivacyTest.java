package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ScoreGames.GameDef;
import dev.phonelink.autoplay.ScoreGames.LocalScoreDef;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.games.Rhythm;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.Sweeper;
import dev.thephonemod.net.RhythmBoard;
import dev.thephonemod.proto.Proto;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

/** Regression tests for Score Privacy, upload pathways, local deletion and truthful online deletion. */
public final class ScorePrivacyTest {
    private static int checks;

    private ScorePrivacyTest() {
    }

    public static void main(String[] args) {
        try {
            testRegistryFromHostGames();
            testDefaultsAndPersistence();
            testGlobalOverrideAndGameToggles();
            testSubmissionPathways();
            testQueueCancellation();
            testLocalScoresAndIsolation();
            testOnlineScoresMockServerAndDeletion();
            testNoServerDeleteProtocol();
            System.out.println("ALL SCORE PRIVACY TESTS PASSED (" + checks + " checks)");
        } finally {
            AutoPlayConfig.apply(new Properties());
            ScorePrivacy.resetTrackingForTests();
        }
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void testRegistryFromHostGames() {
        List<GameDef> games = ScoreGames.games();
        check(games.size() == 16, "expected 16 supported game/mode entries, got " + games.size());
        Set<String> ids = new HashSet<>();
        for (GameDef g : games) {
            check(ids.add(g.id()), "duplicate game id " + g.id());
            check(g.title() != null && !g.title().isBlank(), "title for " + g.id());
            check(g.description() != null && !g.description().isBlank(), "description for " + g.id());
            check(g.scores() != null && g.stats() != null, "lists for " + g.id());
        }
        for (String id : List.of("chess", "rhythm", "purrzle", "stacker", "stackerblitz",
                "connect4", "cards", "blocks", "snake", "flap", "run", "siege", "digger", "hop", "sweeper")) {
            check(ids.contains(id), "missing game " + id);
        }
        check(ScoreGames.byId("stackerblitz").title().contains("Blitz"), "Blitz is discoverable");
        check(ScoreGames.byId("rhythm").onlineUploadSupported(), "only Rhythm has online upload");
        for (GameDef g : games) {
            if (!"rhythm".equals(g.id())) {
                check(!g.onlineUploadSupported(), g.id() + " must not claim online upload support");
            }
        }
        check(ScoreGames.byId("rhythm").scores().size() == Rhythm.SONGS.size(),
                "Rhythm song records generated from Rhythm.SONGS");
        check(ScoreGames.byId("purrzle").scores().size() == CatGrid.Level.values().length,
                "Purrzle level records generated from CatGrid.Level");
        check(ScoreGames.byId("hop").scores().size() == BeatHop.LEVELS.size(),
                "Beat Hop level records generated from BeatHop.LEVELS");
        check(ScoreGames.byId("siege").scores().size() == SiegeGame.LEVELS.size(),
                "Mob Siege level records generated from SiegeGame.LEVELS");
        check(ScoreGames.byId("sweeper").scores().size() == Sweeper.Level.values().length,
                "Sweeper records generated from Sweeper.Level");
        check(ScoreGames.byId("rhythm").scores().stream()
                        .allMatch(s -> s.keys().size() == 1 && s.keys().get(0).startsWith("map:keybeat.best.")),
                "Rhythm records use host best keys");
    }

    private static void testDefaultsAndPersistence() {
        AutoPlayConfig.apply(new Properties());
        check(!AutoPlayConfig.scoreUpload, "new install blocks all uploads by default");
        check(AutoPlayConfig.scoreUploadRhythm, "legacy rhythm preference default preserved");
        for (GameDef g : ScoreGames.games()) {
            if (!"rhythm".equals(g.id())) {
                check(!AutoPlayConfig.gameUploadPreference(g.id()), g.id() + " preference defaults off");
            }
            check(!ScorePrivacy.allowed(g.id()), g.id() + " blocked while global default off");
        }
        Properties defaults = AutoPlayConfig.toProperties();
        check("false".equals(defaults.getProperty("scoreUpload")), "global setting saved as false");
        check("true".equals(defaults.getProperty("scoreUpload.rhythm")), "rhythm setting saved");

        Properties saved = new Properties();
        saved.setProperty("enabled", "true");
        saved.setProperty("scoreUpload", "true");
        saved.setProperty("scoreUpload.rhythm", "false");
        saved.setProperty("scoreUpload.purrzle", "true");
        saved.setProperty("scoreUpload.stackerblitz", "true");
        saved.setProperty("scoreUpload.unknown", "true");
        saved.setProperty("rhythmRate", "4");
        AutoPlayConfig.apply(saved);
        check(AutoPlayConfig.scoreUpload, "global true loaded");
        check(!ScorePrivacy.allowed("rhythm"), "saved rhythm false loaded");
        check(ScorePrivacy.gamePreference("purrzle"), "saved Purrzle preference loaded");
        check(ScorePrivacy.gamePreference("stackerblitz"), "saved Blitz preference loaded");
        check(!ScorePrivacy.allowed("unknown"), "unknown game remains blocked");
        Properties roundTrip = AutoPlayConfig.toProperties();
        AutoPlayConfig.apply(new Properties());
        AutoPlayConfig.apply(roundTrip);
        check(AutoPlayConfig.scoreUpload, "global survives restart round trip");
        check(!AutoPlayConfig.scoreUploadRhythm, "rhythm survives restart round trip");
        check(ScorePrivacy.gamePreference("purrzle"), "Purrzle survives restart round trip");
        check(ScorePrivacy.gamePreference("stackerblitz"), "Blitz survives restart round trip");
        check(AutoPlayConfig.rhythmRate == 4, "unrelated settings survive round trip");

        Properties legacy = new Properties();
        legacy.setProperty("scoreUpload", "true");
        legacy.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(legacy);
        check(ScorePrivacy.allowed("rhythm"), "legacy enabled preferences preserved");
        Properties legacyOff = new Properties();
        legacyOff.setProperty("scoreUpload", "true");
        legacyOff.setProperty("scoreUpload.rhythm", "false");
        AutoPlayConfig.apply(legacyOff);
        check(!ScorePrivacy.allowed("rhythm"), "legacy explicitly disabled rhythm preserved");
        Properties bad = new Properties();
        bad.setProperty("scoreUpload", "yes");
        bad.setProperty("scoreUpload.rhythm", "maybe");
        AutoPlayConfig.apply(bad);
        check(!AutoPlayConfig.scoreUpload, "bad boolean leaves global blocked");
        check(AutoPlayConfig.scoreUploadRhythm, "bad rhythm boolean uses safe legacy fallback");
    }

    private static void testGlobalOverrideAndGameToggles() {
        Properties allOn = new Properties();
        allOn.setProperty("scoreUpload", "false");
        allOn.setProperty("scoreUpload.rhythm", "true");
        for (GameDef g : ScoreGames.games()) {
            if (!"rhythm".equals(g.id())) {
                allOn.setProperty("scoreUpload." + g.id(), "true");
            }
        }
        AutoPlayConfig.apply(allOn);
        for (GameDef g : ScoreGames.games()) {
            check(ScorePrivacy.gamePreference(g.id()), g.id() + " preference is set on");
            check(!ScorePrivacy.allowed(g.id()), "global off overrides " + g.id());
            check(ScorePrivacy.statusFor(g.id()).startsWith("BLOCKED (global)"),
                    "status shows global override for " + g.id());
        }

        allOn.setProperty("scoreUpload", "true");
        AutoPlayConfig.apply(allOn);
        check(ScorePrivacy.allowed("rhythm"), "global on + rhythm on permits rhythm");
        check(ScorePrivacy.statusFor("rhythm").equals("ALLOWED"), "Rhythm status allowed");
        for (GameDef g : ScoreGames.games()) {
            if (!"rhythm".equals(g.id())) {
                check(ScorePrivacy.allowed(g.id()), g.id() + " policy preference on");
                check(ScorePrivacy.statusFor(g.id()).equals("NO UPLOAD PATH"),
                        g.id() + " has no online upload path");
            }
        }

        Properties rhythmOff = new Properties();
        rhythmOff.setProperty("scoreUpload", "true");
        rhythmOff.setProperty("scoreUpload.rhythm", "false");
        AutoPlayConfig.apply(rhythmOff);
        check(!ScorePrivacy.allowed("rhythm"), "per-game rhythm off blocks Rhythm");
        check(ScorePrivacy.statusFor("rhythm").contains("game"), "status reports game block");
    }

    private static void testSubmissionPathways() {
        ScorePrivacy.resetTrackingForTests();
        Properties blocked = new Properties();
        blocked.setProperty("scoreUpload", "false");
        blocked.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(blocked);

        String[] pathways = {
                "manual gameplay", "Rhythm completion", "Auto Play", "game completion callback",
                "game transition", "background callback", "queued upload", "automatic retry"
        };
        for (String source : pathways) {
            check(!ScorePrivacy.allowGameUpload("rhythm", source), "blocked pathway: " + source);
        }
        check(ScorePrivacy.blockedCount() >= pathways.length, "blocked attempts are tracked");
        check(!ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_SCORE), "relay protocol blocks score opcode");
        check(ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_TOP), "board lookup opcode stays allowed");
        check(ScorePrivacy.protocolAllowed((byte) 5), "unrelated contact/network opcode stays allowed");

        Properties allowed = new Properties();
        allowed.setProperty("scoreUpload", "true");
        allowed.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(allowed);
        check(ScorePrivacy.allowGameUpload("rhythm", "manual gameplay"), "allowed policy for manual path");
        check(ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_SCORE), "allowed score opcode when policy on");
        check(ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_TOP), "board lookup unaffected");
        check(ScorePrivacy.protocolAllowed((byte) 8), "unrelated opcode unaffected");

        allowed.setProperty("scoreUpload.rhythm", "false");
        AutoPlayConfig.apply(allowed);
        check(!ScorePrivacy.allowGameUpload("rhythm", "Auto Play"), "per-game off blocks Auto Play path");
        check(!ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_SCORE), "per-game off blocks relay boundary");
    }

    private static void testQueueCancellation() {
        Deque<byte[]> queue = new ArrayDeque<>();
        queue.add(new byte[]{Proto.C_RHYTHM_SCORE, 1, 2});
        queue.add(new byte[]{5, 9});
        queue.add(new byte[]{Proto.C_RHYTHM_SCORE, 3});
        queue.add(new byte[]{Proto.C_RHYTHM_TOP, 4});
        check(ScorePrivacy.countFrames(queue, Proto.C_RHYTHM_SCORE) == 2, "two queued score frames counted");
        int purged = ScorePrivacy.purgeFrames(queue, Proto.C_RHYTHM_SCORE);
        check(purged == 2, "two queued score frames cancelled");
        check(ScorePrivacy.countFrames(queue, Proto.C_RHYTHM_SCORE) == 0, "no score frames remain");
        check(queue.size() == 2, "unrelated queued frames preserved");
        check(queue.stream().anyMatch(f -> f[0] == 5), "contact frame preserved");
        check(queue.stream().anyMatch(f -> f[0] == Proto.C_RHYTHM_TOP), "board lookup frame preserved");

        Properties off = new Properties();
        off.setProperty("scoreUpload", "false");
        off.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(off);
        check(!ScorePrivacy.protocolAllowed(Proto.C_RHYTHM_SCORE),
                "queued score frame blocked at write boundary after disabling");
    }

    private static void testLocalScoresAndIsolation() {
        AutoPlayConfig.apply(new Properties());
        MemoryStore store = new MemoryStore();
        store.map.put("field:blocksBest", "250");
        store.map.put("field:blocksLines", "12");
        store.map.put("field:stackerBlitzBest", "500");
        store.map.put("field:stackerWins", "3");
        store.map.put("field:stackerLines", "40");
        store.map.put("field:chessWins", "6");
        store.map.put("field:snakeBest", "77");
        store.map.put("field:sweeperEasy", "22");
        store.map.put("array:hopBest:0", "80");
        store.map.put("array:siegeStars:0", "3");
        store.map.put("map:keybeat.best.sunrise", "1000,10,2,1,0,20");
        store.map.put("map:keybeat.best.lanterns", "900,9,1,0,1,15");
        store.map.put("map:keybeat.clears", "4");
        store.map.put("map:keybeat.speed", "15");
        store.map.put("map:purrzle.best.EASY", "15");
        store.map.put("ext:bestMs:1", "1200");
        store.map.put("map:purrzle.solved", "9");
        store.map.put("ext:puzzlesSolved", "7");
        store.map.put("map:cards.wins", "2");
        store.map.put("field:coins", "999");
        store.map.put("field:ownedData", "keep");

        GameDef blocks = ScoreGames.byId("blocks");
        GameDef rhythm = ScoreGames.byId("rhythm");
        GameDef purrzle = ScoreGames.byId("purrzle");
        check(LocalScoreManager.valueLabel(blocks.scores().get(0), store).equals("250"), "Blocks best value");
        check(LocalScoreManager.valueLabel(purrzle.scores().get(1), store).equals("1.5s"), "Purrzle time value");
        LocalScoreDef sunrise = ScoreGames.score(rhythm, "song.sunrise");
        check(sunrise != null && LocalScoreManager.valueLabel(sunrise, store).equals("1,000"),
                "Rhythm score parsed from host record");
        check(LocalScoreManager.valueLabel(ScoreGames.byId("hop").scores().get(0), store).equals("80"),
                "Beat Hop level best value");
        check(LocalScoreManager.valueLabel(ScoreGames.byId("siege").scores().get(0), store).equals("3/3 stars"),
                "Mob Siege stars value");
        check(LocalScoreManager.valueLabel(ScoreGames.byId("sweeper").scores().get(0), store).equals("22s"),
                "Sweeper best seconds");
        check(LocalScoreManager.statsSummary(ScoreGames.byId("chess"), store).contains("6"),
                "Chess stats summary");

        // Local score tracking stays available while uploads are disabled.
        int savesBefore = store.saveCount;
        Properties blocked = new Properties();
        blocked.setProperty("scoreUpload", "false");
        AutoPlayConfig.apply(blocked);
        check(ScorePrivacy.allowGameUpload("rhythm", "manual") == false, "gate blocked for local test");
        check(LocalScoreManager.valueLabel(blocks.scores().get(0), store).equals("250"),
                "local values still visible when uploads blocked");
        check(store.saveCount == savesBefore, "privacy gate does not alter local store");

        LocalScoreManager.DeleteResult r = LocalScoreManager.deleteScore("blocks", "best", false, store);
        check(r.success() && r.scoresRemoved() == 1 && r.statsRemoved() == 0, "individual local delete");
        check("0".equals(store.map.get("field:blocksBest")), "target local score cleared");
        check("12".equals(store.map.get("field:blocksLines")), "stats kept on score-only delete");
        check("999".equals(store.map.get("field:coins")), "unrelated data untouched");
        check("keep".equals(store.map.get("field:ownedData")), "unrelated field untouched");

        r = LocalScoreManager.deleteScore("rhythm", "song.sunrise", false, store);
        check(r.scoresRemoved() == 1, "individual Rhythm song deleted");
        check(!store.map.containsKey("map:keybeat.best.sunrise"), "Rhythm song key removed");
        check("900,9,1,0,1,15".equals(store.map.get("map:keybeat.best.lanterns")),
                "other Rhythm song kept");
        check("4".equals(store.map.get("map:keybeat.clears")), "Rhythm stats kept");
        check("15".equals(store.map.get("map:keybeat.speed")), "unrelated Rhythm setting kept");

        r = LocalScoreManager.deleteGameScores("rhythm", true, store);
        check(r.scoresRemoved() == 1 && r.statsRemoved() == 1, "clear Rhythm with stats");
        check(!store.map.containsKey("map:keybeat.best.lanterns"), "all Rhythm scores cleared");
        check(!store.map.containsKey("map:keybeat.clears"), "selected Rhythm stats cleared");
        check("15".equals(store.map.get("map:keybeat.speed")), "settings untouched by game clear");

        r = LocalScoreManager.deleteGameScores("purrzle", false, store);
        check(r.scoresRemoved() == 1 && r.statsRemoved() == 0, "Purrzle scores cleared without stats");
        check(!store.map.containsKey("map:purrzle.best.EASY"), "host Purrzle best removed");
        check("-1".equals(store.map.get("ext:bestMs:1")), "extension Purrzle best cleared");
        check("9".equals(store.map.get("map:purrzle.solved")), "Purrzle host stats kept");
        check("7".equals(store.map.get("ext:puzzlesSolved")), "extension stats kept");

        r = LocalScoreManager.deleteAllStats(store);
        check(r.statsRemoved() >= 4 && r.scoresRemoved() == 0, "stats-only clear");
        check("77".equals(store.map.get("field:snakeBest")), "scores stay on stats-only clear");
        check("0".equals(store.map.get("field:stackerWins")), "Stacker wins stat cleared");
        check("0".equals(store.map.get("field:chessWins")), "Chess wins stat cleared");
        check(!store.map.containsKey("map:cards.wins"), "Cards wins stat cleared");
        check(!store.map.containsKey("map:purrzle.solved"), "Purrzle host stats cleared");
        check("0".equals(store.map.get("ext:puzzlesSolved")), "extension stats cleared");
        check("999".equals(store.map.get("field:coins")), "coins untouched by stats clear");
        check("keep".equals(store.map.get("field:ownedData")), "unrelated data untouched by stats clear");

        store.map.put("field:blockBest", "ignored");
        store.map.put("field:blocksBest", "111");
        store.map.put("field:stackerBlitzBest", "222");
        store.map.put("field:stackerLines", "40");
        store.map.put("map:keybeat.best.sunrise", "333,1,1,1,0,1");
        store.map.put("array:hopBest:0", "44");
        r = LocalScoreManager.deleteAllScores(false, store);
        check(r.scoresRemoved() >= 4, "all-games local score clear counted records");
        check("0".equals(store.map.get("field:blocksBest")), "Blocks score cleared by all");
        check("0".equals(store.map.get("field:stackerBlitzBest")), "Blitz score cleared by all");
        check(!store.map.containsKey("map:keybeat.best.sunrise"), "Rhythm score cleared by all");
        check("0".equals(store.map.get("array:hopBest:0")), "Beat Hop score cleared by all");
        check("0".equals(store.map.get("field:snakeBest")), "snake score cleared by all-score clear");
        check("40".equals(store.map.get("field:stackerLines")), "stats preserved by score-only clear");
        check("999".equals(store.map.get("field:coins")), "coins preserved by all-score clear");

        LocalScoreManager.DeleteResult unknown = LocalScoreManager.deleteScore("unknown", "x", false, store);
        check(!unknown.success() && unknown.scoresRemoved() == 0, "unknown local request rejected");
    }

    private static void testOnlineScoresMockServerAndDeletion() {
        Map<String, RhythmBoard.Board> backup = new LinkedHashMap<>(RhythmBoard.boards);
        try {
            RhythmBoard.boards.clear();
            Rhythm.Song song = Rhythm.SONGS.get(0);
            UUID me = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            long now = System.currentTimeMillis();
            RhythmBoard.Entry otherEntry = new RhythmBoard.Entry(other, "Other", 9999, 20, 0, 0, 0, 20, now);
            RhythmBoard.Entry myEntry = new RhythmBoard.Entry(me, "Me", 1234, 10, 2, 1, 0, 12, now);
            RhythmBoard.Board board = new RhythmBoard.Board(List.of(otherEntry, myEntry), 1, myEntry, now);
            RhythmBoard.boards.put(song.id(), board);

            java.util.List<OnlineScores.OwnScore> own = OnlineScores.rhythmOwnScores();
            OnlineScores.OwnScore mine = own.stream().filter(s -> s.songId().equals(song.id())).findFirst().orElseThrow();
            check(mine.found() && mine.score() == 1234 && mine.rank() == 1,
                    "mock server response exposes only my own submitted score");
            OnlineScores.OwnScore otherSong = own.stream().filter(s -> !s.songId().equals(song.id())).findFirst().orElseThrow();
            check(!otherSong.boardLoaded() && !otherSong.found(), "unloaded songs reported honestly");

            ScorePrivacy.resetTrackingForTests();
            LocalScoreManager.DeleteResult del = OnlineScores.tryDeleteOnline("rhythm", song.id());
            check(del.online() && !del.success() && del.scoresRemoved() == 0 && del.statsRemoved() == 0,
                    "unsupported online deletion reports no removal");
            check(del.message().contains("NOT SUPPORTED") && del.message().contains("No online record"),
                    "online deletion message is honest");
            check(RhythmBoard.boards.get(song.id()) == board, "mock server board unchanged");
            check("None".equals(ScorePrivacy.lastSuccessfulDeletionSummary()),
                    "unsupported online deletion is not recorded as successful");
            check(ScorePrivacy.lastOnlineAttemptSummary().contains("NOT SUPPORTED"),
                    "online attempt is recorded separately");

            LocalScoreManager.DeleteResult all = OnlineScores.tryDeleteAllOnline();
            check(all.online() && !all.success() && all.scoresRemoved() == 0,
                    "delete-all online reports zero removed");
            check(all.message().contains("account-data deletion request"),
                    "account-data deletion limitation reported");
            LocalScoreManager.DeleteResult purrzle = OnlineScores.tryDeleteOnline("purrzle", null);
            check(purrzle.online() && !purrzle.success() && purrzle.message().contains("NOT SUPPORTED"),
                    "games without a leaderboard report unsupported deletion");
        } finally {
            RhythmBoard.boards.clear();
            RhythmBoard.boards.putAll(backup);
        }
    }

    private static void testNoServerDeleteProtocol() {
        check(!ScorePrivacy.serverDeleteSupported(), "no server-side score delete");
        check(!ScorePrivacy.accountDataDeleteSupported(), "no account-data delete request in host");
        boolean deleteMethod = Arrays.stream(RhythmBoard.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(n -> n.toLowerCase().contains("delete") || n.toLowerCase().contains("remove"));
        check(!deleteMethod, "RhythmBoard exposes no delete method");
        for (java.lang.reflect.Field f : Proto.class.getDeclaredFields()) {
            String name = f.getName().toUpperCase();
            if (name.startsWith("C_") && name.contains("RHYTHM") && name.contains("DELETE")) {
                throw new AssertionError("FAILED: unexpected score delete opcode " + name);
            }
        }
        checks++;
    }

    private static final class MemoryStore implements ScoreStore {
        final Map<String, String> map = new HashMap<>();
        int saveCount;

        @Override
        public String get(String key) {
            return map.get(key);
        }

        @Override
        public void set(String key, String value) {
            if (value == null) {
                map.remove(key);
            } else {
                map.put(key, value);
            }
        }

        @Override
        public void save() {
            saveCount++;
        }
    }
}
