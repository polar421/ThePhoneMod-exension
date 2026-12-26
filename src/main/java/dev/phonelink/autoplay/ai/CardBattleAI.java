package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.CardBattle;
import dev.thephonemod.games.Cards;

import java.util.List;

public final class CardBattleAI {
    private static final float HALF_LINE = 8.25F;
    private static final float SUPPORT_Y = 9.4F;

    /** A chosen card and its field position in real board coordinates. */
    public record Choice(String card, float x, float y) {
    }

    private CardBattleAI() {
    }

    /** Local bot-battle step: plays as side 0. */
    public static boolean step(CardBattle b) {
        Choice ch = choose(b, 0);
        if (ch == null) {
            return false;
        }
        return b.playCard(0, ch.card(), ch.x(), ch.y());
    }

    /**
     * Picks the next card and deployment position for either side.
     * The logic works in a "my side is at the bottom" view and mirrors the field for side 1.
     */
    public static Choice choose(CardBattle b, int me) {
        if (b == null || b.winner >= 0 || (me != 0 && me != 1)) {
            return null;
        }
        int them = 1 - me;
        List<String> hand = b.hands.get(me);
        float mana = b.mana[me];

        // 1. Defend our half: enemy units that crossed (or are about to cross) the river.
        CardBattle.Unit threat = null;
        float threatHp = 0.0F;
        for (CardBattle.Unit u : b.units) {
            if (u.side == them) {
                float uy = py(u.y, me);
                if (uy > 7.2F) {
                    float score = u.hp + (uy > 9.5F ? 400.0F : 0.0F);
                    if (score > threatHp) {
                        threatHp = score;
                        threat = u;
                    }
                }
            }
        }
        if (threat != null) {
            Choice spell = trySpell(b, hand, mana, me, true);
            if (spell != null) {
                return spell;
            }
            int slot = bestDefender(hand, mana, threat);
            if (slot >= 0) {
                float tx = clamp(px(threat.x, me), 0.6F, 8.4F);
                float baseY = clamp(py(threat.y, me) - 0.6F, HALF_LINE, 11.5F);
                for (int i = 0; i < 4; i++) {
                    float y = baseY + i * 0.55F;
                    float x = clamp(tx + (i % 2 == 0 ? 0.0F : 0.6F), 0.6F, 8.4F);
                    if (!occupied(b, me, x, y) && canDeploy(b, me, hand.get(slot), x, y)) {
                        return choice(hand.get(slot), x, y, me);
                    }
                }
            }
            return null;
        }

        // 2. Enemy lane tower is down: rush the core from the opened lane.
        int openLane = openLane(b, me);
        if (openLane >= 0) {
            Choice spell = trySpell(b, hand, mana, me, false);
            if (spell != null) {
                return spell;
            }
            float needRush = b.time > 90.0F ? 5.5F : 7.0F;
            if (mana >= needRush) {
                int slot = bestAttacker(hand, mana, false);
                if (slot >= 0) {
                    Cards.Card c = Cards.card(hand.get(slot));
                    float baseX = openLane == 0 ? 4.0F : 5.0F;
                    for (int i = 0; i < 4; i++) {
                        float x = clamp(baseX + (i % 2 == 0 ? 0.0F : (openLane == 0 ? -0.5F : 0.5F)), 0.4F, 8.6F);
                        float y = 4.7F + (i / 2) * 0.6F;
                        if (!occupied(b, me, x, y) && canDeploy(b, me, c, x, y)) {
                            return choice(hand.get(slot), x, y, me);
                        }
                    }
                }
            }
        }

        // 3. Support an existing push on the enemy half.
        CardBattle.Unit lead = null;
        for (CardBattle.Unit u : b.units) {
            if (u.side == me) {
                float uy = py(u.y, me);
                if (uy < 8.0F && (lead == null || uy < py(lead.y, me))) {
                    lead = u;
                }
            }
        }
        if (lead != null) {
            Choice spell = trySpell(b, hand, mana, me, false);
            if (spell != null) {
                return spell;
            }
            int slot = bestAttacker(hand, mana, true);
            if (slot >= 0) {
                float leadX = px(lead.x, me);
                float leadY = py(lead.y, me);
                int lane = leadX < 4.5F ? 0 : 1;
                float minY = openLane == lane ? 4.6F : HALF_LINE;
                float baseY = clamp(leadY + 1.1F, minY, SUPPORT_Y);
                float x = clamp(leadX + (b.units.size() % 2 == 0 ? 0.25F : -0.25F), 0.6F, 8.4F);
                for (int i = 0; i < 3; i++) {
                    float y = baseY + i * 0.5F;
                    if (!occupied(b, me, x, y) && canDeploy(b, me, Cards.card(hand.get(slot)), x, y)) {
                        return choice(hand.get(slot), x, y, me);
                    }
                }
            }
            return null;
        }

        // 4. Start a new push, but save mana first (so the opponent cannot answer card for card).
        boolean lateGame = b.time > 100.0F;
        float need = lateGame ? 7.0F : 8.6F;
        if (mana >= need) {
            boolean lane = targetLane(b, me);
            float laneX = lane ? 7.0F : 2.0F;
            int slot = bestAttacker(hand, mana, false);
            if (slot < 0) {
                return null;
            }
            Cards.Card c = Cards.card(hand.get(slot));
            if (c == null) {
                return null;
            }
            float y = c.hp() >= 500 ? HALF_LINE : HALF_LINE + 0.4F;
            for (int i = 0; i < 3; i++) {
                float x = clamp(laneX + (i - 1) * 0.4F, 0.6F, 8.4F);
                if (!occupied(b, me, x, y) && canDeploy(b, me, c, x, y)) {
                    return choice(hand.get(slot), x, y, me);
                }
            }
        }
        return null;
    }

    /** Returns the lane (0 left, 1 right) whose enemy tower is down, or -1. */
    private static int openLane(CardBattle b, int me) {
        int them = 1 - me;
        boolean leftAlive = false;
        boolean rightAlive = false;
        for (CardBattle.Tower t : b.towers) {
            if (t.side == them && !t.core) {
                if (t.alive()) {
                    if (px(t.x, me) < 4.5F) {
                        leftAlive = true;
                    } else {
                        rightAlive = true;
                    }
                }
            }
        }
        if (!leftAlive) {
            return 0;
        }
        if (!rightAlive) {
            return 1;
        }
        return -1;
    }

    private static boolean targetLane(CardBattle b, int me) {
        // false = left lane, true = right lane
        int them = 1 - me;
        float left = Float.MAX_VALUE;
        float right = Float.MAX_VALUE;
        for (CardBattle.Tower t : b.towers) {
            if (t.side == them && !t.core && t.alive()) {
                if (px(t.x, me) < 4.5F) {
                    left = Math.min(left, t.hp);
                } else {
                    right = Math.min(right, t.hp);
                }
            }
        }
        if (left == Float.MAX_VALUE && right == Float.MAX_VALUE) {
            return false;
        }
        return right < left;
    }

    private static int bestDefender(List<String> hand, float mana, CardBattle.Unit threat) {
        int best = -1;
        double bestScore = 0.0;
        for (int i = 0; i < hand.size(); i++) {
            Cards.Card c = Cards.card(hand.get(i));
            if (c == null || c.cost() > mana || c.kind() != Cards.Kind.UNIT || c.hp() >= 900 && c.count() == 0) {
                continue;
            }
            if (c.hp() >= 9000) {
                continue;
            }
            if (c.targets() == Cards.Targets.BUILDINGS) {
                continue;
            }
            if (threat.flying() && c.targets() == Cards.Targets.GROUND) {
                continue;
            }
            double dps = c.damage() * c.count() / Math.max(0.1F, c.hitEvery());
            double ehp = c.hp() * c.count();
            double score = (dps * 2.2 + ehp) / Math.max(1, c.cost());
            if (c.range() >= 2.0F) {
                score *= 1.1;
            }
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private static int bestAttacker(List<String> hand, float mana, boolean support) {
        int best = -1;
        double bestScore = 0.0;
        for (int i = 0; i < hand.size(); i++) {
            Cards.Card c = Cards.card(hand.get(i));
            if (c == null || c.cost() > mana || c.kind() != Cards.Kind.UNIT) {
                continue;
            }
            double dps = c.damage() * c.count() / Math.max(0.1F, c.hitEvery());
            double ehp = c.hp() * c.count();
            double score;
            if (support) {
                score = (dps * (c.range() >= 2.0F ? 3.0 : 1.4) + ehp * 0.5) / Math.max(1, c.cost());
            } else {
                boolean buildingKiller = c.targets() == Cards.Targets.BUILDINGS;
                score = (ehp * (buildingKiller ? 1.4 : 1.0) + dps * (buildingKiller ? 3.0 : 2.0)) / Math.max(1, c.cost());
                if (c.count() > 2) {
                    score *= 0.9;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private static Choice trySpell(CardBattle b, List<String> hand, float mana, int me, boolean defensive) {
        int them = 1 - me;
        Choice best = null;
        double bestScore = 0.0;
        for (int i = 0; i < hand.size(); i++) {
            Cards.Card c = Cards.card(hand.get(i));
            if (c == null || c.cost() > mana || c.kind() != Cards.Kind.SPELL) {
                continue;
            }
            float r = c.radius() * 0.85F;
            if (c.damage() < 0.0F) {
                // Heal spell: use on our own damaged units.
                for (CardBattle.Unit u : b.units) {
                    if (u.side != me || u.hp >= u.maxHp - 1.0F) {
                        continue;
                    }
                    double sum = 0.0;
                    for (CardBattle.Unit v : b.units) {
                        if (v.side == me && dist2(u.x, u.y, v.x, v.y) <= r * r) {
                            sum += v.maxHp - v.hp;
                        }
                    }
                    double score = Math.min(sum, -c.damage() * 1.5) * (defensive ? 1.0 : 0.6);
                    if (score > bestScore) {
                        float x = px(u.x, me);
                        float y = py(u.y, me);
                        if (canDeploy(b, me, c, x, y)) {
                            bestScore = score;
                            best = choice(hand.get(i), x, y, me);
                        }
                    }
                }
                continue;
            }
            // Damage spell: find the best enemy cluster.
            for (CardBattle.Unit u : b.units) {
                if (u.side != them) {
                    continue;
                }
                double sum = 0.0;
                for (CardBattle.Unit v : b.units) {
                    if (v.side == them && dist2(u.x, u.y, v.x, v.y) <= r * r) {
                        sum += Math.min(v.hp, c.damage());
                    }
                }
                for (CardBattle.Tower t : b.towers) {
                    if (t.side == them && t.alive() && dist2(u.x, u.y, t.x, t.y) <= (c.radius() + 0.4F) * (c.radius() + 0.4F)) {
                        sum += Math.min(t.hp, c.damage() * 0.35);
                        if (t.hp <= c.damage() * 0.35 + 5.0F) {
                            sum += 500.0;
                        }
                    }
                }
                if (defensive && py(u.y, me) < 7.5F) {
                    sum *= 0.6;
                }
                if (c.stun() > 0.0F) {
                    sum *= 1.15;
                }
                if (sum > bestScore) {
                    float x = px(u.x, me);
                    float y = py(u.y, me);
                    if (canDeploy(b, me, c, x, y)) {
                        bestScore = sum;
                        best = choice(hand.get(i), x, y, me);
                    }
                }
            }
            // No units: hit the weakest alive enemy tower if the spell can finish it or late game chip.
            if (best == null || !defensive) {
                CardBattle.Tower weak = null;
                for (CardBattle.Tower t : b.towers) {
                    if (t.side == them && t.alive() && (weak == null || t.hp < weak.hp)) {
                        weak = t;
                    }
                }
                if (weak != null) {
                    double dmgToTower = c.damage() * 0.35;
                    double score = 0.0;
                    if (weak.hp <= dmgToTower + 5.0F) {
                        score = 900.0;
                    } else if (!defensive && b.units.stream().noneMatch(x -> x.side == me && py(x.y, me) < 8.0F) && mana >= c.cost() + 4.0F) {
                        score = dmgToTower * 0.4;
                    }
                    if (score > bestScore) {
                        float x = px(weak.x, me);
                        float y = py(weak.y, me);
                        if (canDeploy(b, me, c, x, y)) {
                            bestScore = score;
                            best = choice(hand.get(i), x, y, me);
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Mirrors x for side 1 so the logic always sees "my side at the bottom". */
    private static float px(float x, int me) {
        return me == 0 ? x : CardBattle.W - x;
    }

    private static float py(float y, int me) {
        return me == 0 ? y : CardBattle.H - y;
    }

    private static boolean canDeploy(CardBattle b, int me, Cards.Card c, float viewX, float viewY) {
        return b.canDeploy(me, c, px(viewX, me), py(viewY, me));
    }

    private static boolean canDeploy(CardBattle b, int me, String cardId, float viewX, float viewY) {
        Cards.Card c = Cards.card(cardId);
        return c != null && canDeploy(b, me, c, viewX, viewY);
    }

    private static Choice choice(String cardId, float viewX, float viewY, int me) {
        return new Choice(cardId, px(viewX, me), py(viewY, me));
    }

    private static boolean occupied(CardBattle b, int me, float viewX, float viewY) {
        for (CardBattle.Unit u : b.units) {
            if (u.side == me && Math.abs(px(u.x, me) - viewX) < 0.45F && Math.abs(py(u.y, me) - viewY) < 0.45F) {
                return true;
            }
        }
        for (CardBattle.Tower t : b.towers) {
            if (Math.abs(px(t.x, me) - viewX) < 1.2F && Math.abs(py(t.y, me) - viewY) < 1.2F) {
                return true;
            }
        }
        return false;
    }

    private static float dist2(float ax, float ay, float bx, float by) {
        float dx = ax - bx;
        float dy = ay - by;
        return dx * dx + dy * dy;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
