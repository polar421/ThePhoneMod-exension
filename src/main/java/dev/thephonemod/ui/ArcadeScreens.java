package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.PhoneData;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.Chess;
import dev.thephonemod.games.ChessOnline;
import dev.thephonemod.games.Digger;
import dev.thephonemod.games.hd.ChessTable;
import dev.thephonemod.games.hd.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvents;

abstract class ArcadeScreens extends ToolScreens {
    static final int CHESS_COLOR = 0xFF6B4A2B;
    private ChessMode chessMode = ChessMode.BOT;
    private Chess chess;
    private Chess.Level chessLevel = Chess.Level.MEDIUM;
    private boolean chessMeWhite = true;
    private int chessPick = -1;
    private int promoFrom = -1;
    private int promoTo = -1;
    private CompletableFuture<Chess.Move> botThinking;
    private String chessEnded;
    private boolean chessPaid;
    private int menuColour;
    private final ChessTable chessTable = new ChessTable();
    static final int DIGGER_COLOR = 0xFF1F8A8A;

    private void loadChess() {
        if (this.chess == null && !Config.chessSave.isEmpty()) {
            String[] parts = Config.chessSave.split("\\|", -1);
            if (parts.length >= 3) {
                try {
                    this.chessLevel = Chess.Level.valueOf(parts[0]);
                    this.chessMeWhite = Boolean.parseBoolean(parts[1]);
                    Chess c = new Chess();

                    for (String u : parts[2].trim().split(" ")) {
                        if (u.length() >= 4) {
                            int from = u.charAt(0) - 'a' + (u.charAt(1) - '1') * 8;
                            int to = u.charAt(2) - 'a' + (u.charAt(3) - '1') * 8;
                            int promo = u.length() > 4 ? "..nbrq".indexOf(u.charAt(4)) : 0;
                            if (!c.play(new Chess.Move(from, to, Math.max(0, promo)))) {
                                break;
                            }
                        }
                    }

                    this.chess = c;
                    this.chessMode = ChessMode.BOT;
                    this.chessEnded = null;
                    this.chessPaid = c.result() != Chess.Result.PLAYING;
                } catch (IllegalArgumentException e) {
                    Config.chessSave = "";
                }
            }
        }
    }

    private void saveChess() {
        if (this.chessMode == ChessMode.BOT && this.chess != null && this.chess.result() == Chess.Result.PLAYING && this.chessEnded == null) {
            StringBuilder b = new StringBuilder();

            for (Chess.Move m : this.chess.history) {
                b.append(m.uci()).append(' ');
            }

            Config.chessSave = this.chessLevel.name() + "|" + this.chessMeWhite + "|" + b.toString().trim();
            Config.save();
        } else {
            if (this.chessMode == ChessMode.BOT && !Config.chessSave.isEmpty()) {
                Config.chessSave = "";
                Config.save();
            }
        }
    }

    private void newBotGame() {
        this.chessMode = ChessMode.BOT;
        this.chess = new Chess();
        this.chessMeWhite = this.menuColour == 2 ? new Random().nextBoolean() : this.menuColour == 0;
        this.chessEnded = null;
        this.chessPaid = false;
        this.chessPick = this.promoFrom = -1;
        this.botThinking = null;
        this.saveChess();
        if (this.app != PhoneUiBase.App.CHESS_PLAY) {
            this.go(PhoneUiBase.App.CHESS_PLAY);
        }
    }

    private void newLocalGame() {
        this.chessMode = ChessMode.LOCAL;
        this.chess = new Chess();
        this.chessMeWhite = true;
        this.chessEnded = null;
        this.chessPick = this.promoFrom = -1;
        this.botThinking = null;
        if (this.app != PhoneUiBase.App.CHESS_PLAY) {
            this.go(PhoneUiBase.App.CHESS_PLAY);
        }
    }

    public void onChessStarted() {
        this.chessMode = ChessMode.ONLINE;
        this.chessPick = this.promoFrom = -1;
        this.botThinking = null;
        if (this.app != PhoneUiBase.App.CHESS_PLAY) {
            this.go(PhoneUiBase.App.CHESS_PLAY);
        }

        this.toast(ChessOnline.meWhite ? "You're white, your move" : "You're black, " + ChessOnline.opponentName + " moves first");
    }

    private String localEnded() {
        return this.chessMode == ChessMode.ONLINE ? null : this.chessEnded;
    }

    private Chess board() {
        return this.chessMode == ChessMode.ONLINE ? ChessOnline.game : this.chess;
    }

    private boolean meWhite() {
        return this.chessMode == ChessMode.ONLINE
            ? ChessOnline.meWhite
            : (this.chessMode == ChessMode.LOCAL ? this.board() != null && this.board().white : this.chessMeWhite);
    }

    void drawChessMenu(Gfx g) {
        this.loadChess();
        int top = this.header(g, "Chess", true);
        int btm = this.sy + this.sh - 10;
        g.scissor(this.sx, top, this.sx + this.sw, btm);
        int firstHit = this.hits.size();
        int y = top + 6 - this.scroll;
        if (this.chess != null && this.chessMode == ChessMode.BOT && this.chess.result() == Chess.Result.PLAYING && this.chessEnded == null) {
            this.button(
                g, this.sx + 5, y, this.sw - 10, 16, "Resume game (" + this.chessLevel.label + ")", 0xFF3A6B2B, -1, () -> this.go(PhoneUiBase.App.CHESS_PLAY)
            );
            y += 22;
        }

        if (ChessOnline.started && ChessOnline.endedBy == null && ChessOnline.game != null && ChessOnline.game.result() == Chess.Result.PLAYING) {
            this.button(g, this.sx + 5, y, this.sw - 10, 16, "Back to game vs " + ChessOnline.opponentName, 0xFF2B4A6B, -1, () -> {
                this.chessMode = ChessMode.ONLINE;
                this.go(PhoneUiBase.App.CHESS_PLAY);
            });
            y += 22;
        }

        g.textScaled("PLAY THE BOT", this.sx + 7, y, 0.65F, 0xFF9A9AA4);
        y += 9;
        Chess.Level[] levels = Chess.Level.values();

        for (int i = 0; i < levels.length; i++) {
            Chess.Level l = levels[i];
            boolean on = this.chessLevel == l;
            int perRow = i < 3 ? 3 : 2;
            int col = i < 3 ? i : i - 3;
            int cw = (this.sw - 10) / perRow;
            int x = this.sx + 5 + col * cw;
            int yy = y + (i < 3 ? 0 : 16);
            roundRect(g, x + 1, yy, cw - 2, 14, 4, on ? 0xFF6B4A2B : 0xFF202027);
            this.centeredScaled(g, l.label, x + cw / 2, yy + 4, 0.7F, on ? -1 : 0xFF9A9AA4);
            this.hit(x, yy, x + cw, yy + 14, () -> this.chessLevel = l);
        }

        y += 34;
        String[] colours = new String[]{"White", "Black", "Random"};
        int pw = (this.sw - 10) / 3;
        g.textScaled("You play", this.sx + 7, y, 0.6F, 0xFF5E5E68);
        y += 7;

        for (int i = 0; i < 3; i++) {
            int c = i;
            int x = this.sx + 5 + i * pw;
            roundRect(g, x + 1, y, pw - 2, 13, 4, this.menuColour == i ? 0xFF3A3A44 : 0xFF202027);
            this.centeredScaled(g, colours[i], x + pw / 2, y + 4, 0.7F, this.menuColour == i ? -1 : 0xFF9A9AA4);
            this.hit(x, y, x + pw, y + 13, () -> this.menuColour = c);
        }

        y += 17;
        this.button(g, this.sx + 5, y, this.sw - 10, 16, "New game vs bot", 0xFF6B4A2B, -1, this::newBotGame);
        y += 24;
        g.textScaled("TWO PLAYERS", this.sx + 7, y, 0.65F, 0xFF9A9AA4);
        y += 9;
        this.button(g, this.sx + 5, y, this.sw - 10, 16, "Pass and play on this phone", 0xFF2C2C33, -1, this::newLocalGame);
        y += 24;
        g.textScaled("PLAY A FRIEND", this.sx + 7, y, 0.65F, 0xFF9A9AA4);
        y += 9;

        for (ChessOnline.Invite inv : List.copyOf(ChessOnline.invites)) {
            roundRect(g, this.sx + 5, y, this.sw - 10, 18, 5, 0xFF1E2A1E);
            this.fitText(g, inv.name() + " invited you", this.sx + 9, y + 5, this.sw - 54, -1);
            this.button(g, this.sx + this.sw - 40, y + 3, 32, 12, "Play", 0xFF34C759, -1, () -> {
                this.chessMode = ChessMode.ONLINE;
                ChessOnline.join(inv);
                this.toast("Joining...");
            });
            y += 21;
        }

        if (ChessOnline.inRoom() && !ChessOnline.started) {
            g.textScaled(
                this.ellipsize("Waiting for " + ChessOnline.opponentName + " to join...", (int)((this.sw - 14) / 0.7F)), this.sx + 7, y + 2, 0.7F, 0xFFFFD60A
            );
            y += 12;
        }

        int shown = 0;

        for (PhoneData.Contact c : ThePhoneMod.data.sortedContacts()) {
            if (c.mutual() && c.online) {
                shown++;
                roundRect(g, this.sx + 5, y, this.sw - 10, 18, 5, 0xFF1C1C22);
                this.avatar(g, c.id, c.shown(), this.sx + 14, y + 9, 5);
                this.fitText(g, c.shown(), this.sx + 23, y + 5, this.sw - 66, -1);
                UUID id = c.id;
                String name = c.shown();
                this.button(g, this.sx + this.sw - 42, y + 3, 34, 12, "Invite", 0xFF2F7CF6, -1, () -> {
                    ChessOnline.invite(id, name);
                    this.toast("Invited " + name);
                });
                y += 21;
            }
        }

        if (shown == 0) {
            for (String l : this.wrap(
                ThePhoneMod.relay.online()
                    ? "No friends online right now. Contacts who are on show up here."
                    : ThePhoneMod.noService() + ", online games need the relay.",
                (int)((this.sw - 14) / 0.65F)
            )) {
                g.textScaled(l, this.sx + 7, y, 0.65F, 0xFF5E5E68);
                y += 8;
            }
        }

        y += 6;
        g.textScaled("Wins against the bot: " + Config.chessWins, this.sx + 7, y, 0.65F, 0xFFFFD54F);
        y += 10;
        g.endScissor();
        int content = y + this.scroll - top;
        this.scroll = Math.min(this.scroll, Math.max(0, content - (btm - top)));
        this.clipHits(firstHit, top, btm);
    }

    void drawChessPlay(Gfx g) {
        Chess c = this.board();
        if (c == null) {
            this.goBack();
            return;
        }

        this.tickBot(c);
        String title = switch (this.chessMode) {
            case BOT -> "vs Bot (" + this.chessLevel.label + ")";
            case LOCAL -> "Pass and play";
            case ONLINE -> "vs " + ChessOnline.opponentName;
        };
        boolean online = this.chessMode == ChessMode.ONLINE;
        boolean local = this.chessMode == ChessMode.LOCAL;
        boolean over = c.result() != Chess.Result.PLAYING || this.localEnded() != null || online && ChessOnline.endedBy != null;
        if (over) {
            this.payChess(c);
        }

        List<Integer> targets = new ArrayList<>();
        if (this.chessPick >= 0) {
            for (Chess.Move m : c.movesFrom(this.chessPick)) {
                targets.add(m.to());
            }
        }

        String stat = this.chessStatus(c);
        boolean good = stat.contains("win") || stat.startsWith("You") && stat.contains("won");
        String left = over ? (online ? "Back to Chess" : "New game") : (online ? (ChessOnline.drawOfferedToMe ? "Accept draw" : "Offer draw") : "Undo");
        ChessTable.Look look = new ChessTable.Look(
            title,
            this.chessMode == ChessMode.BOT ? "Bot" : (local ? "Black" : ChessOnline.opponentName),
            local ? "White" : "You",
            c.board,
            !local && !this.meWhite(),
            this.chessPick,
            targets,
            c.last == null ? -1 : c.last.from(),
            c.last == null ? -1 : c.last.to(),
            c.history.size(),
            c.inCheck() ? c.kingSquare(c.white) : -1,
            stat,
            good ? Ui.GREEN : (c.inCheck() ? Ui.RED : -1),
            left,
            over ? null : "Resign",
            this.promoFrom < 0 ? 0 : (c.white ? 1 : -1)
        );
        float[] m = this.mouseOnScreen();
        this.chessTable.hover(m == null ? -1.0F : m[0], m == null ? -1.0F : m[1]);
        this.paint(g, (canvas, dt) -> this.chessTable.draw(canvas, look, dt));
        this.touch(new StageScreens.Touch() {
            @Override
            public void press(float x, float y) {
                ArcadeScreens.this.chessTouched(c, over, ArcadeScreens.this.chessTable.tapped(x, y));
            }
        });
    }

    @Override
    Bets.Round round() {
        if (this.app != PhoneUiBase.App.CHESS_PLAY) {
            return super.round();
        }

        Chess c = this.board();
        if (c == null || this.chessMode == ChessMode.LOCAL) {
            return null;
        }

        boolean white = this.meWhite();
        boolean moved = c.history.size() > (white ? 0 : 1);
        if (this.chessMode == ChessMode.ONLINE) {
            return Bets.Round.of("Chess", c, moved, onlineEnd(c, white), 0, new Bets.Offer("Beat " + ChessOnline.opponentName, 2)).withFriend();
        }

        double times = switch (this.chessLevel) {
            case BEGINNER -> 1.2;
            case EASY -> 1.5;
            case MEDIUM -> 2;
            case HARD -> 3;
            case EXPERT -> 5;
        };
        Bets.End end = this.chessEnded != null ? Bets.End.LOST : boardEnd(c, white);
        return Bets.Round.of("Chess", c, moved, end, 0, new Bets.Offer("Beat the " + this.chessLevel.label + " bot", times));
    }

    private static Bets.End boardEnd(Chess c, boolean white) {
        return switch (c.result()) {
            case PLAYING -> null;
            case WHITE_MATES -> white ? Bets.End.WON : Bets.End.LOST;
            case BLACK_MATES -> white ? Bets.End.LOST : Bets.End.WON;
            default -> Bets.End.DRAW;
        };
    }

    private static Bets.End onlineEnd(Chess c, boolean white) {
        String why = ChessOnline.endedBy;
        if (why == null) {
            return boardEnd(c, white);
        }

        return why.endsWith("you win") ? Bets.End.WON : why.equals("You resigned") ? Bets.End.LOST : Bets.End.DRAW;
    }

    private void chessTouched(Chess c, boolean over, int what) {
        boolean online = this.chessMode == ChessMode.ONLINE;
        if (what >= 0 && what < 64) {
            this.chessTap(what);
            return;
        }

        if (what > ChessTable.PROMOTE) {
            Chess.Move m = new Chess.Move(this.promoFrom, this.promoTo, what - ChessTable.PROMOTE);
            this.promoFrom = -1;
            this.playMove(c, m);
            return;
        }

        if (what == ChessTable.NOTHING) {
            return;
        }

        PlaySounds.play("tap");
        if (what == ChessTable.CANCEL) {
            this.promoFrom = -1;
        } else if (what == ChessTable.BACK) {
            this.goBack();
        } else if (what == ChessTable.RIGHT) {
            if (online) {
                ChessOnline.resign();
            } else {
                this.chessEnded = this.chessMode == ChessMode.LOCAL
                    ? (c.white ? "White resigned, Black wins" : "Black resigned, White wins")
                    : "You resigned";
                this.saveChess();
            }
        } else if (!over) {
            if (online) {
                ChessOnline.offerDraw();
            } else {
                this.chessUndo();
            }
        } else if (online) {
            ChessOnline.leave();
            this.goBack();
        } else if (this.chessMode == ChessMode.LOCAL) {
            this.newLocalGame();
        } else {
            this.newBotGame();
        }
    }

    private boolean myMove(Chess c) {
        if (c.result() == Chess.Result.PLAYING && this.localEnded() == null) {
            return switch (this.chessMode) {
                case BOT -> c.white == this.chessMeWhite && this.botThinking == null;
                case LOCAL -> true;
                case ONLINE -> ChessOnline.myTurn();
            };
        } else {
            return false;
        }
    }

    private void chessTap(int sq) {
        Chess c = this.board();
        if (c != null && this.promoFrom < 0 && this.myMove(c)) {
            int sign = c.white ? 1 : -1;
            if (this.chessPick >= 0) {
                for (Chess.Move m : c.movesFrom(this.chessPick)) {
                    if (m.to() == sq) {
                        if (c.promotes(this.chessPick, sq)) {
                            this.promoFrom = this.chessPick;
                            this.promoTo = sq;
                        } else {
                            this.playMove(c, new Chess.Move(this.chessPick, sq, 0));
                        }

                        this.chessPick = -1;
                        return;
                    }
                }
            }

            this.chessPick = c.board[sq] * sign > 0 && sq != this.chessPick ? sq : -1;
        }
    }

    private void playMove(Chess c, Chess.Move m) {
        this.chessPick = -1;
        if (this.chessMode == ChessMode.ONLINE) {
            ChessOnline.move(m);
        } else if (c.play(m)) {
            ThePhoneMod.playClick(1.2F);
            this.saveChess();
        }
    }

    private void chessUndo() {
        Chess c = this.board();
        if (Bets.on(c)) {
            this.toast("No undo while coins are on the game");
            return;
        }

        if (c != null && !c.history.isEmpty() && this.botThinking == null) {
            int back = this.chessMode == ChessMode.BOT ? (c.white == this.chessMeWhite ? 2 : 1) : 1;
            List<Chess.Move> keep = c.history.subList(0, Math.max(0, c.history.size() - back));
            Chess n = new Chess();

            for (Chess.Move m : List.copyOf(keep)) {
                n.play(m);
            }

            this.chess = n;
            this.chessPick = -1;
            this.saveChess();
        }
    }

    private void tickBot(Chess c) {
        if (this.chessMode == ChessMode.BOT && this.chessEnded == null && c.result() == Chess.Result.PLAYING) {
            if (this.botThinking != null) {
                if (this.botThinking.isDone()) {
                    Chess.Move m = this.botThinking.getNow(null);
                    this.botThinking = null;
                    if (m != null && c.white != this.chessMeWhite) {
                        c.play(m);
                        ThePhoneMod.playClick(0.9F);
                        this.saveChess();
                    }
                }
            } else if (c.white != this.chessMeWhite) {
                Chess copy = new Chess();

                for (Chess.Move m : c.history) {
                    copy.play(m);
                }

                Chess.Level lvl = this.chessLevel;
                long minDone = System.currentTimeMillis() + 350L;
                this.botThinking = CompletableFuture.supplyAsync(() -> {
                    Chess.Move m = copy.botMove(lvl, new Random());
                    long wait = minDone - System.currentTimeMillis();
                    if (wait > 0L) {
                        try {
                            Thread.sleep(wait);
                        } catch (InterruptedException ignored) {
                        }
                    }

                    return m;
                });
            }
        }
    }

    private String chessStatus(Chess c) {
        if (this.chessMode == ChessMode.ONLINE && ChessOnline.endedBy != null) {
            return ChessOnline.endedBy;
        }

        if (this.localEnded() != null) {
            return this.localEnded();
        }

        Chess.Result r = c.result();
        boolean meW = this.chessMode == ChessMode.LOCAL || this.meWhite();
        switch (r) {
            case WHITE_MATES:
            case BLACK_MATES:
                boolean whiteWon = r == Chess.Result.WHITE_MATES;
                if (this.chessMode == ChessMode.LOCAL) {
                    return "Checkmate, " + (whiteWon ? "White" : "Black") + " wins";
                }

                return whiteWon == meW ? "Checkmate, you win!" : "Checkmate, you lost";
            case STALEMATE:
                return "Stalemate, a draw";
            case FIFTY_MOVES:
                return "Draw (50 moves without a capture)";
            case REPETITION:
                return "Draw by repetition";
            case MATERIAL:
                return "Draw, nobody can checkmate";
            default:
                String check = c.inCheck() ? "Check! " : "";

                return switch (this.chessMode) {
                    case BOT -> this.botThinking == null && c.white == this.chessMeWhite ? check + "Your move" : check + "Bot is thinking...";
                    case LOCAL -> check + (c.white ? "White" : "Black") + " to move";
                    case ONLINE -> ChessOnline.myTurn() ? check + "Your move" : check + ChessOnline.opponentName + " is thinking...";
                };
        }
    }

    private void payChess(Chess c) {
        if (this.chessMode == ChessMode.BOT && !this.chessPaid) {
            this.chessPaid = true;
            this.saveChess();
            Chess.Result r = c.result();
            boolean won = this.chessEnded == null
                && r == Chess.Result.WHITE_MATES == this.chessMeWhite
                && (r == Chess.Result.WHITE_MATES || r == Chess.Result.BLACK_MATES);
            if (won) {
                int coins = switch (this.chessLevel) {
                    case BEGINNER -> 10;
                    case EASY -> 20;
                    case MEDIUM -> 40;
                    case HARD -> 80;
                    case EXPERT -> 150;
                };
                Config.coins += coins;
                Config.coinsEarned += coins;
                Config.chessWins++;
                Config.save();
                this.toast("You won! +" + coins + " coins");
            }
        }
    }

    private void fitText(Gfx g, String text, int x, int y, int maxW, float scale, int col) {
        float sc = Math.max(0.5F, Math.min(scale, (float)maxW / Math.max(1, this.font().width(text))));
        g.textScaled(this.ellipsize(text, (int)(maxW / sc)), x, y + Math.round((scale - sc) * 4.0F), sc, col);
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        if (from == PhoneUiBase.App.CHESS_PLAY) {
            this.chessPick = this.promoFrom = -1;
        }

        if (from == PhoneUiBase.App.DIGGER) {
            Digger.save();
        }
    }

    enum ChessMode {
        BOT,
        LOCAL,
        ONLINE;
    }
}
