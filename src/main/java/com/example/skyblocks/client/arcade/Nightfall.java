package com.example.skyblocks.client.arcade;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * NIGHTFALL: hold out until dawn. You only walk - your gear fights by itself - while the night's creatures pour in from
 * the dark, more and worse every minute. What they drop is light; enough of it and you level up and pick one of three
 * upgrades: a new weapon, a stronger one, or a charm that helps them all. A weapon at its fifth level with its charm
 * beside it can be awakened into something far stronger. A warden comes at the end. Six minutes to the sunrise.
 */
public class Nightfall extends ArcadeGame {
    private static final float DT = 1 / 60.0F, RUN = 360, BOSS_AT = 285;
    private static final int MAX_ENEMIES = 280;

    // ================================================================ the gear

    /** Weapons 0-5, charms 6-12. */
    private static final String[] NAMES = {"EMBER BOLT", "WISPS", "SICKLE", "HALO", "CHAIN SPARK", "FROST SHARDS",
            "SWIFT BOOTS", "HEARTSTONE", "LODESTONE", "OLD TOME", "WHETSTONE", "LENS", "CLOVER"};
    private static final String[] AWAKENED = {"SUNFIRE", "MOTH STORM", "REAPER'S ARC", "SANCTUM", "STORMCALLER", "BLIZZARD"};
    /** Each weapon's charm: with it, at level 5, the weapon can awaken. */
    private static final int[] PARTNER = {9, 11, 10, 7, 12, 6};
    private static final String[][] DESC = {
            {"FIRES AT THE NEAREST FOE", "ONE MORE BOLT", "HITS HARDER, FIRES FASTER", "PIERCES ONE MORE", "ONE MORE BOLT"},
            {"LIGHTS CIRCLE YOU", "ONE MORE WISP", "HITS HARDER, WIDER", "ONE MORE WISP", "FASTER, HARDER"},
            {"THROWN AHEAD, COMES BACK", "HITS HARDER", "ONE MORE SICKLE", "FLIES FURTHER, HARDER", "ONE MORE SICKLE"},
            {"HURTS ALL CLOSE BY", "WIDER", "HURTS MORE", "WIDER, PUSHES BACK", "HURTS MORE"},
            {"LIGHTNING THAT JUMPS", "JUMPS TO ONE MORE", "HITS HARDER", "STRIKES MORE OFTEN", "JUMPS TO TWO MORE"},
            {"ICE THAT SLOWS THEM", "TWO MORE SHARDS", "HITS HARDER", "TWO MORE SHARDS", "SLOWS LONGER, HARDER"},
            {"WALK 8% FASTER"}, {"+20 HEALTH, HEALS SLOWLY"}, {"PICK UP LIGHT FROM FURTHER"}, {"WEAPONS 8% QUICKER"},
            {"WEAPONS HIT 10% HARDER"}, {"WEAPONS 10% WIDER"}, {"MORE LIGHT, MORE LUCK"}};
    private static final String[] AWAKE_DESC = {"A STORM OF EXPLODING FIRE", "TWO RINGS OF FURIOUS MOTHS", "FOUR BLADES CIRCLE YOU",
            "HOLY GROUND: HEALS AS IT HURTS", "THE SKY ANSWERS: 3 STRIKES", "ICE ALL AROUND: IT FREEZES"};

    private final int[] lv = new int[13];
    private final boolean[] awake = new boolean[6];
    private final List<Integer> weapons = new ArrayList<>(), charms = new ArrayList<>();
    private final float[] cool = new float[6];

    // ================================================================ the world

    private static final class Enemy {
        int kind, id;
        float x, y, hp, maxHp, speed, dmg, r, kx, ky, flash, slow, frozen, phase, shoot, hitCool;
        int xp;
        boolean elite;
    }

    private static final class Shot {
        int kind; // 0 ember, 1 sickle, 2 frost, 3 enemy orb, 4 boss orb
        float x, y, vx, vy, dmg, life, age, r, ox, oy;
        int pierce;
        final java.util.Set<Integer> hit = new java.util.HashSet<>();
    }

    private static final class Pickup {
        int kind; // 0 heart, 1 magnet, 2 chest
        float x, y, age;
    }

    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<float[]> gems = new ArrayList<>(); // x, y, pulled, value
    private final List<Pickup> pickups = new ArrayList<>();
    private final List<float[]> particles = new ArrayList<>(); // x y vx vy life colour size
    private final List<float[]> numbers = new ArrayList<>(); // x y value life
    private final List<float[]> bolts = new ArrayList<>(); // x0 y0 x1 y1 life (lightning)
    private int nextId;

    private float px, py, faceX = 1, faceY, hp, maxHp, iframes, hurtFlash, time, spawnDebt, walkPhase;
    private boolean upHeld, downHeld, leftHeld, rightHeld, paused;
    private int level, xp, kills, bossHp = -1;
    private Enemy boss;
    private float wispAngle, haloTick, shake;
    private int sfxGap, gemPitch, gemPitchTimer;
    private boolean dawn;
    private float dawnTimer;
    private String banner = "";
    private float bannerTime;
    private final boolean[] eventDone = new boolean[16];

    // level-up choices
    private final List<int[]> choices = new ArrayList<>(); // {item, kind: 0 new/upgrade 1 awaken 2 heal 3 gold}
    private int pick, pendingLevels;
    private float chestTimer;
    private int[] chestGift;

    @Override
    public String name() {
        return "NIGHTFALL";
    }

    @Override
    public String[] help() {
        return new String[] {"WALK: YOUR GEAR FIGHTS FOR YOU", "SURVIVE TILL DAWN  P: PAUSE"};
    }

    @Override
    public int rate() {
        return 60;
    }

    @Override
    public String music() {
        if (dawn) return null;
        return boss != null ? "music_nightfall_boss" : "music_nightfall";
    }

    @Override
    public void start() {
        java.util.Arrays.fill(lv, 0);
        java.util.Arrays.fill(awake, false);
        java.util.Arrays.fill(cool, 0);
        java.util.Arrays.fill(eventDone, false);
        weapons.clear();
        charms.clear();
        enemies.clear();
        shots.clear();
        gems.clear();
        pickups.clear();
        particles.clear();
        numbers.clear();
        bolts.clear();
        choices.clear();
        px = py = 0;
        faceX = 1;
        faceY = 0;
        maxHp = hp = 100;
        iframes = hurtFlash = time = spawnDebt = 0;
        upHeld = downHeld = leftHeld = rightHeld = paused = false;
        level = 1;
        xp = kills = 0;
        boss = null;
        dawn = false;
        dawnTimer = 0;
        score = 0;
        over = won = false;
        pendingLevels = 0;
        chestTimer = 0;
        chestGift = null;
        banner = "";
        ticks = 0;
        give(0); // (everyone starts with an ember bolt)
        for (int i = 0; i < 8; i++) spawn(0, -1); // (a few to begin with)
    }

    private void give(int item) {
        if (lv[item] == 0) (item < 6 ? weapons : charms).add(item);
        lv[item]++;
        if (item == 7) {
            maxHp += 20;
            hp += 20;
        }
    }

    // ================================================================ input

    @Override
    public void keyPressed(int key) {
        if (choosing()) {
            if (chestTimer > 0) {
                if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) chestTimer = Math.min(chestTimer, 0.01F);
                return;
            }
            if (up(key)) {
                pick = (pick + choices.size() - 1) % choices.size();
                sfx(Sfx.BLIP);
            } else if (down(key)) {
                pick = (pick + 1) % choices.size();
                sfx(Sfx.BLIP);
            } else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
                take(choices.get(pick));
            } else if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_4 && key - GLFW.GLFW_KEY_1 < choices.size()) {
                take(choices.get(key - GLFW.GLFW_KEY_1));
            }
            holdKey(key, true);
            return;
        }
        if (key == GLFW.GLFW_KEY_P) {
            paused = !paused;
            sfx(Sfx.SELECT);
            return;
        }
        holdKey(key, true);
    }

    @Override
    public void keyReleased(int key) {
        holdKey(key, false);
    }

    private void holdKey(int key, boolean on) {
        if (up(key)) upHeld = on;
        if (down(key)) downHeld = on;
        if (left(key)) leftHeld = on;
        if (right(key)) rightHeld = on;
    }

    @Override
    public void mouseClicked(double x, double y, int button) {
        if (!choosing() || chestTimer > 0) return;
        for (int i = 0; i < choices.size(); i++) {
            int top = cardTop(i);
            if (y >= top && y < top + CARD_H && x >= 8 && x < W - 8) {
                if (pick == i) take(choices.get(i));
                else {
                    pick = i;
                    sfx(Sfx.BLIP);
                }
            }
        }
    }

    private boolean choosing() {
        return !choices.isEmpty() || chestTimer > 0;
    }

    // ================================================================ levelling

    private int need() {
        return level < 20 ? 4 + level * 2 : 44 + (level - 20) * 6;
    }

    private void addXp(int v) {
        float boost = 1 + lv[12] * 0.08F;
        xp += Math.max(1, Math.round(v * boost));
        while (xp >= need()) {
            xp -= need();
            level++;
            pendingLevels++;
        }
        if (pendingLevels > 0 && choices.isEmpty() && chestTimer <= 0) offer();
    }

    private void offer() {
        pendingLevels--;
        choices.clear();
        pick = 0;
        // an awakening ready: it's offered first, in gold
        for (int w : weapons) {
            if (!awake[w] && lv[w] >= 5 && lv[PARTNER[w]] > 0) {
                choices.add(new int[] {w, 1});
                break;
            }
        }
        List<Integer> pool = new ArrayList<>();
        List<Float> weight = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            boolean isWeapon = i < 6;
            int max = isWeapon ? 5 : 5;
            if (lv[i] >= max) continue;
            if (lv[i] == 0 && (isWeapon ? weapons.size() >= 4 : charms.size() >= 4)) continue;
            if (isWeapon && awake[i]) continue;
            pool.add(i);
            weight.add(lv[i] > 0 ? 1.6F : 1.0F); // (what you have comes up more)
        }
        while (choices.size() < 3 && !pool.isEmpty()) {
            float sum = 0;
            for (float w : weight) sum += w;
            float r = random.nextFloat() * sum;
            int k = 0;
            while (k < pool.size() - 1 && (r -= weight.get(k)) > 0) k++;
            choices.add(new int[] {pool.remove(k), 0});
            weight.remove(k);
        }
        if (choices.isEmpty()) { // (all of it maxed: something small)
            choices.add(new int[] {-1, 2});
            choices.add(new int[] {-1, 3});
        }
        sfx(Sfx.LEVELUP);
    }

    private void take(int[] c) {
        switch (c[1]) {
            case 0 -> give(c[0]);
            case 1 -> {
                awake[c[0]] = true;
                banner = AWAKENED[c[0]] + "!";
                bannerTime = 2.5F;
                sfx(Sfx.WIN, 1.0F, 0.8F);
                burst(px, py, 0xFFFFD84A, 30, 60);
            }
            case 2 -> hp = Math.min(maxHp, hp + 40);
            case 3 -> score += 250;
        }
        if (c[1] != 1) sfx(Sfx.SELECT);
        choices.clear();
        if (pendingLevels > 0) offer();
    }

    /** A chest: an awakening if one's ready, else an upgrade - shown off for a moment. */
    private void openChest() {
        int[] gift = null;
        for (int w : weapons) {
            if (!awake[w] && lv[w] >= 5 && lv[PARTNER[w]] > 0) {
                gift = new int[] {w, 1};
                break;
            }
        }
        if (gift == null) {
            List<Integer> have = new ArrayList<>();
            for (int w : weapons) if (lv[w] < 5 && !awake[w]) have.add(w);
            for (int ch : charms) if (lv[ch] < 5) have.add(ch);
            gift = have.isEmpty() ? new int[] {-1, 3} : new int[] {have.get(random.nextInt(have.size())), 0};
        }
        chestGift = gift;
        chestTimer = 2.2F;
        sfx(Sfx.BONUS);
    }

    // ================================================================ the night's creatures

    /** Kinds: 0 gloomling, 1 flitter, 2 bonewalker, 3 spitter, 4 husk, 5 wraith (elite), 6 the warden. */
    private static final float[][] STATS = { // hp, speed, damage, radius, xp
            {8, 21, 6, 3.5F, 1}, {5, 36, 5, 3, 1}, {22, 14, 10, 4.5F, 2}, {18, 13, 8, 4, 3}, {80, 10, 14, 6.5F, 8},
            {420, 17, 16, 7, 25}, {6000, 15, 25, 11, 0}};

    private Enemy spawn(int kind, float angle) {
        if (enemies.size() >= MAX_ENEMIES && kind < 5) return null;
        Enemy e = new Enemy();
        e.kind = kind;
        e.id = nextId++;
        float[] s = STATS[kind];
        float toughen = 1 + time / 60.0F * 0.3F + Math.max(0, time - 150) / 60.0F * 0.55F;
        e.maxHp = e.hp = kind == 6 ? s[0] : s[0] * toughen;
        e.speed = s[1] * (0.9F + random.nextFloat() * 0.2F);
        e.dmg = s[2];
        e.r = s[3];
        e.xp = (int) s[4];
        e.elite = kind >= 5;
        e.phase = random.nextFloat() * 6.28F;
        e.shoot = 1.5F + random.nextFloat() * 2;
        float a = angle >= 0 ? angle : random.nextFloat() * 6.2832F;
        float d = 118 + random.nextFloat() * 20; // (just past the screen's edge)
        e.x = px + (float) Math.cos(a) * d * 1.15F;
        e.y = py + (float) Math.sin(a) * d * 0.85F;
        enemies.add(e);
        return e;
    }

    private void director() {
        float m = time / 60.0F;
        if (time >= RUN) return;
        // a steady stream, thicker every minute
        // (as many about as the hour calls for: topped up quickly when they're thinned out, a trickle more when not)
        float target = 12 + m * 26 + m * m * 4.5F;
        if (boss != null) target *= 0.6F;
        float perSecond = enemies.size() < target ? 4 + m * 3 : 0.5F + m * 0.2F;
        spawnDebt += perSecond * DT;
        while (spawnDebt >= 1) {
            spawnDebt -= 1;
            float r = random.nextFloat();
            int kind;
            if (m < 1) kind = r < 0.8F ? 0 : 1;
            else if (m < 2) kind = r < 0.55F ? 0 : r < 0.8F ? 1 : 2;
            else if (m < 3) kind = r < 0.35F ? 0 : r < 0.55F ? 1 : r < 0.8F ? 2 : 3;
            else kind = r < 0.25F ? 0 : r < 0.42F ? 1 : r < 0.66F ? 2 : r < 0.82F ? 3 : 4;
            spawn(kind, -1);
        }
        // the night's events
        event(0, 60, () -> elite("A WRAITH APPROACHES"));
        event(1, 90, () -> swarm(24, "A SWARM!"));
        event(2, 120, () -> elite("A WRAITH APPROACHES"));
        event(3, 150, () -> ring(2, 26, "THEY CLOSE IN"));
        event(4, 180, () -> elite("TWO WRAITHS!"));
        event(5, 181, () -> spawn(5, -1));
        event(6, 210, () -> swarm(36, "A GREAT SWARM!"));
        event(7, 240, () -> elite("A WRAITH APPROACHES"));
        event(8, 255, () -> ring(4, 20, "THEY CLOSE IN"));
        event(9, BOSS_AT, () -> {
            boss = spawn(6, -1);
            banner = "THE WARDEN WAKES";
            bannerTime = 3.0F;
            sfx(Sfx.RAGE);
            shake = 1.0F;
        });
        event(10, 320, () -> swarm(40, "THE LAST SWARM"));
        event(11, 300, () -> elite(""));
    }

    private void event(int i, float at, Runnable r) {
        if (!eventDone[i] && time >= at) {
            eventDone[i] = true;
            r.run();
        }
    }

    private void elite(String text) {
        spawn(5, -1);
        if (!text.isEmpty()) {
            banner = text;
            bannerTime = 2.2F;
            sfx(Sfx.ROUND, 0.8F, 0.6F);
        }
    }

    /** A line of flitters sweeping across, straight past you. */
    private void swarm(int n, String text) {
        float a = random.nextFloat() * 6.2832F;
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
        for (int i = 0; i < n; i++) {
            Enemy e = spawn(1, -1);
            if (e == null) break;
            float side = (i - n / 2.0F) * 6;
            e.x = px - dx * 130 - dy * side + (random.nextFloat() - 0.5F) * 6;
            e.y = py - dy * 100 + dx * side + (random.nextFloat() - 0.5F) * 6;
            e.kx = dx; // (a heading, kept: they fly straight)
            e.ky = dy;
            e.phase = -1000; // (marks a swarmer)
            e.speed = 46;
        }
        banner = text;
        bannerTime = 2.0F;
        sfx(Sfx.WHOOSH, 0.6F);
    }

    /** A ring of them all round you, walking in. */
    private void ring(int kind, int n, String text) {
        for (int i = 0; i < n; i++) {
            Enemy e = spawn(kind, -1);
            if (e == null) break;
            float a = i * 6.2832F / n;
            e.x = px + (float) Math.cos(a) * 105;
            e.y = py + (float) Math.sin(a) * 80;
        }
        banner = text;
        bannerTime = 2.0F;
        sfx(Sfx.ROUND, 0.7F, 0.6F);
    }

    // ================================================================ a tick

    @Override
    public void tick() {
        ticks++;
        if (sfxGap > 0) sfxGap--;
        if (gemPitchTimer > 0 && --gemPitchTimer == 0) gemPitch = 0;
        if (bannerTime > 0) bannerTime -= DT;
        if (chestTimer > 0) {
            chestTimer -= DT;
            if (chestTimer <= 0) {
                take(chestGift);
                chestGift = null;
                if (pendingLevels > 0 && choices.isEmpty()) offer();
            }
            return;
        }
        if (paused || !choices.isEmpty()) return;
        if (dawn) {
            dawnTimer += DT;
            for (Enemy e : enemies) { // (the light scatters them)
                if (e.hp > 0 && random.nextFloat() < 0.06F) die(e, false);
            }
            enemies.removeIf(e -> e.hp <= 0);
            stepParticles();
            if (dawnTimer > 3.0F) {
                won = true;
                over = true;
            }
            return;
        }
        time += DT;
        if (time >= RUN) {
            dawn = true;
            banner = "DAWN!";
            bannerTime = 3.0F;
            score += 5000;
            sfx(Sfx.WIN);
            return;
        }
        movePlayer();
        director();
        buildGrid();
        weapons();
        moveEnemies();
        buildGrid();
        moveShots();
        collect();
        stepParticles();
        if (lv[7] > 0) hp = Math.min(maxHp, hp + lv[7] * 0.2F * DT);
        if (awake[3]) hp = Math.min(maxHp, hp + 0.6F * DT);
        iframes = Math.max(0, iframes - DT);
        hurtFlash = Math.max(0, hurtFlash - DT * 3);
        shake = Math.max(0, shake - DT * 2.5F);
        if (hp <= 0) {
            hp = 0;
            over = true;
            won = false;
            burst(px, py, 0xFFFFE0A0, 40, 50);
        }
    }

    private float speed() {
        return 44 * (1 + lv[6] * 0.08F);
    }

    /** (the render test, and testing the balance: it plays itself - away from them, toward the light, picking the first card) */
    public static boolean autopilot;

    /** (the render test: the first so many seconds of a night, played straight away) */
    public void skip(float seconds) {
        autopilot = true;
        for (int i = 0; i < seconds * 60 && !over; i++) {
            if (!choices.isEmpty()) take(autoPick());
            if (chestTimer > 0) chestTimer = 0.001F;
            tick();
        }
    }

    /** What the autopilot takes: an awakening, else a weapon, else what's first. */
    public int[] autoPick() {
        for (int[] c : choices) if (c[1] == 1) return c;
        for (int[] c : choices) if (c[1] == 0 && c[0] < 6) return c;
        for (int[] c : choices) if (c[1] == 0 && c[0] == PARTNER[weapons.get(0)]) return c;
        return choices.get(0);
    }

    /** (the render test: the level-up cards shown) */
    public void testLevelUp() {
        autopilot = false;
        pendingLevels++;
        offer();
    }

    private float[] autoDir() {
        float ax = 0, ay = 0;
        for (Enemy e : enemies) {
            float dx = px - e.x, dy = py - e.y, d2 = dx * dx + dy * dy;
            if (d2 > 80 * 80) continue;
            float w = (e.elite ? 3 : 1) / (d2 + 30);
            ax += dx * w;
            ay += dy * w;
        }
        for (Shot s : shots) {
            if (s.kind < 3) continue;
            float dx = px - s.x, dy = py - s.y, d2 = dx * dx + dy * dy;
            if (d2 < 40 * 40) {
                ax += dx * 2 / (d2 + 10);
                ay += dy * 2 / (d2 + 10);
            }
        }
        float danger = (float) Math.sqrt(ax * ax + ay * ay);
        float[] best = null;
        float bd = 90 * 90;
        for (float[] gm : gems) {
            float dx = gm[0] - px, dy = gm[1] - py, d2 = dx * dx + dy * dy;
            if (d2 < bd) {
                bd = d2;
                best = gm;
            }
        }
        if (best != null) {
            float d = (float) Math.sqrt(bd) + 1;
            float want = danger < 0.05F ? 0.08F : 0.015F; // (safe: off to the light)
            ax += (best[0] - px) / d * want;
            ay += (best[1] - py) / d * want;
        }
        ax += (float) Math.cos(time * 0.3F) * 0.004F; // (a slow wander, round and round)
        ay += (float) Math.sin(time * 0.3F) * 0.004F;
        float l = (float) Math.sqrt(ax * ax + ay * ay);
        return l < 1e-5F ? new float[] {0, 0} : new float[] {ax / l, ay / l};
    }

    private void movePlayer() {
        float mx = (rightHeld ? 1 : 0) - (leftHeld ? 1 : 0), my = (downHeld ? 1 : 0) - (upHeld ? 1 : 0);
        if (autopilot) {
            float[] d = autoDir();
            mx = d[0];
            my = d[1];
        }
        float l = (float) Math.sqrt(mx * mx + my * my);
        if (l > 0) {
            mx /= l;
            my /= l;
            px += mx * speed() * DT;
            py += my * speed() * DT;
            faceX = mx;
            faceY = my;
            walkPhase += DT * 9;
        }
    }

    private float might() {
        return 1 + lv[10] * 0.1F;
    }

    private float area() {
        return 1 + lv[11] * 0.1F;
    }

    private float haste() {
        return 1 - lv[9] * 0.08F;
    }

    // ---- the weapons, each on its own clock

    private void weapons() {
        for (int w : weapons) {
            cool[w] -= DT;
            switch (w) {
                case 0 -> ember();
                case 1 -> wisps();
                case 2 -> sickle();
                case 3 -> halo();
                case 4 -> spark();
                case 5 -> frost();
            }
        }
    }

    private void ember() {
        if (cool[0] > 0) return;
        int l = lv[0];
        boolean a = awake[0];
        cool[0] = (a ? 0.62F : l >= 3 ? 0.75F : 0.95F) * haste();
        int n = a ? 4 : 1 + (l >= 2 ? 1 : 0) + (l >= 5 ? 1 : 0);
        List<Enemy> targets = nearest(n);
        for (int i = 0; i < n; i++) {
            float tx, ty;
            if (!targets.isEmpty()) {
                Enemy e = targets.get(i % targets.size());
                tx = e.x - px;
                ty = e.y - py;
            } else {
                tx = faceX;
                ty = faceY;
            }
            float d = (float) Math.sqrt(tx * tx + ty * ty);
            if (d < 0.01F) continue;
            float spread = (i - (n - 1) / 2.0F) * (targets.size() >= n ? 0 : 0.18F);
            float ang = (float) Math.atan2(ty, tx) + spread;
            Shot s = new Shot();
            s.kind = 0;
            s.x = px;
            s.y = py - 2;
            s.vx = (float) Math.cos(ang) * 150;
            s.vy = (float) Math.sin(ang) * 150;
            s.dmg = (a ? 21 : l >= 3 ? 15 : 11) * might();
            s.life = 1.2F;
            s.r = (a ? 3 : 2) * area();
            s.pierce = a ? 2 : l >= 4 ? 1 : 0;
            shots.add(s);
        }
        if (sfxGap == 0) {
            sfx(Sfx.EMBER, 1.0F + random.nextFloat() * 0.2F, 0.35F);
        }
    }

    private void wisps() {
        int l = lv[1];
        boolean a = awake[1];
        float spin = (a ? 4.2F : l >= 5 ? 3.4F : 2.6F);
        wispAngle += spin * DT;
        if (cool[1] > 0) return;
        cool[1] = 0.05F;
        float dmg = (a ? 16 : l >= 3 ? 10 : 7) * might();
        for (float[] w : wispSpots()) {
            float wr = 4.5F * area();
            for (Enemy e : near(w[0], w[1], wr + 8)) {
                if (e.hitCool > 0) continue;
                float dx = e.x - w[0], dy = e.y - w[1];
                if (dx * dx + dy * dy < (wr + e.r) * (wr + e.r)) {
                    e.hitCool = 0.45F;
                    hurt(e, dmg, e.x - px, e.y - py, 2.5F);
                }
            }
        }
    }

    private List<float[]> wispSpots() {
        List<float[]> out = new ArrayList<>();
        if (lv[1] == 0) return out;
        int l = lv[1];
        boolean a = awake[1];
        int n = a ? 5 : 2 + (l >= 2 ? 1 : 0) + (l >= 4 ? 1 : 0);
        float rad = (a ? 26 : l >= 3 ? 23 : 20) * area();
        for (int i = 0; i < n; i++) {
            float ang = wispAngle + i * 6.2832F / n;
            out.add(new float[] {px + (float) Math.cos(ang) * rad, py + (float) Math.sin(ang) * rad * 0.85F});
        }
        if (a) { // (an inner ring, the other way)
            for (int i = 0; i < 4; i++) {
                float ang = -wispAngle * 1.3F + i * 6.2832F / 4;
                out.add(new float[] {px + (float) Math.cos(ang) * rad * 0.55F, py + (float) Math.sin(ang) * rad * 0.47F});
            }
        }
        return out;
    }

    private void sickle() {
        if (awake[2]) { // four blades always circling, wide
            if (cool[2] > 0) return;
            cool[2] = 0.05F;
            float rad = 34 * area();
            for (int i = 0; i < 4; i++) {
                float ang = ticks * 0.07F + i * 1.5708F;
                float wx = px + (float) Math.cos(ang) * rad, wy = py + (float) Math.sin(ang) * rad * 0.8F;
                for (Enemy e : near(wx, wy, 14)) {
                    if (e.hitCool > 0) continue;
                    float dx = e.x - wx, dy = e.y - wy;
                    if (dx * dx + dy * dy < (7 + e.r) * (7 + e.r)) {
                        e.hitCool = 0.35F;
                        hurt(e, 34 * might(), e.x - px, e.y - py, 4);
                    }
                }
            }
            return;
        }
        if (cool[2] > 0) return;
        int l = lv[2];
        cool[2] = 1.6F * haste();
        int n = 1 + (l >= 3 ? 1 : 0) + (l >= 5 ? 1 : 0);
        for (int i = 0; i < n; i++) {
            float ang = (float) Math.atan2(faceY, faceX) + (i - (n - 1) / 2.0F) * 0.5F;
            Shot s = new Shot();
            s.kind = 1;
            s.x = px;
            s.y = py;
            float sp = l >= 4 ? 135 : 115;
            s.vx = (float) Math.cos(ang) * sp;
            s.vy = (float) Math.sin(ang) * sp;
            s.dmg = (l >= 4 ? 26 : l >= 2 ? 19 : 14) * might();
            s.life = 2.4F;
            s.r = 5 * area();
            s.pierce = 999;
            shots.add(s);
        }
        sfx(Sfx.WHOOSH, 1.3F, 0.4F);
    }

    private void halo() {
        haloTick -= DT;
        if (haloTick > 0) return;
        haloTick = 0.4F;
        float r = haloRadius();
        int l = lv[3];
        float dmg = (awake[3] ? 12 : l >= 5 ? 8 : l >= 3 ? 6 : 4) * might();
        for (Enemy e : near(px, py, r + 8)) {
            float dx = e.x - px, dy = e.y - py;
            if (dx * dx + dy * dy < (r + e.r) * (r + e.r)) {
                hurt(e, dmg, dx, dy, l >= 4 || awake[3] ? 3 : 1);
                if (awake[3]) hp = Math.min(maxHp, hp + 0.15F);
            }
        }
    }

    private float haloRadius() {
        int l = lv[3];
        return (awake[3] ? 34 : l >= 4 ? 27 : l >= 2 ? 23 : 18) * area();
    }

    private void spark() {
        if (cool[4] > 0) return;
        int l = lv[4];
        boolean a = awake[4];
        cool[4] = (a ? 1.0F : l >= 4 ? 1.5F : 2.1F) * haste();
        int strikes = a ? 3 : 1, jumps = a ? 6 : 1 + (l >= 2 ? 1 : 0) + (l >= 5 ? 2 : 0);
        float dmg = (a ? 34 : l >= 3 ? 24 : 17) * might();
        List<Enemy> seen = onScreen();
        if (seen.isEmpty()) return;
        for (int s = 0; s < strikes; s++) {
            Enemy at = seen.get(random.nextInt(seen.size()));
            bolts.add(new float[] {at.x + (random.nextFloat() - 0.5F) * 20, at.y - 90, at.x, at.y, 0.18F});
            java.util.Set<Integer> hit = new java.util.HashSet<>();
            for (int j = 0; j <= jumps && at != null; j++) {
                hurt(at, dmg, 0, 0, 0);
                hit.add(at.id);
                Enemy next = null;
                float best = (40 * area()) * (40 * area());
                for (Enemy e : near(at.x, at.y, 40 * area())) {
                    if (hit.contains(e.id) || e.hp <= 0) continue;
                    float dx = e.x - at.x, dy = e.y - at.y, d = dx * dx + dy * dy;
                    if (d < best) {
                        best = d;
                        next = e;
                    }
                }
                if (next != null) bolts.add(new float[] {at.x, at.y, next.x, next.y, 0.15F});
                at = next;
            }
        }
        sfx(Sfx.ELECTRIC, 1.0F + random.nextFloat() * 0.3F, 0.45F);
    }

    private void frost() {
        if (cool[5] > 0) return;
        int l = lv[5];
        boolean a = awake[5];
        cool[5] = (a ? 1.4F : 1.8F) * haste();
        int n = a ? 16 : 3 + (l >= 2 ? 2 : 0) + (l >= 4 ? 2 : 0);
        float base = (float) Math.atan2(faceY, faceX);
        for (int i = 0; i < n; i++) {
            float ang = a ? i * 6.2832F / n : base + (i - (n - 1) / 2.0F) * 0.16F;
            Shot s = new Shot();
            s.kind = 2;
            s.x = px;
            s.y = py - 1;
            s.vx = (float) Math.cos(ang) * 120;
            s.vy = (float) Math.sin(ang) * 120;
            s.dmg = (a ? 14 : l >= 3 ? 9 : 6) * might();
            s.life = 0.7F;
            s.r = 2 * area();
            s.pierce = a ? 2 : 0;
            shots.add(s);
        }
        sfx(Sfx.FROST, 1.0F + random.nextFloat() * 0.2F, 0.4F);
    }

    // ---- finding them

    private List<Enemy> nearest(int n) {
        List<Enemy> out = new ArrayList<>();
        float[] best = new float[n];
        java.util.Arrays.fill(best, Float.MAX_VALUE);
        Enemy[] pick = new Enemy[n];
        for (Enemy e : enemies) {
            float dx = e.x - px, dy = e.y - py, d = dx * dx + dy * dy;
            if (d > 130 * 130) continue;
            for (int i = 0; i < n; i++) {
                if (d < best[i]) {
                    for (int k = n - 1; k > i; k--) {
                        best[k] = best[k - 1];
                        pick[k] = pick[k - 1];
                    }
                    best[i] = d;
                    pick[i] = e;
                    break;
                }
            }
        }
        for (Enemy e : pick) if (e != null) out.add(e);
        return out;
    }

    private List<Enemy> onScreen() {
        List<Enemy> out = new ArrayList<>();
        for (Enemy e : enemies) if (Math.abs(e.x - px) < W / 2.0F - 4 && Math.abs(e.y - py) < H / 2.0F - 4 && e.hp > 0) out.add(e);
        return out;
    }

    // a grid of who's where (16 px cells round the player), for what's near what
    private static final int GRID = 40, CELL = 16;
    private final int[] head = new int[GRID * GRID];
    private int[] next = new int[MAX_ENEMIES + 8];
    private float gridX, gridY;

    private void buildGrid() {
        java.util.Arrays.fill(head, -1);
        if (next.length < enemies.size()) next = new int[enemies.size() + 32];
        gridX = px - GRID * CELL / 2.0F;
        gridY = py - GRID * CELL / 2.0F;
        for (int i = 0; i < enemies.size(); i++) {
            int c = cell(enemies.get(i).x, enemies.get(i).y);
            if (c < 0) continue;
            next[i] = head[c];
            head[c] = i;
        }
    }

    private int cell(float x, float y) {
        int cx = (int) Math.floor((x - gridX) / CELL), cy = (int) Math.floor((y - gridY) / CELL);
        return cx < 0 || cy < 0 || cx >= GRID || cy >= GRID ? -1 : cy * GRID + cx;
    }

    private final List<Enemy> nearBuf = new ArrayList<>();

    private List<Enemy> near(float x, float y, float r) {
        nearBuf.clear();
        int c0x = (int) Math.floor((x - r - gridX) / CELL), c1x = (int) Math.floor((x + r - gridX) / CELL);
        int c0y = (int) Math.floor((y - r - gridY) / CELL), c1y = (int) Math.floor((y + r - gridY) / CELL);
        for (int cy = Math.max(0, c0y); cy <= Math.min(GRID - 1, c1y); cy++) {
            for (int cx = Math.max(0, c0x); cx <= Math.min(GRID - 1, c1x); cx++) {
                for (int i = head[cy * GRID + cx]; i >= 0; i = next[i]) {
                    if (i < enemies.size() && enemies.get(i).hp > 0) nearBuf.add(enemies.get(i));
                }
            }
        }
        return new ArrayList<>(nearBuf);
    }

    // ---- them moving

    private void moveEnemies() {
        buildGrid();
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.hp <= 0) continue;
            e.flash = Math.max(0, e.flash - DT * 6);
            e.hitCool = Math.max(0, e.hitCool - DT);
            e.slow = Math.max(0, e.slow - DT);
            e.frozen = Math.max(0, e.frozen - DT);
            float dx = px - e.x, dy = py - e.y, d = (float) Math.sqrt(dx * dx + dy * dy) + 0.001F;
            float sp = e.speed * (e.frozen > 0 ? 0 : e.slow > 0 ? 0.45F : 1);
            float vx, vy;
            if (e.phase <= -999) { // a swarmer: straight on, gone when it's far
                vx = e.kx * sp;
                vy = e.ky * sp;
                if (d > 240) {
                    e.hp = 0;
                    continue;
                }
            } else {
                vx = dx / d * sp;
                vy = dy / d * sp;
                if (e.kind == 1) { // flitters weave
                    e.phase += DT * 7;
                    float w = (float) Math.sin(e.phase) * 0.8F;
                    vx += -dy / d * sp * w;
                    vy += dx / d * sp * w;
                } else if (e.kind == 3) { // spitters keep their distance, and spit
                    if (d < 55) {
                        vx = -vx * 0.6F;
                        vy = -vy * 0.6F;
                    } else if (d < 70) {
                        vx = -dy / d * sp * 0.6F;
                        vy = dx / d * sp * 0.6F;
                    }
                    e.shoot -= DT;
                    if (e.shoot <= 0 && d < 110 && e.frozen <= 0) {
                        e.shoot = 3.0F;
                        Shot s = new Shot();
                        s.kind = 3;
                        s.x = e.x;
                        s.y = e.y;
                        s.vx = dx / d * 55;
                        s.vy = dy / d * 55;
                        s.dmg = 9;
                        s.life = 3;
                        s.r = 2;
                        shots.add(s);
                    }
                } else if (e.kind == 6) { // the warden: rings of orbs, now and then a charge
                    e.shoot -= DT;
                    if (e.shoot <= 0) {
                        e.shoot = 3.2F;
                        int n = e.hp < e.maxHp / 2 ? 16 : 12;
                        float off = random.nextFloat();
                        for (int k = 0; k < n; k++) {
                            float a = (k + off) * 6.2832F / n;
                            Shot s = new Shot();
                            s.kind = 4;
                            s.x = e.x;
                            s.y = e.y;
                            s.vx = (float) Math.cos(a) * 42;
                            s.vy = (float) Math.sin(a) * 42;
                            s.dmg = 12;
                            s.life = 5;
                            s.r = 3;
                            shots.add(s);
                        }
                        sfx(Sfx.KI, 0.6F, 0.5F);
                    }
                    e.phase += DT;
                    if ((int) (e.phase / 6) % 2 == 1 && e.phase % 6 < 1.2F) {
                        vx *= 3.2F; // (a lunge)
                        vy *= 3.2F;
                    }
                }
            }
            // knocked back
            vx += e.kx * (e.phase <= -999 ? 0 : 1);
            vy += e.ky * (e.phase <= -999 ? 0 : 1);
            if (e.phase > -999) {
                e.kx *= 0.82F;
                e.ky *= 0.82F;
            }
            // not on top of each other
            int c = cell(e.x, e.y);
            if (c >= 0) {
                int cx = c % GRID, cy = c / GRID;
                for (int oy = -1; oy <= 1; oy++) {
                    for (int ox = -1; ox <= 1; ox++) {
                        int nx = cx + ox, ny = cy + oy;
                        if (nx < 0 || ny < 0 || nx >= GRID || ny >= GRID) continue;
                        for (int j = head[ny * GRID + nx]; j >= 0; j = next[j]) {
                            if (j == i || j >= enemies.size()) continue;
                            Enemy o = enemies.get(j);
                            float ddx = e.x - o.x, ddy = e.y - o.y, min = (e.r + o.r) * 0.8F;
                            float dd = ddx * ddx + ddy * ddy;
                            if (dd < min * min && dd > 0.0001F) {
                                float dl = (float) Math.sqrt(dd), push = (min - dl) / min * 30;
                                if (e.kind == 6) push *= 0.1F;
                                vx += ddx / dl * push;
                                vy += ddy / dl * push;
                            }
                        }
                    }
                }
            }
            e.x += vx * DT;
            e.y += vy * DT;
            // too far behind: brought round ahead of you again
            if (d > 230 && e.phase > -999 && e.kind != 6) {
                float a = (float) Math.atan2(faceY, faceX) + (random.nextFloat() - 0.5F) * 1.4F;
                e.x = px + (float) Math.cos(a) * 125;
                e.y = py + (float) Math.sin(a) * 95;
            }
            // touching you
            if (d < e.r + 3.5F && iframes <= 0) {
                hp -= e.dmg;
                iframes = 0.45F;
                hurtFlash = 1;
                shake = Math.max(shake, 0.35F);
                sfx(Sfx.HURT, 1.0F, 0.7F);
            }
        }
        enemies.removeIf(e -> e.hp <= 0);
    }

    private void moveShots() {
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot s = shots.get(i);
            s.age += DT;
            s.life -= DT;
            if (s.kind == 1) { // the sickle slows, turns round, comes back to you
                float back = s.age > 0.55F ? 1 : 0;
                if (back > 0) {
                    float dx = px - s.x, dy = py - s.y, d = (float) Math.sqrt(dx * dx + dy * dy) + 0.01F;
                    s.vx += dx / d * 520 * DT;
                    s.vy += dy / d * 520 * DT;
                    float v = (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy);
                    if (v > 170) {
                        s.vx *= 170 / v;
                        s.vy *= 170 / v;
                    }
                    if (d < 6 && s.age > 0.8F) s.life = 0;
                    if (s.age > 0.6F && s.age < 0.65F) s.hit.clear(); // (it can hit them again on the way back)
                } else {
                    s.vx *= 0.965F;
                    s.vy *= 0.965F;
                }
            }
            s.x += s.vx * DT;
            s.y += s.vy * DT;
            if (s.kind >= 3) { // theirs: at you
                float dx = s.x - px, dy = s.y - py;
                if (dx * dx + dy * dy < (s.r + 3) * (s.r + 3) && iframes <= 0) {
                    hp -= s.dmg;
                    iframes = 0.45F;
                    hurtFlash = 1;
                    shake = Math.max(shake, 0.3F);
                    sfx(Sfx.HURT, 1.1F, 0.6F);
                    s.life = 0;
                }
            } else {
                for (Enemy e : near(s.x, s.y, s.r + 12)) {
                    if (s.hit.contains(e.id)) continue;
                    float dx = e.x - s.x, dy = e.y - s.y;
                    if (dx * dx + dy * dy < (s.r + e.r) * (s.r + e.r)) {
                        s.hit.add(e.id);
                        hurt(e, s.dmg, s.vx, s.vy, s.kind == 1 ? 3 : 1.5F);
                        if (s.kind == 2) {
                            if (awake[5]) e.frozen = 1.2F;
                            else e.slow = lv[5] >= 5 ? 2.5F : 1.5F;
                        }
                        if (s.kind == 0 && awake[0]) { // sunfire: it bursts
                            for (Enemy o : near(e.x, e.y, 14 * area())) {
                                if (o != e) hurt(o, s.dmg * 0.35F, o.x - e.x, o.y - e.y, 2);
                            }
                            burst(e.x, e.y, 0xFFFFB040, 8, 40);
                        }
                        if (s.pierce-- <= 0) {
                            s.life = 0;
                            break;
                        }
                    }
                }
            }
            if (s.life <= 0) shots.remove(i);
        }
        for (int i = bolts.size() - 1; i >= 0; i--) {
            bolts.get(i)[4] -= DT;
            if (bolts.get(i)[4] <= 0) bolts.remove(i);
        }
    }

    private void hurt(Enemy e, float dmg, float fromX, float fromY, float knock) {
        if (e.hp <= 0) return;
        boolean crit = random.nextFloat() < 0.04F + lv[12] * 0.02F;
        if (crit) dmg *= 2;
        e.hp -= dmg;
        e.flash = 1;
        float l = (float) Math.sqrt(fromX * fromX + fromY * fromY);
        if (l > 0.01F && knock > 0 && e.kind < 5 && e.phase > -999) {
            e.kx += fromX / l * knock * 22;
            e.ky += fromY / l * knock * 22;
        }
        if (numbers.size() < 40) numbers.add(new float[] {e.x, e.y - e.r - 2, Math.round(dmg), 0.6F, crit ? 1 : 0});
        if (sfxGap == 0) {
            sfx(Sfx.HIT_LIGHT, 1.3F + random.nextFloat() * 0.3F, 0.18F);
            sfxGap = 3;
        }
        if (e.hp <= 0) die(e, true);
    }

    private void die(Enemy e, boolean drops) {
        e.hp = 0;
        int colour = BODY[e.kind];
        burst(e.x, e.y, colour, e.elite ? 24 : 6, e.elite ? 50 : 30);
        if (!drops) return;
        kills++;
        score += e.kind == 6 ? 3000 : e.elite ? 200 : 10 + e.xp * 2;
        if (e.kind == 6) {
            boss = null;
            banner = "THE WARDEN FALLS";
            bannerTime = 3.0F;
            sfx(Sfx.KO, 1.0F, 0.8F);
            shake = 1;
            for (int k = 0; k < 30; k++) gems.add(new float[] {e.x + (random.nextFloat() - 0.5F) * 30, e.y + (random.nextFloat() - 0.5F) * 30, 0, 10});
            pickups.add(pickupAt(2, e.x, e.y));
            return;
        }
        if (e.elite) {
            pickups.add(pickupAt(2, e.x, e.y));
            sfx(Sfx.CRUSH, 0.9F, 0.6F);
        }
        if (e.phase > -999 || random.nextFloat() < 0.4F) {
            if (gems.size() > 300) { // (too many on the ground: this one's light joins one already there)
                gems.get(random.nextInt(gems.size()))[3] += e.xp;
            } else {
                gems.add(new float[] {e.x, e.y, 0, e.xp});
            }
        }
        float luck = 1 + lv[12] * 0.15F;
        float r = random.nextFloat();
        if (r < 0.006F * luck) pickups.add(pickupAt(0, e.x, e.y));
        else if (r < 0.008F * luck) pickups.add(pickupAt(1, e.x, e.y));
    }

    private Pickup pickupAt(int kind, float x, float y) {
        Pickup p = new Pickup();
        p.kind = kind;
        p.x = x;
        p.y = y;
        return p;
    }

    private void collect() {
        float reach = 30 * (1 + lv[8] * 0.35F);
        int gained = 0;
        for (int i = gems.size() - 1; i >= 0; i--) {
            float[] p = gems.get(i);
            float dx = px - p[0], dy = py - p[1], d2 = dx * dx + dy * dy;
            if (p[2] <= 0 && d2 < reach * reach * 4) { // (light drifts toward the lantern from further off, slowly)
                float d = (float) Math.sqrt(d2) + 0.01F;
                p[0] += dx / d * 16 * DT;
                p[1] += dy / d * 16 * DT;
            }
            if (p[2] > 0 || d2 < reach * reach) {
                p[2] = Math.min(1, p[2] + DT * 3);
                float d = (float) Math.sqrt(d2) + 0.01F, sp = 60 + p[2] * 160;
                p[0] += dx / d * sp * DT;
                p[1] += dy / d * sp * DT;
                if (d < 4) {
                    gained += (int) p[3];
                    gems.remove(i);
                }
            }
        }
        if (gained > 0) {
            score += gained;
            if (sfxGap <= 1) {
                sfx(Sfx.GEM, 1.0F + Math.min(gemPitch, 12) * 0.05F, 0.3F);
                gemPitch++;
                gemPitchTimer = 40;
            }
            addXp(gained);
        }
        for (int i = pickups.size() - 1; i >= 0; i--) {
            Pickup p = pickups.get(i);
            p.age += DT;
            float dx = px - p.x, dy = py - p.y;
            if (dx * dx + dy * dy < 7 * 7) {
                pickups.remove(i);
                switch (p.kind) {
                    case 0 -> {
                        hp = Math.min(maxHp, hp + 30);
                        sfx(Sfx.CATCH, 1.2F, 0.6F);
                    }
                    case 1 -> {
                        for (float[] g : gems) g[2] = 0.01F;
                        sfx(Sfx.POWER, 1.0F, 0.6F);
                    }
                    case 2 -> openChest();
                }
            }
        }
    }

    private void burst(float x, float y, int colour, int n, float speed) {
        for (int i = 0; i < n && particles.size() < 400; i++) {
            float a = random.nextFloat() * 6.2832F, s = speed * (0.3F + random.nextFloat() * 0.7F);
            particles.add(new float[] {x, y, (float) Math.cos(a) * s, (float) Math.sin(a) * s, 0.3F + random.nextFloat() * 0.35F, colour,
                    random.nextFloat() < 0.3F ? 2 : 1});
        }
    }

    private void stepParticles() {
        for (int i = particles.size() - 1; i >= 0; i--) {
            float[] p = particles.get(i);
            p[0] += p[2] * DT;
            p[1] += p[3] * DT;
            p[2] *= 0.92F;
            p[3] *= 0.92F;
            p[4] -= DT;
            if (p[4] <= 0) particles.remove(i);
        }
        for (int i = numbers.size() - 1; i >= 0; i--) {
            float[] n = numbers.get(i);
            n[1] -= 12 * DT;
            n[3] -= DT;
            if (n[3] <= 0) numbers.remove(i);
        }
    }

    @Override
    public String status() {
        int left = Math.max(0, (int) Math.ceil(RUN - time));
        return String.format("LV%d  %d:%02d", level, left / 60, left % 60);
    }

    // ================================================================ drawing

    private static final int[] BODY = {0xFF7A4BD8, 0xFF5AC8C8, 0xFFD8D2C0, 0xFF6ACB3A, 0xFF8A5A3A, 0xFFA8D8FF, 0xFF3A2A5A};

    /** The creatures' pictures: two frames each (rows of letters: a colour each, '.' clear). */
    private static final String[][][] ART = {
            { // gloomling: a shadow blob with eyes
                    {"..###..", ".#####.", "##e#e##", "#######", "#######", ".#.#.#."},
                    {"..###..", ".#####.", "##e#e##", "#######", "#######", "#.#.#.#"}},
            { // flitter: wings up, wings down
                    {"w.....w", "ww.#.ww", ".w###w.", "..#e#..", "...#..."},
                    {".......", "...#...", "ww###ww", "w.#e#.w", "...#..."}},
            { // bonewalker
                    {".###.", "#e#e#", ".###.", "..#..", "#####", "..#..", ".#.#.", ".#..#"},
                    {".###.", "#e#e#", ".###.", "..#..", "#####", "..#..", ".#.#.", "#..#."}},
            { // spitter: a bulb with a mouth
                    {"..##..", ".####.", "#e##e#", "##mm##", ".####.", "#.##.#"},
                    {"..##..", ".####.", "#e##e#", "##mm##", ".####.", ".#..#."}},
            { // husk: big and slow
                    {"..#####..", ".#######.", "##e###e##", "#########", "####m####", "#########", ".#######.", ".##...##."},
                    {"..#####..", ".#######.", "##e###e##", "#########", "####m####", "#########", ".#######.", "##.....##"}},
            { // wraith: a hooded drifting ghost
                    {"...###...", "..#####..", ".##e#e##.", ".#######.", "#########", "#########", "#.#.#.#.#", "..#...#.."},
                    {"...###...", "..#####..", ".##e#e##.", ".#######.", "#########", "#########", ".#.#.#.#.", "#...#...#"}},
            { // the warden: a crowned hulk
                    {"y...y...y", "yy.yyy.yy", ".#######.", "##e###e##", "#########", "###mmm###", "#########", "##.###.##", "##.....##"},
                    {"y...y...y", "yy.yyy.yy", ".#######.", "##e###e##", "#########", "###mmm###", "#########", "##.###.##", ".##...##."}}};

    /** The lantern-bearer: a hooded figure, a lantern in hand; facing right (flipped for left), two steps. */
    private static final String[][] HERO = {
            {"..hhh...", ".hhhhh..", ".hsshh..", ".hssh...", "ccccc.l.", "ccccccL.", "ccccc.l.", ".c..c..."},
            {"..hhh...", ".hhhhh..", ".hsshh..", ".hssh...", "ccccc.l.", "ccccccL.", "ccccc.l.", "..cc...."}};

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float partialTick) {
        float sx = 0, sy = 0;
        if (shake > 0) {
            sx = (random.nextFloat() - 0.5F) * shake * 4;
            sy = (random.nextFloat() - 0.5F) * shake * 4;
        }
        float camX = px - W / 2.0F + sx, camY = py - H / 2.0F - 4 + sy;
        floor(g, x0, y0, camX, camY);
        // light on the ground
        for (float[] p : gems) {
            int gx = Math.round(p[0] - camX), gy = Math.round(p[1] - camY);
            if (gx < -2 || gy < -2 || gx > W + 2 || gy > H + 2) continue;
            int c = p[3] >= 10 ? 0xFFFF5A7A : p[3] >= 3 ? 0xFF5AFF8A : 0xFF5AB8FF;
            g.fill(x0 + gx, y0 + gy - 1, x0 + gx + 1, y0 + gy + 2, c);
            g.fill(x0 + gx - 1, y0 + gy, x0 + gx + 2, y0 + gy + 1, c);
            if ((ticks / 8 + gx) % 6 == 0) g.fill(x0 + gx, y0 + gy, x0 + gx + 1, y0 + gy + 1, 0xFFFFFFFF);
        }
        for (Pickup p : pickups) {
            int qx = Math.round(p.x - camX), qy = Math.round(p.y - camY - (float) Math.sin(p.age * 4) * 1.5F);
            if (qx < -6 || qy < -6 || qx > W + 6 || qy > H + 6) {
                if (p.kind == 2) arrow(g, x0, y0, p.x - px, p.y - py, 0xFFFFD84A);
                continue;
            }
            drawIcon(g, x0 + qx - 3, y0 + qy - 3, p.kind == 0 ? PICKUP_HEART : p.kind == 1 ? PICKUP_MAGNET : PICKUP_CHEST, 1);
        }
        // the halo under everything that walks
        if (lv[3] > 0) ring(g, x0, y0, px - camX, py - camY, haloRadius(), awake[3] ? 0x40FFE88A : 0x30FFD8A0, 0x80FFE8A0);
        // them, top to bottom (the lower ones in front)
        enemies.sort((a, b) -> Float.compare(a.y, b.y));
        int heroY = Math.round(py - camY);
        boolean heroDrawn = false;
        for (Enemy e : enemies) {
            if (!heroDrawn && e.y > py) {
                hero(g, x0, y0, camX, camY);
                heroDrawn = true;
            }
            enemy(g, x0, y0, e, camX, camY);
        }
        if (!heroDrawn) hero(g, x0, y0, camX, camY);
        // the weapons
        for (float[] w : wispSpots()) {
            int wx = Math.round(w[0] - camX), wy = Math.round(w[1] - camY);
            int core = awake[1] ? 0xFFFFC8F0 : 0xFFE8FFF8, halo = awake[1] ? 0x66FF7AD9 : 0x6688FFE8;
            g.fill(x0 + wx - 2, y0 + wy - 1, x0 + wx + 3, y0 + wy + 2, halo);
            g.fill(x0 + wx - 1, y0 + wy - 2, x0 + wx + 2, y0 + wy + 3, halo);
            g.fill(x0 + wx, y0 + wy, x0 + wx + 1, y0 + wy + 1, core);
            if (awake[1]) { // (moth wings, flapping)
                int f = (ticks / 3) % 2;
                g.fill(x0 + wx - 2, y0 + wy - 1 - f, x0 + wx, y0 + wy, 0xAAFF7AD9);
                g.fill(x0 + wx + 1, y0 + wy - 1 - f, x0 + wx + 3, y0 + wy, 0xAAFF7AD9);
            }
        }
        if (awake[2]) {
            float rad = 34 * area();
            for (int i = 0; i < 4; i++) {
                float ang = ticks * 0.07F + i * 1.5708F;
                sickleAt(g, x0, y0, px + (float) Math.cos(ang) * rad - camX, py + (float) Math.sin(ang) * rad * 0.8F - camY, ticks * 0.5F + i, true);
            }
        }
        for (Shot s : shots) shot(g, x0, y0, s, camX, camY);
        for (float[] b : bolts) bolt(g, x0, y0, b, camX, camY);
        for (float[] p : particles) {
            int qx = Math.round(p[0] - camX), qy = Math.round(p[1] - camY), sz = (int) p[6];
            int a = Math.round(255 * Math.min(1, p[4] * 3));
            g.fill(x0 + qx, y0 + qy, x0 + qx + sz, y0 + qy + sz, (a << 24) | ((int) p[5] & 0xFFFFFF));
        }
        // the dark, the lantern's light round you
        darkness(g, x0, y0, px - camX, py - camY - 2);
        // eyes in the dark: theirs glow through it
        for (Enemy e : enemies) {
            int ex = Math.round(e.x - camX), ey = Math.round(e.y - camY);
            float dx = e.x - px, dy = e.y - py;
            if (dx * dx + dy * dy < 50 * 50 || ex < 0 || ey < 0 || ex > W || ey > H) continue;
            int col = e.elite ? 0xFFFFE060 : 0xFFFF5040;
            int w = e.kind == 4 || e.kind >= 5 ? 2 : 1;
            int top = ey - (int) (e.r * 0.5F);
            g.fill(x0 + ex - 1 - w, y0 + top, x0 + ex - 1, y0 + top + 1, col);
            g.fill(x0 + ex + 1, y0 + top, x0 + ex + 1 + w, y0 + top + 1, col);
        }
        for (float[] n : numbers) {
            int a = Math.round(255 * Math.min(1, n[3] * 3));
            int col = n[4] > 0 ? 0xFFFFD84A : 0xFFFFFFFF;
            tinyNumber(g, x0 + Math.round(n[0] - camX), y0 + Math.round(n[1] - camY), (int) n[2], (a << 24) | (col & 0xFFFFFF));
        }
        // your health, under you
        int hx = Math.round(px - camX), hy = heroY + 6;
        g.fill(x0 + hx - 7, y0 + hy, x0 + hx + 7, y0 + hy + 2, 0xFF300810);
        g.fill(x0 + hx - 7, y0 + hy, x0 + hx - 7 + Math.round(14 * hp / maxHp), y0 + hy + 2, hp / maxHp < 0.3F && (ticks / 6) % 2 == 0 ? 0xFFFFFFFF : 0xFFFF3A4A);
        if (hurtFlash > 0) g.fill(x0, y0, x0 + W, y0 + H, (Math.round(hurtFlash * 60) << 24) | 0xFF0000);
        if (dawn) g.fill(x0, y0, x0 + W, y0 + H, (Math.round(Math.min(1, dawnTimer / 3) * 150) << 24) | 0xFFE8B0);
        hud(g, font, x0, y0);
        if (chestTimer > 0) drawChest(g, font, x0, y0);
        else if (!choices.isEmpty()) drawChoices(g, font, x0, y0);
        else if (paused) drawPaused(g, font, x0, y0);
    }

    /** The ground: dark grass, tufts, stones, the odd flower, graves and dead trees here and there. */
    private void floor(GuiGraphics g, int x0, int y0, float camX, float camY) {
        g.fill(x0, y0, x0 + W, y0 + H, 0xFF18201A);
        int c0x = (int) Math.floor(camX / 16) - 1, c0y = (int) Math.floor(camY / 16) - 1;
        for (int cy = c0y; cy < c0y + H / 16 + 3; cy++) {
            for (int cx = c0x; cx < c0x + W / 16 + 3; cx++) {
                int h = hash(cx, cy);
                int bx = Math.round(cx * 16 - camX), by = Math.round(cy * 16 - camY);
                if ((h & 3) == 0) g.fill(x0 + bx, y0 + by, x0 + bx + 16, y0 + by + 16, 0xFF1B2420); // (patches)
                for (int k = 0; k < 3; k++) {
                    int hk = hash(h, k);
                    int ox = bx + (hk & 15), oy = by + (hk >> 4 & 15), what = hk >> 8 & 15;
                    if (ox < -2 || oy < -2 || ox > W + 2 || oy > H + 2) continue;
                    if (what < 6) { // a tuft
                        g.fill(x0 + ox, y0 + oy, x0 + ox + 1, y0 + oy + 2, 0xFF2A3A28);
                        g.fill(x0 + ox + 2, y0 + oy - 1, x0 + ox + 3, y0 + oy + 2, 0xFF2A3A28);
                    } else if (what < 8) { // a stone
                        g.fill(x0 + ox, y0 + oy, x0 + ox + 2, y0 + oy + 1, 0xFF3A3E44);
                    } else if (what == 8) { // a flower
                        g.fill(x0 + ox, y0 + oy, x0 + ox + 1, y0 + oy + 1, (hk & 1) == 0 ? 0xFF8A5AAA : 0xFFB0A040);
                    }
                }
                if ((h >> 12 & 63) == 0) grave(g, x0 + bx + 4, y0 + by + 3);
                else if ((h >> 12 & 63) == 1) deadTree(g, x0 + bx + 6, y0 + by + 2);
            }
        }
    }

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7FFFFFFF;
    }

    private void grave(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 5, y + 1, 0xFF4A4E58);
        g.fill(x, y + 1, x + 6, y + 8, 0xFF4A4E58);
        g.fill(x + 2, y + 2, x + 4, y + 3, 0xFF2E3138);
        g.fill(x + 1, y + 4, x + 5, y + 5, 0xFF2E3138);
        g.fill(x - 1, y + 8, x + 7, y + 9, 0xFF22301E);
    }

    private void deadTree(GuiGraphics g, int x, int y) {
        int c = 0xFF2E2620;
        g.fill(x + 2, y + 2, x + 4, y + 12, c);
        g.fill(x, y + 3, x + 2, y + 4, c);
        g.fill(x - 1, y + 1, x, y + 3, c);
        g.fill(x + 4, y + 5, x + 6, y + 6, c);
        g.fill(x + 6, y + 3, x + 7, y + 5, c);
        g.fill(x + 1, y, x + 2, y + 3, c);
    }

    private void hero(GuiGraphics g, int x0, int y0, float camX, float camY) {
        int hx = Math.round(px - camX) - 4, hy = Math.round(py - camY) - 6;
        boolean flip = faceX < 0;
        boolean moving = upHeld || downHeld || leftHeld || rightHeld || autopilot;
        String[] art = HERO[moving && ((int) walkPhase) % 2 == 1 ? 1 : 0];
        boolean blink = iframes > 0 && (ticks / 3) % 2 == 0;
        int bob = moving && ((int) walkPhase) % 2 == 1 ? -1 : 0;
        // the lantern's warm pool on the ground
        g.fill(x0 + hx - 2, y0 + hy + 8, x0 + hx + 10, y0 + hy + 9, 0x30000000);
        for (int r = 0; r < art.length; r++) {
            String row = art[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                int col = switch (ch) {
                    case 'h' -> 0xFF3A3466;
                    case 's' -> 0xFFF0C8A0;
                    case 'c' -> 0xFF5A4A9A;
                    case 'l' -> 0xFF8A7050;
                    case 'L' -> (ticks / 5) % 3 == 0 ? 0xFFFFF0A0 : 0xFFFFD050;
                    default -> 0;
                };
                if (col == 0) continue;
                if (blink) col = 0xFFFFFFFF;
                int dx = flip ? 7 - c : c;
                g.fill(x0 + hx + dx, y0 + hy + r + bob, x0 + hx + dx + 1, y0 + hy + r + 1 + bob, col);
            }
        }
    }

    private void enemy(GuiGraphics g, int x0, int y0, Enemy e, float camX, float camY) {
        String[] art = ART[e.kind][(ticks / 10 + e.id) % 2];
        int w = art[0].length(), h = art.length;
        int ex = Math.round(e.x - camX) - w / 2, ey = Math.round(e.y - camY) - h / 2;
        if (ex < -w - 2 || ey < -h - 2 || ex > W + 2 || ey > H + 2) return;
        boolean flip = e.x > px;
        int body = BODY[e.kind];
        if (e.frozen > 0) body = 0xFFB8E8FF;
        else if (e.slow > 0) body = mix(body, 0xFF8AD0FF, 0.5F);
        int dark = shade(body, 0.6F);
        boolean white = e.flash > 0.5F;
        g.fill(x0 + ex, y0 + ey + h - 1, x0 + ex + w, y0 + ey + h, 0x40000000); // (shadow)
        for (int r = 0; r < h; r++) {
            String row = art[r];
            int run = -1, runCol = 0;
            for (int c = 0; c <= w; c++) {
                int col = 0;
                if (c < w) {
                    char ch = row.charAt(flip ? w - 1 - c : c);
                    col = switch (ch) {
                        case '#' -> r < h / 3 ? mix(body, 0xFFFFFFFF, 0.15F) : r >= h - 2 ? dark : body;
                        case 'e' -> e.elite ? 0xFFFFE060 : 0xFFFF4030;
                        case 'm' -> 0xFF200810;
                        case 'w' -> shade(body, 0.8F);
                        case 'y' -> 0xFFFFD84A;
                        default -> 0;
                    };
                    if (white && col != 0) col = 0xFFFFFFFF;
                }
                if (col != runCol || c == w) {
                    if (runCol != 0) g.fill(x0 + ex + run, y0 + ey + r, x0 + ex + c, y0 + ey + r + 1, runCol);
                    run = c;
                    runCol = col;
                }
            }
        }
        if (e.elite && e.kind == 5) { // its cold glow
            g.fill(x0 + ex - 1, y0 + ey - 1, x0 + ex + w + 1, y0 + ey + h + 1, 0x188AD8FF);
        }
        if (e.kind >= 5 && e.hp < e.maxHp) {
            g.fill(x0 + ex, y0 + ey - 3, x0 + ex + w, y0 + ey - 2, 0xFF300810);
            g.fill(x0 + ex, y0 + ey - 3, x0 + ex + Math.round(w * e.hp / e.maxHp), y0 + ey - 2, 0xFFFF7A3A);
        }
    }

    private void shot(GuiGraphics g, int x0, int y0, Shot s, float camX, float camY) {
        int sx = Math.round(s.x - camX), sy = Math.round(s.y - camY);
        if (sx < -8 || sy < -8 || sx > W + 8 || sy > H + 8) return;
        switch (s.kind) {
            case 0 -> { // an ember: a hot core, a tail
                float l = (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy);
                float tx = -s.vx / l, ty = -s.vy / l;
                boolean big = awake[0];
                for (int k = 3; k >= 1; k--) {
                    int c = k == 3 ? 0x66FF4A10 : k == 2 ? 0xAAFF8A20 : 0xFFFFC040;
                    g.fill(x0 + sx + Math.round(tx * k * 1.5F), y0 + sy + Math.round(ty * k * 1.5F), x0 + sx + Math.round(tx * k * 1.5F) + 1,
                            y0 + sy + Math.round(ty * k * 1.5F) + 1, c);
                }
                g.fill(x0 + sx - (big ? 1 : 0), y0 + sy - (big ? 1 : 0), x0 + sx + (big ? 2 : 1), y0 + sy + (big ? 2 : 1), 0xFFFFF0B0);
            }
            case 1 -> sickleAt(g, x0, y0, s.x - camX, s.y - camY, s.age * 18, false);
            case 2 -> { // an ice shard
                float l = (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy);
                float tx = s.vx / l, ty = s.vy / l;
                for (int k = -2; k <= 1; k++) {
                    g.fill(x0 + sx + Math.round(tx * k), y0 + sy + Math.round(ty * k), x0 + sx + Math.round(tx * k) + 1, y0 + sy + Math.round(ty * k) + 1,
                            k == 1 ? 0xFFFFFFFF : 0xCC9AE0FF);
                }
            }
            case 3 -> { // a spit
                g.fill(x0 + sx - 1, y0 + sy - 1, x0 + sx + 2, y0 + sy + 2, 0xCC6ACB3A);
                g.fill(x0 + sx, y0 + sy, x0 + sx + 1, y0 + sy + 1, 0xFFDFFF8A);
            }
            case 4 -> { // the warden's orb
                g.fill(x0 + sx - 2, y0 + sy - 1, x0 + sx + 3, y0 + sy + 2, 0xAA9A3AFF);
                g.fill(x0 + sx - 1, y0 + sy - 2, x0 + sx + 2, y0 + sy + 3, 0xAA9A3AFF);
                g.fill(x0 + sx, y0 + sy, x0 + sx + 1, y0 + sy + 1, 0xFFF0D0FF);
            }
        }
    }

    /** A curved blade, spinning: drawn as a short arc of dots. */
    private void sickleAt(GuiGraphics g, int x0, int y0, float x, float y, float spin, boolean awakened) {
        float r = awakened ? 5 : 4;
        for (int k = 0; k < 7; k++) {
            float a = spin + k * 0.42F;
            int qx = Math.round(x + (float) Math.cos(a) * r), qy = Math.round(y + (float) Math.sin(a) * r);
            int col = k == 6 ? 0xFFFFFFFF : awakened ? 0xFFE04A6A : 0xFFC8D0E0;
            g.fill(x0 + qx, y0 + qy, x0 + qx + 1, y0 + qy + 1, col);
        }
        g.fill(x0 + Math.round(x), y0 + Math.round(y), x0 + Math.round(x) + 1, y0 + Math.round(y) + 1, 0xFF6A4A30);
    }

    private void bolt(GuiGraphics g, int x0, int y0, float[] b, float camX, float camY) {
        java.util.Random r = new java.util.Random(Float.floatToIntBits(b[0] + b[2]) + ticks / 2);
        float ax = b[0] - camX, ay = b[1] - camY, bx = b[2] - camX, by = b[3] - camY;
        int steps = 8;
        float lx = ax, ly = ay;
        int col = awake[4] ? 0xFFFFF08A : 0xFFB8E0FF;
        for (int i = 1; i <= steps; i++) {
            float k = i / (float) steps;
            float nx = ax + (bx - ax) * k + (i < steps ? (r.nextFloat() - 0.5F) * 6 : 0), ny = ay + (by - ay) * k + (i < steps ? (r.nextFloat() - 0.5F) * 6 : 0);
            line(g, x0, y0, lx, ly, nx, ny, col);
            lx = nx;
            ly = ny;
        }
        g.fill(x0 + Math.round(bx) - 2, y0 + Math.round(by) - 2, x0 + Math.round(bx) + 3, y0 + Math.round(by) + 3, 0x88FFFFFF);
    }

    private static void line(GuiGraphics g, int x0, int y0, float ax, float ay, float bx, float by, int col) {
        int n = Math.max(1, Math.round(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
        for (int i = 0; i <= n; i++) {
            int x = Math.round(ax + (bx - ax) * i / n), y = Math.round(ay + (by - ay) * i / n);
            g.fill(x0 + x, y0 + y, x0 + x + 1, y0 + y + 1, col);
        }
    }

    /** A ring on the ground (an ellipse, flattened), filled faintly, its edge brighter. */
    private void ring(GuiGraphics g, int x0, int y0, float cx, float cy, float r, int fill, int edge) {
        float ry = r * 0.8F;
        for (int y = (int) -ry; y <= ry; y++) {
            float k = 1 - (y * y) / (ry * ry);
            if (k < 0) continue;
            int half = Math.round(r * (float) Math.sqrt(k));
            int yy = Math.round(cy + y);
            g.fill(x0 + Math.round(cx) - half, y0 + yy, x0 + Math.round(cx) + half, y0 + yy + 1, fill);
            g.fill(x0 + Math.round(cx) - half, y0 + yy, x0 + Math.round(cx) - half + 1, y0 + yy + 1, edge);
            g.fill(x0 + Math.round(cx) + half - 1, y0 + yy, x0 + Math.round(cx) + half, y0 + yy + 1, edge);
        }
    }

    /** The night: darker as it goes on, but for the lantern's circle round you (soft bands of it at the edge). */
    private void darkness(GuiGraphics g, int x0, int y0, float cx, float cy) {
        float m = time / 60.0F;
        float night = Math.min(0.8F, 0.4F + m * 0.11F);
        if (time > RUN - 30) night *= Math.max(0, (RUN - time) / 30.0F) * 0.5F + 0.5F; // (the sky greying before dawn)
        if (dawn) night *= Math.max(0, 1 - dawnTimer / 1.5F);
        if (night < 0.02F) return;
        float light = 48 + lv[11] * 3;
        float[] radii = {light * 1.35F, light * 1.12F, light * 0.92F, light * 0.74F};
        float[] alpha = {1, 0.72F, 0.46F, 0.22F};
        int icx = Math.round(cx);
        for (int y = 0; y < H; y++) {
            float dy = (y - cy) * 1.15F;
            int outer = -1; // (the half-width of the band outside this one; -1: none on this row)
            for (int b = 0; b < radii.length; b++) {
                int colour = (Math.round(alpha[b] * night * 255) << 24) | 0x05040C;
                int half = Math.abs(dy) < radii[b] ? Math.round((float) Math.sqrt(radii[b] * radii[b] - dy * dy)) : -1;
                if (b == 0) {
                    if (half < 0) {
                        g.fill(x0, y0 + y, x0 + W, y0 + y + 1, colour);
                        break;
                    }
                    g.fill(x0, y0 + y, x0 + clampX(icx - half), y0 + y + 1, colour);
                    g.fill(x0 + clampX(icx + half), y0 + y, x0 + W, y0 + y + 1, colour);
                } else if (half < 0) {
                    g.fill(x0 + clampX(icx - outer), y0 + y, x0 + clampX(icx + outer), y0 + y + 1, colour);
                    break;
                } else {
                    g.fill(x0 + clampX(icx - outer), y0 + y, x0 + clampX(icx - half), y0 + y + 1, colour);
                    g.fill(x0 + clampX(icx + half), y0 + y, x0 + clampX(icx + outer), y0 + y + 1, colour);
                }
                outer = half;
            }
        }
    }

    private static int clampX(int x) {
        return Math.max(0, Math.min(W, x));
    }

    private void arrow(GuiGraphics g, int x0, int y0, float dx, float dy, int col) {
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1) return;
        dx /= l;
        dy /= l;
        float k = Math.min((W / 2.0F - 8) / Math.max(0.01F, Math.abs(dx)), (H / 2.0F - 8) / Math.max(0.01F, Math.abs(dy)));
        int ax = Math.round(W / 2.0F + dx * k), ay = Math.round(H / 2.0F + dy * k);
        if ((ticks / 10) % 2 == 0) drawIcon(g, x0 + ax - 3, y0 + ay - 3, PICKUP_CHEST, 1);
    }

    // ---- the HUD

    private void hud(GuiGraphics g, Font font, int x0, int y0) {
        // experience along the very top
        g.fill(x0, y0, x0 + W, y0 + 2, 0xFF101830);
        g.fill(x0, y0, x0 + Math.round(W * Math.min(1, xp / (float) need())), y0 + 2, 0xFF4AA8FF);
        // what you carry, bottom left: weapons, then charms
        int x = x0 + 2, y = y0 + H - 9;
        for (int w : weapons) {
            g.fill(x - 1, y - 1, x + 8, y + 8, awake[w] ? 0xAAFFD84A : 0x88000000);
            drawIcon(g, x + 1, y + 1, ICONS[w], 1);
            pips(g, x, y + 7, awake[w] ? 5 : lv[w], awake[w]);
            x += 10;
        }
        x += 3;
        for (int c : charms) {
            g.fill(x - 1, y - 1, x + 8, y + 8, 0x88000000);
            drawIcon(g, x + 1, y + 1, ICONS[c], 1);
            pips(g, x, y + 7, lv[c], false);
            x += 10;
        }
        // kills, bottom right
        String k = Integer.toString(kills);
        int kx = x0 + W - 3 - k.length() * 4;
        tinyNumber(g, kx + k.length() * 2, y0 + H - 7, kills, 0xFFD8D8E0);
        drawIcon(g, kx - 8, y0 + H - 8, SKULL, 1);
        // the warden's health, across the top
        if (boss != null) {
            int bw = 120, bx = x0 + W / 2 - bw / 2, by = y0 + 13;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 4, 0xFF000000);
            g.fill(bx, by, bx + Math.round(bw * boss.hp / boss.maxHp), by + 3, 0xFFB03AFF);
        }
        if (bannerTime > 0 && !banner.isEmpty()) {
            int a = Math.round(255 * Math.min(1, bannerTime * 2));
            if (a > 8) centred(g, font, banner, x0 + W / 2, y0 + 26, (a << 24) | (banner.startsWith("THE WARDEN") || banner.contains("WRAITH") ? 0xFF7A9A : 0xFFE88A));
        }
    }

    private void pips(GuiGraphics g, int x, int y, int n, boolean gold) {
        for (int i = 0; i < 5; i++) g.fill(x + i * 2 - 1 + 1, y, x + i * 2 + 1, y + 1, i < n ? (gold ? 0xFFFFD84A : 0xFFFFFFFF) : 0x44FFFFFF);
    }

    private static final int CARD_H = 30;

    private int cardTop(int i) {
        return 30 + i * (CARD_H + 3);
    }

    private void drawChoices(GuiGraphics g, Font font, int x0, int y0) {
        g.fill(x0, y0, x0 + W, y0 + H, 0xA0000008);
        centred(g, font, "LEVEL UP!", x0 + W / 2, y0 + 17, (ticks / 8) % 2 == 0 ? 0xFFFFE74A : 0xFFFFFFFF);
        for (int i = 0; i < choices.size(); i++) {
            int[] c = choices.get(i);
            int top = y0 + cardTop(i);
            boolean on = i == pick;
            boolean gold = c[1] == 1;
            int frame = gold ? 0xFFFFD84A : on ? 0xFFFFFFFF : 0xFF4A5470;
            g.fill(x0 + 8, top, x0 + W - 8, top + CARD_H, frame);
            g.fill(x0 + 9, top + 1, x0 + W - 9, top + CARD_H - 1, gold ? 0xFF3A2C08 : on ? 0xFF1E2848 : 0xFF121828);
            String name, desc, tag;
            int[][] icon;
            if (c[1] == 2) {
                name = "A HEARTY MEAL";
                desc = "HEALS 40";
                tag = "";
                icon = PICKUP_HEART;
            } else if (c[1] == 3) {
                name = "A BAG OF COINS";
                desc = "+250 POINTS";
                tag = "";
                icon = COINS;
            } else if (gold) {
                name = AWAKENED[c[0]];
                desc = AWAKE_DESC[c[0]];
                tag = "AWAKEN";
                icon = ICONS[c[0]];
            } else {
                name = NAMES[c[0]];
                String[] d = DESC[c[0]];
                desc = c[0] < 6 ? d[Math.min(lv[c[0]], 4)] : d[0];
                tag = lv[c[0]] == 0 ? "NEW!" : "LV " + (lv[c[0]] + 1);
                icon = ICONS[c[0]];
            }
            g.fill(x0 + 13, top + 4, x0 + 35, top + 26, 0xFF000000);
            drawIcon(g, x0 + 15, top + 6, icon, 3);
            g.drawString(font, name, x0 + 40, top + 5, gold ? 0xFFFFE74A : 0xFFFFFFFF, false);
            if (!tag.isEmpty()) g.drawString(font, tag, x0 + W - 12 - font.width(tag), top + 5, tag.startsWith("NEW") ? 0xFF5BFF6A : gold ? 0xFFFFD84A : 0xFF9AD8FF, false);
            String dd = desc;
            while (font.width(dd) > W - 52 && dd.length() > 3) dd = dd.substring(0, dd.length() - 1);
            g.drawString(font, dd, x0 + 40, top + 17, 0xFFB8C2D2, false);
            if (on) g.drawString(font, ">", x0 + 3, top + 11, 0xFFFFFFFF, false);
        }
    }

    private void drawChest(GuiGraphics g, Font font, int x0, int y0) {
        g.fill(x0, y0, x0 + W, y0 + H, 0x90000008);
        float open = Math.max(0, Math.min(1, (2.2F - chestTimer) / 0.6F));
        centred(g, font, "TREASURE!", x0 + W / 2, y0 + 24, 0xFFFFE74A);
        drawIcon(g, x0 + W / 2 - 18, y0 + 42 - Math.round(open * 4), PICKUP_CHEST, 6);
        if (open >= 1 && chestGift != null) {
            // rays
            for (int i = 0; i < 8; i++) {
                float a = i * 0.785F + ticks * 0.03F;
                line(g, x0, y0, W / 2.0F + (float) Math.cos(a) * 26, 60 + (float) Math.sin(a) * 26, W / 2.0F + (float) Math.cos(a) * 40, 60 + (float) Math.sin(a) * 40,
                        0x88FFE88A);
            }
            int[] c = chestGift;
            String what = c[1] == 1 ? AWAKENED[c[0]] + "!" : c[1] == 3 ? "+250 POINTS" : NAMES[c[0]] + " LV " + (lv[c[0]] + 1);
            centred(g, font, what, x0 + W / 2, y0 + 92, c[1] == 1 ? 0xFFFFD84A : 0xFFFFFFFF);
            if (c[1] == 1) centred(g, font, AWAKE_DESC[c[0]], x0 + W / 2, y0 + 104, 0xFFB8C2D2);
        }
    }

    private void drawPaused(GuiGraphics g, Font font, int x0, int y0) {
        g.fill(x0, y0, x0 + W, y0 + H, 0xA0000008);
        centred(g, font, "PAUSED", x0 + W / 2, y0 + 20, 0xFFFFFFFF);
        int y = y0 + 36;
        for (int w : weapons) {
            drawIcon(g, x0 + 20, y, ICONS[w], 1);
            g.drawString(font, (awake[w] ? AWAKENED[w] : NAMES[w] + " LV" + lv[w]), x0 + 30, y - 1, awake[w] ? 0xFFFFD84A : 0xFFFFFFFF, false);
            y += 10;
        }
        y += 3;
        for (int c : charms) {
            drawIcon(g, x0 + 20, y, ICONS[c], 1);
            g.drawString(font, NAMES[c] + " LV" + lv[c], x0 + 30, y - 1, 0xFFB8C2D2, false);
            y += 10;
        }
        centred(g, font, "P: CARRY ON", x0 + W / 2, y0 + H - 14, 0xFF8A96AA);
    }

    // ---- little pictures (6 x 6)

    private static int[][] icon(String palette, String... rows) {
        int[][] out = new int[rows.length][rows[0].length()];
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                int k = palette.indexOf(rows[r].charAt(c));
                out[r][c] = k <= 0 ? 0 : COLOURS[k];
            }
        }
        return out;
    }

    private static final int[] COLOURS = {0, 0xFFFFFFFF, 0xFFFFD84A, 0xFFFF8A20, 0xFFFF3A3A, 0xFF8AE8FF, 0xFF4A8AFF, 0xFF5BFF6A, 0xFFB8C0D0,
            0xFF8A6A40, 0xFFC86AFF, 0xFF6A6A78, 0xFF2A2A34};
    private static final String P = ".wyorcbgsnpdk";
    private static final int[][][] ICONS = {
            icon(P, "....o.", "...oy.", "..oyo.", ".oyw..", ".oy...", "o....."), // ember bolt
            icon(P, ".c....", "cwc..c", ".c..cw", "....c.", ".c....", "cwc..."), // wisps
            icon(P, ".sss..", "s...s.", "....s.", "...s..", "..n...", ".n...."), // sickle
            icon(P, ".yyyy.", "y....y", "y....y", "y....y", ".yyyy.", "......"), // halo
            icon(P, "...yy.", "..yy..", ".yyyy.", "...yy.", "..yy..", ".y...."), // chain spark
            icon(P, "c..c..", ".cwc..", "cwwwc.", ".cwc..", "c..c..", "......"), // frost
            icon(P, "......", ".nn...", ".nn...", ".nnnn.", ".nnnnn", "......"), // boots
            icon(P, ".r.r..", "rrrrr.", "rrwrr.", ".rrr..", "..r...", "......"), // heartstone
            icon(P, "r...b.", "r...b.", "r...b.", "rr.bb.", ".rbb..", "......"), // lodestone
            icon(P, ".pppp.", ".pwwp.", ".pppp.", ".pwwp.", ".pppp.", "......"), // tome
            icon(P, "....s.", "...ss.", "..ss..", ".ss...", "dd....", "......"), // whetstone
            icon(P, ".bbb..", "b.w.b.", "b...b.", ".bbb..", "....d.", ".....d"), // lens
            icon(P, ".g.g..", "ggggg.", ".ggg..", "ggggg.", ".g.g..", "..n..."), // clover
    };
    private static final int[][] PICKUP_HEART = icon(P, ".r.r..", "rrrrr.", "rwrrr.", ".rrr..", "..r...", "......");
    private static final int[][] PICKUP_MAGNET = icon(P, "r...b.", "r...b.", "rr.bb.", ".rbb..", "......", "......");
    private static final int[][] PICKUP_CHEST = icon(P, ".nnnn.", "nyyyyn", "nnyynn", "nnnnnn", "nnnnnn", "......");
    private static final int[][] COINS = icon(P, "..yy..", ".yooy.", ".yooy.", "..yy..", "yy....", "yy....");
    private static final int[][] SKULL = icon(P, ".www..", "wwwww.", "wkwkw.", "wwwww.", ".w.w..", "......");

    private static void drawIcon(GuiGraphics g, int x, int y, int[][] icon, int scale) {
        for (int r = 0; r < icon.length; r++) {
            for (int c = 0; c < icon[r].length; c++) {
                if (icon[r][c] != 0) g.fill(x + c * scale, y + r * scale, x + (c + 1) * scale, y + (r + 1) * scale, icon[r][c]);
            }
        }
    }

    /** Digits 3 x 5, for the damage numbers. */
    private static final int[] DIGITS = {0x7B6F, 0x2C97, 0x73E7, 0x73CF, 0x5BC9, 0x79CF, 0x79EF, 0x7249, 0x7BEF, 0x7BCF};

    private static void tinyNumber(GuiGraphics g, int cx, int y, int value, int colour) {
        String s = Integer.toString(Math.max(0, value));
        int x = cx - s.length() * 2;
        for (char ch : s.toCharArray()) {
            int bits = DIGITS[ch - '0'];
            for (int r = 0; r < 5; r++) {
                for (int c = 0; c < 3; c++) {
                    if ((bits >> (14 - r * 3 - c) & 1) != 0) g.fill(x + c, y + r, x + c + 1, y + r + 1, colour);
                }
            }
            x += 4;
        }
    }

    private static int shade(int c, float k) {
        int r = Math.min(255, Math.round((c >> 16 & 255) * k)), g = Math.min(255, Math.round((c >> 8 & 255) * k)), b = Math.min(255, Math.round((c & 255) * k));
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, float k) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    @Override
    public int sample(float x, float y) {
        float dx = x - W / 2.0F, dy = y - H / 2.0F;
        if (dx * dx + dy * dy < 9) return 8;
        float wx = px + dx, wy = py + dy;
        for (Enemy e : enemies) {
            if (Math.abs(e.x - wx) < e.r && Math.abs(e.y - wy) < e.r) return e.elite ? 5 : 11;
        }
        return dx * dx + dy * dy < 48 * 48 ? 14 : 0;
    }
}
