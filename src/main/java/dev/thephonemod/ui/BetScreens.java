package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.Bets;
import java.util.List;

abstract class BetScreens extends HomeScreens {
    private static final int GOLD = 0xFFFFC83D;
    private boolean betOpen;
    private int betStake = 25;
    private int betPick;

    // Fills the island while a game is up, returns false when there is nothing to show
    boolean drawBetIsland(Gfx g) {
        Bets.Round r = this.round();
        if (r == null || r.offers().isEmpty()) {
            this.betOpen = false;
            return false;
        }

        Bets.Bet b = Bets.current();
        boolean mine = b != null && b.name.equals(r.name());
        boolean riding = mine && b.riding();
        String done = Bets.result();
        String text = done != null ? done : riding ? b.stake + " " + b.offer.odds() : mine ? String.valueOf(b.stake) : "Bet";
        int ink = done != null ? (done.startsWith("-") ? 0xFFFF6B6B : 0xFF5BE37D) : riding ? 0xFF5BE37D : mine ? GOLD : -1;
        float scale = 0.7F;
        int w = Math.max(28, Math.round(this.font().width(text) * scale) + 15);
        int x = this.sx + (this.sw - w) / 2;
        int y = this.sy + 1;
        LightGfx.raw(g, () -> {
            roundRect(g, x, y, w, 10, 5, 0xFF000000);
            roundRect(g, x + 3, y + 2, 6, 6, 3, 0xFFB57A10);
            roundRect(g, x + 3, y + 2, 5, 5, 2, GOLD);
            g.textScaled(text, x + 11, y + 2.5F, scale, ink);
        });
        if (!riding && r.open()) {
            this.hit(x - 4, this.sy, x + w + 4, y + 13, () -> {
                PlaySounds.play("tap");
                this.betOpen = true;
                if (mine) {
                    this.betPick = b.pick;
                }
            });
        }

        return true;
    }

    boolean betSheetKey(int key) {
        if (!this.betOpen) {
            return false;
        }

        if (key == 41 || key == 42) {
            this.betOpen = false;
        }

        return true;
    }

    void drawBetSheet(Gfx g) {
        Bets.Round r = this.betOpen ? this.round() : null;
        if (r == null || !r.open() || Bets.current() != null && Bets.current().riding()) {
            this.betOpen = false;
            return;
        }

        List<Bets.Offer> offers = r.offers();
        this.betPick = Math.min(this.betPick, offers.size() - 1);
        Bets.Bet b = Bets.current();
        boolean mine = b != null && b.name.equals(r.name());
        int left = Math.max(this.sx, this.sx + this.sw / 2 - 90);
        int wide = Math.min(this.sw, 180);
        int rows = 0;
        for (Bets.Offer o : offers) {
            rows += this.offerTall(o, wide);
        }

        int tall = 72 + rows + (mine ? 0 : 20);
        int bottom = this.sy + this.sh;
        int y = Math.max(this.sy + 14, bottom - tall);
        this.hits.clear();
        this.hit(this.sx, this.sy, this.sx + this.sw, bottom, () -> this.betOpen = false);
        this.hit(left, y, left + wide, bottom, () -> {
        });
        g.fill(this.sx, this.sy, this.sx + this.sw, bottom, 0x90000000);
        roundRect(g, left, y, wide, bottom - y, 9, 0xFF16161B);
        g.fill(left, bottom - 9, left + wide, bottom, 0xFF16161B);
        g.textScaled("§lBet on " + r.name(), left + 8, y + 8, 0.8F, -1);
        String coins = String.format("%,d coins", Config.coins);
        g.textScaled("You have " + coins, left + 8, y + 18, 0.6F, GOLD);
        y += 29;
        if (!mine) {
            int each = (wide - 12) / Bets.STAKES.length;
            for (int i = 0; i < Bets.STAKES.length; i++) {
                int stake = Bets.STAKES[i];
                int x = left + 6 + i * each;
                boolean on = this.betStake == stake;
                boolean can = Config.coins >= stake;
                roundRect(g, x + 1, y, each - 2, 15, 5, on ? 0xFF7A5710 : 0xFF26262C);
                this.centeredScaled(g, String.valueOf(stake), x + each / 2, y + 5, 0.7F, !can ? 0xFF5E5E68 : on ? GOLD : -1);
                this.hit(x, y, x + each, y + 15, () -> this.betStake = stake);
            }

            y += 20;
        }

        for (int i = 0; i < offers.size(); i++) {
            Bets.Offer o = offers.get(i);
            int at = i;
            int h = this.offerTall(o, wide);
            boolean on = mine ? b.pick == i : this.betPick == i;
            roundRect(g, left + 7, y, wide - 14, h - 3, 5, on ? 0xFF1F3A2A : 0xFF202027);
            int ty = y + 5;
            for (String line : this.wrapMax(o.text(), this.offerWide(o, wide), 3)) {
                g.textScaled(line, left + 12, ty, 0.65F, on ? -1 : 0xFFCFCFD6);
                ty += 8;
            }

            String odds = o.odds();
            g.textScaled(odds, left + wide - 12 - this.font().width(odds) * 0.75F, y + 4, 0.75F, on ? 0xFF5BE37D : 0xFF9A9AA4);
            if (!mine) {
                this.hit(left + 7, y, left + wide - 7, y + h - 3, () -> this.betPick = at);
            }

            y += h;
        }

        Bets.Offer o = offers.get(mine ? Math.min(b.pick, offers.size() - 1) : this.betPick);
        if (mine) {
            this.centeredScaled(g, b.stake + " coins on your next game", left + wide / 2, y + 3, 0.65F, 0xFF9A9AA4);
            this.button(g, left + 7, y + 13, wide - 14, 17, "Take it back", 0xFF3A3A42, 0xFFFF6B6B, () -> {
                Bets.cancel();
                this.betOpen = false;
            });
            return;
        }

        boolean can = Config.coins >= this.betStake;
        String pays = Bets.left() == 0
            ? "The house is out of coins until tomorrow"
            : o.times() <= 0 ? "Quitting halfway loses the bet" : "Pays " + String.format("%,d", Bets.pays(this.betStake, o.times())) + ", quitting loses it";
        this.centeredScaled(g, pays, left + wide / 2, y + 3, Math.min(0.6F, (wide - 14F) / this.font().width(pays)), 0xFF9A9AA4);
        boolean ok = can && Bets.left() > 0;
        String label = can ? "Bet " + this.betStake + " coins" : "Not enough coins";
        this.button(g, left + 7, y + 13, wide - 14, 17, label, ok ? 0xFF2E9E4F : 0xFF3A3A42, ok ? -1 : 0xFF9A9AA4, () -> {
            if (ok && Bets.place(r.name(), this.betStake, this.betPick)) {
                PlaySounds.play("tap");
                this.betOpen = false;
                this.toast("Bet placed");
            }
        });
    }

    private int offerWide(Bets.Offer o, int wide) {
        return (int)((wide - (o.times() <= 0 ? 24 : 48)) / 0.65F);
    }

    private int offerTall(Bets.Offer o, int wide) {
        return 9 + 8 * this.wrapMax(o.text(), this.offerWide(o, wide), 3).size();
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        this.betOpen = false;
    }
}
