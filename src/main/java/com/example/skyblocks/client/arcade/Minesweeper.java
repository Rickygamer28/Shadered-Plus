package com.example.skyblocks.client.arcade;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * Minesweeper: 16 x 11, 22 mines. Click to open (the first is always safe), right-click to flag - or the arrows, Space
 * and F. Clear it for a score that's higher the quicker you were.
 */
public class Minesweeper extends ArcadeGame {
    private static final int COLS = 16, ROWS = 11, CELL = 12, TOP = 12, MINES = 22;
    private final boolean[][] mine = new boolean[ROWS][COLS], open = new boolean[ROWS][COLS], flag = new boolean[ROWS][COLS];
    private final int[][] near = new int[ROWS][COLS];
    private boolean placed;
    private int cursorX, cursorY, opened, flags;
    private static final int[] NUMBER = {0, 10, 9, 6, 11, 7, 12, 4, 13};
    private long endedAt; // (when it ended: the mines go off one after another from then)
    private int boomX = -1, boomY = -1;
    private final float[][] openedAt = new float[ROWS][COLS]; // (when each opened: it pops in)
    private float clock;

    @Override
    public String name() {
        return "MINESWEEPER";
    }

    @Override
    public String[] help() {
        return new String[] {"Click: open   Right-click: flag", "or arrows, Space: open, F: flag"};
    }

    @Override
    public void start() {
        score = 0;
        over = won = false;
        placed = false;
        opened = flags = 0;
        ticks = 0;
        cursorX = COLS / 2;
        cursorY = ROWS / 2;
        fx.clear();
        endedAt = 0;
        boomX = boomY = -1;
        clock = 0;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                mine[y][x] = open[y][x] = flag[y][x] = false;
                near[y][x] = 0;
            }
        }
    }

    private void place(int sx, int sy) {
        placed = true;
        int put = 0;
        while (put < MINES) {
            int x = random.nextInt(COLS), y = random.nextInt(ROWS);
            if (mine[y][x] || (Math.abs(x - sx) <= 1 && Math.abs(y - sy) <= 1)) {
                continue; // (none on or round the first square opened)
            }
            mine[y][x] = true;
            put++;
        }
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx >= 0 && ny >= 0 && nx < COLS && ny < ROWS && mine[ny][nx]) n++;
                    }
                }
                near[y][x] = n;
            }
        }
    }

    private void reveal(int x, int y) {
        if (over || flag[y][x] || open[y][x]) {
            return;
        }
        if (!placed) {
            place(x, y);
        }
        if (mine[y][x]) {
            sfx(Sfx.BOOM);
            over = true;
            open[y][x] = true;
            score = opened * 5;
            boomX = x;
            boomY = y;
            endedAt = System.currentTimeMillis();
            fx.burst(x * CELL + CELL / 2.0F, TOP + y * CELL + CELL / 2.0F, 0xFFFF8A2A, 30, 110, 60);
            fx.burst(x * CELL + CELL / 2.0F, TOP + y * CELL + CELL / 2.0F, 0xFFFFE74A, 16, 80, 60);
            fx.shake(1.2F);
            fx.flash(0xFFFF8A2A, 0.8F);
            return;
        }
        int before = opened;
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        todo.add(new int[] {x, y});
        while (!todo.isEmpty()) {
            int[] c = todo.poll();
            if (open[c[1]][c[0]] || flag[c[1]][c[0]]) continue;
            open[c[1]][c[0]] = true;
            openedAt[c[1]][c[0]] = clock + (Math.abs(c[0] - x) + Math.abs(c[1] - y)) * 0.025F; // (a patch ripples open from the click)
            opened++;
            if (near[c[1]][c[0]] == 0) { // (nothing round it: its neighbours open too)
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = c[0] + dx, ny = c[1] + dy;
                        if (nx >= 0 && ny >= 0 && nx < COLS && ny < ROWS && !open[ny][nx]) todo.add(new int[] {nx, ny});
                    }
                }
            }
        }
        score = opened * 5;
        sfx(opened - before > 1 ? Sfx.FLOOD : Sfx.REVEAL); // (a whole patch opening: a sweep)
        if (opened == COLS * ROWS - MINES) {
            won = over = true;
            score = 1000 + Math.max(0, 3000 - ticks / 20 * 10);
            endedAt = System.currentTimeMillis();
            for (int k = 0; k < 6; k++) fx.burst(20 + k * 30, 40 + (k % 2) * 40, new int[] {0xFFFF4D5E, 0xFFFFE74A, 0xFF5BFF6A, 0xFF4DA6FF, 0xFFB45BFF, 0xFFFF7AD9}[k], 14, 90, 80);
            fx.flash(0xFFFFFFFF, 0.4F);
        }
    }

    /** A number already open, with as many flags round it as it says: everything else round it opens. */
    private void chord(int x, int y) {
        if (over || !open[y][x] || near[y][x] == 0) return;
        int flagsNear = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < COLS && ny < ROWS && flag[ny][nx]) flagsNear++;
            }
        }
        if (flagsNear != near[y][x]) return;
        for (int dy = -1; dy <= 1 && !over; dy++) {
            for (int dx = -1; dx <= 1 && !over; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < COLS && ny < ROWS && !open[ny][nx] && !flag[ny][nx]) reveal(nx, ny);
            }
        }
    }

    private void toggleFlag(int x, int y) {
        if (!over && !open[y][x]) {
            flag[y][x] = !flag[y][x];
            sfx(Sfx.FLAG, flag[y][x] ? 1.0F : 0.8F);
            flags += flag[y][x] ? 1 : -1;
        }
    }

    @Override
    public void tick() {
        clock += 0.05F;
        fx.tick(0.05F);
        if (placed && !over) {
            ticks++;
        }
    }

    @Override
    public void keyPressed(int key) {
        if (left(key)) cursorX = Math.max(0, cursorX - 1);
        if (right(key)) cursorX = Math.min(COLS - 1, cursorX + 1);
        if (up(key)) cursorY = Math.max(0, cursorY - 1);
        if (down(key)) cursorY = Math.min(ROWS - 1, cursorY + 1);
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            if (open[cursorY][cursorX]) chord(cursorX, cursorY);
            else reveal(cursorX, cursorY);
        }
        if (key == GLFW.GLFW_KEY_F) toggleFlag(cursorX, cursorY);
    }

    @Override
    public void mouseClicked(double mx, double my, int button) {
        int x = (int) Math.floor(mx / CELL), y = (int) Math.floor((my - TOP) / CELL);
        if (x < 0 || y < 0 || x >= COLS || y >= ROWS) return;
        cursorX = x;
        cursorY = y;
        if (button == 1) {
            toggleFlag(x, y);
        } else if (open[y][x]) {
            chord(x, y);
        } else {
            reveal(x, y);
        }
    }

    private int colourOf(int x, int y) {
        if (!open[y][x]) {
            if (over && mine[y][x]) return 4;
            return flag[y][x] ? 3 : 13;
        }
        if (mine[y][x]) return 6;
        return near[y][x] == 0 ? 14 : NUMBER[near[y][x]];
    }

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float pt) {
        float[] o = fx.offset();
        int sx = x0 + Math.round(o[0]), sy = y0 + Math.round(o[1]);
        float now = clock + pt * 0.05F;
        float since = endedAt == 0 ? -1 : (System.currentTimeMillis() - endedAt) / 1000.0F;
        g.fill(x0, y0, x0 + W, y0 + TOP, 0xFF0E1428);
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int px = sx + x * CELL, py = sy + TOP + y * CELL;
                boolean lost = over && !won;
                // the mines go off one after another (nearest the first first), once it's lost
                boolean shownMine = lost && mine[y][x] && !flag[y][x]
                        && since >= 0 && since > 0.06F * (Math.abs(x - boomX) + Math.abs(y - boomY));
                if (!open[y][x] && !shownMine) {
                    Fx.bevel(g, px, py, CELL, CELL, 0xFF5A6E9A);
                    g.fill(px + 2, py + 2, px + CELL - 2, py + CELL - 2, 0xFF54678F);
                    if (flag[y][x]) {
                        flag(g, px, py);
                        if (lost && !mine[y][x] && since > 0.4F) { // (a flag that was wrong: crossed out)
                            for (int k = 1; k < CELL - 1; k++) {
                                g.fill(px + k, py + k, px + k + 1, py + k + 1, 0xFFFF3A4A);
                                g.fill(px + CELL - 1 - k, py + k, px + CELL - k, py + k + 1, 0xFFFF3A4A);
                            }
                        }
                    }
                } else {
                    float age = over ? 1 : now - openedAt[y][x];
                    if (!shownMine && age < 0) { // (not opened yet, as the ripple goes)
                        Fx.bevel(g, px, py, CELL, CELL, 0xFF5A6E9A);
                        continue;
                    }
                    boolean boom = x == boomX && y == boomY;
                    Fx.sunken(g, px, py, CELL, CELL, boom || shownMine ? (boom ? 0xFFE0303A : 0xFF5A2030) : 0xFF1A2238);
                    if (mine[y][x]) {
                        mineAt(g, px, py, boom);
                    } else if (near[y][x] > 0) {
                        String n = Integer.toString(near[y][x]);
                        int col = rgb(NUMBER[near[y][x]]);
                        g.drawString(font, n, px + 4, py + 3, Fx.shade(col, 0.35F), false);
                        g.drawString(font, n, px + 3, py + 2, col, false);
                    }
                    if (age >= 0 && age < 0.15F) g.fill(px, py, px + CELL, py + CELL, Fx.alpha(0xFFFFFF, 0.5F * (1 - age / 0.15F)));
                }
                if (x == cursorX && y == cursorY && !over) {
                    int pulse = (int) (now * 6) % 2;
                    g.renderOutline(px - 1 - pulse, py - 1 - pulse, CELL + 1 + pulse * 2, CELL + 1 + pulse * 2, 0xFFFFE74A);
                }
            }
        }
        fx.draw(g, sx, sy);
        fx.drawTop(g, font, x0, y0, W, H);
    }

    private static void flag(GuiGraphics g, int px, int py) {
        g.fill(px + 3, py + 9, px + 9, py + 10, 0xFF202020); // (its foot)
        g.fill(px + 5, py + 2, px + 6, py + 9, 0xFF303030); // (the pole)
        g.fill(px + 6, py + 2, px + 9, py + 3, 0xFFFF3A4A);
        g.fill(px + 6, py + 3, px + 10, py + 5, 0xFFFF3A4A);
        g.fill(px + 6, py + 5, px + 8, py + 6, 0xFFD02A3A);
    }

    private static void mineAt(GuiGraphics g, int px, int py, boolean boom) {
        int cx = px + CELL / 2, cy = py + CELL / 2;
        g.fill(cx - 1, py + 1, cx + 1, py + CELL - 1, 0xFF101010); // (its spikes)
        g.fill(px + 1, cy - 1, px + CELL - 1, cy + 1, 0xFF101010);
        g.fill(cx - 4, cy - 4, cx - 3, cy - 3, 0xFF101010);
        g.fill(cx + 3, cy - 4, cx + 4, cy - 3, 0xFF101010);
        g.fill(cx - 4, cy + 3, cx - 3, cy + 4, 0xFF101010);
        g.fill(cx + 3, cy + 3, cx + 4, cy + 4, 0xFF101010);
        Fx.disc(g, cx, cy, 3.5F, 0xFF181818);
        g.fill(cx - 2, cy - 2, cx, cy, boom ? 0xFFFFE0A0 : 0xFFE8E8E8); // (a shine)
    }

    @Override
    public int sample(float x, float y) {
        int cx = (int) (x / CELL), cy = (int) ((y - TOP) / CELL);
        if (cx < 0 || cy < 0 || cx >= COLS || cy >= ROWS) return 0;
        return colourOf(cx, cy);
    }

    @Override
    public String status() {
        return "MINES " + (MINES - flags) + "  " + ticks / 20 + "s";
    }
}
