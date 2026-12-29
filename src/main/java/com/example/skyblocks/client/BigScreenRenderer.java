package com.example.skyblocks.client;

import com.example.skyblocks.ArcadeBlockEntity;
import com.example.skyblocks.BigScreenBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A wall of big screens: one picture across all of them (drawn once, by the screen at its bottom left), showing the
 * nearest arcade cabinet that's being played - on the same old tube as the cabinets', only big. Nobody playing near:
 * the cabinets' demo.
 */
public class BigScreenRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    /** The biggest wall that's one screen (blocks); how near a cabinet must be to be shown (blocks). */
    static final int MAX_W = 16, MAX_H = 12, REACH = 32;
    private static final float FRONT = 13.0F / 16, EDGE = 0.1F;
    private final Font font;

    public BigScreenRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    private static boolean same(Level level, BlockPos pos, Direction facing) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof BigScreenBlock && st.getValue(BigScreenBlock.FACING) == facing;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState st = be.getBlockState();
        if (ArcadeRenderer.shader == null || level == null || !(st.getBlock() instanceof BigScreenBlock)) return;
        Direction facing = st.getValue(BigScreenBlock.FACING);
        Direction right = facing.getCounterClockWise(); // (as you look at it)
        BlockPos pos = be.getBlockPos();
        if (same(level, pos.relative(right.getOpposite()), facing) || same(level, pos.below(), facing)) return; // (not the bottom left: drawn by that one)
        int w = 1, h = 1;
        while (w < MAX_W && same(level, pos.relative(right, w), facing)) w++;
        while (h < MAX_H && same(level, pos.above(h), facing)) h++;
        if (!EntitySightCulling.inView(new AABB(pos).minmax(new AABB(pos.relative(right, w - 1).above(h - 1))).inflate(0.1))) return; // (hidden behind walls)
        Vec3 middle = Vec3.atLowerCornerOf(pos).add(0.5, h / 2.0, 0.5).add(Vec3.atLowerCornerOf(right.getNormal()).scale((w - 1) / 2.0));
        boolean tv = st.getValue(BigScreenBlock.SOURCE) == 1;
        ArcadeBlockEntity source = tv ? null : nearest(level, middle);

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F))); // (as the model's turned: its front to the north)
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        // (the wall, in this frame: from x = 1 - w to 1 - its right towards -x - and y 0 to h; the picture 4:3 in it)
        float aw = w - 2 * EDGE, ah = h - 2 * EDGE;
        if (st.getValue(BigScreenBlock.SOURCE) == 2) { // (the hall of fame: the nearest cabinet's best scores)
            scores(poseStack, buffers, be, level, middle, 1 - w / 2.0F, h / 2.0F, aw, ah, partialTick);
            poseStack.popPose();
            return;
        }
        if (tv) { // (the nearest television playing, its picture filling the wall)
            television(poseStack, buffers, com.example.skyblocks.client.tv.TvPlayers.nearestScreen(middle, REACH), 1 - w / 2.0F, h / 2.0F, aw, ah);
            poseStack.popPose();
            return;
        }
        float pw = Math.min(aw, ah * 4 / 3.0F), ph = pw * 3 / 4.0F;
        float cx = 1 - w / 2.0F, cy = h / 2.0F;
        ArcadeRenderer.drawTube(poseStack, buffers, source, pos, level, partialTick, cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2, FRONT - 0.004F);
        if (source != null && ArcadeRenderer.playing(source, level)) { // (whose game, under it)
            int game = source.liveGame;
            String title = game >= 0 && game < ArcadeBlockEntity.TITLES.length ? ArcadeBlockEntity.TITLES[game].toUpperCase(java.util.Locale.ROOT) : "";
            String name = source.liveName.length() > 16 ? source.liveName.substring(0, 16) : source.liveName;
            text(poseStack, buffers, title + "  -  " + name, cx, cy - ph / 2 + ph * 0.035F, pw * 0.85F, ph * 0.045F, 0xFFE9F27A);
        }
        poseStack.popPose();
    }

    /** A television's picture (or a song's cover and the line being sung) on the wall, fitted in aw by ah round (cx, cy); "no signal" with none. */
    private void television(PoseStack poseStack, MultiBufferSource buffers, @org.jetbrains.annotations.Nullable com.example.skyblocks.client.tv.VideoPlayer p,
                            float cx, float cy, float aw, float ah) {
        org.joml.Matrix4f m = poseStack.last().pose();
        float z = FRONT - 0.004F;
        rect(buffers.getBuffer(net.minecraft.client.renderer.RenderType.textBackground()), m, cx + aw / 2, cy - ah / 2, cx - aw / 2, cy + ah / 2, FRONT - 0.002F, 0xFF040506);
        if (p == null) {
            text(poseStack, buffers, "NO SIGNAL", cx, cy - ah * 0.03F, aw * 0.5F, ah * 0.06F, 0xFF7A8696);
            return;
        }
        com.example.skyblocks.client.tv.Music music = p.music();
        if (music != null) { // (a song: its cover, and the line being sung under it)
            net.minecraft.resources.ResourceLocation cover = p.cover();
            float s = ah * 0.62F;
            if (cover != null) picture(buffers.getBuffer(net.minecraft.client.renderer.RenderType.text(cover)), m, cx + s / 2, cy - s / 2 + ah * 0.1F, cx - s / 2, cy + s / 2 + ah * 0.1F, z, 0xFFFFFFFF);
            String line = music.lineAt(p.position());
            text(poseStack, buffers, line.isEmpty() ? music.title + " - " + music.artist : line, cx, cy - ah * 0.38F, aw * 0.9F, ah * 0.06F, 0xFFE8EEFF);
            return;
        }
        float ar = p.pictureWidth() / (float) Math.max(1, p.pictureHeight());
        float pw = Math.min(aw, ah * ar), ph = pw / ar;
        float x0 = cx + pw / 2, x1 = cx - pw / 2, y0 = cy - ph / 2, y1 = cy + ph / 2;
        int c = p.state() == com.example.skyblocks.client.tv.VideoPlayer.State.PAUSED || p.state() == com.example.skyblocks.client.tv.VideoPlayer.State.ENDED ? 0xFFB8B8B8 : 0xFFFFFFFF;
        picture(buffers.getBuffer(net.minecraft.client.renderer.RenderType.text(p.textureFor(m, new float[] {x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z}))), m, x0, y0, x1, y1, z, c);
    }

    /** (Each scoreboard's cabinet: the nearest one, looked for now and then - {where, when looked}.) */
    private static final java.util.Map<SimpleRenderedBlockEntity, Object[]> CABINETS = new java.util.WeakHashMap<>();

    /** The nearest arcade cabinet within reach (playing or not), looked for every two seconds; null if none. */
    @org.jetbrains.annotations.Nullable
    private static ArcadeBlockEntity cabinet(SimpleRenderedBlockEntity screen, Level level, Vec3 at) {
        Object[] seen = CABINETS.get(screen);
        if (seen == null || level.getGameTime() - (long) seen[1] > 40 || level.getGameTime() < (long) seen[1]) {
            BlockPos best = null;
            double bestD = REACH * REACH;
            int cx = net.minecraft.core.SectionPos.blockToSectionCoord(at.x), cz = net.minecraft.core.SectionPos.blockToSectionCoord(at.z);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    var chunk = level.getChunkSource().getChunk(cx + dx, cz + dz, false);
                    if (chunk == null) continue;
                    for (var e : chunk.getBlockEntities().values()) {
                        if (!(e instanceof ArcadeBlockEntity)) continue;
                        double d = e.getBlockPos().getCenter().distanceToSqr(at);
                        if (d < bestD) {
                            bestD = d;
                            best = e.getBlockPos();
                        }
                    }
                }
            }
            CABINETS.put(screen, seen = new Object[] {best, level.getGameTime()});
        }
        return seen[0] instanceof BlockPos p && level.getBlockEntity(p) instanceof ArcadeBlockEntity a ? a : null;
    }

    /**
     * The hall of fame: on a dark board, the nearest cabinet's best score at each of its games and who set it - a soft
     * light running down the rows - the games nobody has scored at yet dim.
     */
    private void scores(PoseStack poseStack, MultiBufferSource buffers, SimpleRenderedBlockEntity screen, Level level, Vec3 middle,
                        float cx, float cy, float aw, float ah, float partialTick) {
        org.joml.Matrix4f m = poseStack.last().pose();
        float left = cx + aw / 2, right = cx - aw / 2, top = cy + ah / 2, bottom = cy - ah / 2;
        var bg = buffers.getBuffer(net.minecraft.client.renderer.RenderType.textBackground());
        rect(bg, m, left, bottom, right, top, FRONT - 0.002F, 0xFF07091A);
        float hgt = Math.min(ah * 0.085F, aw * 0.07F);
        rect(bg, m, cx + aw * 0.3F, top - ah * 0.07F - hgt * 1.25F, cx - aw * 0.3F, top - ah * 0.07F - hgt * 1.15F, FRONT - 0.003F, 0xFF8A6A1E);
        ArcadeBlockEntity cab = cabinet(screen, level, middle);
        int n = ArcadeBlockEntity.TITLES.length;
        float listTop = top - ah * 0.2F, rowH = (listTop - (bottom + ah * 0.04F)) / n, th = rowH * 0.62F;
        float shine = ((level.getGameTime() % 72000) + partialTick) / 24.0F % (n + 4) - 2; // (the light running down the rows)
        // (its rows' stripes first - the words after, as drawing words ends the stripes' batch)
        for (int i = 0; cab != null && i < n; i++) {
            float y = listTop - rowH * (i + 1);
            float lit = Math.max(0.0F, 1.0F - Math.abs(i - shine) / 1.5F);
            int stripe = i % 2 == 0 ? 0x10 : 0x18;
            int g = stripe + (int) (lit * 22);
            rect(bg, m, left - aw * 0.02F, y, right + aw * 0.02F, y + rowH * 0.92F, FRONT - 0.003F, 0xFF000000 | (g / 2) << 16 | (g / 2 + 2) << 8 | (g + 10));
        }
        textAt(poseStack, buffers, "HALL OF FAME", cx, top - ah * 0.05F - hgt, hgt, 0xFFFFD24A, 0, aw * 0.9F);
        if (cab == null) {
            textAt(poseStack, buffers, "NO CABINET NEARBY", cx, cy - hgt * 0.3F, hgt * 0.6F, 0xFF7A8696, 0, aw * 0.8F);
            return;
        }
        for (int i = 0; i < n; i++) {
            float y = listTop - rowH * (i + 1);
            int best = cab.best(i);
            float ty = y + (rowH - th) / 2;
            boolean none = best <= 0;
            textAt(poseStack, buffers, ArcadeBlockEntity.TITLES[i].toUpperCase(java.util.Locale.ROOT), left - aw * 0.05F, ty, th, none ? 0xFF5A6478 : 0xFFB8C8FF, -1, aw * 0.38F);
            textAt(poseStack, buffers, none ? "---" : Integer.toString(best), cx - aw * 0.2F, ty, th, none ? 0xFF5A6478 : 0xFFFFFFFF, 1, aw * 0.22F);
            String by = cab.bestBy(i);
            if (!none && by != null && !by.isEmpty()) {
                textAt(poseStack, buffers, by.length() > 16 ? by.substring(0, 16) : by, cx - aw * 0.25F, ty, th, 0xFF7FE0A8, -1, aw * 0.22F);
            }
        }
    }

    /** Words at x (their left edge as you look - align -1, middle 0, or right edge 1), their bottom at y, so tall, kept within room. */
    private void textAt(PoseStack poseStack, MultiBufferSource buffers, String line, float x, float y, float height, int colour, int align, float room) {
        float scale = height / 9.0F;
        int w = Math.max(1, font.width(line));
        if (w * scale > room) scale = room / w;
        poseStack.pushPose();
        poseStack.translate(x, y + 9 * scale - (height - 9 * scale) * 0.0F, FRONT - 0.008F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, -scale, scale);
        float start = align < 0 ? 0.0F : align > 0 ? -w : -w / 2.0F;
        font.drawInBatch(line, start, 0.0F, colour, false, poseStack.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    /** A picture from (x0, y0) to (x1, y1) (x0 the left as you look at it), the texture's (0, 1) at its top left. */
    private static void picture(com.mojang.blaze3d.vertex.VertexConsumer v, org.joml.Matrix4f m, float x0, float y0, float x1, float y1, float z, int c) {
        int light = LightTexture.FULL_BRIGHT;
        v.addVertex(m, x0, y0, z).setColor(c).setUv(0, 1).setLight(light);
        v.addVertex(m, x1, y0, z).setColor(c).setUv(1, 1).setLight(light);
        v.addVertex(m, x1, y1, z).setColor(c).setUv(1, 0).setLight(light);
        v.addVertex(m, x0, y1, z).setColor(c).setUv(0, 0).setLight(light);
    }

    private static void rect(com.mojang.blaze3d.vertex.VertexConsumer v, org.joml.Matrix4f m, float x0, float y0, float x1, float y1, float z, int c) {
        int light = LightTexture.FULL_BRIGHT;
        v.addVertex(m, x0, y0, z).setColor(c).setLight(light);
        v.addVertex(m, x1, y0, z).setColor(c).setLight(light);
        v.addVertex(m, x1, y1, z).setColor(c).setLight(light);
        v.addVertex(m, x0, y1, z).setColor(c).setLight(light);
    }

    /** The nearest cabinet someone's playing, near enough (and the ones that have stopped: forgotten). */
    private static ArcadeBlockEntity nearest(Level level, Vec3 at) {
        ArcadeBlockEntity best = null;
        double bestD = REACH * REACH;
        for (var it = ArcadeRenderer.LIVE.iterator(); it.hasNext(); ) {
            BlockPos p = it.next();
            if (!(level.getBlockEntity(p) instanceof ArcadeBlockEntity be) || level.getGameTime() - be.liveAt > 200L) {
                it.remove();
                continue;
            }
            double d = p.getCenter().distanceToSqr(at);
            if (d < bestD && ArcadeRenderer.playing(be, level)) {
                bestD = d;
                best = be;
            }
        }
        return best;
    }

    private void text(PoseStack poseStack, MultiBufferSource buffers, String line, float x, float y, float room, float height, int colour) {
        float scale = height / 9.0F;
        if (font.width(line) * scale > room) scale = room / font.width(line);
        poseStack.pushPose();
        poseStack.translate(x, y + 9 * scale, FRONT - 0.008F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(line, -font.width(line) / 2.0F, 0.0F, colour, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(SimpleRenderedBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(MAX_W, 0, MAX_W).expandTowards(0, MAX_H, 0);
    }
}
