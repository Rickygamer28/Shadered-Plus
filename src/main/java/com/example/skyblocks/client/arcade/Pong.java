package com.example.skyblocks.client.arcade;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Pong against the cabinet: first to 7 takes the match; win and the next match is harder. Lose one and it's over. */
public class Pong extends ArcadeGame {
    private static final int PH = 26, PW = 4, PX = 8, CX = W - 12;
    private float py, cy, py0, cy0, bx, by, bx0, by0, vx, vy, cpuSpeed;
    private int you, cpu, serveWait, serveDir, match;
    private boolean up, down;
    private final float[][] trail = new float[8][2];
    private float hitFlashYou, hitFlashCpu;

    @Override
    public String name() {
        return "PONG";
    }

    @Override
    public String[] help() {
        return new String[] {"Up / down (W / S): your paddle", "First to 7 - each match harder"};
    }

    @Override
    public void start() {
        score = 0;
        over = won = false;
        match = 0;
        cpuSpeed = 2.0F;
        fx.clear();
        newMatch();
    }

    private void newMatch() {
        you = cpu = 0;
        py = cy = py0 = cy0 = H / 2.0F;
        serve(1);
    }

    private void serve(int dir) {
        bx = bx0 = W / 2.0F;
        by = by0 = H / 2.0F;
        vx = vy = 0;
        serveWait = 30;
        serveDir = dir;
    }

    @Override
    public void tick() {
        ticks++;
        fx.tick(0.05F);
        hitFlashYou = Math.max(0, hitFlashYou - 0.15F);
        hitFlashCpu = Math.max(0, hitFlashCpu - 0.15F);
        for (int k = trail.length - 1; k > 0; k--) trail[k] = trail[k - 1].clone();
        trail[0] = new float[] {bx, by};
        py0 = py;
        cy0 = cy;
        bx0 = bx;
        by0 = by;
        if (up) py -= 4.0F;
        if (down) py += 4.0F;
        py = Mth.clamp(py, PH / 2.0F, H - PH / 2.0F);
        // the cabinet's paddle: after the ball when it's coming, back to the middle when not
        float target = vx > 0 ? by + Mth.sin(ticks * 0.05F) * 6.0F : H / 2.0F;
        cy += Mth.clamp(target - cy, -cpuSpeed, cpuSpeed);
        cy = Mth.clamp(cy, PH / 2.0F, H - PH / 2.0F);
        if (serveWait > 0) {
            if (--serveWait == 0) {
                float a = (random.nextFloat() - 0.5F) * 0.9F;
                vx = serveDir * 2.6F * Mth.cos(a);
                vy = 2.6F * Mth.sin(a);
            }
            return;
        }
        for (int s = 0; s < 3; s++) {
            bx += vx / 3.0F;
            by += vy / 3.0F;
            if (by < 2) {
                by = 2;
                vy = Math.abs(vy);
                sfx(Sfx.PONG_WALL);
                fx.burst(bx, 2, 0xFFFFFFFF, 4, 40, 0);
            } else if (by > H - 2) {
                by = H - 2;
                vy = -Math.abs(vy);
                sfx(Sfx.PONG_WALL);
                fx.burst(bx, H - 2, 0xFFFFFFFF, 4, 40, 0);
            }
            if (vx < 0 && bx <= PX + PW + 2 && bx >= PX - 2 && Math.abs(by - py) <= PH / 2.0F + 2) {
                vx = Math.min(Math.abs(vx) * 1.06F, 6.5F);
                vy = Mth.clamp(vy + (by - py) / PH * 2.6F, -4.2F, 4.2F); // (never so steep it just bounces up and down)
                bx = PX + PW + 2;
                score += 10;
                sfx(Sfx.PONG_HIT);
                hitFlashYou = 1;
                fx.burst(bx, by, 0xFF9AD8FF, 8, 70, 0);
            }
            if (vx > 0 && bx >= CX - 2 && bx <= CX + PW + 2 && Math.abs(by - cy) <= PH / 2.0F + 2) {
                vx = -Math.min(Math.abs(vx) * 1.06F, 6.5F);
                vy = Mth.clamp(vy + (by - cy) / PH * 2.6F, -4.2F, 4.2F);
                bx = CX - 2;
                sfx(Sfx.PONG_HIT, 0.85F);
                hitFlashCpu = 1;
                fx.burst(bx, by, 0xFFFF6A7A, 8, 70, 0);
            }
        }
        if (bx < -4) {
            sfx(Sfx.PONG_LOSE);
            fx.shake(0.8F);
            fx.flash(0xFFFF3A4A, 0.4F);
            if (++cpu >= 7) {
                over = true;
            } else {
                serve(1);
            }
        } else if (bx > W + 4) {
            score += 100;
            sfx(Sfx.PONG_SCORE);
            fx.shake(0.5F);
            fx.burst(W - 2, by, 0xFFFFE74A, 16, 90, 0);
            fx.text("+100", W - 30, by - 4, 0xFFFFE74A);
            if (++you >= 7) {
                sfx(Sfx.WIN);
                score += 500 * (match + 1);
                match++;
                cpuSpeed += 0.5F; // (the next one: quicker)
                fx.text("MATCH WON!", W / 2.0F, H / 2.0F - 20, 0xFF5BFF6A);
                newMatch();
            } else {
                serve(-1);
            }
        }
    }

    @Override
    public void keyPressed(int key) {
        up |= up(key);
        down |= down(key);
    }

    @Override
    public void keyReleased(int key) {
        if (up(key)) up = false;
        if (down(key)) down = false;
    }

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float pt) {
        float[] o = fx.offset();
        int sx = x0 + Math.round(o[0]), sy = y0 + Math.round(o[1]);
        // the court: dark blue, its lines, a dashed net glowing faintly
        Fx.bands(g, x0, y0, W, H, 0xFF071428, 0xFF0A0A1E, 8);
        g.fill(sx + 2, sy + 1, sx + W - 2, sy + 2, 0x55FFFFFF);
        g.fill(sx + 2, sy + H - 2, sx + W - 2, sy + H - 1, 0x55FFFFFF);
        for (int y = 2; y < H; y += 8) {
            g.fill(sx + W / 2 - 2, sy + y, sx + W / 2 + 2, sy + y + 4, 0x22FFFFFF);
            g.fill(sx + W / 2 - 1, sy + y, sx + W / 2 + 1, sy + y + 4, 0x88C8D8FF);
        }
        Fx.softDisc(g, sx + W / 2.0F, sy + H / 2.0F, 22, 0xFF4DA6FF, 0.15F);
        // the score, big, on each side
        Fx.digits(g, sx + W / 2 - 28, sy + 10, you, 3, 0x6688C8FF);
        Fx.digits(g, sx + W / 2 + 28, sy + 10, cpu, 3, 0x66FF7A8A);
        float p = Mth.lerp(pt, py0, py), c = Mth.lerp(pt, cy0, cy);
        paddle(g, sx + PX, sy + p - PH / 2.0F, 0xFF4DA6FF, hitFlashYou);
        paddle(g, sx + CX, sy + c - PH / 2.0F, 0xFFFF4D5E, hitFlashCpu);
        if (serveWait == 0 || (ticks / 4) % 2 == 0) {
            float bxx = Mth.lerp(pt, bx0, bx), byy = Mth.lerp(pt, by0, by);
            if (serveWait == 0) {
                for (int k = trail.length - 1; k >= 0; k--) {
                    float a = 0.5F * (1 - k / (float) trail.length), r = 2 - k * 0.2F;
                    g.fill(Math.round(sx + trail[k][0] - r), Math.round(sy + trail[k][1] - r), Math.round(sx + trail[k][0] + r),
                            Math.round(sy + trail[k][1] + r), Fx.alpha(0xFFFFE8A0, a));
                }
            }
            Fx.softDisc(g, sx + bxx, sy + byy, 7, 0xFFFFFFFF, 0.5F);
            Fx.disc(g, sx + bxx, sy + byy, 2.5F, 0xFFFFFFFF);
        }
        fx.draw(g, sx, sy);
        fx.drawTop(g, font, x0, y0, W, H);
    }

    private static void paddle(GuiGraphics g, float x, float y, int colour, float flash) {
        int ix = Math.round(x), iy = Math.round(y);
        Fx.glow(g, ix, iy, PW, PH, colour, 3, 0.7F + flash * 0.6F);
        int c = Fx.mix(colour, 0xFFFFFFFF, flash * 0.7F);
        Fx.rounded(g, ix, iy, PW, PH, c);
        g.fill(ix + 1, iy + 1, ix + 2, iy + PH - 1, Fx.shade(c, 1.5F));
        g.fill(ix + PW - 1, iy + 1, ix + PW, iy + PH - 1, Fx.shade(c, 0.6F));
    }

    @Override
    public int sample(float x, float y) {
        if (Math.abs(x - bx) < 4 && Math.abs(y - by) < 4) return 4;
        if (x >= PX - 2 && x <= PX + PW + 2 && Math.abs(y - py) < PH / 2.0F) return 5;
        if (x >= CX - 2 && x <= CX + PW + 2 && Math.abs(y - cy) < PH / 2.0F) return 6;
        if (Math.abs(x - W / 2.0F) < 2 && ((int) y / 8) % 2 == 0) return 13;
        return 0;
    }

    @Override
    public String status() {
        return "MATCH " + (match + 1);
    }
}
