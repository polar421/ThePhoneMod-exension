package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ai.UciStockfish;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/** Regression checks for the security audit fixes. */
public final class SecurityAuditTest {
    private static int checks;

    private SecurityAuditTest() {
    }

    public static void main(String[] args) throws Exception {
        testConfigDefaults();
        testAutoPlayScoreGate();
        testConfigBounds();
        testScorePrivacy();
        testConfigFileSafety();
        testUciValidation();
        testFakeEngineGuards();
        testExecutableTrust();
        testBlockedPlayers();
        testContactJoinAddresses();
        System.out.println("ALL SECURITY TESTS PASSED (" + checks + " checks)");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void testConfigDefaults() {
        AutoPlayConfig.apply(new Properties());
        check(!AutoPlayConfig.enabled, "Auto Play defaults to off");
        check(AutoPlayConfig.autoRedo, "Auto Redo default");
        check(AutoPlayConfig.redoPauseMs == 0, "redo pause default");
        check(AutoPlayConfig.chessThinkMs == 700, "chess think default");
        check(AutoPlayConfig.chessDepth == 20, "chess depth default");
        check(!AutoPlayConfig.scoreUpload, "score upload global default is off");
        check(AutoPlayConfig.scoreUploadRhythm, "rhythm per-game default");
        check(AutoPlayConfig.rhythmRate == 1, "Keybeat rate default");
        check(AutoPlayConfig.addAllLimit == 50, "Add all limit default");
        for (long best : AutoPlayConfig.bestMs) {
            check(best < 0L, "best score default");
        }
    }

    private static void testAutoPlayScoreGate() {
        Properties on = new Properties();
        on.setProperty("enabled", "true");
        AutoPlayConfig.apply(on);
        check(!AutoPlay.scoresAllowed(), "scores are blocked while Auto Play is on");
        AutoPlayConfig.apply(new Properties());
        check(AutoPlay.scoresAllowed(), "scores are allowed while Auto Play is off");
    }

    private static void testConfigBounds() {
        Properties p = new Properties();
        p.setProperty("enabled", "true");
        p.setProperty("autoRedo", "false");
        p.setProperty("redoPauseMs", "-5");
        p.setProperty("puzzlesStarted", "-3");
        p.setProperty("puzzlesSolved", "not-a-number");
        p.setProperty("chessThinkMs", "99999");
        p.setProperty("chessDepth", "999");
        p.setProperty("best.MINI", "-7");
        p.setProperty("best.HARD", "1234");
        p.setProperty("addAllLimit", "0");
        p.setProperty("rhythmRate", "500");
        AutoPlayConfig.apply(p);
        check(AutoPlayConfig.enabled, "enabled=true is honored");
        check(!AutoPlayConfig.autoRedo, "autoRedo=false is honored");
        check(AutoPlayConfig.redoPauseMs == 0, "negative pause clamps to zero");
        check(AutoPlayConfig.puzzlesStarted == 0L, "negative counter clamps to zero");
        check(AutoPlayConfig.puzzlesSolved == 0L, "bad number uses fallback");
        check(AutoPlayConfig.chessThinkMs == 5000, "think time clamps to max");
        check(AutoPlayConfig.chessDepth == 30, "depth clamps to max");
        check(AutoPlayConfig.bestMs[0] == -1L, "negative best resets to -1");
        check(AutoPlayConfig.bestMs[3] == 1234L, "valid best is kept");
        check(AutoPlayConfig.addAllLimit == 1, "add limit clamps to minimum");
        check(AutoPlayConfig.rhythmRate == 100, "Keybeat rate clamps to 100x");

        Properties lowRate = new Properties();
        lowRate.setProperty("rhythmRate", "0");
        AutoPlayConfig.apply(lowRate);
        check(AutoPlayConfig.rhythmRate == 1, "Keybeat rate clamps to 1x");

        Properties badBool = new Properties();
        badBool.setProperty("enabled", "yes");
        AutoPlayConfig.apply(badBool);
        check(!AutoPlayConfig.enabled, "unknown boolean does not enable Auto Play");
        check(AutoPlayConfig.rhythmRate == 1, "missing Keybeat rate uses fallback");
    }

    private static void testScorePrivacy() {
        Properties off = new Properties();
        off.setProperty("scoreUpload", "false");
        off.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(off);
        check(!ScorePrivacy.rhythmAllowed(), "global off overrides per-game on");
        check(!ScorePrivacy.allowed("unknown"), "unknown game is blocked");

        Properties rhythmOff = new Properties();
        rhythmOff.setProperty("scoreUpload", "true");
        rhythmOff.setProperty("scoreUpload.rhythm", "false");
        AutoPlayConfig.apply(rhythmOff);
        check(!ScorePrivacy.rhythmAllowed(), "per-game off blocks rhythm");

        Properties bothOn = new Properties();
        bothOn.setProperty("scoreUpload", "true");
        bothOn.setProperty("scoreUpload.rhythm", "true");
        AutoPlayConfig.apply(bothOn);
        check(ScorePrivacy.rhythmAllowed(), "global and per-game on allow rhythm");
        check(!ScorePrivacy.serverDeleteSupported(), "host has no server-side score delete");
    }

    private static void testConfigFileSafety() throws Exception {
        Path dir = Files.createTempDirectory("phonelink-config-test");
        try {
            setPerms(dir, "rwx------");
            Path normal = dir.resolve("phonelink-autoplay.properties");
            Files.writeString(normal, "enabled=true\n");
            check(AutoPlayConfig.isSafeRegularFile(normal), "small regular config is accepted");

            Path big = dir.resolve("big.properties");
            Files.write(big, new byte[64 * 1024 + 1]);
            check(!AutoPlayConfig.isSafeRegularFile(big), "oversized config is rejected");

            Path sub = Files.createDirectory(dir.resolve("sub"));
            check(!AutoPlayConfig.isSafeRegularFile(sub), "directory is rejected");

            Path link = dir.resolve("link.properties");
            try {
                Files.createSymbolicLink(link, normal);
                check(!AutoPlayConfig.isSafeRegularFile(link), "symlink config is rejected");
            } catch (UnsupportedOperationException | IOException ignored) {
                // Symlinks are not available on this file system.
            }
        } finally {
            deleteTree(dir);
        }
    }

    private static void testUciValidation() {
        check(UciStockfish.isSafeMoveToken("e2e4"), "normal move accepted");
        check(UciStockfish.isSafeMoveToken("a7a8q"), "promotion move accepted");
        check(!UciStockfish.isSafeMoveToken("e2e4\nquit"), "newline in move is rejected");
        check(!UciStockfish.isSafeMoveToken("e2e4 quit"), "space in move is rejected");
        check(!UciStockfish.isSafeMoveToken("i2i4"), "bad square is rejected");
        check(!UciStockfish.isSafeMoveToken(""), "empty move is rejected");
        check(!UciStockfish.isSafeMoveToken(null), "null move is rejected");

        String start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
        check(UciStockfish.isSafeFen(start), "normal FEN accepted");
        check(!UciStockfish.isSafeFen(start + "\nquit"), "newline in FEN is rejected");
        check(!UciStockfish.isSafeFen("8/8/8/8/8/8/8/8 w - - 0 1\r\nsetoption name Hash value 1"), "CRLF in FEN is rejected");
        check(!UciStockfish.isSafeFen(""), "empty FEN is rejected");
        check(!UciStockfish.isSafeFen(null), "null FEN is rejected");
        check(!UciStockfish.isSafeFen("8/8/8/8/8/8/8/8 w - - 0 1\u0007"), "control character in FEN is rejected");
        check(!UciStockfish.isSafeFen("x".repeat(257)), "oversized FEN is rejected");
    }

    private static void testFakeEngineGuards() throws Exception {
        Path dir = Files.createTempDirectory("phonelink-uci-test");
        try {
            setPerms(dir, "rwx------");
            Path normal = dir.resolve("fake-stockfish");
            Files.writeString(normal, """
                    #!/bin/sh
                    while IFS= read -r line; do
                      case "$line" in
                        uci) echo uciok ;;
                        isready) echo readyok ;;
                        go*) echo "bestmove e2e4" ;;
                      esac
                    done
                    """);
            setPerms(normal, "rwx------");
            String start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
            try (UciStockfish sf = new UciStockfish(normal, 1, 16)) {
                boolean rejectedFen = false;
                try {
                    sf.searchFen(start + "\nquit", 50, 1);
                } catch (IOException expected) {
                    rejectedFen = true;
                }
                check(rejectedFen, "FEN injection is rejected");
                boolean rejectedHistory = false;
                try {
                    sf.searchHistory(List.of("e2e4\nquit"), 50, 1);
                } catch (IOException expected) {
                    rejectedHistory = true;
                }
                check(rejectedHistory, "history injection is rejected");
                check(sf.isOpen(), "invalid input does not close the engine");
                UciStockfish.SearchResult result = sf.searchHistory(List.of("e2e4"), 100, 1);
                check("e2e4".equals(result.bestMove()), "valid search still works");
            }

            Path flood = dir.resolve("flood-stockfish");
            Files.writeString(flood, """
                    #!/bin/sh
                    while IFS= read -r line; do
                      case "$line" in
                        uci) echo uciok ;;
                        isready) echo readyok; (yes "info depth 1" | head -n 20000) & ;;
                        go*) echo "bestmove e2e4" ;;
                      esac
                    done
                    """);
            setPerms(flood, "rwx------");
            boolean failed = false;
            try {
                try (UciStockfish sf = new UciStockfish(flood, 1, 16)) {
                    long deadline = System.currentTimeMillis() + 5000L;
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            sf.searchFen(start, 50, 1);
                            Thread.sleep(20L);
                        } catch (IOException expected) {
                            failed = true;
                            break;
                        }
                    }
                    check(!sf.isOpen(), "runaway Stockfish process is killed");
                }
            } catch (IOException expected) {
                failed = true;
            }
            check(failed, "runaway Stockfish output is stopped");
        } finally {
            deleteTree(dir);
        }
    }

    private static void testExecutableTrust() throws Exception {
        Path dir = Files.createTempDirectory("phonelink-exec-test");
        try {
            setPerms(dir, "rwx------");
            Path exe = dir.resolve("stockfish-test");
            Files.writeString(exe, "#!/bin/sh\nexit 0\n");
            setPerms(exe, "rwxr-x---");
            check(ChessAutoPlay.isTrustedExecutable(exe), "private executable is accepted");

            setPerms(exe, "rwxrwxrwx");
            check(!ChessAutoPlay.isTrustedExecutable(exe), "world-writable executable is rejected");

            setPerms(exe, "rwxr-x---");
            check(!ChessAutoPlay.isTrustedExecutable(Path.of("gradlew")), "relative path is rejected");
            check(!ChessAutoPlay.isTrustedExecutable(dir), "directory is rejected");
            check(!ChessAutoPlay.isTrustedExecutable(dir.resolve("missing")), "missing file is rejected");

            Path openDir = Files.createDirectory(dir.resolve("open"));
            setPerms(openDir, "rwxrwxrwx");
            Path openExe = openDir.resolve("stockfish");
            Files.copy(exe, openExe);
            setPerms(openExe, "rwxr-xr-x");
            check(!ChessAutoPlay.isTrustedExecutable(openExe), "executable in world-writable directory is rejected");
        } finally {
            deleteTree(dir);
        }
    }

    private static void testBlockedPlayers() {
        UUID blocked = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Map<UUID, String> map = new HashMap<>();
        map.put(blocked, "BlockedPlayer");
        check(PlayerAddOverlay.isBlocked(map, blocked), "blocked player is detected");
        check(!PlayerAddOverlay.isBlocked(map, other), "unblocked player is allowed");
        check(!PlayerAddOverlay.isBlocked(null, blocked), "null map is handled");
        check(!PlayerAddOverlay.isBlocked(Map.of(), blocked), "empty map is handled");
    }

    private static void testContactJoinAddresses() {
        check("mcpvp.club".equals(ContactServerJoin.joinable("mcpvp.club")), "plain server address is joinable");
        check("play.example.com:25565".equals(ContactServerJoin.joinable(" play.example.com:25565 ")), "server address with port is joinable");
        check(ContactServerJoin.joinable("Singleplayer") == null, "Singleplayer status is not a server");
        check(ContactServerJoin.joinable("In game") == null, "In game status is not a server");
        check(ContactServerJoin.joinable("In menus") == null, "In menus status is not a server");
        check(ContactServerJoin.joinable("singleplayer:World") == null, "singleplayer world is not joinable");
        check(ContactServerJoin.joinable("host with spaces") == null, "invalid address is rejected");
        check(ContactServerJoin.joinable("host:999999") == null, "out-of-range port is rejected");
        check(ContactServerJoin.joinable(null) == null, "null status is rejected");
    }

    private static void setPerms(Path path, String perms) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(perms));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }

    private static void deleteTree(Path dir) {
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
