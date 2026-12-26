package dev.phonelink.autoplay;

import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.games.Rhythm;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.StackerGame;
import dev.thephonemod.games.Sweeper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Registry of PhoneLink games and the local score/stat records they keep.
 *
 * The list is built from PhoneLink's own game classes, level enums and song list.
 * Only Keybeat (Rhythm) has an online score submission path in the host protocol.
 */
public final class ScoreGames {
    public record LocalScoreDef(String id, String label, String format, List<String> keys) {
    }

    public record StatDef(String id, String label, String format, String key) {
    }

    public record GameDef(String id, String title, String description, boolean onlineUploadSupported,
                          List<LocalScoreDef> scores, List<StatDef> stats) {
    }

    private static final String NO_UPLOAD_DESC = "No online score upload exists; local scores stay.";
    private static final String RHYTHM_DESC = "Blocks Keybeat leaderboard uploads; local stays.";

    private static volatile List<GameDef> cache;
    private static volatile Map<String, GameDef> byId;

    private ScoreGames() {
    }

    public static List<GameDef> games() {
        List<GameDef> list = cache;
        if (list == null) {
            synchronized (ScoreGames.class) {
                list = cache;
                if (list == null) {
                    list = build();
                    Map<String, GameDef> index = new LinkedHashMap<>();
                    for (GameDef g : list) {
                        index.put(g.id(), g);
                    }
                    byId = Collections.unmodifiableMap(index);
                    cache = Collections.unmodifiableList(list);
                }
            }
        }
        return list;
    }

    public static GameDef byId(String id) {
        if (id == null) {
            return null;
        }
        games();
        return byId.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isKnownId(String id) {
        return byId(id) != null;
    }

    public static LocalScoreDef score(GameDef game, String scoreId) {
        if (game == null || scoreId == null) {
            return null;
        }
        for (LocalScoreDef s : game.scores()) {
            if (scoreId.equals(s.id())) {
                return s;
            }
        }
        return null;
    }

    private static List<GameDef> build() {
        List<GameDef> out = new ArrayList<>();

        out.add(new GameDef("blocks", "Blocks",
                NO_UPLOAD_DESC, false,
                List.of(new LocalScoreDef("best", "Best score", "number", List.of("field:blocksBest"))),
                List.of(new StatDef("lines", "Lines cleared", "number", "field:blocksLines"))));

        addStackerGames(out);

        out.add(new GameDef("snake", "Snake",
                NO_UPLOAD_DESC, false,
                List.of(new LocalScoreDef("best", "Best score", "number", List.of("field:snakeBest"))),
                List.of(new StatDef("apples", "Apples", "number", "field:snakeApples"))));

        out.add(new GameDef("flap", "Chicken Flap",
                NO_UPLOAD_DESC, false,
                List.of(new LocalScoreDef("best", "Best score", "number", List.of("field:flapBest"))),
                List.of()));

        out.add(new GameDef("run", "Mine Dash",
                NO_UPLOAD_DESC, false,
                List.of(new LocalScoreDef("best", "Best score", "number", List.of("field:runBest"))),
                List.of(new StatDef("emeralds", "Emeralds", "number", "field:runEmeralds"))));

        List<LocalScoreDef> siegeScores = new ArrayList<>();
        for (int i = 0; i < SiegeGame.LEVELS.size(); i++) {
            SiegeGame.Level level = SiegeGame.LEVELS.get(i);
            siegeScores.add(new LocalScoreDef("level." + i, level.name(), "stars",
                    List.of("array:siegeStars:" + i)));
        }
        out.add(new GameDef("siege", "Mob Siege",
                NO_UPLOAD_DESC, false,
                List.copyOf(siegeScores), List.of()));

        out.add(new GameDef("chess", "Chess",
                NO_UPLOAD_DESC, false,
                List.of(),
                List.of(new StatDef("wins", "Wins", "number", "field:chessWins"))));

        out.add(new GameDef("digger", "Gem Digger",
                "No online upload; dig progress stays.", false,
                List.of(), List.of()));

        List<LocalScoreDef> hopScores = new ArrayList<>();
        for (int i = 0; i < BeatHop.LEVELS.size(); i++) {
            BeatHop.Level level = BeatHop.LEVELS.get(i);
            hopScores.add(new LocalScoreDef("level." + i,
                    level.name() + " (" + level.difficulty() + ")", "number",
                    List.of("array:hopBest:" + i)));
        }
        out.add(new GameDef("hop", "Beat Hop",
                NO_UPLOAD_DESC, false,
                List.copyOf(hopScores), List.of()));

        List<LocalScoreDef> sweeperScores = new ArrayList<>();
        for (Sweeper.Level level : Sweeper.Level.values()) {
            String field;
            switch (level.name()) {
                case "EASY" -> field = "field:sweeperEasy";
                case "MEDIUM" -> field = "field:sweeperMedium";
                case "HARD" -> field = "field:sweeperHard";
                default -> {
                    continue;
                }
            }
            sweeperScores.add(new LocalScoreDef("level." + level.name().toLowerCase(Locale.ROOT),
                    level.label, "seconds", List.of(field)));
        }
        out.add(new GameDef("sweeper", "Creeper Sweeper",
                NO_UPLOAD_DESC, false,
                List.copyOf(sweeperScores), List.of()));

        out.add(new GameDef("connect4", "Connect Four",
                "No online upload; no local score is stored.", false,
                List.of(), List.of()));

        List<LocalScoreDef> purrzleScores = new ArrayList<>();
        for (CatGrid.Level level : CatGrid.Level.values()) {
            purrzleScores.add(new LocalScoreDef(
                    "level." + level.name().toLowerCase(Locale.ROOT), level.label, "purrzle",
                    List.of("map:purrzle.best." + level.name(), "ext:bestMs:" + level.ordinal())));
        }
        out.add(new GameDef("purrzle", "Purrzle",
                NO_UPLOAD_DESC, false,
                List.copyOf(purrzleScores),
                List.of(
                        new StatDef("solved", "Solved", "number", "map:purrzle.solved"),
                        new StatDef("extStarted", "Auto starts", "number", "ext:puzzlesStarted"),
                        new StatDef("extSolved", "Auto solved", "number", "ext:puzzlesSolved"),
                        new StatDef("extFailed", "Auto failed", "number", "ext:puzzlesFailed"),
                        new StatDef("extTime", "Auto time", "ms", "ext:totalSolveMs"))));

        List<LocalScoreDef> rhythmScores = new ArrayList<>();
        for (Rhythm.Song song : Rhythm.SONGS) {
            rhythmScores.add(new LocalScoreDef("song." + song.id(),
                    song.name() + " (" + song.difficulty() + ")", "number",
                    List.of("map:keybeat.best." + song.id())));
        }
        out.add(new GameDef("rhythm", "Rhythm (Keybeat)",
                RHYTHM_DESC, true,
                List.copyOf(rhythmScores),
                List.of(new StatDef("clears", "Clears", "number", "map:keybeat.clears"))));

        out.add(new GameDef("cards", "Tower Tussle",
                NO_UPLOAD_DESC, false,
                List.of(),
                List.of(
                        new StatDef("wins", "Bot wins", "number", "map:cards.wins"),
                        new StatDef("games", "Bot games", "number", "map:cards.games"),
                        new StatDef("friendWins", "Friend wins", "number", "map:cards.friendWins"),
                        new StatDef("friendGames", "Friend games", "number", "map:cards.friendGames"))));

        return out;
    }

    private static void addStackerGames(List<GameDef> out) {
        boolean first = true;
        for (StackerGame.Mode mode : StackerGame.Mode.values()) {
            String id;
            String field;
            String title;
            switch (mode.name()) {
                case "MARATHON" -> {
                    id = "stacker";
                    field = "field:stackerMarathonBest";
                    title = "Stacker";
                }
                case "SPRINT" -> {
                    id = "stackersprint";
                    field = "field:stackerSprintBest";
                    title = "Stacker Sprint";
                }
                case "BLITZ" -> {
                    id = "stackerblitz";
                    field = "field:stackerBlitzBest";
                    title = "Stacker Blitz";
                }
                default -> {
                    // Stacker Battle is a multiplayer match and keeps no best score.
                    continue;
                }
            }
            List<StatDef> stats = List.of();
            if (first) {
                stats = List.of(
                        new StatDef("wins", "Battle wins", "number", "field:stackerWins"),
                        new StatDef("lines", "Lines", "number", "field:stackerLines"));
                first = false;
            }
            out.add(new GameDef(id, title,
                    "No online upload; local best and stats stay.", false,
                    List.of(new LocalScoreDef("best", mode.title + " best", "number", List.of(field))),
                    stats));
        }
    }
}
