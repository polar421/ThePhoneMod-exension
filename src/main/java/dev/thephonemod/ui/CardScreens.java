package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.CardBattle;
import dev.thephonemod.games.Cards;
import dev.thephonemod.games.CardsOnline;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.hd.BattleView;
import dev.thephonemod.games.hd.Canvas;
import dev.thephonemod.games.hd.Stage;
import dev.thephonemod.games.hd.Troops;
import dev.thephonemod.games.hd.Ui;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

abstract class CardScreens extends RhythmScreens {
    static final int CARDS_COLOR = 0xFF2E7DA8;
    private static final String[] SKILLS = new String[]{"Easy", "Normal", "Hard"};
    private static final int[][] REWARD = new int[][]{{15, 30, 50}, {8, 8, 8}, {3, 3, 3}};
    public CardBattle battle;
    int battleSkill;
    public boolean battleOnline;
    private int rewardedMatch;
    private long resignTapAt;
    private final BattleView battleView = new BattleView();
    private Canvas battleCanvas;
    private long battleLast;
    private float battleAcc;
    private boolean battleRewarded;
    private int battleCoins;
    public List<Cards.Pull> packShown;
    private long packAt;
    private int deckSlot = -1;
    private String cardInfo;
    private final Random packRandom = new Random();

    void cardTile(Gfx g, Cards.Card c, int x, int y, int w, int h, int level, boolean dim, boolean sel) {
        this.picture(g, "card_" + c.id() + "_" + level + (sel ? "s" : ""), x - 2, y - 2, w + 4, h + 4, p -> Troops.card(p, c, 2, 2, w, h, 1.0F, sel, level));
        if (dim) {
            g.fill(x, y, x + w, y + h, 0xA0101014);
        }
    }

    void drawCards(Gfx g) {
        int top = this.header(g, "Tower Tussle", true);
        if (this.packShown != null) {
            this.drawPack(g, top);
        } else {
            String coins = String.format("%,d coins · %d wins", Config.coins, Config.gameInt("cards.wins", 0) + Config.gameInt("cards.friendWins", 0));
            this.centeredScaled(g, coins, this.sx + this.sw / 2, top + 3, 0.65F, 0xFFFFD54F);
            int y = top + 14;
            roundRect(g, this.sx + 6, y, this.sw - 12, 44, 8, 0xFF1E3A52);
            g.textScaled("§lBattle", this.sx + 12, y + 5, 0.8F, -1);
            int bw = (this.sw - 24) / 3;

            for (int i = 0; i < 3; i++) {
                int skill = i;
                this.button(
                    g, this.sx + 9 + i * (bw + 3), y + 20, bw, 16, SKILLS[i], new int[]{0xFF2E7D32, 0xFF1E5FD8, 0xFF8B1A1A}[i], -1, () -> this.startBattle(skill)
                );
            }

            int fw0 = 38;
            int fx0 = this.sx + this.sw - 11 - fw0;
            this.button(g, fx0, y + 4, fw0, 12, CardsOnline.playing() ? "Match" : "Friend", 0xFF7B4FE0, -1, () -> {
                if (CardsOnline.playing()) {
                    this.battleOnline = true;
                    this.go(PhoneUiBase.App.CARDS_PLAY);
                } else {
                    this.go(PhoneUiBase.App.CARDS_FRIENDS);
                }
            });
            if (!CardsOnline.invites.isEmpty()) {
                circle(g, fx0 + fw0 - 2, y + 4, 5, 0xFFFF3B30);
                this.centeredScaled(g, String.valueOf(Math.min(9, CardsOnline.invites.size())), fx0 + fw0 - 2, y + 1, 0.6F, -1);
            }

            y += 50;
            List<String> deck = Cards.deck();
            Map<String, Integer> copies = Cards.copies();
            g.textScaled("§lYour deck", this.sx + 8, y, 0.7F, -1);
            this.button(g, this.sx + this.sw - 46, y - 2, 40, 11, "Edit", 0xFF34303F, -1, () -> {
                this.deckSlot = -1;
                this.cardInfo = null;
                this.go(PhoneUiBase.App.CARDS_DECK);
            });
            y += 12;
            int cw = (this.sw - 12 - 9) / 4;
            int ch = cw + 8;

            for (int i = 0; i < deck.size(); i++) {
                Cards.Card c = Cards.card(deck.get(i));
                int x = this.sx + 6 + i % 4 * (cw + 3);
                int cy = y + i / 4 * (ch + 3);
                this.cardTile(g, c, x, cy, cw, ch, Cards.levelFor(copies.getOrDefault(c.id(), 0)), false, false);
            }

            y += 2 * (ch + 3) + 4;
            boolean afford = Config.coins >= 60;
            this.button(g, this.sx + 6, y, this.sw - 12, 16, "Card pack · 60 coins", afford ? 0xFFB8860B : 0xFF3A3328, afford ? -1 : 0xFF8A7A50, () -> {
                List<Cards.Pull> got = Cards.openPack(this.packRandom);
                if (got == null) {
                    this.toast("You need 60 coins (games give coins)");
                } else {
                    this.packShown = got;
                    this.packAt = System.currentTimeMillis();
                    ThePhoneMod.playMessage();
                }
            });
            this.centeredScaled(
                g, Cards.ownedCount() + " of " + Cards.ALL.size() + " cards found · copies level them up", this.sx + this.sw / 2, y + 20, 0.5F, 0xFF9A9AA4
            );
        }
    }

    private void drawPack(Gfx g, int top) {
        long since = System.currentTimeMillis() - this.packAt;
        this.centeredScaled(g, "§lYou got", this.sx + this.sw / 2, top + 6, 0.9F, -1);
        int n = this.packShown.size();
        int cw = Math.min(40, (this.sw - 16) / n - 4);
        int ch = cw + 14;
        int x0 = this.sx + (this.sw - (n * (cw + 4) - 4)) / 2;
        int y = top + 22;

        for (int i = 0; i < n; i++) {
            Cards.Pull p = this.packShown.get(i);
            int x = x0 + i * (cw + 4);
            boolean shown = since > 350L * (i + 1);
            if (!shown) {
                roundRect(g, x, y, cw, ch, 4, 0xFF5A4AA0);
                this.centeredScaled(g, "?", x + cw / 2, y + ch / 2 - 4, 1.2F, 0xFFD9C6FF);
            } else {
                this.cardTile(g, p.card(), x, y, cw, ch, p.levelAfter(), false, false);
                this.centeredScaled(g, p.card().rarity().label, x + cw / 2, y + ch + 2, 0.5F, p.card().rarity().color);
                String note = p.refund() > 0
                    ? "+" + p.refund() + " coins"
                    : (p.isNew() ? "New!" : (p.levelAfter() > p.levelBefore() ? "Level up!" : "+1 copy"));
                this.centeredScaled(g, note, x + cw / 2, y + ch + 9, 0.5F, !p.isNew() && p.levelAfter() <= p.levelBefore() ? 0xFF9A9AA4 : 0xFFFFD54F);
                this.centeredScaled(g, this.ellipsize(p.card().name(), (int)((cw + 2) / 0.45F)), x + cw / 2, y + ch + 16, 0.45F, -1);
            }
        }

        if (since > 350L * (n + 1)) {
            Cards.Pull best = this.packShown.get(0);

            for (Cards.Pull p : this.packShown) {
                if (p.card().rarity().ordinal() > best.card().rarity().ordinal()) {
                    best = p;
                }
            }

            int ty = y + ch + 28;

            for (String l : this.wrap(
                best.card().text() + (best.card().nod().isEmpty() ? "" : " (a nod to " + best.card().nod() + ")"), (int)((this.sw - 16) / 0.55F)
            )) {
                this.centeredScaled(g, l, this.sx + this.sw / 2, ty, 0.55F, 0xFFCFD8DC);
                ty += 7;
            }

            boolean again = Config.coins >= 60;
            int bw = (this.sw - 16) / 2;
            this.button(g, this.sx + 6, this.sy + this.sh - 20, bw, 13, "Done", 0xFF34303F, -1, () -> this.packShown = null);
            this.button(g, this.sx + 10 + bw, this.sy + this.sh - 20, bw, 13, "Another", again ? 0xFFB8860B : 0xFF3A3328, again ? -1 : 0xFF8A7A50, () -> {
                List<Cards.Pull> got = Cards.openPack(this.packRandom);
                if (got != null) {
                    this.packShown = got;
                    this.packAt = System.currentTimeMillis();
                    ThePhoneMod.playMessage();
                }
            });
        }
    }

    void drawCardsDeck(Gfx g) {
        int top = this.header(g, "Deck", true);
        List<String> deck = Cards.deck();
        Map<String, Integer> copies = Cards.copies();
        this.centeredScaled(
            g, this.deckSlot < 0 ? "Tap a deck card, then one to swap in" : "Now tap a card below to put in", this.sx + this.sw / 2, top + 2, 0.5F, 0xFF9A9AA4
        );
        int cw = (this.sw - 12 - 9) / 4;
        int ch = cw + 8;
        int y = top + 10;

        for (int i = 0; i < deck.size(); i++) {
            Cards.Card c = Cards.card(deck.get(i));
            int x = this.sx + 6 + i % 4 * (cw + 3);
            int cy = y + i / 4 * (ch + 3);
            this.cardTile(g, c, x, cy, cw, ch, Cards.levelFor(copies.getOrDefault(c.id(), 0)), false, this.deckSlot == i);
            int slot = i;
            this.hit(x, cy, x + cw, cy + ch, () -> {
                this.deckSlot = this.deckSlot == slot ? -1 : slot;
                this.cardInfo = c.id();
            });
        }

        y += 2 * (ch + 3) + 4;
        g.fill(this.sx + 6, y, this.sx + this.sw - 6, y + 1, 872415231);
        y += 4;
        int infoH = 30;
        int yEnd = this.sy + this.sh - infoH - 4;
        int cols = 5;
        int sw5 = (this.sw - 12 - (cols - 1) * 2) / cols;
        int sh5 = sw5 + 8;
        g.scissor(this.sx, y, this.sx + this.sw, yEnd);
        int hit0 = this.hits.size();
        int yy = y - this.scroll;
        int i = 0;

        for (Cards.Card c : Cards.ALL) {
            int have = copies.getOrDefault(c.id(), 0);
            int x = this.sx + 6 + i % cols * (sw5 + 2);
            int cy = yy + i / cols * (sh5 + 2);
            boolean inDeck = deck.contains(c.id());
            if (have > 0) {
                this.cardTile(g, c, x, cy, sw5, sh5, Cards.levelFor(have), inDeck, c.id().equals(this.cardInfo));
            } else {
                roundRect(g, x, cy, sw5, sh5, 4, 0xFF1A1A20);
                this.centeredScaled(g, "?", x + sw5 / 2, cy + sh5 / 2 - 4, 0.9F, 0xFF3A3A44);
            }

            this.hit(x, cy, x + sw5, cy + sh5, () -> {
                this.cardInfo = c.id();
                if (have > 0 && this.deckSlot >= 0) {
                    Cards.swapInto(this.deckSlot, c.id());
                    this.deckSlot = -1;
                }
            });
            i++;
        }

        g.endScissor();
        int stuff = (i + cols - 1) / cols * (sh5 + 2);
        this.scroll = Math.min(this.scroll, Math.max(0, stuff - (yEnd - y)));
        this.clipHits(hit0, y, yEnd);
        Cards.Card c = this.cardInfo == null ? null : Cards.card(this.cardInfo);
        int iy = this.sy + this.sh - infoH;
        roundRect(g, this.sx + 4, iy, this.sw - 8, infoH - 3, 5, 0xFF1C1C22);
        if (c == null) {
            this.centeredScaled(g, "Find more cards in packs from the Tower Tussle menu", this.sx + this.sw / 2, iy + 10, 0.5F, 0xFF9A9AA4);
        } else {
            int have = copies.getOrDefault(c.id(), 0);
            g.textScaled("§l" + (have > 0 ? c.name() : "???"), this.sx + 8, iy + 3, 0.6F, c.rarity().color);
            String right = have > 0
                ? "Lv" + Cards.levelFor(have) + (Cards.nextLevelAt(have) > 0 ? " · " + have + "/" + Cards.nextLevelAt(have) : " · max")
                : c.rarity().label;
            g.textScaled(right, this.sx + this.sw - 8 - this.font().width(right) * 0.5F, iy + 4, 0.5F, 0xFF9A9AA4);
            String text = have > 0 ? c.text() + (c.kind() == Cards.Kind.UNIT ? " · " + statLine(c, Cards.levelFor(have)) : "") : "Not found yet";
            int ty = iy + 11;

            for (String l : this.wrapMax(text, (int)((this.sw - 16) / 0.45F), (infoH - 8 - 11) / 6 + 1)) {
                g.textScaled(l, this.sx + 8, ty, 0.45F, 0xFFCFD8DC);
                ty += 6;
            }
        }
    }

    private static String statLine(Cards.Card c, int lvl) {
        float s = Cards.scale(lvl);
        return (c.count() > 1 ? c.count() + "x " : "")
            + Math.round(c.hp() * s)
            + " hp, "
            + Math.round(c.damage() * s)
            + " dmg"
            + (c.flying() ? ", flies" : "")
            + (c.range() >= 1.5F ? ", ranged" : "");
    }

    void drawCardsFriends(Gfx g) {
        int top = this.header(g, "Play a friend", true);
        int bottom = this.sy + this.sh - 10;
        g.scissor(this.sx, top, this.sx + this.sw, bottom);
        int hit0 = this.hits.size();
        int y = top + 5 - this.scroll;
        if (CardsOnline.started && CardsOnline.sim != null) {
            this.button(
                g,
                this.sx + 5,
                y,
                this.sw - 10,
                15,
                (CardsOnline.playing() ? "Back to the match vs " : "Last match vs ") + CardsOnline.opponentName,
                0xFF2E7DA8,
                -1,
                () -> {
                    this.battleOnline = true;
                    this.go(PhoneUiBase.App.CARDS_PLAY);
                }
            );
            y += 20;
        }

        for (String l : this.wrap(
            "Battle a friend who's online. You each bring your own deck and card levels. Wins pay 20 coins.", (int)((this.sw - 14) / 0.55F)
        )) {
            g.textScaled(l, this.sx + 7, y, 0.55F, 0xFF9A9AA4);
            y += 7;
        }

        y += 4;

        for (CardsOnline.Invite inv : List.copyOf(CardsOnline.invites)) {
            roundRect(g, this.sx + 5, y, this.sw - 10, 18, 5, 0xFF1E2A1E);
            this.fitText(g, inv.name() + " invited you", this.sx + 9, y + 5, this.sw - 54, -1);
            this.button(g, this.sx + this.sw - 40, y + 3, 32, 12, "Play", 0xFF34C759, -1, () -> {
                CardsOnline.join(inv);
                this.toast("Joining...");
            });
            y += 21;
        }

        if (CardsOnline.inRoom() && !CardsOnline.started) {
            g.textScaled(
                this.ellipsize("Waiting for " + CardsOnline.opponentName + " to join...", (int)((this.sw - 14) / 0.7F)), this.sx + 7, y + 2, 0.7F, 0xFFFFD60A
            );
            y += 12;
        }

        y = this.friendList(g, y, (id, name) -> {
            CardsOnline.invite(id, name);
            this.toast("Invited " + name);
        });
        g.endScissor();
        int content = y + this.scroll - top;
        this.scroll = Math.max(0, Math.min(this.scroll, content - (bottom - top)));
        this.clipHits(hit0, top, bottom);
    }

    public void onCardsOnlineStarted() {
        this.battleOnline = true;
        if (this.app != PhoneUiBase.App.CARDS
            && this.app != PhoneUiBase.App.CARDS_FRIENDS
            && this.app != PhoneUiBase.App.GAMES
            && this.app != PhoneUiBase.App.CARDS_PLAY) {
            this.toast("Tower Tussle with " + CardsOnline.opponentName + " has started");
        } else if (this.app != PhoneUiBase.App.CARDS_PLAY) {
            this.go(PhoneUiBase.App.CARDS_PLAY);
        }
    }

    @Override
    Bets.Round round() {
        boolean match = this.app == PhoneUiBase.App.CARDS_PLAY;
        if (!match && this.app != PhoneUiBase.App.CARDS && this.app != PhoneUiBase.App.CARDS_FRIENDS) {
            return super.round();
        }

        if (CardsOnline.started && CardsOnline.sim != null && (!match || this.battleOnline)) {
            int w = CardsOnline.winner();
            String why = CardsOnline.endedBy;
            Bets.End end = w == CardsOnline.me ? Bets.End.WON : w == 2 ? Bets.End.DRAW : w >= 0 ? Bets.End.LOST : why != null ? Bets.End.DRAW : null;
            if (why != null && (why.contains("sync") || why.contains("connection"))) {
                end = Bets.End.DRAW;
            }

            return Bets.Round.of("Tower Tussle", CardsOnline.matchNo, true, end, 0, new Bets.Offer("Beat " + CardsOnline.opponentName, 2)).withFriend();
        }

        CardBattle b = match ? this.battle : null;
        if (b == null) {
            return Bets.Round.menu("Tower Tussle", new Bets.Offer("Win the next battle. Easy x1.5, Normal x2, Hard x3, a friend x2", 0));
        }

        Bets.End end = b.winner < 0 ? null : b.winner == 0 ? Bets.End.WON : b.winner == 2 ? Bets.End.DRAW : Bets.End.LOST;
        double times = this.battleSkill == 0 ? 1.5 : this.battleSkill + 1;
        return Bets.Round.of("Tower Tussle", b, true, end, 0, new Bets.Offer("Beat the " + SKILLS[this.battleSkill].toLowerCase() + " bot", times));
    }

    void startBattle(int skill) {
        this.battleOnline = false;
        this.battleSkill = skill;
        List<String> deck = Cards.deck();
        Map<String, Integer> copies = Cards.copies();
        Map<String, Integer> levels = new HashMap<>();
        int sum = 0;

        for (String id : deck) {
            int l = Math.max(1, Cards.levelFor(copies.getOrDefault(id, 0)));
            levels.put(id, l);
            sum += l;
        }

        int avg = Math.max(1, Math.round((float)sum / deck.size()));
        long seed = System.nanoTime();
        this.battle = new CardBattle(deck, levels, CardBattle.botDeck(seed, skill), Math.min(5, avg + (skill == 2 ? 1 : 0)), skill, seed);
        this.battleLast = System.nanoTime();
        this.battleAcc = 0.0F;
        this.battleRewarded = false;
        this.battleCoins = 0;
        this.go(PhoneUiBase.App.CARDS_PLAY);
    }

    void drawCardsPlay(Gfx g) {
        boolean online = this.battleOnline;
        CardBattle b = online ? CardsOnline.sim : this.battle;
        if (b == null) {
            this.goBack();
            return;
        }

        int me = online ? CardsOnline.me : 0;
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (float)(now - this.battleLast) / 1.0E9F);
        this.battleLast = now;
        if (online) {
            CardsOnline.update();
        } else if (b.winner < 0) {
            for (this.battleAcc += dt; this.battleAcc >= 0.05F && b.winner < 0; this.battleAcc -= 0.05F) {
                b.step();
            }
        }

        BattleView v = this.battleView;
        long left = CardsOnline.startsAt - System.currentTimeMillis();
        boolean waiting = online && CardsOnline.playing() && (left > 0L || !CardsOnline.isHost() && !CardsOnline.hostStarted());
        v.waitTop = waiting ? "vs " + CardsOnline.opponentName : null;
        v.waitLow = left > 0L ? String.valueOf(left / 1000L + 1L) : "Get ready";
        v.player = this.gamePhone.skin();
        v.music = Stage.musicOn(this.gamePhone);
        this.disc(BattleView.DISC);
        BattleView.Ending end = online ? (CardsOnline.winner() >= 0 ? this.onlineOver(b, me) : null) : (b.winner >= 0 ? this.battleOver(b) : null);
        String them = online ? CardsOnline.opponentName : SKILLS[this.battleSkill] + " bot";
        float[] m = this.mouseOnScreen();
        v.hover(m == null ? -1.0F : m[0], m == null ? -1.0F : m[1]);
        this.paint(g, (canvas, t) -> {
            this.battleCanvas = canvas;
            v.draw(canvas, b, me, them, end, t);
        });
        for (String s : v.heard) {
            PlaySounds.play(s);
        }

        v.heard.clear();
        this.touch(new StageScreens.Touch() {
            @Override
            public void press(float x, float y) {
                if (v.onExit(x, y)) {
                    CardScreens.this.leaveBattle(online);
                } else if (v.onMusic(x, y)) {
                    Stage.switchMusic(CardScreens.this.gamePhone, BattleView.DISC);
                } else {
                    v.press(CardScreens.this.battleCanvas, x, y);
                }
            }

            @Override
            public void drag(float x, float y) {
                v.drag(x, y);
            }

            @Override
            public void release(float x, float y) {
                if (end != null) {
                    CardScreens.this.endingTapped(online, v.tappedEnding(CardScreens.this.battleCanvas, x, y));
                    return;
                }

                BattleView.Drop d = v.release(CardScreens.this.battleCanvas, x, y);
                if (d != null) {
                    CardScreens.this.dropCard(b, me, online, d);
                }
            }
        });
    }

    private void leaveBattle(boolean online) {
        PlaySounds.play("tap");
        if (!online || !CardsOnline.playing()) {
            this.goBack();
        } else if (System.currentTimeMillis() - this.resignTapAt < 3000L) {
            CardsOnline.resign();
        } else {
            this.resignTapAt = System.currentTimeMillis();
            this.toast("Tap again to resign");
        }
    }

    private void dropCard(CardBattle b, int me, boolean online, BattleView.Drop d) {
        if (b.winner >= 0 || d.slot() >= b.hands.get(me).size()) {
            return;
        }

        Cards.Card c = Cards.card(b.hands.get(me).get(d.slot()));
        if (c != null && b.mana[me] < c.cost()) {
            this.toast("Not enough XP yet");
        } else if (online ? c == null || !CardsOnline.play(c.id(), d.x(), d.y()) : !b.play(me, d.slot(), d.x(), d.y())) {
            this.toast(online && System.currentTimeMillis() < CardsOnline.startsAt ? "Get ready..." : "Troops go on your own side");
        } else {
            this.battleView.slot = -1;
            PlaySounds.play("place");
        }
    }

    private void endingTapped(boolean online, int which) {
        if (which == 0) {
            return;
        }

        PlaySounds.play("tap");
        if (online) {
            if (which == 1) {
                if (!opponentGone()) {
                    CardsOnline.rematch();
                }
            } else {
                CardsOnline.leave();
                this.battleOnline = false;
                this.goBack();
            }
        } else {
            this.goBack();
            if (which == 1) {
                this.startBattle(this.battleSkill);
            }
        }
    }

    private static boolean opponentGone() {
        String why = CardsOnline.endedBy;
        return why != null && (why.contains("left") || why.contains("connection") || why.contains("closed"));
    }

    private BattleView.Ending onlineOver(CardBattle b, int me) {
        int w = CardsOnline.winner();
        String why = CardsOnline.endedBy;
        boolean counts = why == null || !why.contains("sync");
        if (this.rewardedMatch != CardsOnline.matchNo) {
            this.rewardedMatch = CardsOnline.matchNo;
            this.battleCoins = !counts ? 0 : (w == me ? 20 : 5);
            if (this.battleCoins > 0) {
                Rewards.earn(this.battleCoins);
            }

            if (counts) {
                Config.setGameInt("cards.friendGames", Config.gameInt("cards.friendGames", 0) + 1);
                if (w == me) {
                    Config.setGameInt("cards.friendWins", Config.gameInt("cards.friendWins", 0) + 1);
                }
            }

            Config.save();
            PlaySounds.play(w == me ? "win" : "bad");
        }

        String title = !counts ? "No result" : (w == me ? "Victory!" : (w == 2 ? "Draw" : "Defeat"));
        String line = why != null ? why : b.flames(me) + " to " + b.flames(1 - me) + " flames";
        String again = opponentGone() ? "They left" : (CardsOnline.rematchAsked ? "Waiting..." : (CardsOnline.rematchOffered ? "Accept rematch" : "Rematch"));
        return new BattleView.Ending(title, w == me ? Ui.GOLD : -1, line, this.battleCoins, again, "Leave");
    }

    private BattleView.Ending battleOver(CardBattle b) {
        int row = b.winner == 0 ? 0 : (b.winner == 2 ? 1 : 2);
        if (!this.battleRewarded) {
            this.battleRewarded = true;
            this.battleCoins = REWARD[row][this.battleSkill];
            Rewards.earn(this.battleCoins);
            Config.setGameInt("cards.games", Config.gameInt("cards.games", 0) + 1);
            if (row == 0) {
                Config.setGameInt("cards.wins", Config.gameInt("cards.wins", 0) + 1);
            }

            Config.save();
            PlaySounds.play(row == 0 ? "win" : "bad");
        }

        String title = row == 0 ? "Victory!" : (row == 1 ? "Draw" : "Defeat");
        return new BattleView.Ending(title, row == 0 ? Ui.GOLD : -1, b.flames(0) + " to " + b.flames(1) + " flames", this.battleCoins, "Play again", "Done");
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        if (from == PhoneUiBase.App.CARDS_PLAY && !this.battleOnline && this.battle != null && this.battle.winner < 0) {
            this.battle = null;
        }

        if (from == PhoneUiBase.App.CARDS) {
            this.packShown = null;
        }
    }
}
