package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ScoreGames.GameDef;
import dev.phonelink.autoplay.ScoreGames.LocalScoreDef;
import dev.phonelink.autoplay.ScoreGames.StatDef;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Local score history operations. These only touch PhoneLink's local score/stat entries;
 * online leaderboard records are never changed here.
 */
public final class LocalScoreManager {
    public record DeleteResult(boolean success, boolean online, int scoresRemoved, int statsRemoved,
                               String message, long at) {
        public boolean deletedAny() {
            return success && (scoresRemoved > 0 || statsRemoved > 0);
        }
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final HostScoreStore HOST = new HostScoreStore();

    private LocalScoreManager() {
    }

    public static String valueLabel(LocalScoreDef def, ScoreStore store) {
        if (def == null || store == null) {
            return "--";
        }
        if ("purrzle".equals(def.format())) {
            for (String key : def.keys()) {
                long v = parse(store.get(key), Long.MIN_VALUE);
                if (key.startsWith("map:") && v > 0L) {
                    return trimSeconds(v / 10.0) + "s";
                }
                if (key.startsWith("ext:") && v >= 0L) {
                    return trimSeconds(v / 1000.0) + "s";
                }
            }
            return "--";
        }
        for (String key : def.keys()) {
            String raw = store.get(key);
            if (raw == null || raw.isBlank()) {
                continue;
            }
            long v;
            if (key.startsWith("map:keybeat.best.")) {
                int comma = raw.indexOf(',');
                v = parse(comma >= 0 ? raw.substring(0, comma) : raw, 0L);
            } else {
                v = parse(raw, 0L);
            }
            if (v <= 0L) {
                continue;
            }
            return switch (def.format()) {
                case "seconds" -> v + "s";
                case "stars" -> v + "/3 stars";
                default -> String.format(Locale.ROOT, "%,d", v);
            };
        }
        return "--";
    }

    public static String statLabel(StatDef def, ScoreStore store) {
        if (def == null || store == null) {
            return "0";
        }
        long v = Math.max(0L, parse(store.get(def.key()), 0L));
        if ("ms".equals(def.format())) {
            return trimSeconds(v / 1000.0) + "s";
        }
        return String.format(Locale.ROOT, "%,d", v);
    }

    public static String currentValueLabel(LocalScoreDef def) {
        return valueLabel(def, HOST);
    }

    public static String currentStatsSummary(GameDef game) {
        return statsSummary(game, HOST);
    }

    public static int currentScoreCount(GameDef game) {
        if (game == null) {
            return 0;
        }
        int n = 0;
        for (LocalScoreDef score : game.scores()) {
            if (hasScore(score, HOST)) {
                n++;
            }
        }
        return n;
    }

    public static String statsSummary(GameDef game, ScoreStore store) {
        if (game == null || game.stats().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (StatDef stat : game.stats()) {
            if (!sb.isEmpty()) {
                sb.append("  ");
            }
            sb.append(stat.label()).append(' ').append(statLabel(stat, store));
        }
        return sb.toString();
    }

    public static List<GameDef> allGames() {
        return ScoreGames.games();
    }

    // Production actions (persist through host config and record last deletion).
    public static DeleteResult clearScore(String gameId, String scoreId, boolean includeStats) {
        DeleteResult r = deleteScore(gameId, scoreId, includeStats, HOST);
        afterLocal(r);
        return r;
    }

    public static DeleteResult clearGameScores(String gameId, boolean includeStats) {
        DeleteResult r = deleteGameScores(gameId, includeStats, HOST);
        afterLocal(r);
        return r;
    }

    public static DeleteResult clearAllScores(boolean includeStats) {
        DeleteResult r = deleteAllScores(includeStats, HOST);
        afterLocal(r);
        return r;
    }

    public static DeleteResult clearAllStats() {
        DeleteResult r = deleteAllStats(HOST);
        afterLocal(r);
        return r;
    }

    public static DeleteResult clearGameStats(String gameId) {
        DeleteResult r = deleteGameStats(gameId, HOST);
        afterLocal(r);
        return r;
    }

    // Package-private data operations, used by tests with an in-memory store.
    static DeleteResult deleteScore(String gameId, String scoreId, boolean includeStats, ScoreStore store) {
        long now = System.currentTimeMillis();
        GameDef game = ScoreGames.byId(gameId);
        LocalScoreDef score = ScoreGames.score(game, scoreId);
        if (game == null || score == null || store == null) {
            return result(false, false, 0, 0, "Unknown local score request.", now);
        }
        boolean had = hasScore(score, store);
        boolean changed = false;
        if (had) {
            for (String key : score.keys()) {
                changed |= clearKey(store, key, true);
            }
        }
        int stats = 0;
        if (includeStats) {
            stats = clearStats(game.stats(), store);
            changed |= stats > 0;
        }
        if (changed) {
            store.save();
        }
        int scores = had ? 1 : 0;
        String msg;
        if (scores == 0 && stats == 0) {
            msg = "No local score to clear for " + game.title() + ". Nothing changed.";
        } else {
            msg = "Cleared " + scores + " local score(s)" + statsPhrase(stats, includeStats)
                    + " for " + game.title() + ". Online records not changed.";
        }
        return result(true, false, scores, stats, msg, now);
    }

    static DeleteResult deleteGameScores(String gameId, boolean includeStats, ScoreStore store) {
        long now = System.currentTimeMillis();
        GameDef game = ScoreGames.byId(gameId);
        if (game == null || store == null) {
            return result(false, false, 0, 0, "Unknown game.", now);
        }
        int scores = 0;
        boolean changed = false;
        for (LocalScoreDef score : game.scores()) {
            if (!hasScore(score, store)) {
                continue;
            }
            scores++;
            for (String key : score.keys()) {
                changed |= clearKey(store, key, true);
            }
        }
        int stats = 0;
        if (includeStats) {
            stats = clearStats(game.stats(), store);
            changed |= stats > 0;
        }
        if (changed) {
            store.save();
        }
        String msg;
        if (scores == 0 && stats == 0) {
            msg = "No local scores" + (includeStats ? " or stats" : "") + " to clear for "
                    + game.title() + ". Nothing changed.";
        } else {
            msg = "Cleared " + scores + " local score(s)" + statsPhrase(stats, includeStats)
                    + " for " + game.title() + ". Online records not changed.";
        }
        return result(true, false, scores, stats, msg, now);
    }

    static DeleteResult deleteAllScores(boolean includeStats, ScoreStore store) {
        long now = System.currentTimeMillis();
        if (store == null) {
            return result(false, false, 0, 0, "No local score store.", now);
        }
        int scores = 0;
        boolean changed = false;
        for (GameDef game : ScoreGames.games()) {
            for (LocalScoreDef score : game.scores()) {
                if (!hasScore(score, store)) {
                    continue;
                }
                scores++;
                for (String key : score.keys()) {
                    changed |= clearKey(store, key, true);
                }
            }
        }
        int stats = 0;
        if (includeStats) {
            stats = clearAllStats(store);
            changed |= stats > 0;
        }
        if (changed) {
            store.save();
        }
        String msg;
        if (scores == 0 && stats == 0) {
            msg = "No local scores" + (includeStats ? " or stats" : "") + " to clear. Nothing changed.";
        } else {
            msg = "Cleared " + scores + " local score(s)" + statsPhrase(stats, includeStats)
                    + " across all games. Online records not changed.";
        }
        return result(true, false, scores, stats, msg, now);
    }

    static DeleteResult deleteGameStats(String gameId, ScoreStore store) {
        long now = System.currentTimeMillis();
        GameDef game = ScoreGames.byId(gameId);
        if (game == null || store == null) {
            return result(false, false, 0, 0, "Unknown game.", now);
        }
        int stats = clearStats(game.stats(), store);
        if (stats > 0) {
            store.save();
        }
        String msg = stats == 0
                ? "No local stats to clear for " + game.title() + ". Nothing changed."
                : "Cleared " + stats + " stat(s) for " + game.title() + ". Scores kept.";
        return result(true, false, 0, stats, msg, now);
    }

    static DeleteResult deleteAllStats(ScoreStore store) {
        long now = System.currentTimeMillis();
        if (store == null) {
            return result(false, false, 0, 0, "No local score store.", now);
        }
        int stats = clearAllStats(store);
        if (stats > 0) {
            store.save();
        }
        String msg = stats == 0
                ? "No local stats to clear. Nothing changed."
                : "Cleared " + stats + " personal stat(s). Local scores kept.";
        return result(true, false, 0, stats, msg, now);
    }

    public static int clearAllStats(ScoreStore store) {
        Set<String> seen = new LinkedHashSet<>();
        int count = 0;
        for (GameDef game : ScoreGames.games()) {
            for (StatDef stat : game.stats()) {
                if (!seen.add(stat.key())) {
                    continue;
                }
                if (hasStat(stat, store) && clearKey(store, stat.key(), false)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static int clearStats(List<StatDef> stats, ScoreStore store) {
        int count = 0;
        for (StatDef stat : stats) {
            if (hasStat(stat, store) && clearKey(store, stat.key(), false)) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasScore(LocalScoreDef def, ScoreStore store) {
        if ("purrzle".equals(def.format())) {
            for (String key : def.keys()) {
                long v = parse(store.get(key), Long.MIN_VALUE);
                if (key.startsWith("map:") && v > 0L) {
                    return true;
                }
                if (key.startsWith("ext:") && v >= 0L) {
                    return true;
                }
            }
            return false;
        }
        for (String key : def.keys()) {
            String raw = store.get(key);
            if (raw == null || raw.isBlank()) {
                continue;
            }
            long v;
            if (key.startsWith("map:keybeat.best.")) {
                int comma = raw.indexOf(',');
                v = parse(comma >= 0 ? raw.substring(0, comma) : raw, 0L);
            } else {
                v = parse(raw, 0L);
            }
            if (v > 0L) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasStat(StatDef stat, ScoreStore store) {
        String raw = store.get(stat.key());
        if (raw == null || raw.isBlank()) {
            return false;
        }
        return parse(raw, 0L) > 0L;
    }

    private static boolean clearKey(ScoreStore store, String key, boolean score) {
        if (key.startsWith("map:")) {
            String old = store.get(key);
            if (old == null) {
                return false;
            }
            store.set(key, null);
            return true;
        }
        String reset = score && key.startsWith("ext:bestMs:") ? "-1" : "0";
        String old = store.get(key);
        if (reset.equals(old)) {
            return false;
        }
        store.set(key, reset);
        return true;
    }

    private static void afterLocal(DeleteResult r) {
        if (r != null && r.deletedAny()) {
            ScorePrivacy.noteLocalDeletion(r);
        }
    }

    private static DeleteResult result(boolean ok, boolean online, int scores, int stats,
                                       String msg, long at) {
        return new DeleteResult(ok, online, scores, stats, msg, at);
    }

    private static String statsPhrase(int stats, boolean includeStats) {
        if (stats > 0) {
            return " and " + stats + " stat(s)";
        }
        return includeStats ? " (no stats to clear)" : " (stats kept)";
    }

    private static long parse(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String trimSeconds(double seconds) {
        String s = String.format(Locale.ROOT, "%.1f", seconds);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    public static String formatTime(long at) {
        if (at <= 0L) {
            return "None";
        }
        return TIME.format(LocalTime.ofInstant(java.time.Instant.ofEpochMilli(at),
                java.time.ZoneId.systemDefault()));
    }
}
