package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.ScoreGames.GameDef;
import dev.phonelink.autoplay.ScoreGames.LocalScoreDef;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;

import java.util.ArrayList;
import java.util.List;

/** In-phone Score Privacy, Manage My Scores, Local Scores and Privacy Status interface. */
public final class ScorePrivacyPanel {
    private enum ConfirmType {
        LOCAL_SCORE, LOCAL_GAME, LOCAL_ALL, LOCAL_STATS, ONLINE_SONG, ONLINE_GAME, ONLINE_ALL
    }

    private record Confirm(ConfirmType type, String gameId, String scoreId, boolean includeStats) {
    }

    private record Hot(int x1, int y1, int x2, int y2, Runnable action) {
    }

    private static final int BG = -14935006;
    private static final int CARD = -15790317;
    private static final int BLUE = -12952948;
    private static final int GREEN = -13668514;
    private static final int GRAY = -13882317;
    private static final int RED = -7650758;
    private static final int WHITE = -1;
    private static final int MUTED = -3355444;
    private static final List<Hot> HOTS = new ArrayList<>();

    private static boolean open;
    private static int tab; // 0 Privacy, 1 Manage, 2 Status, 3 Local
    private static int privacyPage;
    private static int managePage;
    private static int statusPage;
    private static int localPage;
    private static int localGameIndex;
    private static int manageGameIndex;
    private static boolean includeStats;
    private static Confirm confirm;
    private static String resultText = "";
    private static boolean resultError;

    private static boolean statusVisible;
    private static boolean overlayVisible;
    private static int statusX1;
    private static int statusY1;
    private static int statusX2;
    private static int statusY2;
    private static int phoneX;
    private static int phoneY;
    private static int phoneW;
    private static int phoneH;

    private ScorePrivacyPanel() {
    }

    /** Called at the start of each phone frame. Keeps panel state, clears per-frame hit boxes. */
    public static void reset() {
        HOTS.clear();
        statusVisible = false;
        overlayVisible = false;
    }

    public static boolean contains(double mx, double my) {
        if (!Compat.phoneOpen()) {
            return false;
        }
        if (open) {
            return inside(mx, my, phoneX, phoneY, phoneX + phoneW, phoneY + phoneH);
        }
        return statusVisible && inside(mx, my, statusX1, statusY1, statusX2, statusY2);
    }

    public static boolean click(double mx, double my, int button) {
        if (button != 0 || !Compat.phoneOpen()) {
            return false;
        }
        if (open) {
            if (!inside(mx, my, phoneX, phoneY, phoneX + phoneW, phoneY + phoneH)) {
                return false;
            }
            for (int i = HOTS.size() - 1; i >= 0; i--) {
                Hot h = HOTS.get(i);
                if (inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2())) {
                    h.action().run();
                    return true;
                }
            }
            return true;
        }
        if (statusVisible && inside(mx, my, statusX1, statusY1, statusX2, statusY2)) {
            open = true;
            confirm = null;
            return true;
        }
        return false;
    }

    public static void draw(Gfx g, int x0, int y0, int W, int H) {
        phoneX = x0;
        phoneY = y0;
        phoneW = W;
        phoneH = H;
        statusVisible = false;
        overlayVisible = false;
        HOTS.clear();

        if (!open) {
            int sw = W - 10;
            int bw = 32;
            int bh = 10;
            int bx = x0 + 5 + sw - 36 - 3 - bw - 2;
            int by = y0 + 6;
            boolean blocked = ScorePrivacy.globalBlocked();
            button(g, bx, by, bw, bh, "SCORES", blocked ? RED : GREEN, () -> {
                open = true;
                confirm = null;
            });
            statusX1 = bx;
            statusY1 = by;
            statusX2 = bx + bw;
            statusY2 = by + bh;
            statusVisible = true;
            return;
        }

        overlayVisible = true;
        g.fill(x0, y0, x0 + W, y0 + H, BG);
        int x = x0 + 4;
        int w = W - 8;
        int contentTop = y0 + 31;
        int contentBottom = y0 + H - 4;

        String title = switch (tab) {
            case 1 -> "Manage My Scores";
            case 2 -> "Privacy Status";
            case 3 -> "Local Scores";
            default -> "Score Privacy";
        };
        int headerY = y0 + 3;
        int closeW = 26;
        fillText(g, title, x + 1, headerY + 1, w - closeW - 4, 0.5F, WHITE);
        button(g, x + w - closeW, headerY, closeW, 11, "CLOSE", GRAY, () -> {
            open = false;
            confirm = null;
        });

        int tabY = y0 + 16;
        int tabW = (w - 3) / 4;
        String[] tabLabels = {"PRIVACY", "MANAGE", "LOCAL", "STATUS"};
        for (int i = 0; i < 4; i++) {
            int tx = x + i * (tabW + 1);
            int target = i;
            button(g, tx, tabY, tabW, 11, tabLabels[i], tab == i ? BLUE : CARD, () -> {
                if (tab != target) {
                    confirm = null;
                }
                tab = target;
                if (target == 1) {
                    maybeRefreshManage();
                }
            });
        }

        boolean showResult = confirm == null && !resultText.isBlank();
        int pageBottom = contentBottom - (showResult ? 21 : 0);
        switch (tab) {
            case 1 -> drawManage(g, x, contentTop, w, pageBottom);
            case 2 -> drawStatus(g, x, contentTop, w, pageBottom);
            case 3 -> drawLocal(g, x, contentTop, w, pageBottom);
            default -> drawPrivacy(g, x, contentTop, w, pageBottom);
        }

        if (confirm != null) {
            HOTS.clear();
            drawConfirm(g, x, contentTop, w, contentBottom, confirm);
        } else if (showResult) {
            drawResult(g, x, contentBottom - 21, w, 19);
        }
    }

    // ---- Privacy tab ----
    private static void drawPrivacy(Gfx g, int x, int top, int w, int bottom) {
        int y = top;
        boolean blocked = ScorePrivacy.globalBlocked();
        roundRect(g, x, y, w, 28, 4, CARD);
        button(g, x + 2, y + 2, w - 4, 10,
                "Disable All Uploads: " + (blocked ? "ON" : "OFF"),
                blocked ? RED : GRAY,
                () -> {
                    String note = ScorePrivacy.setGlobalUploadsAllowed(blocked);
                    toast(note);
                });
        fillText(g, blocked ? "All uploads blocked (overrides games)" : "Uploads follow each game setting",
                x + 3, y + 15, w - 6, 0.36F, blocked ? WHITE : MUTED);

        List<GameDef> games = ScoreGames.games();
        int listTop = y + 31;
        int buttonSpace = 12;
        int rowH = 29;
        int pageSize = Math.max(1, (bottom - listTop - buttonSpace) / rowH);
        int pages = pageCount(games.size(), pageSize);
        privacyPage = clampPage(privacyPage, pages);
        int from = privacyPage * pageSize;
        int to = Math.min(games.size(), from + pageSize);
        for (int i = from; i < to; i++) {
            int ry = listTop + (i - from) * rowH;
            GameDef game = games.get(i);
            drawPrivacyRow(g, x, ry, w, game);
        }
        drawPager(g, x, bottom - 11, w, privacyPage, pages, p -> privacyPage = p);
    }

    private static void drawPrivacyRow(Gfx g, int x, int y, int w, GameDef game) {
        roundRect(g, x, y, w, 27, 3, CARD);
        String status = ScorePrivacy.statusFor(game.id());
        int statusColor = switch (status) {
            case "ALLOWED" -> GREEN;
            case "NO UPLOAD PATH" -> GRAY;
            default -> RED;
        };
        fillText(g, game.title(), x + 2, y + 2, w - 42, 0.43F, WHITE);
        badge(g, x + w - 39, y + 1, 37, 9, ScorePrivacy.shortStatusFor(game.id()), statusColor);
        fillText(g, game.description(), x + 2, y + 10, w - 4, 0.33F, MUTED);
        boolean pref = ScorePrivacy.gamePreference(game.id());
        int bw = (w - 5) / 2;
        button(g, x + 2, y + 16, bw, 9, "ENABLE", pref ? GREEN : GRAY, () -> {
            toast(ScorePrivacy.setGameUpload(game.id(), true));
        });
        button(g, x + 3 + bw, y + 16, w - bw - 5, 9, "DISABLE", pref ? GRAY : RED, () -> {
            toast(ScorePrivacy.setGameUpload(game.id(), false));
        });
    }

    // ---- Local tab ----
    private static void drawLocal(Gfx g, int x, int top, int w, int bottom) {
        List<GameDef> games = ScoreGames.games();
        localGameIndex = clampGame(localGameIndex, games.size());
        GameDef game = games.get(localGameIndex);
        int y = top;
        pagerRow(g, x, y, w, game.title(), () -> {
            localGameIndex = prevGame(localGameIndex, games.size());
            localPage = 0;
            confirm = null;
        }, () -> {
            localGameIndex = nextGame(localGameIndex, games.size());
            localPage = 0;
            confirm = null;
        });
        y += 12;
        fillText(g, "Local only — not online leaderboards.", x + 1, y, w - 2, 0.35F, MUTED);
        y += 8;

        String stats = LocalScoreManager.currentStatsSummary(game);
        if (!stats.isBlank()) {
            fillText(g, "Stats: " + stats, x + 1, y, w - 2, 0.31F, MUTED);
            y += 8;
        }
        int half = (w - 2) / 2;
        button(g, x, y, half, 10, "Stats: " + (includeStats ? "CLEAR" : "KEEP"),
                includeStats ? RED : GRAY, () -> includeStats = !includeStats);
        button(g, x + half + 2, y, w - half - 2, 10, "Clear stats only", GRAY,
                () -> confirm = new Confirm(ConfirmType.LOCAL_STATS, null, null, false));
        y += 13;

        int listTop = y;
        int actionsH = 11;
        int pagerH = 11;
        int rowH = 14;
        int avail = Math.max(rowH, bottom - listTop - actionsH - pagerH - 1);
        int pageSize = Math.max(1, avail / rowH);
        List<LocalScoreDef> scores = game.scores();
        int pages = pageCount(scores.size(), pageSize);
        localPage = clampPage(localPage, pages);
        if (scores.isEmpty()) {
            fillText(g, "No local score records stored.", x + 1, listTop + 1, w - 2, 0.37F, MUTED);
        } else {
            int from = localPage * pageSize;
            int to = Math.min(scores.size(), from + pageSize);
            for (int i = from; i < to; i++) {
                LocalScoreDef score = scores.get(i);
                int ry = listTop + (i - from) * rowH;
                roundRect(g, x, ry, w, 13, 2, CARD);
                String value = LocalScoreManager.currentValueLabel(score);
                int delW = 23;
                fillText(g, score.label(), x + 2, ry + 3, w - delW - 38, 0.35F, WHITE);
                fillTextRight(g, value, x + w - delW - 2, ry + 3, 34, 0.35F,
                        "--".equals(value) ? MUTED : WHITE);
                button(g, x + w - delW - 1, ry + 2, delW, 9, "DEL", RED, () -> {
                    confirm = new Confirm(ConfirmType.LOCAL_SCORE, game.id(), score.id(), includeStats);
                });
            }
        }
        int pageY = bottom - actionsH - pagerH - 1;
        drawPager(g, x, pageY, w, localPage, pages, p -> localPage = p);
        int actionY = bottom - actionsH;
        button(g, x, actionY, half, 10, "Clear game", RED, () -> {
            confirm = new Confirm(ConfirmType.LOCAL_GAME, game.id(), null, includeStats);
        });
        button(g, x + half + 2, actionY, w - half - 2, 10, "Clear ALL local", RED, () -> {
            confirm = new Confirm(ConfirmType.LOCAL_ALL, null, null, includeStats);
        });
    }

    // ---- Manage tab ----
    private static void drawManage(Gfx g, int x, int top, int w, int bottom) {
        List<GameDef> games = ScoreGames.games();
        manageGameIndex = clampGame(manageGameIndex, games.size());
        GameDef game = games.get(manageGameIndex);
        int y = top;
        pagerRow(g, x, y, w, game.title(), () -> {
            manageGameIndex = prevGame(manageGameIndex, games.size());
            managePage = 0;
            confirm = null;
            maybeRefreshManage();
        }, () -> {
            manageGameIndex = nextGame(manageGameIndex, games.size());
            managePage = 0;
            confirm = null;
            maybeRefreshManage();
        });
        y += 12;

        if (game.onlineUploadSupported()) {
            int lineCount = drawWrapped(g,
                    "Online delete NOT supported: relay has no score-delete command. Local scores: LOCAL tab.",
                    x + 1, y, w - 2, 0.34F, RED, 3);
            y += lineCount * 6 + 2;
            int half = (w - 2) / 2;
            button(g, x, y, half, 10, "Refresh online", BLUE, () -> {
                OnlineScores.refreshRhythm();
                toast(OnlineScores.rhythmAvailable()
                        ? "Requested Keybeat boards (read-only)."
                        : "Relay offline or boards unavailable.");
            });
            button(g, x + half + 2, y, w - half - 2, 10, "Delete game", RED, () -> {
                confirm = new Confirm(ConfirmType.ONLINE_GAME, game.id(), null, false);
            });
            y += 13;

            List<OnlineScores.OwnScore> own = OnlineScores.rhythmOwnScores();
            int footerH = 12;
            int pagerH = 10;
            int rowH = 27;
            int avail = Math.max(rowH, bottom - y - footerH - pagerH);
            int pageSize = Math.max(1, avail / rowH);
            int pages = pageCount(own.size(), pageSize);
            managePage = clampPage(managePage, pages);
            int from = managePage * pageSize;
            int to = Math.min(own.size(), from + pageSize);
            if (own.isEmpty()) {
                fillText(g, "No own online scores available.", x + 1, y + 2, w - 2, 0.36F, MUTED);
            }
            for (int i = from; i < to; i++) {
                OnlineScores.OwnScore score = own.get(i);
                int ry = y + (i - from) * rowH;
                roundRect(g, x, ry, w, 25, 3, CARD);
                int delW = 23;
                fillText(g, score.songName(), x + 2, ry + 2, w - delW - 6, 0.4F, WHITE);
                String detail = score.found() ? score.detail()
                        : (score.boardLoaded() ? score.detail() : "Press Refresh to load");
                fillText(g, detail, x + 2, ry + 10, w - delW - 6, 0.32F,
                        score.found() ? GREEN : MUTED);
                button(g, x + w - delW - 1, ry + 8, delW, 9, "DEL", RED, () -> {
                    confirm = new Confirm(ConfirmType.ONLINE_SONG, game.id(), score.songId(), false);
                });
            }
            int pageY = bottom - footerH - pagerH + 1;
            drawPager(g, x, pageY, w, managePage, pages, p -> managePage = p);
            button(g, x, bottom - footerH + 1, w, 10, "Delete ALL my online scores", RED, () -> {
                confirm = new Confirm(ConfirmType.ONLINE_ALL, null, null, false);
            });
        } else {
            int lines = drawWrapped(g, "No online leaderboard for " + game.title()
                            + ". Online deletion is unavailable; local records: "
                            + LocalScoreManager.currentScoreCount(game) + ".",
                    x + 1, y, w - 2, 0.35F, WHITE, 3);
            y += lines * 6 + 4;
            button(g, x, y, w, 10, "Try delete game online", RED, () -> {
                confirm = new Confirm(ConfirmType.ONLINE_GAME, game.id(), null, false);
            });
            y += 13;
            fillText(g, "Browse games with < >. Local scores: LOCAL tab.",
                    x + 1, y, w - 2, 0.32F, MUTED);
            y += 8;
            fillText(g, "Online records only where server supports them.",
                    x + 1, y, w - 2, 0.31F, MUTED);
            button(g, x, bottom - 11, w, 10, "Delete ALL my online scores", RED, () -> {
                confirm = new Confirm(ConfirmType.ONLINE_ALL, null, null, false);
            });
        }
    }

    // ---- Status tab ----
    private static void drawStatus(Gfx g, int x, int top, int w, int bottom) {
        int y = top;
        fillText(g, "Global: " + (ScorePrivacy.globalBlocked()
                ? "BLOCKED (master disable ON)" : "follows per-game settings"),
                x + 1, y, w - 2, 0.37F, ScorePrivacy.globalBlocked() ? RED : GREEN);
        y += 8;
        fillText(g, "Pending queued uploads: " + ScorePrivacy.pendingUploadCount(),
                x + 1, y, w - 2, 0.36F, WHITE);
        y += 8;
        fillText(g, "Blocked attempts: " + ScorePrivacy.lastBlockedSummary(),
                x + 1, y, w - 2, 0.32F, MUTED);
        y += 8;
        int lines = drawWrapped(g, "Last sent: " + ScorePrivacy.lastUploadSummary(),
                x + 1, y, w - 2, 0.32F, MUTED, 2);
        y += lines * 6;
        lines = drawWrapped(g, "Last deletion: " + ScorePrivacy.lastSuccessfulDeletionSummary(),
                x + 1, y, w - 2, 0.32F, MUTED, 2);
        y += lines * 6;
        lines = drawWrapped(g, ScorePrivacy.onlineDeleteLimitation(),
                x + 1, y, w - 2, 0.32F, RED, 3);
        y += lines * 6 + 2;
        if (!"None".equals(ScorePrivacy.lastOnlineAttemptSummary())) {
            lines = drawWrapped(g, "Last online try: " + ScorePrivacy.lastOnlineAttemptSummary(),
                    x + 1, y, w - 2, 0.3F, MUTED, 2);
            y += lines * 6 + 1;
        }

        List<GameDef> games = ScoreGames.games();
        int pagerH = 11;
        int rowH = 10;
        int avail = Math.max(rowH, bottom - y - pagerH);
        int pageSize = Math.max(1, avail / rowH);
        int pages = pageCount(games.size(), pageSize);
        statusPage = clampPage(statusPage, pages);
        int from = statusPage * pageSize;
        int to = Math.min(games.size(), from + pageSize);
        for (int i = from; i < to; i++) {
            GameDef game = games.get(i);
            int ry = y + (i - from) * rowH;
            fillText(g, game.title(), x + 1, ry + 2, w - 44, 0.34F, WHITE);
            fillTextRight(g, ScorePrivacy.shortStatusFor(game.id()), x + w - 1, ry + 2, 42, 0.33F,
                    "ALLOWED".equals(ScorePrivacy.shortStatusFor(game.id())) ? GREEN : MUTED);
        }
        drawPager(g, x, bottom - pagerH + 1, w, statusPage, pages, p -> statusPage = p);
    }

    // ---- confirmation dialog ----
    private static void drawConfirm(Gfx g, int x, int top, int w, int bottom, Confirm c) {
        g.fill(x, top - 2, x + w, bottom, BG);
        int cardY = top + 1;
        int cardH = Math.max(70, bottom - cardY - 1);
        roundRect(g, x + 1, cardY, w - 2, cardH, 4, CARD);
        int cx = x + 4;
        int cw = w - 8;
        String title;
        String body;
        String confirmLabel;
        boolean online = c.type() == ConfirmType.ONLINE_SONG
                || c.type() == ConfirmType.ONLINE_GAME
                || c.type() == ConfirmType.ONLINE_ALL;
        GameDef game = ScoreGames.byId(c.gameId());
        switch (c.type()) {
            case LOCAL_SCORE -> {
                LocalScoreDef def = ScoreGames.score(game, c.scoreId());
                title = "DELETE LOCAL SCORE?";
                body = "" + (game == null ? "?" : game.title())
                        + " — " + (def == null ? c.scoreId() : def.label())
                        + "\nCurrent: " + (def == null ? "--" : LocalScoreManager.currentValueLabel(def))
                        + "\nLocal only. Online leaderboard records are NOT deleted."
                        + "\nPersonal stats: " + (c.includeStats() ? "CLEAR" : "KEEP") + ".";
                confirmLabel = "Delete";
            }
            case LOCAL_GAME -> {
                title = "CLEAR GAME LOCAL SCORES?";
                body = "Clear all local scores for " + (game == null ? "?" : game.title()) + "?"
                        + "\nSelected scores: " + localSummary(game)
                        + "\nLocal only. Online leaderboard records are NOT deleted."
                        + "\nPersonal stats: " + (c.includeStats() ? "CLEAR" : "KEEP") + ".";
                confirmLabel = "Clear";
            }
            case LOCAL_ALL -> {
                title = "CLEAR ALL LOCAL SCORES?";
                body = "Clear local score history for ALL games?"
                        + "\nScores: " + allLocalSummary()
                        + "\nLocal only. Online leaderboard records are NOT deleted."
                        + "\nPersonal stats: " + (c.includeStats() ? "CLEAR" : "KEEP") + ".";
                confirmLabel = "Clear all";
            }
            case LOCAL_STATS -> {
                title = "CLEAR PERSONAL STATS?";
                body = "Clear ALL personal game stats? Local scores are kept. "
                        + "Coins, cards, unlocks and settings are not touched.";
                confirmLabel = "Clear stats";
            }
            case ONLINE_SONG -> {
                title = "ONLINE DELETE UNAVAILABLE";
                String songName = c.scoreId();
                if (game != null) {
                    for (OnlineScores.OwnScore sc : OnlineScores.rhythmOwnScores()) {
                        if (sc.songId().equals(c.scoreId())) {
                            songName = sc.songName();
                            break;
                        }
                    }
                }
                body = "Selected: " + (game == null ? "?" : game.title()) + " — " + songName
                        + "\n" + ScorePrivacy.onlineDeleteLimitation()
                        + "\nNo online record will be deleted.";
                confirmLabel = "OK";
            }
            case ONLINE_GAME -> {
                title = "ONLINE DELETE UNAVAILABLE";
                String own = "";
                if (game != null && game.onlineUploadSupported()) {
                    long n = OnlineScores.rhythmOwnScores().stream()
                            .filter(OnlineScores.OwnScore::found).count();
                    own = "\nOwn online scores shown: " + n;
                }
                body = "Selected game: " + (game == null ? "?" : game.title()) + own
                        + "\n" + ScorePrivacy.onlineDeleteLimitation()
                        + "\nNo online record will be deleted.";
                confirmLabel = "OK";
            }
            case ONLINE_ALL -> {
                title = "ONLINE DELETE UNAVAILABLE";
                body = "Selected: ALL games\n" + ScorePrivacy.onlineDeleteLimitation()
                        + "\nNo online record will be deleted.";
                confirmLabel = "OK";
            }
            default -> {
                title = "CONFIRM";
                body = "";
                confirmLabel = "OK";
            }
        }
        fillText(g, title, cx + 1, cardY + 4, cw - 2, 0.42F, online ? RED : WHITE);
        int btnsH = 11;
        int btnY = cardY + cardH - btnsH - 4;
        int bodyTop = cardY + 15;
        int bodyMaxH = Math.max(6, btnY - bodyTop - 2);
        int maxLines = Math.max(1, bodyMaxH / 6);
        drawWrapped(g, body, cx + 1, bodyTop, cw - 2, 0.35F, WHITE, maxLines);
        int half = (cw - 2) / 2;
        if (online) {
            button(g, cx, btnY, cw, btnsH, "OK", GRAY, () -> doConfirm(c));
        } else {
            button(g, cx, btnY, half, btnsH, "Cancel", GRAY, () -> confirm = null);
            button(g, cx + half + 2, btnY, cw - half - 2, btnsH, confirmLabel, RED,
                    () -> doConfirm(c));
        }
    }

    private static void doConfirm(Confirm c) {
        confirm = null;
        LocalScoreManager.DeleteResult result = switch (c.type()) {
            case LOCAL_SCORE -> LocalScoreManager.clearScore(c.gameId(), c.scoreId(), c.includeStats());
            case LOCAL_GAME -> LocalScoreManager.clearGameScores(c.gameId(), c.includeStats());
            case LOCAL_ALL -> LocalScoreManager.clearAllScores(c.includeStats());
            case LOCAL_STATS -> LocalScoreManager.clearAllStats();
            case ONLINE_SONG -> OnlineScores.tryDeleteOnline(c.gameId(), c.scoreId());
            case ONLINE_GAME -> OnlineScores.tryDeleteOnline(c.gameId(), null);
            case ONLINE_ALL -> OnlineScores.tryDeleteAllOnline();
        };
        resultText = result.message();
        resultError = !result.success();
        toast(resultText);
        if (!result.online()) {
            localPage = 0;
        }
    }

    // ---- result banner ----
    private static void drawResult(Gfx g, int x, int y, int w, int h) {
        roundRect(g, x, y, w, h, 3, CARD);
        drawWrapped(g, resultText, x + 2, y + 2, w - 4, 0.32F, resultError ? RED : WHITE, 2);
    }

    private static String localSummary(GameDef game) {
        if (game == null) {
            return "none";
        }
        if (game.scores().isEmpty()) {
            return "none stored";
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (LocalScoreDef score : game.scores()) {
            String value = LocalScoreManager.currentValueLabel(score);
            if ("--".equals(value)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(score.label()).append(" ").append(value);
            if (++shown >= 3) {
                break;
            }
        }
        return sb.length() == 0 ? "none saved" : sb.toString();
    }

    private static String allLocalSummary() {
        int total = 0;
        for (GameDef game : ScoreGames.games()) {
            total += LocalScoreManager.currentScoreCount(game);
        }
        return total + " local score record(s)";
    }

    // ---- small helpers ----
    private static void drawPager(Gfx g, int x, int y, int w, int page, int pages, java.util.function.IntConsumer setter) {
        if (pages <= 1) {
            return;
        }
        int bw = 20;
        button(g, x, y, bw, 9, "<", BLUE, () -> setter.accept(page <= 0 ? pages - 1 : page - 1));
        button(g, x + w - bw, y, bw, 9, ">", BLUE,
                () -> setter.accept(page >= pages - 1 ? 0 : page + 1));
        String p = (page + 1) + "/" + pages;
        centeredText(g, p, x + w / 2, y + 1, 0.38F, MUTED);
    }

    private static void pagerRow(Gfx g, int x, int y, int w, String title, Runnable prev, Runnable next) {
        int bw = 19;
        button(g, x, y, bw, 11, "<", BLUE, prev);
        button(g, x + w - bw, y, bw, 11, ">", BLUE, next);
        int tw = w - bw * 2 - 6;
        int fontW = PhoneFonts.get().width(title);
        float scale = Math.min(0.43F, (float) tw / Math.max(1, fontW));
        int tx = x + (w - Math.round(fontW * scale)) / 2;
        g.textScaled(title, tx, y + 2, scale, WHITE);
    }

    private static void maybeRefreshManage() {
        List<GameDef> games = ScoreGames.games();
        manageGameIndex = clampGame(manageGameIndex, games.size());
        if (games.get(manageGameIndex).onlineUploadSupported()) {
            boolean anyLoaded = OnlineScores.rhythmOwnScores().stream().anyMatch(OnlineScores.OwnScore::boardLoaded);
            if (!anyLoaded) {
                OnlineScores.refreshRhythm();
            }
        }
    }

    private static int clampGame(int index, int size) {
        if (size <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(size - 1, index));
    }

    private static int prevGame(int index, int size) {
        return size <= 0 ? 0 : (index <= 0 ? size - 1 : index - 1);
    }

    private static int nextGame(int index, int size) {
        return size <= 0 ? 0 : (index >= size - 1 ? 0 : index + 1);
    }

    private static int pageCount(int size, int pageSize) {
        return Math.max(1, (size + pageSize - 1) / pageSize);
    }

    private static int clampPage(int page, int pages) {
        return Math.max(0, Math.min(pages - 1, page));
    }

    private static void badge(Gfx g, int x, int y, int w, int h, String label, int color) {
        roundRect(g, x, y, w, h, 2, color);
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.33F, (float) (w - 2) / Math.max(1, tw));
        g.textScaled(label, x + (w - tw * scale) / 2.0F, y + Math.round((h - 8.0F * scale) / 2.0F),
                scale, WHITE);
    }

    private static void button(Gfx g, int x, int y, int w, int h, String label, int bg, Runnable action) {
        roundRect(g, x, y, w, h, 3, bg);
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.5F, (float) (w - 4) / Math.max(1, tw));
        g.textScaled(label, x + (w - tw * scale) / 2.0F,
                y + Math.round((h - 8.0F * scale) / 2.0F), scale, WHITE);
        if (action != null) {
            HOTS.add(new Hot(x, y, x + w, y + h, action));
        }
    }

    private static void fillText(Gfx g, String text, int x, int y, int maxW, float maxScale, int color) {
        String s = text == null ? "" : text;
        int tw = PhoneFonts.get().width(s);
        float scale = Math.min(maxScale, (float) Math.max(1, maxW) / Math.max(1, tw));
        g.textScaled(s, x, y, scale, color);
    }

    private static void fillTextRight(Gfx g, String text, int rightX, int y, int maxW, float maxScale, int color) {
        String s = text == null ? "" : text;
        int tw = PhoneFonts.get().width(s);
        float scale = Math.min(maxScale, (float) Math.max(1, maxW) / Math.max(1, tw));
        g.textScaled(s, rightX - tw * scale, y, scale, color);
    }

    private static void centeredText(Gfx g, String text, int cx, int y, float maxScale, int color) {
        String s = text == null ? "" : text;
        int tw = PhoneFonts.get().width(s);
        g.textScaled(s, cx - tw * maxScale / 2.0F, y, maxScale, color);
    }

    private static int drawWrapped(Gfx g, String text, int x, int y, int maxW, float scale,
                                   int color, int maxLines) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int allowedUnits = Math.max(8, (int) (maxW / Math.max(0.1F, scale)));
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\n", -1)) {
            String[] words = paragraph.trim().split("\\s+");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (PhoneFonts.get().width(candidate) <= allowedUnits) {
                    line.setLength(0);
                    line.append(candidate);
                } else {
                    if (!line.isEmpty()) {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                    if (PhoneFonts.get().width(word) <= allowedUnits) {
                        line.append(word);
                    } else {
                        lines.add(fitString(word, allowedUnits));
                    }
                }
            }
            if (!line.isEmpty() || paragraph.isEmpty()) {
                lines.add(line.toString());
            }
        }
        int shown = Math.min(maxLines, lines.size());
        int lineH = Math.max(4, Math.round(8.0F * scale) + 1);
        for (int i = 0; i < shown; i++) {
            g.textScaled(lines.get(i), x, y + i * lineH, scale, color);
        }
        return shown;
    }

    private static String fitString(String s, int maxUnits) {
        if (s == null) {
            return "";
        }
        if (PhoneFonts.get().width(s) <= maxUnits) {
            return s;
        }
        String cut = s;
        while (cut.length() > 1 && PhoneFonts.get().width(cut + "..") > maxUnits) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "..";
    }

    private static void toast(String text) {
        try {
            if (text != null && ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean inside(double mx, double my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private static void roundRect(Gfx g, int x, int y, int w, int h, int r, int color) {
        int rr = Math.min(r, Math.min(w, h) / 2);
        if (rr <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + rr, x + w, y + h - rr, color);
        for (int i = 0; i < rr; i++) {
            double dy = rr - i - 0.5;
            int inset = (int) Math.round(rr - Math.sqrt(Math.max(0.0, rr * rr - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }
}
