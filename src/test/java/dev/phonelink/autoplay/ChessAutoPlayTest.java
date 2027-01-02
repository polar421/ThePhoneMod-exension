package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ai.UciStockfish;
import dev.thephonemod.games.Chess;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Unit checks, tactical checks and Expert-bot benchmark for Chess Auto Play. */
public final class ChessAutoPlayTest {
    private static int checks;

    private static final String STARTPOS_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    private static final int[] PIECE_VALUE = {0, 1, 3, 3, 5, 9, 0};

    private record Opening(String name, String[] moves) {
    }

    private static final Opening[] OPENINGS = {
            new Opening("Start position", new String[]{}),
            new Opening("Italian Game", new String[]{"e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"}),
            new Opening("Sicilian Defence", new String[]{"e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4"}),
            new Opening("Queen's Gambit", new String[]{"d2d4", "d7d5", "c2c4", "e7e6", "b1c3", "g8f6"}),
            new Opening("King's Indian", new String[]{"d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "f8g7", "e2e4", "d7d6"}),
            new Opening("English/Reti", new String[]{"g1f3", "g8f6", "c2c4", "e7e6", "b1c3", "d7d5"}),
    };

    private record GameResult(String opening, boolean engineWhite, String result, int plies, int finalMaterial,
                              int engineMoves, int avgDepth, int totalLoss, int blunders, int mistakes,
                              int inaccuracies, int missedTactics, int missedMates, int illegal,
                              long gameMs) {
    }

    private ChessAutoPlayTest() {
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "unit";
        if ("benchmark".equals(mode)) {
            runBenchmark(false, 12, 3);
        } else if ("baseline".equals(mode)) {
            runBenchmark(true, 8, 3);
        } else if ("all".equals(mode)) {
            runUnitTests();
            runBenchmark(false, 12, 3);
            runBenchmark(true, 8, 3);
        } else {
            runUnitTests();
        }
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void runUnitTests() throws Exception {
        testPhoneLinkRules();
        testUciParsing();
        testFallback();
        testStockfishTacticsAndTiming();
        System.out.println("ALL CHESS UNIT TESTS PASSED (" + checks + " checks)");
    }

    private static void testPhoneLinkRules() {
        Chess c = new Chess();
        check(c.perft(1) == 20L, "start perft 1");
        check(c.perft(2) == 400L, "start perft 2");
        check(c.perft(3) == 8902L, "start perft 3");

        Chess castle = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
        Chess.Move kingSide = ChessAutoPlay.parseUciMove(castle, "e1g1");
        check(kingSide != null, "white kingside castling is legal");
        check(castle.play(kingSide), "castling plays");
        check(castle.board[6] == Chess.KING && castle.board[5] == Chess.ROOK, "castling moves king and rook");
        check(castle.board[4] == 0 && castle.board[7] == 0, "castling clears old squares");

        Chess promo = fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
        Chess.Move queen = ChessAutoPlay.parseUciMove(promo, "a7a8q");
        check(queen != null && queen.promo() == Chess.QUEEN, "promotion to queen is legal");
        check(!promo.legalMoves().contains(new Chess.Move(7, 7, 0)), "promotion without piece is not a legal move");
    }

    private static void testUciParsing() {
        Chess c = new Chess();
        Chess.Move e4 = ChessAutoPlay.parseUciMove(c, "e2e4");
        check(e4 != null && e4.from() == 12 && e4.to() == 28 && e4.promo() == 0, "parse e2e4");
        check(ChessAutoPlay.parseUciMove(c, "e2e5") == null, "illegal move is rejected");
        check(ChessAutoPlay.parseUciMove(c, "(none)") == null, "none move is rejected");
        check(ChessAutoPlay.parseUciMove(c, "e7e5") == null, "opponent move is rejected");
        Chess promotion = fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
        Chess.Move knight = ChessAutoPlay.parseUciMove(promotion, "a7a8n");
        check(knight != null && knight.promo() == Chess.KNIGHT, "parse underpromotion");
        Chess castling = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
        check(ChessAutoPlay.parseUciMove(castling, "e1c1") != null, "parse queenside castling");
    }

    private static void testFallback() {
        Chess c = new Chess();
        long t = System.nanoTime();
        Chess.Move m = ChessAutoPlay.chooseFallback(c);
        long ms = (System.nanoTime() - t) / 1_000_000L;
        check(m != null && ChessAutoPlay.isLegal(c, m), "fallback returns a legal move");
        check(ms < 4000L, "fallback finishes in reasonable time");
        Chess tactic = fromFen("4k3/8/8/3q4/4P3/8/8/4K3 w - - 0 1");
        Chess.Move capture = ChessAutoPlay.chooseFallback(tactic);
        check(capture != null && capture.from() == 28 && capture.to() == 35, "fallback captures a hanging queen (" + (capture == null ? "null" : capture.uci()) + ")");
    }

    private static void testStockfishTacticsAndTiming() throws Exception {
        Path path = ChessAutoPlay.locateStockfish();
        check(path != null, "Stockfish executable is found (set PHONELINK_STOCKFISH if needed)");
        try (UciStockfish sf = new UciStockfish(path, 1, 32)) {
            UciStockfish.SearchResult start = sf.searchFen(STARTPOS_FEN, 500, 18);
            Chess startBoard = fromFen(STARTPOS_FEN);
            Chess.Move startMove = ChessAutoPlay.parseUciMove(startBoard, start.bestMove());
            check(startMove != null && ChessAutoPlay.isLegal(startBoard, startMove), "Stockfish start move is legal");
            check(start.depth() >= 10, "Stockfish reaches useful depth (" + start.depth() + ")");
            check(start.timeMs() <= 3000L, "Stockfish responds in time");

            String mateFen = "7k/6pp/8/8/8/8/5Q2/6K1 w - - 0 1";
            UciStockfish.SearchResult mate = sf.searchFen(mateFen, 500, 18);
            Chess mateBoard = fromFen(mateFen);
            Chess.Move mateMove = ChessAutoPlay.parseUciMove(mateBoard, mate.bestMove());
            check(mateMove != null && mateBoard.play(mateMove), "mate move is legal");
            check(mateBoard.result() == Chess.Result.WHITE_MATES, "Stockfish finds mate in one (" + mate.bestMove() + ")");

            String queenFen = "4k3/8/8/3q4/4P3/8/8/4K3 w - - 0 1";
            UciStockfish.SearchResult queen = sf.searchFen(queenFen, 500, 18);
            Chess queenBoard = fromFen(queenFen);
            Chess.Move queenMove = ChessAutoPlay.parseUciMove(queenBoard, queen.bestMove());
            check(queenMove != null && queenMove.from() == 28 && queenMove.to() == 35,
                    "Stockfish takes the hanging queen (" + queen.bestMove() + ")");
        }

        int oldThink = AutoPlayConfig.chessThinkMs;
        int oldDepth = AutoPlayConfig.chessDepth;
        try {
            AutoPlayConfig.chessThinkMs = 300;
            AutoPlayConfig.chessDepth = 14;
            Chess c = new Chess();
            long t = System.nanoTime();
            Chess.Move m = ChessAutoPlay.chooseMove(c);
            long ms = (System.nanoTime() - t) / 1_000_000L;
            check(m != null && ChessAutoPlay.isLegal(c, m), "chooseMove uses the engine and returns a legal move");
            check(ms < 3000L, "chooseMove returns without long blocking (" + ms + " ms)");
            String status = ChessAutoPlay.engineStatus();
            System.out.println("Engine status: " + status);
        } finally {
            AutoPlayConfig.chessThinkMs = oldThink;
            AutoPlayConfig.chessDepth = oldDepth;
        }
    }

    private static void runBenchmark(boolean baseline, int maxGames, int parallel) throws Exception {
        Path path = ChessAutoPlay.locateStockfish();
        if (path == null) {
            throw new IllegalStateException("Stockfish is required for benchmarking. Set PHONELINK_STOCKFISH.");
        }
        List<Opening> tasks = new ArrayList<>();
        for (Opening opening : OPENINGS) {
            tasks.add(opening);
            tasks.add(opening);
        }
        int total = Math.min(maxGames, tasks.size());
        String label = baseline ? "OLD AUTO PLAY (PhoneLink HARD, depth 3)" : "NEW AUTO PLAY (Stockfish)";
        System.out.println("=== " + label + " vs PhoneLink EXPERT ===");
        if (baseline) {
            System.out.println("Old settings: PhoneLink HARD (depth 3, 2000 ms deadline)");
        } else {
            System.out.println(String.format(Locale.ROOT, "Engine settings: Stockfish 19, movetime %d ms, depth cap %d, Threads 1",
                    AutoPlayConfig.chessThinkMs, AutoPlayConfig.chessDepth));
        }
        System.out.println("Expert bot settings: PhoneLink EXPERT (depth 5, 2000 ms deadline, randomness 0)");
        System.out.println("Judge: Stockfish depth 12. Blunder >= 300 cp, mistake 100-299 cp, inaccuracy 50-99 cp.");
        System.out.println("Games: " + total + ", parallel workers: " + parallel);

        ExecutorService pool = Executors.newFixedThreadPool(parallel);
        List<Future<GameResult>> futures = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            final int index = i;
            final Opening opening = tasks.get(i);
            final boolean engineWhite = (i % 2 == 0);
            futures.add(pool.submit(() -> playGame(path, opening, engineWhite, baseline, index, false)));
        }
        pool.shutdown();

        List<GameResult> results = new ArrayList<>();
        for (Future<GameResult> f : futures) {
            results.add(f.get());
        }
        results.sort(Comparator.comparingInt(r -> r.opening().hashCode()));

        int wins = 0;
        int losses = 0;
        int draws = 0;
        int totalPlies = 0;
        int totalMoves = 0;
        int totalLoss = 0;
        int blunders = 0;
        int mistakes = 0;
        int inaccuracies = 0;
        int missedTactics = 0;
        int missedMates = 0;
        int illegal = 0;
        int materialSum = 0;
        long depthSum = 0;
        int depthCount = 0;
        long gameMsSum = 0;
        for (GameResult r : results) {
            switch (r.result()) {
                case "WIN" -> wins++;
                case "LOSS" -> losses++;
                default -> draws++;
            }
            totalPlies += r.plies();
            totalMoves += r.engineMoves();
            totalLoss += r.totalLoss();
            blunders += r.blunders();
            mistakes += r.mistakes();
            inaccuracies += r.inaccuracies();
            missedTactics += r.missedTactics();
            missedMates += r.missedMates();
            illegal += r.illegal();
            materialSum += r.finalMaterial();
            if (r.avgDepth() > 0) {
                depthSum += (long) r.avgDepth() * r.engineMoves();
                depthCount += r.engineMoves();
            }
            gameMsSum += r.gameMs();
            System.out.println(String.format(Locale.ROOT,
                    "Game %-2d %-18s %s  %-5s plies=%-3d material=%+d avgCPL=%.1f blunders=%d mistakes=%d inacc=%d missedTactic=%d missedMate=%d illegal=%d avgDepth=%d time=%.1fs",
                    results.indexOf(r) + 1, r.opening(), r.engineWhite() ? "White" : "Black", r.result(),
                    r.plies(), r.finalMaterial(),
                    r.engineMoves() == 0 ? 0.0 : (double) r.totalLoss() / r.engineMoves(),
                    r.blunders(), r.mistakes(), r.inaccuracies(), r.missedTactics(), r.missedMates(), r.illegal(),
                    r.avgDepth(), r.gameMs() / 1000.0));
        }
        int engineMoves = Math.max(1, totalMoves);
        System.out.println("--- SUMMARY: " + label + " ---");
        System.out.println(String.format(Locale.ROOT,
                "Wins=%d Losses=%d Draws=%d (score %.1f%%) | avg length=%.1f plies (%.1f moves) | avg engine moves/game=%.1f",
                wins, losses, draws, 100.0 * (wins + 0.5 * draws) / Math.max(1, total),
                (double) totalPlies / Math.max(1, total), totalPlies / 2.0 / Math.max(1, total),
                (double) totalMoves / Math.max(1, total)));
        System.out.println(String.format(Locale.ROOT,
                "Move quality: avg CPL=%.1f | best/good=%d inaccuracies=%d mistakes=%d blunders=%d | missed tactics=%d, missed mates=%d | illegal moves=%d",
                (double) totalLoss / engineMoves,
                totalMoves - inaccuracies - mistakes - blunders, inaccuracies, mistakes, blunders,
                missedTactics, missedMates, illegal));
        System.out.println(String.format(Locale.ROOT,
                "Material: average final advantage=%+.1f, worst=%+d | avg depth=%s | total time=%.1fs",
                (double) materialSum / Math.max(1, total),
                results.stream().mapToInt(GameResult::finalMaterial).min().orElse(0),
                depthCount == 0 ? "n/a" : String.format(Locale.ROOT, "%.1f", (double) depthSum / depthCount),
                gameMsSum / 1000.0));
    }

    private static GameResult playGame(Path stockfishPath, Opening opening, boolean engineWhite, boolean baseline,
                                       int seed, boolean unused) throws Exception {
        long gameStart = System.currentTimeMillis();
        Chess c = new Chess();
        for (String uci : opening.moves()) {
            Chess.Move om = ChessAutoPlay.parseUciMove(c, uci);
            if (om == null || !c.play(om)) {
                throw new IllegalStateException("Bad opening move " + uci + " in " + opening.name());
            }
        }
        int openingPlies = c.history.size();
        String engineName = baseline ? "PhoneLink HARD" : "Stockfish";
        UciStockfish engine = baseline ? null : new UciStockfish(stockfishPath, 1, 32);
        UciStockfish judge = new UciStockfish(stockfishPath, 1, 32);
        try {
            Random random = new Random(1000L + seed);
            int engineMoves = 0;
            int totalLoss = 0;
            int blunders = 0;
            int mistakes = 0;
            int inaccuracies = 0;
            int missedTactics = 0;
            int missedMates = 0;
            int illegal = 0;
            long depthSum = 0;
            int plies = 0;
            while (c.result() == Chess.Result.PLAYING && plies < 200) {
                boolean whiteToMove = c.white;
                boolean engineTurn = whiteToMove == engineWhite;
                if (engineTurn) {
                    UciStockfish.SearchResult before = judge.searchHistory(historyUci(c), 3000, 12);
                    int beforeCp = before.sideToMoveCp();
                    Chess.Move move;
                    int depth = 0;
                    if (baseline) {
                        Chess copy = copyOf(c);
                        move = copy.botMove(Chess.Level.HARD, random);
                    } else {
                        UciStockfish.SearchResult res = engine.searchHistory(historyUci(c),
                                AutoPlayConfig.chessThinkMs, AutoPlayConfig.chessDepth);
                        depth = res.depth();
                        move = ChessAutoPlay.parseUciMove(c, res.bestMove());
                        if (move == null || !ChessAutoPlay.isLegal(c, move)) {
                            illegal++;
                            move = ChessAutoPlay.chooseFallback(c);
                        }
                    }
                    if (move == null || !ChessAutoPlay.isLegal(c, move)) {
                        illegal++;
                        throw new IllegalStateException("No legal engine move in " + engineName + " game " + seed);
                    }
                    boolean played = c.play(move);
                    if (!played) {
                        illegal++;
                        throw new IllegalStateException("Engine move was rejected by PhoneLink Chess");
                    }
                    plies++;
                    engineMoves++;
                    Chess.Result afterResult = c.result();
                    boolean terminal = afterResult != Chess.Result.PLAYING;
                    boolean terminalWin = afterResult == Chess.Result.WHITE_MATES && engineWhite
                            || afterResult == Chess.Result.BLACK_MATES && !engineWhite;
                    UciStockfish.SearchResult after = terminal
                            ? new UciStockfish.SearchResult("", 0, terminalWin ? -1 : 0, 0, 0L, 0L, 0, 0, 0)
                            : judge.searchHistory(historyUci(c), 3000, 12);
                    int afterCp = terminal
                            ? (terminalWin ? beforeCp : (afterResult == Chess.Result.WHITE_MATES || afterResult == Chess.Result.BLACK_MATES ? -10000 : 0))
                            : -after.sideToMoveCp();
                    int loss = 0;
                    if (before.mate() > 0) {
                        // The engine already had a forced mate. Check whether it still has one.
                        if (!terminalWin && after.mate() >= 0) {
                            missedMates++;
                        }
                    } else if (before.mate() < 0) {
                        // Already lost; do not blame the engine for the forced sequence.
                        loss = 0;
                    } else if (after.mate() != 0) {
                        // A normal position became a forced mate; the move is good.
                        loss = 0;
                    } else {
                        loss = Math.max(0, beforeCp - afterCp);
                    }
                    totalLoss += loss;
                    if (loss >= 300) {
                        blunders++;
                    } else if (loss >= 100) {
                        mistakes++;
                    } else if (loss >= 50) {
                        inaccuracies++;
                    }
                    if (before.mate() == 0 && beforeCp >= 200 && loss >= 150) {
                        missedTactics++;
                    }
                    depthSum += depth;
                } else {
                    Chess copy = copyOf(c);
                    Chess.Move move = copy.botMove(Chess.Level.EXPERT, random);
                    if (move == null || !ChessAutoPlay.isLegal(c, move) || !c.play(move)) {
                        throw new IllegalStateException("Expert bot illegal move");
                    }
                    plies++;
                }
            }
            Chess.Result result = c.result();
            String outcome;
            if (plies >= 200 && result == Chess.Result.PLAYING) {
                outcome = "DRAW";
            } else if (result == Chess.Result.WHITE_MATES) {
                outcome = engineWhite ? "WIN" : "LOSS";
            } else if (result == Chess.Result.BLACK_MATES) {
                outcome = engineWhite ? "LOSS" : "WIN";
            } else {
                outcome = "DRAW";
            }
            int material = 0;
            for (int p : c.board) {
                material += p > 0 ? PIECE_VALUE[p] : -PIECE_VALUE[-p];
            }
            int finalMaterial = engineWhite ? material : -material;
            int avgDepth = engineMoves == 0 ? 0 : (int) Math.round((double) depthSum / engineMoves);
            return new GameResult(opening.name(), engineWhite, outcome, openingPlies + plies, finalMaterial,
                    engineMoves, avgDepth, totalLoss, blunders, mistakes, inaccuracies, missedTactics,
                    missedMates, illegal, System.currentTimeMillis() - gameStart);
        } finally {
            judge.close();
            if (engine != null) {
                engine.close();
            }
        }
    }

    private static List<String> historyUci(Chess c) {
        List<String> out = new ArrayList<>(c.history.size());
        for (Chess.Move m : c.history) {
            out.add(m.uci());
        }
        return out;
    }

    private static Chess copyOf(Chess c) {
        Chess copy = new Chess();
        for (Chess.Move m : c.history) {
            copy.play(m);
        }
        return copy;
    }

    /** Test helper: 1.2.3 removed Chess.fromFen, so set up a position with reflection. */
    private static Chess fromFen(String fen) {
        try {
            Chess c = new Chess();
            java.util.Arrays.fill(c.board, 0);
            String[] parts = fen.split(" ");
            int rank = 7;
            int file = 0;
            for (char ch : parts[0].toCharArray()) {
                if (ch == '/') {
                    rank--;
                    file = 0;
                } else if (Character.isDigit(ch)) {
                    file += ch - '0';
                } else {
                    int piece = "pnbrqk".indexOf(Character.toLowerCase(ch)) + 1;
                    c.board[rank * 8 + file++] = Character.isUpperCase(ch) ? piece : -piece;
                }
            }
            c.white = parts[1].equals("w");
            String castling = parts[2];
            setField(c, "wk", castling.contains("K"));
            setField(c, "wq", castling.contains("Q"));
            setField(c, "bk", castling.contains("k"));
            setField(c, "bq", castling.contains("q"));
            setField(c, "ep", parts[3].equals("-") ? -1
                    : (parts[3].charAt(0) - 'a') + (parts[3].charAt(1) - '1') * 8);
            @SuppressWarnings("unchecked")
            java.util.Map<Long, Integer> seen = (java.util.Map<Long, Integer>) field(c, "seen").get(c);
            seen.clear();
            return c;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot set up test position", e);
        }
    }

    private static java.lang.reflect.Field field(Object target, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void setField(Object target, String name, Object value) throws ReflectiveOperationException {
        field(target, name).set(target, value);
    }
}
