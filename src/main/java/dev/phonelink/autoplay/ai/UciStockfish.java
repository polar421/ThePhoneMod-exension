package dev.phonelink.autoplay.ai;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Small UCI client for Stockfish.
 *
 * Stockfish is a separate program under GNU GPL v3. This class only sends UCI text commands and
 * reads UCI text replies. The Stockfish executable is not part of this mod's jar.
 */
public final class UciStockfish implements AutoCloseable {
    private static final String EOF = "\u0000EOF";
    private static final int MAX_QUEUED_LINES = 8192;
    private static final Pattern UCI_MOVE = Pattern.compile("^[a-h][1-8][a-h][1-8][qrbn]?$");

    public record SearchResult(String bestMove, int scoreCp, int mate, int depth, long nodes, long timeMs,
                               int wdlWin, int wdlDraw, int wdlLoss) {
        public boolean hasScore() {
            return mate != 0 || scoreCp != 0 || depth > 0;
        }

        /** Evaluation in centipawns from the side to move. Mates are clamped to a large value. */
        public int sideToMoveCp() {
            if (mate > 0) {
                return 10000;
            }
            if (mate < 0) {
                return -10000;
            }
            return Math.max(-5000, Math.min(5000, scoreCp));
        }
    }

    private final Process process;
    private final BufferedWriter writer;
    private final LinkedBlockingQueue<String> lines = new LinkedBlockingQueue<>(MAX_QUEUED_LINES);
    private final Object writeLock = new Object();
    private final Object searchLock = new Object();
    private final String name;
    private volatile boolean closed;
    private volatile boolean overflowed;

    public UciStockfish(Path executable, int threads, int hashMb) throws IOException {
        this.name = executable.getFileName().toString();
        ProcessBuilder builder = new ProcessBuilder(executable.toString());
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);
        this.process = builder.start();
        this.writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        Thread reader = new Thread(this::readLoop, "PhoneLink Stockfish reader");
        reader.setDaemon(true);
        reader.start();
        try {
            send("uci");
            waitFor(token -> token.equals("uciok"), 10000L);
            send("setoption name Threads value " + Math.max(1, threads));
            send("setoption name Hash value " + Math.max(16, hashMb));
            send("setoption name Move Overhead value 20");
            send("setoption name Skill Level value 20");
            send("isready");
            waitFor(token -> token.equals("readyok"), 10000L);
            drain();
        } catch (IOException | RuntimeException e) {
            close();
            throw e instanceof IOException io ? io : new IOException("Stockfish handshake failed", e);
        }
    }

    public String name() {
        return name;
    }

    public boolean isOpen() {
        return !closed && process.isAlive();
    }

    private void readLoop() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!lines.offer(line)) {
                    overflowed = true;
                    process.destroyForcibly();
                    break;
                }
            }
        } catch (IOException ignored) {
        } finally {
            lines.offer(EOF);
        }
    }

    private void send(String command) throws IOException {
        synchronized (writeLock) {
            if (closed) {
                throw new IOException("Stockfish is closed");
            }
            writer.write(command);
            writer.write('\n');
            writer.flush();
        }
    }

    private String pollLine(long deadline) throws IOException {
        if (overflowed) {
            throw new IOException("Stockfish output limit exceeded");
        }
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0L) {
            return null;
        }
        String line;
        try {
            line = lines.poll(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (EOF.equals(line)) {
            lines.offer(EOF);
            return null;
        }
        return line;
    }

    private String waitFor(java.util.function.Predicate<String> match, long timeoutMs) throws IOException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            String line = pollLine(deadline);
            if (line == null) {
                throw new IOException("Stockfish did not reply in time");
            }
            if (match.test(line.trim())) {
                return line;
            }
        }
    }

    private void drain() {
        lines.clear();
    }

    public void newGame() {
        try {
            send("ucinewgame");
            send("isready");
        } catch (IOException ignored) {
        }
    }

    public static boolean isSafeMoveToken(String move) {
        return move != null && UCI_MOVE.matcher(move).matches();
    }

    public static boolean isSafeFen(String fen) {
        if (fen == null) {
            return false;
        }
        String s = fen.strip();
        if (s.isEmpty() || s.length() > 256) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c > 0x7e) {
                return false;
            }
        }
        return true;
    }

    public SearchResult searchHistory(List<String> historyUci, long thinkMs, int maxDepth) throws IOException {
        StringBuilder position = new StringBuilder("position startpos");
        if (historyUci != null && !historyUci.isEmpty()) {
            position.append(" moves");
            for (String move : historyUci) {
                if (!isSafeMoveToken(move)) {
                    throw new IOException("Unsafe UCI move token");
                }
                position.append(' ').append(move);
            }
        }
        return searchCommand(position.toString(), thinkMs, maxDepth);
    }

    public SearchResult searchFen(String fen, long thinkMs, int maxDepth) throws IOException {
        if (!isSafeFen(fen)) {
            throw new IOException("Unsafe UCI position");
        }
        return searchCommand("position fen " + fen.strip(), thinkMs, maxDepth);
    }

    private SearchResult searchCommand(String position, long thinkMs, int maxDepth) throws IOException {
        synchronized (searchLock) {
            if (closed) {
                throw new IOException("Stockfish is closed");
            }
            drain();
            try {
                send(position);
                long limit = Math.max(5L, thinkMs);
                send("go movetime " + limit + (maxDepth > 0 ? " depth " + maxDepth : ""));
            } catch (IOException e) {
                throw e;
            }
            int depth = 0;
            int scoreCp = 0;
            int mate = 0;
            long nodes = 0L;
            long timeMs = 0L;
            int wdlWin = 0;
            int wdlDraw = 0;
            int wdlLoss = 0;
            long deadline = System.currentTimeMillis() + Math.max(5L, thinkMs) + 4000L;
            while (true) {
                String raw = pollLine(deadline);
                if (raw == null) {
                    if (overflowed) {
                        throw new IOException("Stockfish output limit exceeded");
                    }
                    throw new IOException("Stockfish search timed out");
                }
                String line = raw.trim();
                if (line.startsWith("info ")) {
                    String[] parts = line.split("\\s+");
                    for (int i = 0; i < parts.length - 1; i++) {
                        switch (parts[i]) {
                            case "depth" -> depth = parseInt(parts[i + 1], depth);
                            case "nodes" -> nodes = parseLong(parts[i + 1], nodes);
                            case "time" -> timeMs = parseLong(parts[i + 1], timeMs);
                            case "score" -> {
                                if (i + 2 < parts.length) {
                                    if ("cp".equals(parts[i + 1])) {
                                        scoreCp = parseInt(parts[i + 2], scoreCp);
                                        mate = 0;
                                    } else if ("mate".equals(parts[i + 1])) {
                                        mate = parseInt(parts[i + 2], mate);
                                    }
                                }
                            }
                            case "wdl" -> {
                                if (i + 3 < parts.length) {
                                    wdlWin = parseInt(parts[i + 1], wdlWin);
                                    wdlDraw = parseInt(parts[i + 2], wdlDraw);
                                    wdlLoss = parseInt(parts[i + 3], wdlLoss);
                                }
                            }
                            default -> {
                            }
                        }
                    }
                } else if (line.startsWith("bestmove")) {
                    String[] parts = line.split("\\s+");
                    String best = parts.length > 1 ? parts[1] : "";
                    return new SearchResult(best, scoreCp, mate, depth, nodes, timeMs, wdlWin, wdlDraw, wdlLoss);
                }
            }
        }
    }

    /** Send stop without waiting for a running search. Safe to call from another thread. */
    public void requestStop() {
        if (closed) {
            return;
        }
        try {
            synchronized (writeLock) {
                if (!closed) {
                    writer.write("stop\n");
                    writer.flush();
                }
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            synchronized (writeLock) {
                writer.write("quit\n");
                writer.flush();
            }
        } catch (IOException ignored) {
        }
        try {
            writer.close();
        } catch (IOException ignored) {
        }
        try {
            if (!process.waitFor(500L, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
        process.destroy();
    }

    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
