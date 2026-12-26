package dev.phonelink.autoplay;

import dev.thephonemod.Config;

/**
 * Production adapter for local scores stored in PhoneLink's Config and the extension config.
 * Keys are explicit so local deletion can never touch unrelated fields.
 */
public final class HostScoreStore implements ScoreStore {
    private boolean hostDirty;
    private boolean extDirty;

    @Override
    public String get(String key) {
        if (key == null) {
            return null;
        }
        if (key.startsWith("map:")) {
            return Config.games.get(key.substring(4));
        }
        if (key.startsWith("field:")) {
            return getField(key.substring(6));
        }
        if (key.startsWith("array:")) {
            return getArray(key.substring(6));
        }
        if (key.startsWith("ext:")) {
            return getExt(key.substring(4));
        }
        return null;
    }

    @Override
    public void set(String key, String value) {
        if (key == null) {
            return;
        }
        try {
            if (key.startsWith("map:")) {
                String mapKey = key.substring(4);
                if (value == null || value.isEmpty()) {
                    if (Config.games.remove(mapKey) != null) {
                        hostDirty = true;
                    }
                } else {
                    if (!value.equals(Config.games.put(mapKey, value))) {
                        hostDirty = true;
                    }
                }
                return;
            }
            if (key.startsWith("field:")) {
                if (setField(key.substring(6), value)) {
                    hostDirty = true;
                }
                return;
            }
            if (key.startsWith("array:")) {
                if (setArray(key.substring(6), value)) {
                    hostDirty = true;
                }
                return;
            }
            if (key.startsWith("ext:")) {
                if (setExt(key.substring(4), value)) {
                    extDirty = true;
                }
            }
        } catch (RuntimeException ignored) {
            // Invalid values are ignored; local deletion stays best-effort and non-destructive.
        }
    }

    @Override
    public void save() {
        if (hostDirty) {
            Config.save();
            hostDirty = false;
        }
        if (extDirty) {
            AutoPlayConfig.save();
            extDirty = false;
        }
    }

    private static String getField(String name) {
        return switch (name) {
            case "blocksBest" -> Integer.toString(Config.blocksBest);
            case "stackerMarathonBest" -> Integer.toString(Config.stackerMarathonBest);
            case "stackerSprintBest" -> Integer.toString(Config.stackerSprintBest);
            case "stackerBlitzBest" -> Integer.toString(Config.stackerBlitzBest);
            case "stackerWins" -> Integer.toString(Config.stackerWins);
            case "stackerLines" -> Long.toString(Config.stackerLines);
            case "snakeBest" -> Integer.toString(Config.snakeBest);
            case "snakeApples" -> Integer.toString(Config.snakeApples);
            case "flapBest" -> Integer.toString(Config.flapBest);
            case "runBest" -> Integer.toString(Config.runBest);
            case "runEmeralds" -> Integer.toString(Config.runEmeralds);
            case "chessWins" -> Integer.toString(Config.chessWins);
            case "sweeperEasy" -> Integer.toString(Config.sweeperEasy);
            case "sweeperMedium" -> Integer.toString(Config.sweeperMedium);
            case "sweeperHard" -> Integer.toString(Config.sweeperHard);
            case "blocksLines" -> Long.toString(Config.blocksLines);
            case "gamesPlayed" -> Long.toString(Config.gamesPlayed);
            default -> null;
        };
    }

    private static boolean setField(String name, String value) {
        long n = parseLong(value, 0L);
        if (n < 0L) {
            n = 0L;
        }
        int i = (int) Math.min(Integer.MAX_VALUE, n);
        switch (name) {
            case "blocksBest" -> {
                if (Config.blocksBest == i) return false;
                Config.blocksBest = i;
                return true;
            }
            case "stackerMarathonBest" -> {
                if (Config.stackerMarathonBest == i) return false;
                Config.stackerMarathonBest = i;
                return true;
            }
            case "stackerSprintBest" -> {
                if (Config.stackerSprintBest == i) return false;
                Config.stackerSprintBest = i;
                return true;
            }
            case "stackerBlitzBest" -> {
                if (Config.stackerBlitzBest == i) return false;
                Config.stackerBlitzBest = i;
                return true;
            }
            case "stackerWins" -> {
                if (Config.stackerWins == i) return false;
                Config.stackerWins = i;
                return true;
            }
            case "stackerLines" -> {
                if (Config.stackerLines == n) return false;
                Config.stackerLines = n;
                return true;
            }
            case "snakeBest" -> {
                if (Config.snakeBest == i) return false;
                Config.snakeBest = i;
                return true;
            }
            case "snakeApples" -> {
                if (Config.snakeApples == i) return false;
                Config.snakeApples = i;
                return true;
            }
            case "flapBest" -> {
                if (Config.flapBest == i) return false;
                Config.flapBest = i;
                return true;
            }
            case "runBest" -> {
                if (Config.runBest == i) return false;
                Config.runBest = i;
                return true;
            }
            case "runEmeralds" -> {
                if (Config.runEmeralds == i) return false;
                Config.runEmeralds = i;
                return true;
            }
            case "chessWins" -> {
                if (Config.chessWins == i) return false;
                Config.chessWins = i;
                return true;
            }
            case "sweeperEasy" -> {
                if (Config.sweeperEasy == i) return false;
                Config.sweeperEasy = i;
                return true;
            }
            case "sweeperMedium" -> {
                if (Config.sweeperMedium == i) return false;
                Config.sweeperMedium = i;
                return true;
            }
            case "sweeperHard" -> {
                if (Config.sweeperHard == i) return false;
                Config.sweeperHard = i;
                return true;
            }
            case "blocksLines" -> {
                if (Config.blocksLines == n) return false;
                Config.blocksLines = n;
                return true;
            }
            case "gamesPlayed" -> {
                if (Config.gamesPlayed == n) return false;
                Config.gamesPlayed = n;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static String getArray(String spec) {
        int sep = spec.indexOf(':');
        if (sep <= 0) {
            return null;
        }
        String name = spec.substring(0, sep);
        int index = parseInt(spec.substring(sep + 1), -1);
        int[] array = switch (name) {
            case "hopBest" -> Config.hopBest;
            case "siegeStars" -> Config.siegeStars;
            default -> null;
        };
        if (array == null || index < 0 || index >= array.length) {
            return null;
        }
        return Integer.toString(array[index]);
    }

    private static boolean setArray(String spec, String value) {
        int sep = spec.indexOf(':');
        if (sep <= 0) {
            return false;
        }
        String name = spec.substring(0, sep);
        int index = parseInt(spec.substring(sep + 1), -1);
        int[] array = switch (name) {
            case "hopBest" -> Config.hopBest;
            case "siegeStars" -> Config.siegeStars;
            default -> null;
        };
        if (array == null || index < 0 || index >= array.length) {
            return false;
        }
        int i = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, parseLong(value, 0L)));
        if (array[index] == i) {
            return false;
        }
        array[index] = i;
        return true;
    }

    private static String getExt(String name) {
        if (name.startsWith("bestMs:")) {
            int index = parseInt(name.substring(7), -1);
            if (index < 0 || index >= AutoPlayConfig.bestMs.length) {
                return null;
            }
            return Long.toString(AutoPlayConfig.bestMs[index]);
        }
        return switch (name) {
            case "puzzlesStarted" -> Long.toString(AutoPlayConfig.puzzlesStarted);
            case "puzzlesSolved" -> Long.toString(AutoPlayConfig.puzzlesSolved);
            case "puzzlesFailed" -> Long.toString(AutoPlayConfig.puzzlesFailed);
            case "totalSolveMs" -> Long.toString(AutoPlayConfig.totalSolveMs);
            default -> null;
        };
    }

    private static boolean setExt(String name, String value) {
        if (name.startsWith("bestMs:")) {
            int index = parseInt(name.substring(7), -1);
            if (index < 0 || index >= AutoPlayConfig.bestMs.length) {
                return false;
            }
            long ms = parseLong(value, -1L);
            if (ms < 0L) {
                ms = -1L;
            }
            if (AutoPlayConfig.bestMs[index] == ms) {
                return false;
            }
            AutoPlayConfig.bestMs[index] = ms;
            return true;
        }
        long n = Math.max(0L, parseLong(value, 0L));
        switch (name) {
            case "puzzlesStarted" -> {
                if (AutoPlayConfig.puzzlesStarted == n) return false;
                AutoPlayConfig.puzzlesStarted = n;
                return true;
            }
            case "puzzlesSolved" -> {
                if (AutoPlayConfig.puzzlesSolved == n) return false;
                AutoPlayConfig.puzzlesSolved = n;
                return true;
            }
            case "puzzlesFailed" -> {
                if (AutoPlayConfig.puzzlesFailed == n) return false;
                AutoPlayConfig.puzzlesFailed = n;
                return true;
            }
            case "totalSolveMs" -> {
                if (AutoPlayConfig.totalSolveMs == n) return false;
                AutoPlayConfig.totalSolveMs = n;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static long parseLong(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int parseInt(String value, int fallback) {
        long n = parseLong(value, fallback);
        if (n < Integer.MIN_VALUE || n > Integer.MAX_VALUE) {
            return fallback;
        }
        return (int) n;
    }
}
