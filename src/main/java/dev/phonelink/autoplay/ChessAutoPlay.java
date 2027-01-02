package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ai.UciStockfish;
import dev.thephonemod.games.Chess;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Strong move selection for PhoneLink Chess. Uses Stockfish when available, with a safe fallback. */
public final class ChessAutoPlay {
    private static final Object LOCK = new Object();
    private static volatile UciStockfish engine;
    private static boolean engineChecked;
    private static String engineProblem = "Stockfish not found";
    private static List<String> lastHistory = List.of();
    private static long lastProblemLogAt;

    private ChessAutoPlay() {
    }

    public static Path locateStockfish() {
        try {
            String prop = System.getProperty("phonelink.stockfish");
            if (prop != null && !prop.isBlank()) {
                Path p = trusted(Path.of(prop));
                if (p != null) {
                    return p;
                }
            }
            String env = System.getenv("PHONELINK_STOCKFISH");
            if (env != null && !env.isBlank()) {
                Path p = trusted(Path.of(env));
                if (p != null) {
                    return p;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Path cfg = FabricLoader.getInstance().getConfigDir().resolve("phonelink-extension").resolve("stockfish");
            for (String name : new String[]{"stockfish", "stockfish-linux-x86-64-universal", "stockfish-x86-64-avx2", "stockfish.exe"}) {
                Path p = trusted(cfg.resolve(name));
                if (p != null) {
                    return p;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            for (String dir : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
                if (dir.isBlank()) {
                    continue;
                }
                Path dirPath = Path.of(dir);
                if (!dirPath.isAbsolute()) {
                    continue;
                }
                for (String name : new String[]{"stockfish", "stockfish-linux-x86-64-universal"}) {
                    Path p = trusted(dirPath.resolve(name));
                    if (p != null) {
                        return p;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static boolean isTrustedExecutable(Path path) {
        return trusted(path) != null;
    }

    private static Path trusted(Path candidate) {
        try {
            if (candidate == null || !candidate.isAbsolute()) {
                return null;
            }
            Path real = candidate.toRealPath();
            if (!Files.isRegularFile(real) || !Files.isExecutable(real)) {
                return null;
            }
            try {
                Set<PosixFilePermission> perms = Files.getPosixFilePermissions(real);
                if (perms.contains(PosixFilePermission.GROUP_WRITE) || perms.contains(PosixFilePermission.OTHERS_WRITE)) {
                    return null;
                }
            } catch (UnsupportedOperationException ignored) {
            }
            Path parent = real.getParent();
            if (parent != null) {
                try {
                    Set<PosixFilePermission> perms = Files.getPosixFilePermissions(parent);
                    if (perms.contains(PosixFilePermission.OTHERS_WRITE)) {
                        return null;
                    }
                } catch (UnsupportedOperationException ignored) {
                }
            }
            return real;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean stockfishAvailable() {
        synchronized (LOCK) {
            return engine() != null;
        }
    }

    public static String engineStatus() {
        synchronized (LOCK) {
            UciStockfish e = engine();
            return e != null ? "Stockfish: " + e.name() : engineProblem;
        }
    }

    private static UciStockfish engine() {
        if (engineClosed()) {
            engine = null;
        }
        if (engine != null) {
            return engine;
        }
        if (engineChecked && engineProblem != null && System.currentTimeMillis() - lastProblemLogAt < 30000L) {
            return null;
        }
        engineChecked = true;
        lastProblemLogAt = System.currentTimeMillis();
        Path path = locateStockfish();
        if (path == null) {
            engineProblem = "Stockfish not found";
            return null;
        }
        try {
            int threads = Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 2));
            engine = new UciStockfish(path, threads, 64);
            engineProblem = null;
            return engine;
        } catch (Throwable t) {
            engineProblem = "Stockfish failed to start: " + t.getMessage();
            engine = null;
            return null;
        }
    }

    private static boolean engineClosed() {
        return engine != null && !engine.isOpen();
    }

    private static void discardEngine(String problem) {
        DebugLog.log("EXT-CHESS", "Discard Stockfish: " + problem);
        engineProblem = problem;
        lastProblemLogAt = System.currentTimeMillis();
        UciStockfish old = engine;
        engine = null;
        if (old != null) {
            old.close();
        }
    }

    public static Chess.Move chooseMove(Chess position) {
        if (position == null) {
            return null;
        }
        List<Chess.Move> legal = position.legalMoves();
        if (legal.isEmpty()) {
            return null;
        }
        synchronized (LOCK) {
            int thinkMs = Math.max(50, Math.min(10000, AutoPlayConfig.chessThinkMs));
            int depth = Math.max(1, Math.min(40, AutoPlayConfig.chessDepth));
            List<String> history = new ArrayList<>(position.history.size());
            for (Chess.Move m : position.history) {
                history.add(m.uci());
            }
            UciStockfish e = engine();
            if (e != null) {
                try {
                    if (!continues(lastHistory, history)) {
                        e.newGame();
                    }
                    UciStockfish.SearchResult result = e.searchHistory(history, thinkMs, depth);
                    Chess.Move move = parseUciMove(position, result.bestMove());
                    if (move != null && isLegal(legal, move)) {
                        lastHistory = history;
                        DebugLog.log("EXT-CHESS", "Stockfish move " + move.uci() + " think=" + thinkMs + "ms depth=" + depth);
                        return move;
                    }
                    discardEngine("Stockfish returned an invalid move");
                } catch (Throwable t) {
                    discardEngine("Stockfish search failed: " + t.getMessage());
                }
            }
            DebugLog.log("EXT-CHESS", "Fallback move via PhoneLink EXPERT (" + engineProblem + ")");
            return fallbackMove(position);
        }
    }

    public static void cancel() {
        DebugLog.log("EXT-CHESS", "Cancel requested");
        UciStockfish e = engine;
        if (e != null) {
            e.requestStop();
        }
    }

    private static boolean continues(List<String> previous, List<String> current) {
        if (previous.isEmpty()) {
            return current.isEmpty();
        }
        return current.size() >= previous.size() && current.subList(0, previous.size()).equals(previous);
    }

    private static Chess.Move fallbackMove(Chess position) {
        try {
            Chess.Move move = position.botMove(Chess.Level.EXPERT, new Random());
            if (move != null && isLegal(position.legalMoves(), move)) {
                return move;
            }
        } catch (Throwable ignored) {
        }
        List<Chess.Move> legal = position.legalMoves();
        return legal.isEmpty() ? null : legal.get(0);
    }

    /** Fallback path for tests: use PhoneLink's depth-5 search, never the random levels. */
    public static Chess.Move chooseFallback(Chess position) {
        return fallbackMove(position);
    }

    public static Chess.Move parseUciMove(Chess position, String uci) {
        if (position == null || uci == null) {
            return null;
        }
        String s = uci.trim();
        if (s.length() < 4 || s.startsWith("(")) {
            return null;
        }
        int from = square(s.charAt(0), s.charAt(1));
        int to = square(s.charAt(2), s.charAt(3));
        if (from < 0 || to < 0) {
            return null;
        }
        int promo = 0;
        if (s.length() >= 5) {
            promo = switch (Character.toLowerCase(s.charAt(4))) {
                case 'n' -> Chess.KNIGHT;
                case 'b' -> Chess.BISHOP;
                case 'r' -> Chess.ROOK;
                case 'q' -> Chess.QUEEN;
                default -> 0;
            };
        }
        List<Chess.Move> legal = position.legalMoves();
        for (Chess.Move m : legal) {
            if (m.from() == from && m.to() == to) {
                if (m.promo() == promo || (promo == 0 && m.promo() == Chess.QUEEN)) {
                    return m;
                }
            }
        }
        return null;
    }

    public static boolean isLegal(Chess position, Chess.Move move) {
        return position != null && move != null && isLegal(position.legalMoves(), move);
    }

    private static boolean isLegal(List<Chess.Move> legal, Chess.Move move) {
        for (Chess.Move m : legal) {
            if (m.from() == move.from() && m.to() == move.to() && m.promo() == move.promo()) {
                return true;
            }
        }
        return false;
    }

    private static int square(char file, char rank) {
        int f = Character.toLowerCase(file) - 'a';
        int r = rank - '1';
        if (f < 0 || f > 7 || r < 0 || r > 7) {
            return -1;
        }
        return r * 8 + f;
    }

    public static String debugSummary() {
        return String.format(Locale.ROOT, "%s think=%dms depth=%d fallback=PhoneLink Expert",
                engineStatus(), AutoPlayConfig.chessThinkMs, AutoPlayConfig.chessDepth);
    }
}
