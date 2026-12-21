package com.example.skyblocks.client.arcade;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Frogger: hop up across a road of cars and a river of logs to the four homes at the top. Fill all four for the next
 * level (everything faster). Hit by a car, in the water or carried off the side: a life gone.
 */
public class Frogger extends ArcadeGame {
    private static final int CELL = 16, COLS = W / CELL, TOP = 0;
    // rows from the top: 0 homes, 1-3 river, 4 bank, 5-7 road, 8 start (each 16 tall: 144)
    private static final int ROWS = 9, START = 8;
    private static final int[] HOMES = {1, 4, 7, 10};

    private static final class Lane {
        final int row, len, gap, colour;
        final float speed;
        float offset;

        Lane(int row, float speed, int len, int gap, int colour, float offset) {
            this.row = row;
            this.speed = speed;
            this.len = len;
            this.gap = gap;
            this.colour = colour;
            this.offset = offset;
        }

        /** Whether something of this lane is at x. */
        boolean at(float x) {
            float period = len + gap;
            float t = ((x - offset) % period + period) % period;
            return t < len;
        }
    }

    private Lane[] lanes;
    private final boolean[] home = new boolean[HOMES.length];
    private float frogX;
    private int frogRow, lives, level, best, dying, hopWait;
    private int face, deathKind; // (face: 0 up 1 right 2 down 3 left; how it died: 0 water 1 road 2 hedge)

    @Override
    public String name() {
        return "FROGGER";
    }

    @Override
    public String[] help() {
        return new String[] {"Arrows / WASD: hop", "Over the road and river to the 4 homes"};
    }

    @Override
    public void start() {
        score = 0;
        over = won = false;
        lives = 3;
        level = 0;
        java.util.Arrays.fill(home, false);
        fx.clear();
        makeLanes();
        resetFrog();
    }

    private void makeLanes() {
        float k = 1.0F + level * 0.25F;
        lanes = new Lane[] {
                new Lane(1, 0.7F * k, 56, 48, 7, 0), new Lane(2, -0.9F * k, 40, 44, 7, 30), new Lane(3, 0.6F * k, 72, 52, 7, 80),
                new Lane(5, -1.3F * k, 22, 58, 6, 10), new Lane(6, 1.0F * k, 30, 70, 8, 60), new Lane(7, -0.8F * k, 20, 46, 12, 0)};
    }

    private void resetFrog() {
        frogX = (COLS / 2) * CELL + CELL / 2.0F;
        frogRow = START;
        best = START;
        face = 0;
    }

    private Lane lane(int row) {
        for (Lane l : lanes) {
            if (l.row == row) return l;
        }
        return null;
    }

    private void die(int kind) {
        dying = 24;
        deathKind = kind;
        float y = TOP + frogRow * CELL + CELL / 2.0F;
        if (kind == 0) {
            fx.burst(frogX, y, 0xFF9AD8FF, 18, 70, 120);
            fx.burst(frogX, y, 0xFFFFFFFF, 8, 50, 120);
        } else {
            fx.burst(frogX, y, 0xFF5BD84A, 14, 60, 0);
            fx.shake(0.7F);
        }
        if (--lives <= 0) {
            over = true;
        }
    }

    @Override
    public void tick() {
        ticks++;
        fx.tick(0.05F);
        for (Lane l : lanes) {
            l.offset += l.speed;
        }
        if (hopWait > 0) hopWait--;
        if (dying > 0) {
            if (--dying == 0 && !over) resetFrog();
            return;
        }
        Lane l = lane(frogRow);
        if (frogRow >= 1 && frogRow <= 3 && l != null) {
            if (!l.at(frogX)) {
                sfx(Sfx.SPLASH);
                die(0); // (in the water)
                return;
            }
            frogX += l.speed; // (riding the log)
            if (frogX < 2 || frogX > W - 2) {
                sfx(Sfx.SPLASH);
                die(0);
                return;
            }
        } else if (frogRow >= 5 && frogRow <= 7 && l != null) {
            if (l.at(frogX - 5) || l.at(frogX + 5) || l.at(frogX)) {
                sfx(Sfx.SQUASH);
                die(1);
            }
        }
    }

    @Override
    public void keyPressed(int key) {
        if (dying > 0 || over || hopWait > 0) return;
        int dx = left(key) ? -1 : right(key) ? 1 : 0, dy = up(key) ? -1 : down(key) ? 1 : 0;
        if (dx == 0 && dy == 0) return;
        hopWait = 2;
        face = dy < 0 ? 0 : dx > 0 ? 1 : dy > 0 ? 2 : 3;
        sfx(Sfx.HOP);
        frogX = Mth.clamp(frogX + dx * CELL, CELL / 2.0F, W - CELL / 2.0F);
        frogRow = Mth.clamp(frogRow + dy, 0, START);
        if (frogRow < best) {
            best = frogRow;
            score += 10;
        }
        if (frogRow == 0) {
            int col = (int) (frogX / CELL);
            for (int i = 0; i < HOMES.length; i++) {
                if (HOMES[i] == col && !home[i]) {
                    home[i] = true;
                    score += 100;
                    sfx(Sfx.HOME);
                    fx.burst(HOMES[i] * CELL + CELL / 2.0F, TOP + CELL / 2.0F, 0xFFFFE74A, 14, 60, 0);
                    fx.text("+100", HOMES[i] * CELL + CELL / 2.0F, TOP + CELL, 0xFFFFE74A);
                    boolean all = true;
                    for (boolean h : home) all &= h;
                    if (all) { // (all four: the next level)
                        score += 500;
                        sfx(Sfx.LEVELUP);
                        level++;
                        fx.flash(0xFFFFFFFF, 0.5F);
                        fx.text("LEVEL " + (level + 1) + "!", W / 2.0F, H / 2.0F, 0xFF5BFF6A);
                        java.util.Arrays.fill(home, false);
                        makeLanes();
                    }
                    resetFrog();
                    return;
                }
            }
            sfx(Sfx.SQUASH);
            die(2); // (into the hedge, or a home already taken)
        }
    }

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float pt) {
        float[] o = fx.offset();
        int sx = x0 + Math.round(o[0]), sy = y0 + Math.round(o[1]);
        float t = ticks + pt;
        // the rows: hedge and homes, the river, the bank, the road, the grass to start on
        for (int r = 0; r < ROWS; r++) {
            int y = sy + TOP + r * CELL;
            if (r == 0) hedge(g, sx, y, t);
            else if (r <= 3) water(g, sx, y, r, t);
            else if (r == 4 || r == START) grass(g, sx, y, r);
            else road(g, sx, y, r);
        }
        // what moves along each lane
        for (Lane l : lanes) {
            float period = l.len + l.gap;
            float lx = Mth.lerp(pt, l.offset - l.speed, l.offset);
            float start = ((lx % period) + period) % period - period;
            for (float x = start; x < W + period; x += period) {
                int y = sy + TOP + l.row * CELL;
                if (l.row <= 3) log(g, sx + Math.round(x), y, l.len);
                else vehicle(g, sx + Math.round(x), y, l.len, l.row, l.speed > 0, l.colour);
            }
        }
        // the frog
        int fy = sy + TOP + frogRow * CELL;
        int fx0 = sx + Math.round(frogX) - 6;
        if (dying > 0) {
            if (deathKind != 0 && (dying / 3) % 2 == 0) Fx.sprite(g, fx0, fy + 4, SQUASHED, ".gGr", new int[] {0, 0xFF2E8A2E, 0xFF5BD84A, 0xFFE03040}, 1, false);
        } else {
            boolean jump = hopWait > 0;
            String[] art = turned(jump ? FROG_JUMP : FROG, face);
            Fx.sprite(g, fx0 + 1, fy + 3, art, ".gGwby", new int[] {0, 0x60000000, 0x60000000, 0x60000000, 0x60000000, 0x60000000}, 1, false);
            Fx.sprite(g, fx0, fy + 2 - (jump ? 1 : 0), art, ".gGwby", new int[] {0, 0xFF2E8A2E, 0xFF5BD84A, 0xFFFFFFFF, 0xFF101010, 0xFFD8E85A}, 1, false);
        }
        fx.draw(g, sx, sy);
        fx.drawTop(g, font, x0, y0, W, H);
    }

    private void hedge(GuiGraphics g, int x0, int y, float t) {
        g.fill(x0, y, x0 + W, y + CELL, 0xFF1E5A2A);
        for (int x = 0; x < W; x += 4) { // (leaves)
            int h = (x * 7919) % 13;
            g.fill(x0 + x, y + (h % 5), x0 + x + 2, y + (h % 5) + 2, 0xFF2E7A3A);
            g.fill(x0 + x + 2, y + 8 + (h % 6), x0 + x + 3, y + 9 + (h % 6), 0xFF163E1E);
        }
        for (int i = 0; i < HOMES.length; i++) {
            int hx = x0 + HOMES[i] * CELL;
            g.fill(hx + 1, y + 2, hx + CELL - 1, y + CELL, 0xFF184A9A); // (a bay of water)
            g.fill(hx + 2, y + 5 + Math.round((float) Math.sin(t * 0.1 + i) * 0.6F), hx + CELL - 2, y + 6, 0x553A7ADA);
            Fx.disc(g, hx + CELL / 2.0F, y + CELL / 2.0F + 1, 5, 0xFF3AA84A); // (a lily pad)
            g.fill(hx + CELL / 2, y + 4, hx + CELL / 2 + 1, y + CELL / 2 + 1, 0xFF184A9A);
            if (home[i]) {
                Fx.sprite(g, hx + 2, y + 2, FROG, ".gGwby", new int[] {0, 0xFF2E8A2E, 0xFF5BD84A, 0xFFFFFFFF, 0xFF101010, 0xFFD8E85A}, 1, false);
            } else if (((int) t / 8 + i) % 6 == 0) {
                g.fill(hx + 5, y + 5, hx + 6, y + 6, 0xFFFFE8F0); // (a flower on the pad, twinkling)
            }
        }
    }

    private void water(GuiGraphics g, int x0, int y, int r, float t) {
        g.fill(x0, y, x0 + W, y + CELL, r == 2 ? 0xFF1A3E92 : 0xFF1A3A8A);
        Lane l = lane(r);
        float drift = l == null ? 0 : l.offset * 0.6F;
        for (int k = 0; k < 9; k++) { // (ripples, drifting with the current)
            float wx = ((k * 37 + drift + (float) Math.sin(t * 0.05 + k) * 3) % (W + 20) + W + 20) % (W + 20) - 10;
            int wy = y + 3 + (k * 5) % 10;
            g.fill(x0 + Math.round(wx), wy, x0 + Math.round(wx) + 6, wy + 1, 0x553A8ADA);
            g.fill(x0 + Math.round(wx) + 2, wy + 1, x0 + Math.round(wx) + 4, wy + 2, 0x332A6ACA);
        }
    }

    private void grass(GuiGraphics g, int x0, int y, int r) {
        g.fill(x0, y, x0 + W, y + CELL, r == START ? 0xFF2E6A2E : 0xFF4A3A6A);
        int tuft = r == START ? 0xFF3E8A3A : 0xFF5A4A7A, dark = r == START ? 0xFF245A24 : 0xFF3A2C58;
        for (int x = 3; x < W; x += 9) {
            int h = (x * 31 + r * 17) % 11;
            g.fill(x0 + x, y + 3 + h % 8, x0 + x + 1, y + 6 + h % 8, tuft);
            g.fill(x0 + x + 2, y + 2 + h % 8, x0 + x + 3, y + 6 + h % 8, tuft);
            g.fill(x0 + x + 5, y + 10 + h % 4, x0 + x + 7, y + 11 + h % 4, dark);
            if (h == 3) g.fill(x0 + x + 4, y + 4, x0 + x + 5, y + 5, r == START ? 0xFFFFE74A : 0xFFFF7AD9);
        }
        g.fill(x0, y, x0 + W, y + 1, 0x33000000);
    }

    private void road(GuiGraphics g, int x0, int y, int r) {
        g.fill(x0, y, x0 + W, y + CELL, 0xFF2A2A32);
        for (int x = 1; x < W; x += 5) { // (the asphalt's grit)
            int h = (x * 131 + r * 71) % 17;
            g.fill(x0 + x, y + h % CELL, x0 + x + 1, y + h % CELL + 1, h % 2 == 0 ? 0xFF34343E : 0xFF22222A);
        }
        if (r == 5) g.fill(x0, y, x0 + W, y + 1, 0xFFB8B8C0); // (the kerb)
        if (r == 7) g.fill(x0, y + CELL - 1, x0 + W, y + CELL, 0xFFB8B8C0);
        if (r <= 6) for (int x = 4; x < W; x += 24) g.fill(x0 + x, y + CELL - 1, x0 + x + 12, y + CELL, 0xFFE8E8E8);
    }

    private static void log(GuiGraphics g, int x, int y, int len) {
        int top = y + 3, h = CELL - 6;
        g.fill(x + 1, top + h, x + len - 1, top + h + 1, 0x55000000);
        g.fill(x + 2, top, x + len - 2, top + h, 0xFF8A5A2A);
        g.fill(x + 2, top, x + len - 2, top + 1, 0xFFB07A3A);
        g.fill(x + 2, top + h - 1, x + len - 2, top + h, 0xFF5A3A1A);
        for (int k = 6; k < len - 6; k += 9) g.fill(x + k, top + 3 + (k / 9) % 3, x + k + 5, top + 4 + (k / 9) % 3, 0xFF6A4220); // (grain)
        for (int e : new int[] {x, x + len - 4}) { // (its ends: rings)
            g.fill(e, top, e + 4, top + h, 0xFFC89A5A);
            g.fill(e + 1, top + 2, e + 3, top + h - 2, 0xFF8A5A2A);
        }
    }

    private static void vehicle(GuiGraphics g, int x, int y, int len, int row, boolean right, int colour) {
        int body = rgb(colour), top = y + 3, h = CELL - 6;
        // wheels
        for (int wx : new int[] {x + 3, x + len - 7}) {
            g.fill(wx, top - 1, wx + 4, top + 1, 0xFF101014);
            g.fill(wx, top + h - 1, wx + 4, top + h + 1, 0xFF101014);
        }
        g.fill(x + 1, top + h + 1, x + len - 1, top + h + 2, 0x55000000);
        if (row == 6) { // a lorry: the cab at the front, a box behind
            int cab = 9, cx = right ? x + len - cab : x;
            int bx = right ? x : x + cab + 1;
            Fx.bevel(g, bx, top - 1, len - cab - 1, h + 2, 0xFFD8D8E0);
            g.fill(bx + 2, top + h / 2, bx + len - cab - 3, top + h / 2 + 1, 0xFFB0B0BA);
            Fx.bevel(g, cx, top, cab, h, body);
            g.fill(right ? cx + cab - 3 : cx + 1, top + 1, right ? cx + cab - 1 : cx + 3, top + h - 1, 0xFF9AD8FF);
        } else {
            Fx.rounded(g, x, top, len, h, body);
            g.fill(x + 1, top, x + len - 1, top + 1, Fx.shade(body, 1.4F));
            g.fill(x + 1, top + h - 1, x + len - 1, top + h, Fx.shade(body, 0.6F));
            int roof = len / 2 - 2, rx = x + (len - roof) / 2 + (right ? -1 : 1);
            g.fill(rx, top + 1, rx + roof, top + h - 1, Fx.shade(body, 0.75F));
            g.fill(right ? rx + roof - 2 : rx, top + 1, right ? rx + roof : rx + 2, top + h - 1, 0xFF9AD8FF); // (the windscreen)
            if (row == 5) g.fill(x + 2, top + h / 2, x + len - 2, top + h / 2 + 1, 0xFFFFFFFF); // (a racing stripe)
        }
        // lights: white-yellow at the front, red behind
        int fxl = right ? x + len - 1 : x, rxl = right ? x : x + len - 1;
        g.fill(fxl, top + 1, fxl + 1, top + 3, 0xFFFFF4A0);
        g.fill(fxl, top + h - 3, fxl + 1, top + h - 1, 0xFFFFF4A0);
        g.fill(rxl, top + 1, rxl + 1, top + 2, 0xFFFF3040);
        g.fill(rxl, top + h - 2, rxl + 1, top + h - 1, 0xFFFF3040);
    }

    /** The frog, facing up (turned for the other ways). */
    private static final String[] FROG = {"g..GG..g..", "gG.wGGw.Gg", ".GGbGGbGG.", "..GGGGGG..", ".GGGyyGGG.", "..GGGGGG..", ".gGGGGGGg.",
            "gg.G..G.gg", "g........g", ".........."};
    private static final String[] FROG_JUMP = {".g.GGG.g..", "..GwGGwGg.", "..GbGGbG..", "..GGGGGG..", "..GGyyGG..", "..GGGGGG..", ".g.GGGG.g.",
            ".g......g.", ".g......g.", ".........."};
    private static final String[] SQUASHED = {".g.GGGG.g.", "gGGGrGGGGg", "ggGGGGGrgg", ".g.GGGG.g."};

    private static String[] turned(String[] art, int face) {
        String[] out = art;
        for (int k = 0; k < face; k++) { // (a quarter turn clockwise, as many times as it faces round)
            int n = out.length;
            String[] r = new String[n];
            for (int y = 0; y < n; y++) {
                StringBuilder b = new StringBuilder();
                for (int x = 0; x < n; x++) b.append(out[n - 1 - x].charAt(y));
                r[y] = b.toString();
            }
            out = r;
        }
        return out;
    }

    @Override
    public int sample(float x, float y) {
        int r = (int) ((y - TOP) / CELL);
        if (r < 0 || r >= ROWS) return 0;
        if (Math.abs(x - frogX) < 6 && r == frogRow) return dying > 0 ? 3 : 1;
        if (r == 0) {
            int c = (int) (x / CELL);
            for (int i = 0; i < HOMES.length; i++) {
                if (HOMES[i] == c) return home[i] ? 1 : 14;
            }
            return 9;
        }
        Lane l = lane(r);
        if (l != null && l.at(x)) return r <= 3 ? 7 : l.colour;
        return r <= 3 ? 10 : r == 4 ? 11 : r <= 7 ? 13 : 9;
    }

    @Override
    public String status() {
        return "LIVES " + lives + "  LV " + (level + 1);
    }
}
