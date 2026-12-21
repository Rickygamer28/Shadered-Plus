package com.example.skyblocks.client.arcade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * ROYAL RUSH: poker hands against rising targets. Each table you get a few plays and a few discards: pick up to five
 * cards from your hand and play them - the poker hand they make gives chips and a multiplier, every card that counts adds
 * its chips, and your charms add more (or multiply it). Chips x mult must reach the table's target before your plays run
 * out. Win a table, get coins; spend them at the shop on charms (up to five) and almanacs (a hand made stronger). Three
 * tables a round - the third a boss with a rule of its own - five rounds to win.
 */
public class RoyalRush extends ArcadeGame {
    // ================================================================ the rules

    private static final String[] HANDS = {"HIGH CARD", "PAIR", "TWO PAIR", "THREE OF A KIND", "STRAIGHT", "FLUSH", "FULL HOUSE",
            "FOUR OF A KIND", "STRAIGHT FLUSH"};
    private static final int[][] HAND_BASE = {{5, 1}, {10, 2}, {20, 2}, {30, 3}, {30, 4}, {35, 4}, {40, 4}, {60, 7}, {100, 8}};
    private static final int[][] HAND_GROW = {{10, 1}, {15, 1}, {20, 1}, {20, 2}, {30, 3}, {15, 2}, {25, 2}, {30, 3}, {40, 4}};
    private static final int ROUNDS = 5;
    private static final int[] TARGET = {300, 800, 2000, 5000, 11000};
    private static final float[] TABLE_X = {1.0F, 1.5F, 2.0F};
    private static final String[] TABLE_NAME = {"TABLE 1", "TABLE 2", "BOSS"};

    private static final String[] BOSSES = {"THE HUSH", "THE PIN", "THE WALL", "THE DRAIN", "THE MIST", "THE PINCH", "THE TAX", "THE FLOOR"};
    private static final String[] BOSS_RULE = {"HEARTS DON'T SCORE", "ONE PLAY ONLY", "HALF AS HIGH AGAIN", "NO DISCARDS", "FACES COME FACE DOWN",
            "TWO CARDS FEWER IN HAND", "DISCARDS COST 1 COIN EACH", "PLAY EXACTLY FIVE CARDS"};

    /** The charms: name, what it does, price. */
    private static final String[] CHARM = {"RED THREAD", "BLACK CAT", "GOLD LEAF", "FOUR LEAVES", "LANTERN", "WHETSTONE", "TWIN MASKS", "TRIDENT",
            "LADDER", "PEACOCK", "CROWN", "HOURGLASS", "MINER", "SNOWBALL", "PIGGY BANK", "ODD ONE", "EVENTIDE", "HIGH ROLLER",
            "FACE PAINT", "ECHO", "SMALL WONDER", "DEEP POCKETS", "SPARE HAND", "RECYCLER", "PRISM", "LOADED DIE"};
    private static final String[] CHARM_DESC = {"+3 MULT FOR EACH HEART", "+3 MULT FOR EACH SPADE", "+3 MULT FOR EACH DIAMOND",
            "+3 MULT FOR EACH CLUB", "+4 MULT", "+40 CHIPS", "+8 MULT WITH A PAIR", "+12 MULT WITH THREE ALIKE", "+90 CHIPS WITH A STRAIGHT",
            "+70 CHIPS WITH A FLUSH", "X1.5 MULT IF A FACE SCORES", "+2 MULT PER DISCARD LEFT", "+2 CHIPS PER CARD IN DECK",
            "+1 MULT EACH PLAY (KEEPS IT)", "+3 COINS AFTER EACH TABLE", "+4 MULT FOR EACH ODD CARD", "+12 CHIPS FOR EACH EVEN CARD",
            "ACES: +20 CHIPS AND +4 MULT", "FACES: +5 MULT EACH", "THE FIRST CARD SCORES TWICE", "X2 MULT WITH 3 CARDS OR FEWER",
            "+1 CARD IN HAND", "+1 PLAY EACH TABLE", "+1 DISCARD EACH TABLE", "X2 MULT WITH A FLUSH", "1 IN 3: X2.5 MULT"};
    private static final int[] PRICE = {5, 5, 5, 5, 3, 4, 4, 5, 5, 5, 7, 5, 5, 6, 5, 6, 5, 6, 6, 7, 6, 7, 8, 5, 7, 6};
    private static final int MAX_CHARMS = 5;

    // ================================================================ the state

    private record Card(int rank, int suit) {} // rank 2..14 (ace), suit 0 spades 1 hearts 2 clubs 3 diamonds

    private enum Phase { INTRO, PLAY, SCORING, CASHOUT, SHOP, OVER }

    private Phase phase;
    private int round, table, boss, coins, handLevel[] = new int[9], timesPlayed[] = new int[9];
    private long tableTarget, tableScore, shownScore;
    private int plays, discards, handSize;
    private final List<Card> deck = new ArrayList<>(), hand = new ArrayList<>();
    private final boolean[] chosen = new boolean[12];
    private int cursor;
    private boolean sortBySuit;
    private final List<Integer> charms = new ArrayList<>();
    private int snowball;
    private final java.util.Set<Card> faceDown = new java.util.HashSet<>();
    private final List<Integer> bossOrder = new ArrayList<>();
    private float phaseTime, clock, totalPop;
    private boolean frozen;
    private final java.util.Map<Card, Float> dealtAt = new java.util.HashMap<>(); // (when each came into the hand: it slides up)
    private String note = "";
    private float noteTime;

    // the scoring, step by step
    private final List<Card> played = new ArrayList<>();
    private final boolean[] counts = new boolean[5];
    private int playedHand;
    private final List<Step> steps = new ArrayList<>();
    private int step;
    private float stepTime, stepLen;
    private long chips, mult100; // (mult in hundredths: x1.5 stays exact)
    private long handTotal;

    /** One beat of the scoring: who (a played card, or a charm), what it adds. */
    private record Step(int card, int charm, int chips, int multAdd, int multTimes100, String text, int colour) {}

    // the shop
    private final int[] shopCharm = new int[2];
    private final int[] shopBook = new int[2];
    private final boolean[] sold = new boolean[4];
    private int rerollCost, shopCursor, shopRow;
    private int[] cash; // the cash-out lines: table, plays left, interest, piggy

    @Override
    public String name() {
        return "ROYAL RUSH";
    }

    @Override
    public String[] help() {
        return new String[] {"MAKE POKER HANDS, BEAT THE TARGET", "SPACE: PICK  ENTER: PLAY  X: DISCARD"};
    }

    @Override
    public String music() {
        return phase == Phase.SHOP || phase == Phase.CASHOUT ? "music_royal_shop" : "music_royal";
    }

    @Override
    public int rate() {
        return 60;
    }

    @Override
    public void start() {
        frozen = false;
        round = 0;
        table = 0;
        coins = 4;
        java.util.Arrays.fill(handLevel, 1);
        java.util.Arrays.fill(timesPlayed, 0);
        charms.clear();
        snowball = 0;
        score = 0;
        over = won = false;
        bossOrder.clear();
        for (int i = 0; i < BOSSES.length; i++) bossOrder.add(i);
        Collections.shuffle(bossOrder, new java.util.Random(random.nextLong()));
        // (the first boss a gentle one: the hush, the mist, the tax or the floor)
        while (bossOrder.get(0) != 0 && bossOrder.get(0) != 4 && bossOrder.get(0) != 6 && bossOrder.get(0) != 7) Collections.rotate(bossOrder, 1);
        newTable();
    }

    private boolean bossIs(int b) {
        return table == 2 && boss == b;
    }

    private void newTable() {
        boss = table == 2 ? bossOrder.get(round % bossOrder.size()) : -1;
        tableTarget = Math.round(TARGET[round] * TABLE_X[table] * (bossIs(2) ? 1.5F : 1) * (bossIs(1) ? 0.6F : 1));
        tableScore = shownScore = 0;
        plays = bossIs(1) ? 1 : 4 + (has(22) ? 1 : 0);
        discards = bossIs(3) ? 0 : 3 + (has(23) ? 1 : 0);
        handSize = 8 + (has(21) ? 1 : 0) - (bossIs(5) ? 2 : 0);
        deck.clear();
        for (int s = 0; s < 4; s++) for (int r = 2; r <= 14; r++) deck.add(new Card(r, s));
        Collections.shuffle(deck, new java.util.Random(random.nextLong()));
        hand.clear();
        faceDown.clear();
        dealtAt.clear();
        fx.clear();
        java.util.Arrays.fill(chosen, false);
        cursor = 0;
        phase = Phase.INTRO;
        phaseTime = 0;
        sfx(Sfx.SHUFFLE);
    }

    private void deal() {
        while (hand.size() < handSize && !deck.isEmpty()) {
            Card c = deck.remove(deck.size() - 1);
            if (bossIs(4) && c.rank() >= 11 && c.rank() <= 13) faceDown.add(c);
            dealtAt.put(c, clock + 0.05F * (hand.size() % 8));
            hand.add(c);
        }
        sortHand();
        cursor = Math.min(cursor, Math.max(0, hand.size() - 1));
    }

    private void sortHand() {
        List<Card> picked = new ArrayList<>();
        for (int i = 0; i < hand.size(); i++) if (chosen[i]) picked.add(hand.get(i));
        hand.sort(sortBySuit ? (a, b) -> a.suit() != b.suit() ? a.suit() - b.suit() : b.rank() - a.rank()
                : (a, b) -> a.rank() != b.rank() ? b.rank() - a.rank() : a.suit() - b.suit());
        java.util.Arrays.fill(chosen, false);
        for (int i = 0; i < hand.size(); i++) chosen[i] = picked.contains(hand.get(i));
    }

    private boolean has(int charm) {
        return charms.contains(charm);
    }

    private int chosenCount() {
        int n = 0;
        for (int i = 0; i < hand.size(); i++) if (chosen[i]) n++;
        return n;
    }

    private List<Card> chosenCards() {
        List<Card> out = new ArrayList<>();
        for (int i = 0; i < hand.size(); i++) if (chosen[i]) out.add(hand.get(i));
        return out;
    }

    // ================================================================ poker

    /** The best hand these cards make, and which of them count (true at their index). */
    private static int evaluate(List<Card> cards, boolean[] counts) {
        int n = cards.size();
        java.util.Arrays.fill(counts, false);
        if (n == 0) return 0;
        int[] byRank = new int[15];
        for (Card c : cards) byRank[c.rank()]++;
        boolean flush = n == 5;
        for (Card c : cards) if (c.suit() != cards.get(0).suit()) flush = false;
        boolean straight = false;
        if (n == 5) {
            int[] r = cards.stream().mapToInt(Card::rank).sorted().toArray();
            boolean distinct = true;
            for (int i = 1; i < 5; i++) if (r[i] == r[i - 1]) distinct = false;
            straight = distinct && (r[4] - r[0] == 4 || (r[4] == 14 && r[0] == 2 && r[3] == 5)); // (the wheel: A-2-3-4-5)
        }
        int fours = 0, threes = 0, pairs = 0;
        for (int r = 2; r <= 14; r++) {
            if (byRank[r] == 4) fours++;
            else if (byRank[r] == 3) threes++;
            else if (byRank[r] == 2) pairs++;
        }
        int hand;
        if (straight && flush) hand = 8;
        else if (fours > 0) hand = 7;
        else if (threes > 0 && pairs > 0) hand = 6;
        else if (flush) hand = 5;
        else if (straight) hand = 4;
        else if (threes > 0) hand = 3;
        else if (pairs >= 2) hand = 2;
        else if (pairs == 1) hand = 1;
        else hand = 0;
        if (hand == 8 || hand == 6 || hand == 5 || hand == 4) {
            java.util.Arrays.fill(counts, 0, n, true);
        } else if (hand == 0) {
            int best = 0;
            for (int i = 1; i < n; i++) if (cards.get(i).rank() > cards.get(best).rank()) best = i;
            counts[best] = true;
        } else {
            int need = hand == 7 ? 4 : hand == 3 ? 3 : 2;
            for (int i = 0; i < n; i++) counts[i] = byRank[cards.get(i).rank()] == need || (hand == 2 && byRank[cards.get(i).rank()] == 2);
        }
        return hand;
    }

    private static int cardChips(Card c) {
        return c.rank() == 14 ? 11 : Math.min(10, c.rank());
    }

    private static boolean face(Card c) {
        return c.rank() >= 11 && c.rank() <= 13;
    }

    private int baseChips(int h) {
        return HAND_BASE[h][0] + HAND_GROW[h][0] * (handLevel[h] - 1);
    }

    private int baseMult(int h) {
        return HAND_BASE[h][1] + HAND_GROW[h][1] * (handLevel[h] - 1);
    }

    // ================================================================ playing a hand

    private void play() {
        int n = chosenCount();
        if (n == 0 || plays <= 0 || phase != Phase.PLAY) return;
        if (bossIs(7) && n != Math.min(5, hand.size())) {
            note("THE FLOOR: PLAY EXACTLY FIVE");
            sfx(Sfx.LOSE, 1.4F, 0.4F);
            return;
        }
        played.clear();
        played.addAll(chosenCards());
        for (Card c : played) faceDown.remove(c);
        List<Card> keep = new ArrayList<>();
        for (int i = 0; i < hand.size(); i++) if (!chosen[i]) keep.add(hand.get(i));
        hand.clear();
        hand.addAll(keep);
        java.util.Arrays.fill(chosen, false);
        plays--;
        playedHand = evaluate(played, counts);
        timesPlayed[playedHand]++;
        steps.clear();
        steps.addAll(stepsFor(played, counts, playedHand, true));
        phase = Phase.SCORING;
        step = -1;
        stepTime = 0;
        stepLen = 0.5F;
        chips = baseChips(playedHand);
        mult100 = baseMult(playedHand) * 100L;
        sfx(Sfx.CARD, 0.9F);
    }

    /** The beats of scoring these cards. Live: as it's really played (the snowball grows, the die is rolled). */
    private List<Step> stepsFor(List<Card> played, boolean[] counts, int playedHand, boolean live) {
        List<Step> steps = new ArrayList<>();
        // the cards that count, left to right (the first twice with an echo)
        boolean first = true;
        for (int i = 0; i < played.size(); i++) {
            if (!counts[i]) continue;
            Card c = played.get(i);
            int times = first && has(19) ? 2 : 1;
            first = false;
            for (int t = 0; t < times; t++) {
                if (bossIs(0) && c.suit() == 1) {
                    steps.add(new Step(i, -1, 0, 0, 0, "HUSHED", 0xFF8A8A9A));
                    continue;
                }
                steps.add(new Step(i, -1, cardChips(c), 0, 0, "+" + cardChips(c), 0xFF4AC8FF));
                // charms that answer each card
                for (int k = 0; k < charms.size(); k++) {
                    int ch = charms.get(k);
                    if (ch <= 3 && c.suit() == new int[] {1, 0, 3, 2}[ch]) steps.add(new Step(i, k, 0, 3, 0, "+3 MULT", 0xFFFF5A4A));
                    if (ch == 15 && c.rank() % 2 == 1 && c.rank() != 11 && c.rank() != 13) steps.add(new Step(i, k, 0, 4, 0, "+4 MULT", 0xFFFF5A4A));
                    if (ch == 15 && c.rank() == 14) steps.add(new Step(i, k, 0, 4, 0, "+4 MULT", 0xFFFF5A4A)); // (an ace counts as one: odd)
                    if (ch == 16 && c.rank() <= 10 && c.rank() % 2 == 0) steps.add(new Step(i, k, 12, 0, 0, "+12", 0xFF4AC8FF));
                    if (ch == 17 && c.rank() == 14) steps.add(new Step(i, k, 20, 4, 0, "+20 +4 MULT", 0xFFFFD84A));
                    if (ch == 18 && face(c)) steps.add(new Step(i, k, 0, 5, 0, "+5 MULT", 0xFFFF5A4A));
                }
            }
        }
        // then the charms on their own, left to right
        boolean faceScored = false;
        for (int i = 0; i < played.size(); i++) if (counts[i] && face(played.get(i)) && !(bossIs(0) && played.get(i).suit() == 1)) faceScored = true;
        boolean hasPair = playedHand == 1 || playedHand == 2 || playedHand == 6 || playedHand == 3 || playedHand == 7;
        boolean hasThree = playedHand == 3 || playedHand == 6 || playedHand == 7;
        boolean straight = playedHand == 4 || playedHand == 8, flush = playedHand == 5 || playedHand == 8;
        for (int k = 0; k < charms.size(); k++) {
            int ch = charms.get(k);
            switch (ch) {
                case 4 -> steps.add(new Step(-1, k, 0, 4, 0, "+4 MULT", 0xFFFF5A4A));
                case 5 -> steps.add(new Step(-1, k, 40, 0, 0, "+40", 0xFF4AC8FF));
                case 6 -> { if (hasPair) steps.add(new Step(-1, k, 0, 8, 0, "+8 MULT", 0xFFFF5A4A)); }
                case 7 -> { if (hasThree) steps.add(new Step(-1, k, 0, 12, 0, "+12 MULT", 0xFFFF5A4A)); }
                case 8 -> { if (straight) steps.add(new Step(-1, k, 90, 0, 0, "+90", 0xFF4AC8FF)); }
                case 9 -> { if (flush) steps.add(new Step(-1, k, 70, 0, 0, "+70", 0xFF4AC8FF)); }
                case 10 -> { if (faceScored) steps.add(new Step(-1, k, 0, 0, 150, "X1.5 MULT", 0xFFFF8A2A)); }
                case 11 -> { if (discards > 0) steps.add(new Step(-1, k, 0, 2 * discards, 0, "+" + 2 * discards + " MULT", 0xFFFF5A4A)); }
                case 12 -> { if (!deck.isEmpty()) steps.add(new Step(-1, k, 2 * deck.size(), 0, 0, "+" + 2 * deck.size(), 0xFF4AC8FF)); }
                case 13 -> {
                    int sb = snowball + 1;
                    if (live) snowball = sb;
                    steps.add(new Step(-1, k, 0, sb, 0, "+" + sb + " MULT", 0xFFFF5A4A));
                }
                case 20 -> { if (played.size() <= 3) steps.add(new Step(-1, k, 0, 0, 200, "X2 MULT", 0xFFFF8A2A)); }
                case 24 -> { if (flush) steps.add(new Step(-1, k, 0, 0, 200, "X2 MULT", 0xFFFF8A2A)); }
                case 25 -> {
                    if (live && random.nextInt(3) == 0) steps.add(new Step(-1, k, 0, 0, 250, "X2.5 MULT", 0xFFFF8A2A));
                    else if (live) steps.add(new Step(-1, k, 0, 0, 0, "NOTHING", 0xFF6A6A78));
                }
                default -> {
                }
            }
        }
        return steps;
    }

    /** What these cards would score (the die not counted on). */
    private long estimate(List<Card> cards) {
        boolean[] c = new boolean[5];
        int h = evaluate(cards, c);
        long ch = baseChips(h), m = baseMult(h) * 100L;
        for (Step s : stepsFor(cards, c, h, false)) {
            ch += s.chips();
            m += s.multAdd() * 100L;
            if (s.multTimes100() > 0) m = m * s.multTimes100() / 100;
        }
        return ch * m / 100;
    }

    // ---- the autopilot (the render test; and checking it can be won)

    /** (the render test: so many moves made by the autopilot; then, if asked, a hand played and caught mid-count) */
    public void testRun(int moves, boolean scoring, boolean shop) {
        for (int m = 0; m < moves && !over; m++) {
            autoStep();
            for (int t = 0; t < 900 && phase == Phase.SCORING; t++) tick();
        }
        if (shop) {
            for (int m = 0; m < 200 && phase != Phase.SHOP && !over; m++) {
                autoStep();
                for (int t = 0; t < 900 && phase == Phase.SCORING; t++) tick();
            }
            frozen = true;
            return;
        }
        if (scoring && phase == Phase.PLAY) {
            autoStep();
            for (int t = 0; t < 70 && phase == Phase.SCORING; t++) tick();
            frozen = true; // (held there for the picture)
        }
    }

    /** One sensible move for wherever it is: the best hand it can find, discards when it's weak, the shop sensibly. */
    public void autoStep() {
        switch (phase) {
            case INTRO -> beginTable();
            case PLAY -> {
                int n = hand.size();
                long best = -1;
                int bestMask = 0;
                for (int mask = 1; mask < (1 << n); mask++) {
                    int bits = Integer.bitCount(mask);
                    if (bits > 5 || (bossIs(7) && bits != Math.min(5, n))) continue;
                    List<Card> cs = new ArrayList<>();
                    for (int i = 0; i < n; i++) if ((mask >> i & 1) != 0) cs.add(hand.get(i));
                    long v = estimate(cs);
                    if (bossIs(0)) { // (hearts don't count: roughly)
                        for (Card c : cs) if (c.suit() == 1) v = v * 3 / 4;
                    }
                    if (v > best) {
                        best = v;
                        bestMask = mask;
                    }
                }
                long need = tableTarget - tableScore;
                java.util.Arrays.fill(chosen, false);
                if (best * plays < need && discards > 0 && !(bossIs(6) && coins <= 0)) { // too weak: throw away what isn't helping (up to five)
                    int thrown = 0;
                    for (int i = n - 1; i >= 0 && thrown < 5; i--) {
                        if ((bestMask >> i & 1) == 0) {
                            chosen[i] = true;
                            thrown++;
                        }
                    }
                    if (thrown > 0) {
                        discard();
                        return;
                    }
                }
                for (int i = 0; i < n; i++) chosen[i] = (bestMask >> i & 1) != 0;
                play();
            }
            case SCORING -> stepLen = Math.min(stepLen, 0.01F);
            case CASHOUT -> afterCashOut();
            case SHOP -> {
                for (int i = 0; i < 2; i++) {
                    if (!sold[i] && shopCharm[i] >= 0 && coins >= PRICE[shopCharm[i]] && charms.size() < MAX_CHARMS) buy(i);
                }
                int most = 0;
                for (int h = 0; h < 9; h++) if (timesPlayed[h] > timesPlayed[most]) most = h;
                for (int i = 2; i < 4; i++) if (!sold[i] && shopBook[i - 2] == most && coins >= 3) buy(i);
                nextTable();
            }
            case OVER -> {
            }
        }
    }

    private void tickScoring() {
        stepTime += DT;
        if (stepTime < stepLen) return;
        stepTime = 0;
        step++;
        // (quicker as it goes, when there's a lot)
        float pace = steps.size() > 10 ? 0.6F : 1.0F;
        if (step < steps.size()) {
            Step s = steps.get(step);
            chips += s.chips();
            mult100 += s.multAdd() * 100L;
            if (s.multTimes100() > 0) mult100 = mult100 * s.multTimes100() / 100;
            stepLen = 0.32F * pace;
            if (s.chips() > 0 && s.multAdd() == 0) sfx(Sfx.CHIPS, 0.9F + Math.min(step, 12) * 0.05F, 0.6F);
            else if (s.multTimes100() > 0) sfx(Sfx.MULT, 1.25F, 0.8F);
            else if (s.multAdd() > 0) sfx(Sfx.MULT, 1.0F, 0.6F);
            else sfx(Sfx.BLIP, 0.6F, 0.4F);
            return;
        }
        if (step == steps.size()) { // the total
            handTotal = chips * mult100 / 100;
            tableScore += handTotal;
            score += (int) Math.min(Integer.MAX_VALUE - score, handTotal);
            stepLen = 0.9F;
            sfx(handTotal >= tableTarget / 2 ? Sfx.FOUR : Sfx.LINE, 1.0F, 0.7F);
            float big = Math.min(1, handTotal / (float) Math.max(1, tableTarget));
            totalPop = 1;
            fx.burst(128, PLAYED_Y + 16, 0xFFFFE07A, 10 + Math.round(big * 30), 60 + big * 80, 40);
            fx.shake(0.2F + big * 0.8F);
            if (tableScore >= tableTarget) fx.flash(0xFFFFE07A, 0.35F);
            return;
        }
        // done: the played cards go, more are dealt
        played.clear();
        if (tableScore >= tableTarget) {
            cashOut();
            return;
        }
        if (plays <= 0) {
            phase = Phase.OVER;
            phaseTime = 0;
            over = true;
            won = false;
            return;
        }
        deal();
        phase = Phase.PLAY;
        sfx(Sfx.CARD, 1.2F, 0.5F);
    }

    private void discard() {
        int n = chosenCount();
        if (n == 0 || phase != Phase.PLAY) return;
        if (discards <= 0) {
            note(bossIs(3) ? "THE DRAIN: NO DISCARDS" : "NO DISCARDS LEFT");
            sfx(Sfx.LOSE, 1.4F, 0.4F);
            return;
        }
        if (bossIs(6)) {
            if (coins <= 0) {
                note("THE TAX: NO COINS TO PAY");
                sfx(Sfx.LOSE, 1.4F, 0.4F);
                return;
            }
            coins--;
        }
        List<Card> keep = new ArrayList<>();
        for (int i = 0; i < hand.size(); i++) if (!chosen[i]) keep.add(hand.get(i));
        hand.clear();
        hand.addAll(keep);
        java.util.Arrays.fill(chosen, false);
        discards--;
        deal();
        sfx(Sfx.CARD, 1.3F, 0.6F);
    }

    private void cashOut() {
        int base = 3 + table;
        int left = plays;
        int interest = Math.min(5, coins / 5);
        int piggy = has(14) ? 3 : 0;
        cash = new int[] {base, left, interest, piggy};
        coins += base + left + interest + piggy;
        phase = Phase.CASHOUT;
        phaseTime = 0;
        sfx(Sfx.CASH);
    }

    private void afterCashOut() {
        if (table == 2 && round == ROUNDS - 1) { // the last boss beaten: the house is yours
            score += 2000;
            won = true;
            over = true;
            phase = Phase.OVER;
            sfx(Sfx.WIN);
            return;
        }
        openShop();
    }

    // ================================================================ the shop

    private void openShop() {
        phase = Phase.SHOP;
        rerollCost = 3;
        shopCursor = 0;
        shopRow = 0;
        stock();
    }

    private void stock() {
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < CHARM.length; i++) if (!has(i)) pool.add(i);
        Collections.shuffle(pool, new java.util.Random(random.nextLong()));
        shopCharm[0] = pool.size() > 0 ? pool.get(0) : -1;
        shopCharm[1] = pool.size() > 1 ? pool.get(1) : -1;
        // almanacs: lean to the hands you've played most
        shopBook[0] = pickHand(-1);
        shopBook[1] = pickHand(shopBook[0]);
        java.util.Arrays.fill(sold, false);
    }

    private int pickHand(int not) {
        float total = 0;
        float[] w = new float[9];
        for (int h = 0; h < 9; h++) {
            if (h == not) continue;
            w[h] = 1 + timesPlayed[h] * 1.5F;
            total += w[h];
        }
        float r = random.nextFloat() * total;
        for (int h = 0; h < 9; h++) {
            if ((r -= w[h]) <= 0 && h != not) return h;
        }
        return not == 1 ? 2 : 1;
    }

    /** The shop's items: 0-1 charms, 2-3 almanacs, 4 reroll, 5 next table; row 1: your charms (to sell). */
    private void shopKey(int key) {
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            shopRow = shopRow == 0 && !charms.isEmpty() ? 1 : 0;
            shopCursor = Math.min(shopCursor, shopRow == 0 ? 5 : charms.size() - 1);
            sfx(Sfx.BLIP);
        } else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            int n = shopRow == 0 ? 6 : charms.size();
            shopCursor = (shopCursor + n + (key == GLFW.GLFW_KEY_LEFT ? -1 : 1)) % n;
            sfx(Sfx.BLIP);
        } else if (key == GLFW.GLFW_KEY_SPACE) {
            if (shopRow == 1) sell(shopCursor);
            else buy(shopCursor);
        } else if (key == GLFW.GLFW_KEY_ENTER) {
            nextTable();
        } else if (key == GLFW.GLFW_KEY_V && shopRow == 1) {
            sell(shopCursor);
        }
    }

    private void buy(int i) {
        if (i == 5) {
            nextTable();
            return;
        }
        if (i == 4) {
            if (coins < rerollCost) {
                note("NOT ENOUGH COINS");
                sfx(Sfx.LOSE, 1.4F, 0.4F);
                return;
            }
            coins -= rerollCost;
            rerollCost++;
            stock();
            sfx(Sfx.SHUFFLE, 1.2F, 0.7F);
            return;
        }
        if (sold[i]) return;
        int price = i < 2 ? (shopCharm[i] < 0 ? 999 : PRICE[shopCharm[i]]) : 3;
        if (i < 2 && shopCharm[i] < 0) return;
        if (coins < price) {
            note("NOT ENOUGH COINS");
            sfx(Sfx.LOSE, 1.4F, 0.4F);
            return;
        }
        if (i < 2 && charms.size() >= MAX_CHARMS) {
            note("FIVE CHARMS AT MOST: SELL ONE");
            sfx(Sfx.LOSE, 1.4F, 0.4F);
            return;
        }
        coins -= price;
        sold[i] = true;
        if (i < 2) {
            charms.add(shopCharm[i]);
        } else {
            handLevel[shopBook[i - 2]]++;
            note(HANDS[shopBook[i - 2]] + " NOW LV " + handLevel[shopBook[i - 2]]);
        }
        sfx(Sfx.CASH, 1.2F, 0.7F);
    }

    private void sell(int k) {
        if (k < 0 || k >= charms.size()) return;
        int ch = charms.remove(k);
        coins += Math.max(1, PRICE[ch] / 2);
        if (ch == 13) snowball = 0;
        sfx(Sfx.COIN, 1.0F, 0.6F);
        if (charms.isEmpty()) shopRow = 0;
        shopCursor = Math.max(0, Math.min(shopCursor, shopRow == 0 ? 5 : charms.size() - 1));
    }

    private void nextTable() {
        table++;
        if (table > 2) {
            table = 0;
            round++;
        }
        sfx(Sfx.SELECT);
        newTable();
    }

    // ================================================================ input

    private static final float DT = 1 / 60.0F;

    @Override
    public void keyPressed(int key) {
        switch (phase) {
            case INTRO -> {
                if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) beginTable();
            }
            case PLAY -> {
                if (hand.isEmpty()) return;
                if (key == GLFW.GLFW_KEY_LEFT) {
                    cursor = (cursor + hand.size() - 1) % hand.size();
                    sfx(Sfx.MOVE);
                } else if (key == GLFW.GLFW_KEY_RIGHT) {
                    cursor = (cursor + 1) % hand.size();
                    sfx(Sfx.MOVE);
                } else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_UP) {
                    toggle(cursor);
                } else if (key == GLFW.GLFW_KEY_ENTER) {
                    play();
                } else if (key == GLFW.GLFW_KEY_X) {
                    discard();
                } else if (key == GLFW.GLFW_KEY_Z) {
                    sortBySuit = !sortBySuit;
                    sortHand();
                    sfx(Sfx.SHUFFLE, 1.4F, 0.5F);
                } else if (key == GLFW.GLFW_KEY_DOWN) {
                    java.util.Arrays.fill(chosen, false);
                    sfx(Sfx.BLIP, 0.8F);
                }
            }
            case SCORING -> {
                if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) stepLen = Math.min(stepLen, 0.08F); // (hurry it along)
            }
            case CASHOUT -> {
                if ((key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) && phaseTime > 0.4F) afterCashOut();
            }
            case SHOP -> shopKey(key);
            case OVER -> {
            }
        }
    }

    private void toggle(int i) {
        if (i >= hand.size()) return;
        if (!chosen[i] && chosenCount() >= 5) {
            note("FIVE CARDS AT MOST");
            sfx(Sfx.BLIP, 0.6F);
            return;
        }
        chosen[i] = !chosen[i];
        sfx(Sfx.CARD, chosen[i] ? 1.4F : 1.1F, 0.5F);
    }

    private void beginTable() {
        if (phase != Phase.INTRO) return;
        phase = Phase.PLAY;
        deal();
        sfx(Sfx.CARD);
    }

    @Override
    public void mouseClicked(double x, double y, int button) {
        switch (phase) {
            case INTRO -> beginTable();
            case PLAY -> {
                for (int i = hand.size() - 1; i >= 0; i--) {
                    int cx = handX(i), cy = HAND_Y - (chosen[i] ? 6 : 0);
                    if (x >= cx && x < cx + CW && y >= cy && y < cy + CH) {
                        cursor = i;
                        toggle(i);
                        return;
                    }
                }
                if (in(x, y, BTN_PLAY)) play();
                else if (in(x, y, BTN_DISCARD)) discard();
                else if (in(x, y, BTN_SORT)) keyPressed(GLFW.GLFW_KEY_Z);
            }
            case SCORING -> stepLen = Math.min(stepLen, 0.08F);
            case CASHOUT -> {
                if (phaseTime > 0.4F) afterCashOut();
            }
            case SHOP -> {
                for (int i = 0; i < 6; i++) {
                    if (in(x, y, shopBox(i))) {
                        if (shopRow == 0 && shopCursor == i) buy(i);
                        else {
                            shopRow = 0;
                            shopCursor = i;
                            sfx(Sfx.BLIP);
                        }
                        return;
                    }
                }
                for (int k = 0; k < charms.size(); k++) {
                    if (in(x, y, new int[] {charmX(k), OWN_Y, 22, 22})) {
                        if (shopRow == 1 && shopCursor == k) sell(k);
                        else {
                            shopRow = 1;
                            shopCursor = k;
                            sfx(Sfx.BLIP);
                        }
                        return;
                    }
                }
            }
            case OVER -> {
            }
        }
    }

    private static boolean in(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    private void note(String s) {
        note = s;
        noteTime = 1.6F;
    }

    // ================================================================ the clock

    @Override
    public void tick() {
        if (frozen) return;
        ticks++;
        clock += DT;
        totalPop = Math.max(0, totalPop - DT * 3);
        fx.tick(DT);
        phaseTime += DT;
        if (noteTime > 0) noteTime -= DT;
        if (shownScore < tableScore) shownScore = Math.min(tableScore, shownScore + Math.max(1, (tableScore - shownScore) / 8));
        if (phase == Phase.SCORING) tickScoring();
        if (phase == Phase.INTRO && phaseTime > 2.2F) beginTable();
    }

    @Override
    public String status() {
        return "ROUND " + (round + 1) + "/" + ROUNDS;
    }

    // ================================================================ drawing

    private static final int CW = 20, CH = 28, HAND_Y = 112, PLAYED_Y = 72, OWN_Y = 104, CHARMS_Y = 14;
    private static final int[] BTN_PLAY = {138, 90, 52, 11}, BTN_DISCARD = {80, 90, 54, 11}, BTN_SORT = {62, 90, 16, 11};
    private static final int FELT = 0xFF0E3A2A, FELT_DARK = 0xFF0A2A1E, CHIP_BLUE = 0xFF2A7AD8, MULT_RED = 0xFFD8402A;

    private int handX(int i) {
        int n = Math.max(1, hand.size());
        int span = Math.min(22, (W - 8 - CW) / Math.max(1, n - 1));
        int total = span * (n - 1) + CW;
        return W / 2 - total / 2 + i * span;
    }

    private static int charmX(int k) {
        return 66 + k * 25;
    }

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float partialTick) {
        float[] o = fx.offset();
        x0 += Math.round(o[0]);
        y0 += Math.round(o[1]);
        // the felt
        g.fill(x0, y0, x0 + W, y0 + H, FELT);
        for (int y = 0; y < H; y += 4) {
            for (int x = (y / 4) % 2 * 2; x < W; x += 4) g.fill(x0 + x, y0 + y, x0 + x + 1, y0 + y + 1, 0xFF103E2E);
        }
        if (phase == Phase.SHOP) {
            drawShop(g, font, x0, y0);
            return;
        }
        // the left panel: the table, the target, how it's going
        g.fill(x0 + 2, y0 + 12, x0 + 60, y0 + 87, 0xCC06180F);
        String tname = table == 2 ? BOSSES[boss] : TABLE_NAME[table];
        g.drawString(font, fit(font, tname, 56), x0 + 4, y0 + 14, table == 2 ? 0xFFFF6A7A : 0xFFFFE07A, false);
        g.drawString(font, "BEAT", x0 + 4, y0 + 25, 0xFF9AB0A4, false);
        g.drawString(font, fmt(tableTarget), x0 + 4 + font.width("BEAT "), y0 + 25, 0xFFFFFFFF, false);
        g.drawString(font, "HAVE", x0 + 4, y0 + 35, 0xFF9AB0A4, false);
        g.drawString(font, fmt(shownScore), x0 + 4 + font.width("HAVE "), y0 + 35, shownScore >= tableTarget ? 0xFF5BFF6A : 0xFFFFFFFF, false);
        // a bar toward the target
        g.fill(x0 + 4, y0 + 45, x0 + 58, y0 + 47, 0xFF1A3A2A);
        g.fill(x0 + 4, y0 + 45, x0 + 4 + (int) Math.min(54, 54 * shownScore / Math.max(1, tableTarget)), y0 + 47, 0xFFFFD84A);
        pill(g, font, x0 + 4, y0 + 51, "PLAYS", plays, CHIP_BLUE);
        pill(g, font, x0 + 4, y0 + 62, "DISC.", discards, MULT_RED);
        g.drawString(font, "$" + coins, x0 + 4, y0 + 75, 0xFFFFD84A, false);
        g.drawString(font, deck.size() + "/52", x0 + 58 - font.width(deck.size() + "/52"), y0 + 75, 0xFF9AB0A4, false);
        // the charms, along the top
        for (int k = 0; k < MAX_CHARMS; k++) {
            int cx = x0 + charmX(k), cy = y0 + CHARMS_Y;
            if (k >= charms.size()) {
                g.fill(cx, cy, cx + 22, cy + 22, 0x3306180F);
                continue;
            }
            int bump = 0;
            if (phase == Phase.SCORING && step >= 0 && step < steps.size() && steps.get(step).charm() == k) bump = stepTime < 0.12F ? -2 : 0;
            charmTile(g, x0 + charmX(k), cy + bump, charms.get(k), false);
        }
        // the hand being played: its name, chips x mult
        int hy = y0 + 39;
        String hname;
        long showChips, showMult100;
        int lvl;
        if (phase == Phase.SCORING) {
            hname = HANDS[playedHand];
            lvl = handLevel[playedHand];
            showChips = chips;
            showMult100 = mult100;
        } else if (phase == Phase.PLAY && chosenCount() > 0) {
            boolean[] tmp = new boolean[5];
            int h = evaluate(chosenCards(), tmp);
            hname = bossIs(4) && anyFaceDownChosen() ? "???" : HANDS[h];
            lvl = handLevel[h];
            showChips = baseChips(h);
            showMult100 = baseMult(h) * 100L;
        } else {
            hname = "";
            lvl = 0;
            showChips = 0;
            showMult100 = 0;
        }
        if (!hname.isEmpty()) {
            String full = hname + (lvl > 1 ? " LV" + lvl : "");
            g.drawString(font, fit(font, full, 124), x0 + 66, hy, 0xFFFFFFFF, false);
        }
        // chips (blue) x mult (red)
        int bx = x0 + 66;
        g.fill(bx, hy + 10, bx + 56, hy + 21, CHIP_BLUE);
        g.fill(bx + 66, hy + 10, bx + 122, hy + 21, MULT_RED);
        String cs = showChips > 0 ? fmt(showChips) : "-", ms = showMult100 > 0 ? fmtMult(showMult100) : "-";
        g.drawString(font, cs, bx + 53 - font.width(cs), hy + 12, 0xFFFFFFFF, false);
        g.drawString(font, "X", bx + 59, hy + 12, 0xFFFFFFFF, false);
        g.drawString(font, ms, bx + 69, hy + 12, 0xFFFFFFFF, false);
        // the played cards, and what each adds as it counts
        if (phase == Phase.SCORING) {
            int n = played.size();
            int span = 24, startX = x0 + 66 + (124 - (span * (n - 1) + CW)) / 2;
            Step cur = step >= 0 && step < steps.size() ? steps.get(step) : null;
            for (int i = 0; i < n; i++) {
                int cx = startX + i * span, cy = y0 + PLAYED_Y + 4;
                boolean active = cur != null && cur.card() == i;
                if (counts[i]) cy -= 3;
                if (active && stepTime < 0.12F) cy -= 2;
                card(g, font, cx, cy, played.get(i), false, counts[i] ? 0xFFFFE07A : 0);
                if (!counts[i]) g.fill(cx, cy, cx + CW, cy + CH, 0x66000000);
            }
            if (cur != null && !cur.text().isEmpty()) {
                int px, py;
                if (cur.card() >= 0) {
                    px = startX + cur.card() * span + CW / 2;
                    py = y0 + PLAYED_Y - 6;
                } else {
                    px = x0 + charmX(cur.charm()) + 11;
                    py = y0 + CHARMS_Y + 24;
                }
                int rise = Math.round(Math.min(stepTime, 0.2F) * 20);
                popup(g, font, cur.text(), px, py - rise, cur.colour());
                if (cur.card() >= 0 && cur.charm() >= 0) { // (the charm that answered it, flashing)
                    g.fill(x0 + charmX(cur.charm()) - 1, y0 + CHARMS_Y - 1, x0 + charmX(cur.charm()) + 23, y0 + CHARMS_Y + 23, 0x66FFFFFF);
                }
            }
            if (step >= steps.size()) { // the total, popping in big then settling
                String t = fmt(chips * mult100 / 100);
                float k = 1 + totalPop * 0.6F;
                int tw = font.width(t);
                g.pose().pushPose();
                g.pose().translate(x0 + 128, y0 + PLAYED_Y + 16, 0);
                g.pose().scale(k, k, 1);
                g.fill(-tw / 2 - 5, -7, tw / 2 + 5, 7, 0xEE000000);
                g.renderOutline(-tw / 2 - 5, -7, tw + 10, 14, 0xFFFFE07A);
                g.drawString(font, t, -tw / 2, -4, (ticks / 4) % 2 == 0 ? 0xFFFFE07A : 0xFFFFFFFF, false);
                g.pose().popPose();
            }
        }
        // buttons
        if (phase == Phase.PLAY) {
            button(g, font, x0, y0, BTN_PLAY, "PLAY", chosenCount() > 0 ? 0xFF2A7AD8 : 0xFF1A3048);
            button(g, font, x0, y0, BTN_DISCARD, "DISCARD", chosenCount() > 0 && discards > 0 ? 0xFFD8402A : 0xFF482018);
            button(g, font, x0, y0, BTN_SORT, sortBySuit ? "S" : "R", 0xFF3A5A4A);
        }
        // the hand
        for (int i = 0; i < hand.size(); i++) {
            boolean cur = phase == Phase.PLAY && i == cursor;
            float since = clock - dealtAt.getOrDefault(hand.get(i), -9F);
            float slide = since < 0 ? 1 : Math.max(0, 1 - since / 0.22F);
            int cx = x0 + handX(i), cy = y0 + HAND_Y - (chosen[i] ? 7 : 0) - (cur && !chosen[i] ? 2 : 0) + Math.round(slide * slide * 40);
            card(g, font, cx, cy, hand.get(i), faceDown.contains(hand.get(i)), chosen[i] ? 0xFFFFE07A : cur ? 0xFFFFFFFF : 0);
            if (cur) g.fill(cx + CW / 2 - 1, y0 + H - 2, cx + CW / 2 + 2, y0 + H - 1, 0xFFFFFFFF);
        }
        fx.draw(g, x0, y0);
        if (phase == Phase.INTRO) drawIntro(g, font, x0, y0);
        if (phase == Phase.CASHOUT) drawCash(g, font, x0, y0);
        fx.drawTop(g, font, x0, y0, W, H);
        if (noteTime > 0) {
            int a = Math.round(255 * Math.min(1, noteTime * 3));
            int w = font.width(note) + 8;
            g.fill(x0 + W / 2 - w / 2, y0 + 96, x0 + W / 2 + w / 2, y0 + 108, (Math.min(a, 220) << 24));
            centred(g, font, note, x0 + W / 2, y0 + 98, (a << 24) | 0xFFE07A);
        }
        // the charm under the cursor... (in play: the hand-cursor is on cards; charms explained at the shop)
    }

    private boolean anyFaceDownChosen() {
        for (int i = 0; i < hand.size(); i++) if (chosen[i] && faceDown.contains(hand.get(i))) return true;
        return false;
    }

    private void drawIntro(GuiGraphics g, Font font, int x0, int y0) {
        g.fill(x0 + 20, y0 + 30, x0 + W - 20, y0 + 96, 0xF0081810);
        g.fill(x0 + 20, y0 + 30, x0 + W - 20, y0 + 31, 0xFFFFD84A);
        g.fill(x0 + 20, y0 + 95, x0 + W - 20, y0 + 96, 0xFFFFD84A);
        centred(g, font, "ROUND " + (round + 1) + "  -  " + (table == 2 ? "THE BOSS TABLE" : TABLE_NAME[table]), x0 + W / 2, y0 + 36, 0xFFFFE07A);
        if (table == 2) {
            centred(g, font, BOSSES[boss], x0 + W / 2, y0 + 52, 0xFFFF6A7A);
            centred(g, font, BOSS_RULE[boss], x0 + W / 2, y0 + 63, 0xFFFFFFFF);
        } else {
            centred(g, font, "SCORE AT LEAST", x0 + W / 2, y0 + 55, 0xFFB8C8C0);
        }
        centred(g, font, fmt(tableTarget), x0 + W / 2, y0 + (table == 2 ? 76 : 67), 0xFFFFFFFF);
        if ((ticks / 15) % 2 == 0) centred(g, font, "SPACE: DEAL", x0 + W / 2, y0 + 86, 0xFF8AA89A);
    }

    private void drawCash(GuiGraphics g, Font font, int x0, int y0) {
        g.fill(x0 + 30, y0 + 24, x0 + W - 30, y0 + 104, 0xF0081810);
        g.fill(x0 + 30, y0 + 24, x0 + W - 30, y0 + 25, 0xFF5BFF6A);
        centred(g, font, "TABLE BEATEN!", x0 + W / 2, y0 + 29, 0xFF5BFF6A);
        String[] lines = {"WINNINGS", "PLAYS LEFT", "INTEREST", "PIGGY BANK"};
        int y = y0 + 43;
        for (int i = 0; i < 4; i++) {
            if (cash[i] <= 0 && i > 0) continue;
            if (phaseTime < 0.25F * (i + 1)) break;
            g.drawString(font, lines[i], x0 + 38, y, 0xFFB8C8C0, false);
            String v = "$" + cash[i];
            g.drawString(font, v, x0 + W - 38 - font.width(v), y, 0xFFFFD84A, false);
            y += 11;
        }
        centred(g, font, "COINS: $" + coins, x0 + W / 2, y0 + 86, 0xFFFFFFFF);
        if (phaseTime > 0.6F && (ticks / 15) % 2 == 0) centred(g, font, "SPACE: TO THE SHOP", x0 + W / 2, y0 + 95, 0xFF8AA89A);
    }

    private int[] shopBox(int i) {
        return switch (i) {
            case 0 -> new int[] {6, 24, 40, 50};
            case 1 -> new int[] {50, 24, 40, 50};
            case 2 -> new int[] {98, 24, 28, 38};
            case 3 -> new int[] {130, 24, 28, 38};
            case 4 -> new int[] {162, 24, 26, 18};
            default -> new int[] {162, 46, 26, 28};
        };
    }

    private void drawShop(GuiGraphics g, Font font, int x0, int y0) {
        g.drawString(font, "THE SHOP", x0 + 6, y0 + 13, 0xFFFFE07A, false);
        String c = "COINS $" + coins;
        g.drawString(font, c, x0 + W - 6 - font.width(c), y0 + 13, 0xFFFFD84A, false);
        for (int i = 0; i < 6; i++) {
            int[] b = shopBox(i);
            boolean on = shopRow == 0 && shopCursor == i;
            int bx = x0 + b[0], by = y0 + b[1];
            g.fill(bx - 1, by - 1, bx + b[2] + 1, by + b[3] + 1, on ? 0xFFFFFFFF : 0xFF0A2A1E);
            g.fill(bx, by, bx + b[2], by + b[3], 0xFF06180F);
            if (i < 2) {
                int ch = shopCharm[i];
                if (ch < 0 || sold[i]) {
                    centred(g, font, sold[i] ? "SOLD" : "-", bx + b[2] / 2, by + 20, 0xFF5A6A62);
                    continue;
                }
                charmTile(g, bx + 9, by + 4, ch, true);
                centred(g, font, "$" + PRICE[ch], bx + b[2] / 2, by + 38, coins >= PRICE[ch] ? 0xFFFFD84A : 0xFF8A6A3A);
            } else if (i < 4) {
                if (sold[i]) {
                    centred(g, font, "SOLD", bx + b[2] / 2, by + 15, 0xFF5A6A62);
                    continue;
                }
                book(g, bx + 6, by + 3, shopBook[i - 2]);
                centred(g, font, "$3", bx + b[2] / 2, by + 27, coins >= 3 ? 0xFFFFD84A : 0xFF8A6A3A);
            } else if (i == 4) {
                centred(g, font, "NEW", bx + b[2] / 2, by + 1, 0xFFFFFFFF);
                centred(g, font, "$" + rerollCost, bx + b[2] / 2, by + 9, coins >= rerollCost ? 0xFFFFD84A : 0xFF8A6A3A);
            } else {
                g.fill(bx, by, bx + b[2], by + b[3], on ? 0xFF2A8A4A : 0xFF1A5A32);
                centred(g, font, "NEXT", bx + b[2] / 2, by + 5, 0xFFFFFFFF);
                centred(g, font, ">>", bx + b[2] / 2, by + 15, 0xFFFFFFFF);
            }
        }
        // your charms, to sell
        g.drawString(font, "YOURS", x0 + 6, y0 + OWN_Y + 7, 0xFF9AB0A4, false);
        for (int k = 0; k < MAX_CHARMS; k++) {
            int cx = x0 + charmX(k) - 24, cy = y0 + OWN_Y;
            if (k >= charms.size()) {
                g.fill(cx, cy, cx + 22, cy + 22, 0x3306180F);
                continue;
            }
            boolean on = shopRow == 1 && shopCursor == k;
            if (on) g.fill(cx - 1, cy - 1, cx + 23, cy + 23, 0xFFFFFFFF);
            charmTile(g, cx, cy, charms.get(k), false);
        }
        // what's under the cursor, explained
        String title, line;
        if (shopRow == 1 && shopCursor < charms.size()) {
            int ch = charms.get(shopCursor);
            title = CHARM[ch] + "  (SELL $" + Math.max(1, PRICE[ch] / 2) + ")";
            line = CHARM_DESC[ch] + (ch == 13 ? " NOW +" + snowball : "");
        } else if (shopCursor < 2) {
            int ch = shopCharm[shopCursor];
            title = ch < 0 ? "" : CHARM[ch];
            line = ch < 0 ? "" : CHARM_DESC[ch];
        } else if (shopCursor < 4) {
            int h = shopBook[shopCursor - 2];
            title = "ALMANAC: " + HANDS[h];
            line = "LV" + handLevel[h] + " -> " + (handLevel[h] + 1) + ": +" + HAND_GROW[h][0] + " CHIPS +" + HAND_GROW[h][1] + " MULT";
        } else if (shopCursor == 4) {
            title = "NEW STOCK";
            line = "FRESH CHARMS AND ALMANACS";
        } else {
            title = "ON TO THE NEXT TABLE";
            line = table == 2 ? "ROUND " + (round + 2) + " AWAITS" : (table == 1 ? "THE BOSS AWAITS" : "TABLE 2 AWAITS");
        }
        g.fill(x0 + 2, y0 + 78, x0 + W - 2, y0 + 100, 0xCC06180F);
        g.drawString(font, fit(font, title, W - 10), x0 + 6, y0 + 80, 0xFFFFE07A, false);
        g.drawString(font, fit(font, line, W - 10), x0 + 6, y0 + 90, 0xFFFFFFFF, false);
        centred(g, font, "SPACE: BUY/SELL  ENTER: NEXT", x0 + W / 2, y0 + H - 10, 0xFF6A8A7A);
        if (noteTime > 0) {
            int a = Math.round(255 * Math.min(1, noteTime * 3));
            centred(g, font, note, x0 + W / 2, y0 + 128, (a << 24) | 0xFF8A6A);
        }
    }

    // ---- pieces

    private static void pill(GuiGraphics g, Font font, int x, int y, String label, int n, int colour) {
        g.drawString(font, label, x, y + 1, 0xFF9AB0A4, false);
        g.fill(x + 40, y, x + 54, y + 9, colour);
        String s = Integer.toString(n);
        g.drawString(font, s, x + 47 - font.width(s) / 2, y + 1, 0xFFFFFFFF, false);
    }

    private static void button(GuiGraphics g, Font font, int x0, int y0, int[] b, String text, int colour) {
        g.fill(x0 + b[0], y0 + b[1], x0 + b[0] + b[2], y0 + b[1] + b[3], colour);
        g.fill(x0 + b[0], y0 + b[1] + b[3] - 1, x0 + b[0] + b[2], y0 + b[1] + b[3], 0x55000000);
        g.drawString(font, text, x0 + b[0] + b[2] / 2 - font.width(text) / 2, y0 + b[1] + 2, 0xFFFFFFFF, false);
    }

    private static void popup(GuiGraphics g, Font font, String s, int cx, int y, int colour) {
        int w = font.width(s) + 6;
        g.fill(cx - w / 2, y - 1, cx + w / 2, y + 9, colour);
        g.drawString(font, s, cx - font.width(s) / 2, y, 0xFFFFFFFF, false);
    }

    private static String fit(Font font, String s, int w) {
        while (font.width(s) > w && s.length() > 2) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String fmt(long v) {
        if (v >= 10_000_000) return (v / 1_000_000) + "M";
        if (v >= 100_000) return (v / 1000) + "K";
        return Long.toString(v);
    }

    private static String fmtMult(long m100) {
        if (m100 % 100 == 0) return Long.toString(m100 / 100);
        return String.format(java.util.Locale.ROOT, "%.1f", m100 / 100.0);
    }

    private static final int[] SUIT_COLOUR = {0xFF1E2440, 0xFFD02A3A, 0xFF1E7A3A, 0xFFE07A10};
    private static final String[] RANK = {"", "", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A"};
    /** The suits' pips, 5 x 5. */
    private static final String[][] PIP = {
            {"..#..", ".###.", "#####", "#####", "..#.."}, // spade
            {".#.#.", "#####", "#####", ".###.", "..#.."}, // heart
            {".###.", ".###.", "#####", "#####", "..#.."}, // club
            {"..#..", ".###.", "#####", ".###.", "..#.."}}; // diamond

    private static void pip(GuiGraphics g, int x, int y, int suit, int scale) {
        String[] p = PIP[suit];
        int c = SUIT_COLOUR[suit];
        for (int r = 0; r < 5; r++) {
            for (int k = 0; k < 5; k++) {
                if (p[r].charAt(k) == '#') g.fill(x + k * scale, y + r * scale, x + (k + 1) * scale, y + (r + 1) * scale, c);
            }
        }
    }

    private void card(GuiGraphics g, Font font, int x, int y, Card c, boolean down, int outline) {
        g.fill(x + 2, y + CH, x + CW, y + CH + 1, 0x66000000); // (its shadow)
        g.fill(x + CW, y + 2, x + CW + 1, y + CH, 0x44000000);
        if (outline != 0) Fx.glow(g, x, y, CW, CH, outline, 2, 0.6F);
        Fx.rounded(g, x, y, CW, CH, outline != 0 ? outline : 0xFF2A2A30);
        if (down) { // the back: a purple lattice
            Fx.rounded(g, x + 1, y + 1, CW - 2, CH - 2, 0xFF4A2A7A);
            for (int yy = 2; yy < CH - 2; yy++) {
                for (int xx = 2; xx < CW - 2; xx++) {
                    if ((xx + yy) % 4 == 0 || (xx - yy + 64) % 4 == 0) g.fill(x + xx, y + yy, x + xx + 1, y + yy + 1, 0xFF6A4AA8);
                }
            }
            return;
        }
        Fx.rounded(g, x + 1, y + 1, CW - 2, CH - 2, 0xFFF4EEDC);
        g.fill(x + 2, y + CH - 3, x + CW - 2, y + CH - 2, 0xFFE0D8C0); // (a little depth at its foot)
        String r = RANK[c.rank()];
        int col = SUIT_COLOUR[c.suit()];
        g.drawString(font, r, x + 2, y + 2, col, false);
        pip(g, x + 2, y + 11, c.suit(), 1);
        if (face(c)) { // a little crown over the big pip
            int cx = x + 10;
            g.fill(cx - 3, y + 14, cx + 4, y + 15, 0xFFE0B020);
            g.fill(cx - 3, y + 12, cx - 2, y + 14, 0xFFE0B020);
            g.fill(cx, y + 11, cx + 1, y + 14, 0xFFE0B020);
            g.fill(cx + 3, y + 12, cx + 4, y + 14, 0xFFE0B020);
            pip(g, x + 8, y + 17, c.suit(), 1);
            g.fill(x + 7, y + 23, x + 14, y + 24, col);
        } else {
            pip(g, x + 8, y + 15, c.suit(), 2);
        }
    }

    /** A charm's tile (22 x 22): a frame, a little picture of its own. */
    private void charmTile(GuiGraphics g, int x, int y, int ch, boolean big) {
        int frame = PRICE[ch] >= 7 ? 0xFFE0B020 : PRICE[ch] >= 6 ? 0xFFB06AE0 : 0xFF6AA8D8;
        g.fill(x, y, x + 22, y + 22, frame);
        g.fill(x + 1, y + 1, x + 21, y + 21, 0xFF1A1E2A);
        String[] art = CHARM_ART[ch];
        String palette = ".wyorgbpnskdc";
        int[] cols = {0, 0xFFFFFFFF, 0xFFFFD84A, 0xFFFF8A20, 0xFFE0303A, 0xFF3ACB5A, 0xFF3A8AFF, 0xFFB06AE0, 0xFF8A6A40, 0xFFB8C0D0, 0xFF2A2A34,
                0xFF5A5A68, 0xFF6AE8FF};
        for (int r = 0; r < art.length; r++) {
            for (int k = 0; k < art[r].length(); k++) {
                int idx = palette.indexOf(art[r].charAt(k));
                if (idx > 0) g.fill(x + 3 + k * 2, y + 3 + r * 2, x + 5 + k * 2, y + 5 + r * 2, cols[idx]);
            }
        }
        if (ch == 13 && snowball > 0 && !big) tinyNum(g, x + 20, y + 15, snowball);
    }

    private static void tinyNum(GuiGraphics g, int right, int y, int v) {
        String s = Integer.toString(v);
        int[] digits = {0x7B6F, 0x2C97, 0x73E7, 0x73CF, 0x5BC9, 0x79CF, 0x79EF, 0x7249, 0x7BEF, 0x7BCF};
        int x = right - s.length() * 4;
        g.fill(x - 1, y - 1, right, y + 6, 0xCC000000);
        for (char ch : s.toCharArray()) {
            int bits = digits[ch - '0'];
            for (int r = 0; r < 5; r++) for (int c = 0; c < 3; c++) if ((bits >> (14 - r * 3 - c) & 1) != 0) g.fill(x + c, y + r, x + c + 1, y + r + 1, 0xFFFFFFFF);
            x += 4;
        }
    }

    /** An almanac: a little book in the colour of its hand. */
    private void book(GuiGraphics g, int x, int y, int h) {
        int c = new int[] {0xFF6A7A8A, 0xFF3A8AFF, 0xFF3ACBB0, 0xFF3ACB5A, 0xFFE0B020, 0xFFFF8A20, 0xFFE0303A, 0xFFB06AE0, 0xFFFFFFFF}[h];
        g.fill(x, y, x + 16, y + 20, c);
        g.fill(x + 2, y + 2, x + 14, y + 18, 0xFFF4EEDC);
        g.fill(x, y, x + 2, y + 20, shade(c));
        g.fill(x + 4, y + 5, x + 12, y + 6, c);
        g.fill(x + 4, y + 8, x + 12, y + 9, c);
        g.fill(x + 4, y + 11, x + 10, y + 12, c);
        String n = new String[] {"HC", "P", "2P", "3K", "ST", "FL", "FH", "4K", "SF"}[h];
        tinyLetters(g, x + 8, y + 13, n);
    }

    private static int shade(int c) {
        return 0xFF000000 | ((c >> 17 & 0x7F) << 16) | ((c >> 9 & 0x7F) << 8) | (c >> 1 & 0x7F);
    }

    private static void tinyLetters(GuiGraphics g, int cx, int y, String s) {
        // (3x5 letters and digits, just those the almanacs need)
        java.util.Map<Character, Integer> f = java.util.Map.of('H', 0x5BED, 'C', 0x7927, 'P', 0x7BE4, 'K', 0x5BAD, 'S', 0x79CF, 'T', 0x7492,
                'F', 0x79E4, 'L', 0x4927, '2', 0x73E7, '3', 0x73CF);
        java.util.Map<Character, Integer> more = java.util.Map.of('4', 0x5BC9);
        int x = cx - s.length() * 2;
        for (char ch : s.toCharArray()) {
            Integer bits = f.containsKey(ch) ? f.get(ch) : more.get(ch);
            if (bits != null) {
                for (int r = 0; r < 5; r++) for (int c = 0; c < 3; c++) if ((bits >> (14 - r * 3 - c) & 1) != 0) g.fill(x + c, y + r, x + c + 1, y + r + 1, 0xFF2A2A34);
            }
            x += 4;
        }
    }

    /** The charms' pictures, 8 x 8 (each pixel drawn 2 x 2). */
    private static final String[][] CHARM_ART = {
            {"........", "..rrrr..", ".r....r.", "....rr..", "...r....", "..r.....", ".r......", "r......."}, // red thread
            {"k.....k.", "kk...kk.", "kkkkkkk.", "kykkyk..", "kkkkkkk.", ".kkkkk..", "..k.k...", "........"}, // black cat
            {"...y....", "..yyy...", ".yyyyy..", "yyyyyyy.", ".yyyyy..", "..yyy...", "...y....", "........"}, // gold leaf
            {".gg.gg..", "gggggg..", ".gggg...", "gggggg..", ".gg.gg..", "...n....", "...n....", "........"}, // four leaves
            {"...k....", "..kkk...", ".kyyyk..", ".kyoyk..", ".kyyyk..", "..kkk...", "...k....", "........"}, // lantern
            {"......s.", ".....ss.", "....ss..", "...ss...", "..ss....", ".nn.....", "nn......", "........"}, // whetstone
            {"ww..pp..", "wwk.ppk.", "ww..pp..", ".w...p..", "........", "........", "........", "........"}, // twin masks
            {"y.y.y...", "y.y.y...", "yyyyy...", "..y.....", "..y.....", "..y.....", "..y.....", "........"}, // trident
            {"n....n..", "nnnnnn..", "n....n..", "nnnnnn..", "n....n..", "nnnnnn..", "n....n..", "........"}, // ladder
            {"..bgb...", ".bgcgb..", "bgcgcgb.", ".bgcgb..", "..bgb...", "...n....", "...n....", "........"}, // peacock
            {"y.y.y...", "yyyyy...", "yryby...", "yyyyy...", "........", "........", "........", "........"}, // crown
            {"nnnnnn..", ".yyyy...", "..yy....", "..yy....", ".y..y...", "nnnnnn..", "........", "........"}, // hourglass
            {"..ss....", ".s..s...", "....n...", "...n....", "..n.....", ".n......", "n.......", "........"}, // miner (a pick)
            {"..ww....", ".wwww...", "wwwwww..", "wwwwww..", ".wwww...", "..ww....", "........", "........"}, // snowball
            {"..pp....", ".pppp.p.", "pppwppp.", "pppppp..", ".pppp...", ".p..p...", "........", "........"}, // piggy bank
            {"..oo....", ".o..o...", "....o...", "...o....", "..o.....", ".oooo...", "........", "........"}, // odd one (a curly 7ish)
            {"...y....", "..y.....", ".y......", ".y......", "..y.....", "...yyy..", "........", "........"}, // eventide (a moon)
            {"..ww....", ".w..w...", "w.yy.w..", "w.yy.w..", ".w..w...", "..ww....", "........", "........"}, // high roller (a die)
            {"..ss....", ".sbbs...", ".sbbs...", "..rr....", "..rr....", "..ss....", "........", "........"}, // face paint (a brush)
            {".c...c..", "c.c.c.c.", ".c...c..", "........", ".c...c..", "c.c.c.c.", ".c...c..", "........"}, // echo
            {"...y....", "...y....", ".yyyyy..", "...y....", "..y.y...", ".y...y..", "........", "........"}, // small wonder (a star)
            {"nnnnnn..", "n....n..", "n....n..", "n.yy.n..", "n....n..", "nnnnnn..", "........", "........"}, // deep pockets
            {".w..w...", ".w..w...", ".wwww...", "wwwwww..", "wwwwww..", ".wwww...", "........", "........"}, // spare hand
            {"..ggg...", ".g...g..", "g.....g.", "g...ggg.", "g....g..", ".g......", "........", "........"}, // recycler
            {"...w....", "..wcw...", ".wcpcw..", "wcpypcw.", ".wcpcw..", "..wcw...", "...w....", "........"}, // prism
            {"wwwwww..", "wr..rw..", "w.rr.w..", "w.rr.w..", "wr..rw..", "wwwwww..", "........", "........"}}; // loaded die

    @Override
    public int sample(float x, float y) {
        if (phase == Phase.PLAY || phase == Phase.SCORING) {
            for (int i = 0; i < hand.size(); i++) {
                int cx = handX(i), cy = HAND_Y - (chosen[i] ? 7 : 0);
                if (x >= cx && x < cx + CW && y >= cy && y < cy + CH) {
                    Card c = hand.get(i);
                    return c.suit() == 1 ? 3 : c.suit() == 3 ? 7 : 4;
                }
            }
        }
        if (y < 12) return 0;
        return 1;
    }
}
