package dev.phonelink.autoplay;

import dev.phonelink.autoplay.mixin.PhoneUiBaseInvoker;
import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.games.Cases;
import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.ui.Gfx;

/** Adds a Buy all button to the Style Phone finishes list and the case maker finishes list. */
public final class BuyAllButton {
    private static final String FINISH_KEY = "buyall:finish";
    private static final String CASE_KEY = "buyall:case";
    private static final int WIDTH = 64;
    private static final int HEIGHT = 10;

    private BuyAllButton() {
    }

    /** Draws the button at the right side of a section heading row. */
    public static void drawHeading(Gfx g, int sx, int sw, int headingY, boolean caseFinishes, PhoneUiBaseInvoker ui) {
        String key = caseFinishes ? CASE_KEY : FINISH_KEY;
        String noun = caseFinishes ? "case finishes" : "finishes";
        int found = 0;
        int sum = 0;
        if (caseFinishes) {
            for (Cosmetics.Item i : Cosmetics.inSlot(Cosmetics.Slot.CASE)) {
                if (i.goal() == null && i.price() > 0 && !Cosmetics.owns(i)) {
                    found++;
                    sum += i.price();
                }
            }
        } else {
            for (Cases.Material m : Cases.FINISHES) {
                if (m.price() > 0 && !Cases.ownsFinish(m)) {
                    found++;
                    sum += m.price();
                }
            }
        }
        final int count = found;
        final int total = sum;
        boolean confirming = key.equals(ui.phonelinkAutoplay$confirmBuy());
        String label;
        int bg;
        int fg;
        if (count == 0) {
            label = "All owned";
            bg = 0xFF26262C;
            fg = 0xFF8A8A92;
        } else if (confirming) {
            label = "Buy? " + total;
            bg = 0xFF6E5A12;
            fg = 0xFFFFE27A;
        } else if (Config.coins >= total) {
            label = "Buy all " + total;
            bg = 0xFF2C62D8;
            fg = -1;
        } else {
            label = "Buy all " + total;
            bg = 0xFF2C2C34;
            fg = 0xFF8A8A92;
        }
        int x = sx + sw - WIDTH - 4;
        ui.phonelinkAutoplay$button(g, x, headingY, WIDTH, HEIGHT, label, bg, fg,
                () -> tap(caseFinishes, key, noun, count, total, ui));
    }

    private static void tap(boolean caseFinishes, String key, String noun, int count, int total,
                            PhoneUiBaseInvoker ui) {
        if (count == 0) {
            toast("You own all " + noun);
            return;
        }
        if (Config.coins < total) {
            toast("You need " + (total - Config.coins) + " more coins");
            return;
        }
        if (!key.equals(ui.phonelinkAutoplay$confirmBuy())) {
            ui.phonelinkAutoplay$setConfirmBuy(key);
            toast("Tap again to buy " + count + " " + noun + " for " + total + " coins");
            ThePhoneMod.playClick(1.4F);
            return;
        }
        ui.phonelinkAutoplay$setConfirmBuy(null);
        Rewards.spend(total);
        if (caseFinishes) {
            for (Cosmetics.Item i : Cosmetics.inSlot(Cosmetics.Slot.CASE)) {
                if (i.goal() == null && i.price() > 0 && !Cosmetics.owns(i)) {
                    Config.owned.add(i.id());
                }
            }
        } else {
            for (Cases.Material m : Cases.FINISHES) {
                if (m.price() > 0 && !Cases.ownsFinish(m)) {
                    Config.owned.add("finish_" + m.id());
                }
            }
        }
        Config.save();
        Rewards.onBought();
        toast("Bought " + count + " " + noun);
        ThePhoneMod.playClick(1.8F);
    }

    private static void toast(String text) {
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast(text);
        }
    }
}
