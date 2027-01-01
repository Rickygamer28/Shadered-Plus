package com.example.skyblocks;

import com.example.skyblocks.island.IslandData;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Item data components. */
public final class ModComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SkyBlocksMod.MOD_ID);

    /** The scanned island a Sky Island item holds. */
    /** A record's vinyl colour (dyed on the lathe while blank), RGB. None: black. */
    public static final Supplier<DataComponentType<Integer>> VINYL = COMPONENTS.register("vinyl",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** An OIIA cat block's coat (OiiaCatCoat: 0 tabby .. ), kept when it's picked up. */
    public static final Supplier<DataComponentType<Integer>> COAT = COMPONENTS.register("coat",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** A picture disc (paper on a blank, on the lathe): its cover printed across the whole record, under clear vinyl. */
    public static final Supplier<DataComponentType<Boolean>> PICTURE = COMPONENTS.register("picture_disc",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    public static final Supplier<DataComponentType<IslandData>> ISLAND = COMPONENTS.register("island",
            () -> DataComponentType.<IslandData>builder()
                    .persistent(IslandData.CODEC)
                    .networkSynchronized(IslandData.STREAM_CODEC)
                    .build());

    /**
     * A burned record: what it plays (a song, album or playlist link - YouTube, YouTube Music or Spotify), its name, its
     * artist, its cover's picture, its tracks' names, how long it is (seconds, 0 unknown) and who burned it.
     */
    public record Burned(String source, String title, String artist, String cover, java.util.List<String> tracks, int seconds, String by) {
        public static final com.mojang.serialization.Codec<Burned> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.STRING.fieldOf("source").forGetter(Burned::source),
                com.mojang.serialization.Codec.STRING.fieldOf("title").forGetter(Burned::title),
                com.mojang.serialization.Codec.STRING.optionalFieldOf("artist", "").forGetter(Burned::artist),
                com.mojang.serialization.Codec.STRING.optionalFieldOf("cover", "").forGetter(Burned::cover),
                com.mojang.serialization.Codec.STRING.listOf().optionalFieldOf("tracks", java.util.List.of()).forGetter(Burned::tracks),
                com.mojang.serialization.Codec.INT.optionalFieldOf("seconds", 0).forGetter(Burned::seconds),
                com.mojang.serialization.Codec.STRING.optionalFieldOf("by", "").forGetter(Burned::by)).apply(i, Burned::new));
    }

    public static final Supplier<DataComponentType<Burned>> RECORD = COMPONENTS.register("burned_record",
            () -> DataComponentType.<Burned>builder().persistent(Burned.CODEC)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.fromCodec(Burned.CODEC)).build());

    /** What a tablet plays (TabletState). */
    public static final Supplier<DataComponentType<TabletState>> TABLET = COMPONENTS.register("tablet",
            () -> DataComponentType.<TabletState>builder().persistent(TabletState.CODEC).networkSynchronized(TabletState.STREAM_CODEC).build());

    /** A trophy's engraving: who, at which arcade game, what score. */
    /** A trophy's engraving: who, which game, what score; its place (1 gold, 2 silver, 3 bronze), and the winner (their face on the plaque). */
    public record Trophy(String name, String game, int score, int place, java.util.Optional<net.minecraft.world.item.component.ResolvableProfile> profile) {
        public Trophy(String name, String game, int score) {
            this(name, game, score, 1, java.util.Optional.empty());
        }

        public static final com.mojang.serialization.Codec<Trophy> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.STRING.fieldOf("name").forGetter(Trophy::name),
                com.mojang.serialization.Codec.STRING.fieldOf("game").forGetter(Trophy::game),
                com.mojang.serialization.Codec.INT.fieldOf("score").forGetter(Trophy::score),
                com.mojang.serialization.Codec.intRange(1, 3).optionalFieldOf("place", 1).forGetter(Trophy::place),
                net.minecraft.world.item.component.ResolvableProfile.CODEC.optionalFieldOf("profile").forGetter(Trophy::profile)).apply(i, Trophy::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, Trophy> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, Trophy::name,
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, Trophy::game,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, Trophy::score,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, Trophy::place,
                        net.minecraft.network.codec.ByteBufCodecs.optional(net.minecraft.world.item.component.ResolvableProfile.STREAM_CODEC), Trophy::profile,
                        Trophy::new);
    }

    public static final Supplier<DataComponentType<Trophy>> TROPHY = COMPONENTS.register("trophy",
            () -> DataComponentType.<Trophy>builder().persistent(Trophy.CODEC).networkSynchronized(Trophy.STREAM_CODEC).build());

    /** A sky's glow (SkyGlow): arrows, tridents and elytra trail it; a Sky Crystal and armour trimmed with one show it. */
    public static final Supplier<DataComponentType<String>> SKY_GLOW = COMPONENTS.register("sky_glow",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());

    /** The sky in a bottle of sky (SkyBottleBlock): its name (Shadered's SkyblockType). */
    public static final Supplier<DataComponentType<String>> SKY_BOTTLE = COMPONENTS.register("sky_bottle",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());

    /** The sky a Sky Brush (SkyBrushItem) is loaded with: its name (Shadered's SkyblockType). */
    public static final Supplier<DataComponentType<String>> SKY_BRUSH = COMPONENTS.register("sky_brush",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());

    /**
     * A photo (CameraItem): which picture (PhotoStore), who took it, on which day, where (and in which dimension: "" for
     * the first photos, from before it was noted), through which filter (PhotoFilters), its shape (PhotoShapes) and when
     * it was printed (game time: it develops for a few seconds after; 0 - the first photos - developed long ago).
     */
    public record Photo(int id, String by, long day, net.minecraft.core.BlockPos where, String dim, int filter, int shape, long printed) {
        public Photo(int id, String by, long day) {
            this(id, by, day, net.minecraft.core.BlockPos.ZERO, "", 0, 0, 0L);
        }

        public Photo(int id, String by, long day, net.minecraft.core.BlockPos where, String dim, int filter) {
            this(id, by, day, where, dim, filter, 0, 0L);
        }

        public static final com.mojang.serialization.Codec<Photo> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("id").forGetter(Photo::id),
                com.mojang.serialization.Codec.STRING.fieldOf("by").forGetter(Photo::by),
                com.mojang.serialization.Codec.LONG.fieldOf("day").forGetter(Photo::day),
                net.minecraft.core.BlockPos.CODEC.optionalFieldOf("where", net.minecraft.core.BlockPos.ZERO).forGetter(Photo::where),
                com.mojang.serialization.Codec.STRING.optionalFieldOf("dim", "").forGetter(Photo::dim),
                com.mojang.serialization.Codec.INT.optionalFieldOf("filter", 0).forGetter(Photo::filter),
                com.mojang.serialization.Codec.INT.optionalFieldOf("shape", 0).forGetter(Photo::shape),
                com.mojang.serialization.Codec.LONG.optionalFieldOf("printed", 0L).forGetter(Photo::printed)).apply(i, Photo::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, Photo> STREAM_CODEC = net.minecraft.network.codec.StreamCodec.of(
                (buf, p) -> {
                    net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buf, p.id());
                    net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.encode(buf, p.by());
                    net.minecraft.network.codec.ByteBufCodecs.VAR_LONG.encode(buf, p.day());
                    net.minecraft.core.BlockPos.STREAM_CODEC.encode(buf, p.where());
                    net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.encode(buf, p.dim());
                    net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buf, p.filter());
                    net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buf, p.shape());
                    net.minecraft.network.codec.ByteBufCodecs.VAR_LONG.encode(buf, p.printed());
                },
                buf -> new Photo(net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(buf), net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.decode(buf),
                        net.minecraft.network.codec.ByteBufCodecs.VAR_LONG.decode(buf), net.minecraft.core.BlockPos.STREAM_CODEC.decode(buf),
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.decode(buf), net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(buf),
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(buf), net.minecraft.network.codec.ByteBufCodecs.VAR_LONG.decode(buf)));
    }

    public static final Supplier<DataComponentType<Photo>> PHOTO = COMPONENTS.register("photo",
            () -> DataComponentType.<Photo>builder().persistent(Photo.CODEC).networkSynchronized(Photo.STREAM_CODEC).build());

    /** A photo album's photos (AlbumItem), in order: each a photo item (its name: its caption). */
    public record Album(java.util.List<net.minecraft.world.item.ItemStack> photos) {
        public static final int MAX = 64;
        public static final Album EMPTY = new Album(java.util.List.of());

        public Album {
            photos = photos.stream().map(net.minecraft.world.item.ItemStack::copy).toList();
        }

        public static final com.mojang.serialization.Codec<Album> CODEC =
                net.minecraft.world.item.ItemStack.CODEC.listOf(0, MAX).xmap(Album::new, Album::photos);
        public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, Album> STREAM_CODEC =
                net.minecraft.world.item.ItemStack.STREAM_CODEC.apply(net.minecraft.network.codec.ByteBufCodecs.list(MAX)).map(Album::new, Album::photos);

        @Override
        public boolean equals(Object o) {
            return o instanceof Album a && net.minecraft.world.item.ItemStack.listMatches(photos, a.photos);
        }

        @Override
        public int hashCode() {
            return net.minecraft.world.item.ItemStack.hashStackList(photos);
        }
    }

    public static final Supplier<DataComponentType<Album>> ALBUM = COMPONENTS.register("album",
            () -> DataComponentType.<Album>builder().persistent(Album.CODEC).networkSynchronized(Album.STREAM_CODEC).cacheEncoding().build());

    /** The power core a core tuner has picked (CoreTunerItem). */
    public static final Supplier<DataComponentType<net.minecraft.core.GlobalPos>> TUNED_CORE = COMPONENTS.register("tuned_core",
            () -> DataComponentType.<net.minecraft.core.GlobalPos>builder().persistent(net.minecraft.core.GlobalPos.CODEC)
                    .networkSynchronized(net.minecraft.core.GlobalPos.STREAM_CODEC).build());

    /** A camera's filter (PhotoFilters: 0 none). */
    public static final Supplier<DataComponentType<Integer>> CAMERA_FILTER = COMPONENTS.register("camera_filter",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** A camera's photo shape (PhotoShapes: classic, wide, tall). */
    public static final Supplier<DataComponentType<Integer>> CAMERA_SHAPE = COMPONENTS.register("camera_shape",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** A camera's portrait focus (what it's pointed at sharp, the rest blurred by how far it is from it). */
    public static final Supplier<DataComponentType<Boolean>> CAMERA_FOCUS = COMPONENTS.register("camera_focus",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    /**
     * Skies painted onto an item's texture at the infusion altar: for each pixel of its sprite (w x h, row by row from
     * the top), which (ShaderPaintStyles: two bytes, high first; 0: none).
     */
    public record ShaderPaint(int w, int h, byte[] pixels) {
        public static final com.mojang.serialization.Codec<ShaderPaint> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("w").forGetter(ShaderPaint::w),
                com.mojang.serialization.Codec.INT.fieldOf("h").forGetter(ShaderPaint::h),
                com.mojang.serialization.Codec.BYTE_BUFFER.xmap(b -> {
                    byte[] a = new byte[b.remaining()];
                    b.duplicate().get(a);
                    return a;
                }, java.nio.ByteBuffer::wrap).fieldOf("pixels").forGetter(ShaderPaint::pixels)).apply(i, ShaderPaint::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, ShaderPaint> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ShaderPaint::w,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ShaderPaint::h,
                        net.minecraft.network.codec.ByteBufCodecs.byteArray(64 * 64 * 2), ShaderPaint::pixels, ShaderPaint::new);

        public static ShaderPaint of(int w, int h, int[] styles) {
            byte[] b = new byte[w * h * 2];
            for (int i = 0; i < w * h; i++) {
                b[i * 2] = (byte) (styles[i] >> 8);
                b[i * 2 + 1] = (byte) styles[i];
            }
            return new ShaderPaint(w, h, b);
        }

        public int at(int x, int y) {
            if (x < 0 || y < 0 || x >= w || y >= h) {
                return 0;
            }
            int i = (y * w + x) * 2;
            return i + 1 < pixels.length ? (pixels[i] & 255) << 8 | pixels[i + 1] & 255 : 0;
        }

        public int[] styles() {
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out[y * w + x] = at(x, y);
                }
            }
            return out;
        }

        public boolean empty() {
            for (byte b : pixels) {
                if (b != 0) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ShaderPaint p && p.w == w && p.h == h && java.util.Arrays.equals(p.pixels, pixels);
        }

        @Override
        public int hashCode() {
            return (w * 31 + h) * 31 + java.util.Arrays.hashCode(pixels);
        }
    }

    public static final Supplier<DataComponentType<ShaderPaint>> SHADER_PAINT = COMPONENTS.register("shader_paint",
            () -> DataComponentType.<ShaderPaint>builder().persistent(ShaderPaint.CODEC).networkSynchronized(ShaderPaint.STREAM_CODEC).build());

    /**
     * An item's own texture, drawn at the infusion altar: its pixels (w x h, row by row from the top), 4 bytes each
     * (alpha, red, green, blue; alpha 0: no pixel). Drawn instead of the item's own (client/ShaderPaintRender).
     */
    public record ItemTexture(int w, int h, byte[] argb) {
        public static final com.mojang.serialization.Codec<ItemTexture> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("w").forGetter(ItemTexture::w),
                com.mojang.serialization.Codec.INT.fieldOf("h").forGetter(ItemTexture::h),
                com.mojang.serialization.Codec.BYTE_BUFFER.xmap(b -> {
                    byte[] a = new byte[b.remaining()];
                    b.duplicate().get(a);
                    return a;
                }, java.nio.ByteBuffer::wrap).fieldOf("argb").forGetter(ItemTexture::argb)).apply(i, ItemTexture::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, ItemTexture> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ItemTexture::w,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ItemTexture::h,
                        net.minecraft.network.codec.ByteBufCodecs.byteArray(64 * 64 * 4), ItemTexture::argb, ItemTexture::new);

        public static ItemTexture of(int w, int h, int[] argb) {
            byte[] b = new byte[w * h * 4];
            for (int i = 0; i < w * h; i++) {
                b[i * 4] = (byte) (argb[i] >>> 24);
                b[i * 4 + 1] = (byte) (argb[i] >> 16);
                b[i * 4 + 2] = (byte) (argb[i] >> 8);
                b[i * 4 + 3] = (byte) argb[i];
            }
            return new ItemTexture(w, h, b);
        }

        public int at(int x, int y) {
            int i = (y * w + x) * 4;
            if (x < 0 || y < 0 || x >= w || y >= h || i + 3 >= argb.length) {
                return 0;
            }
            return (argb[i] & 255) << 24 | (argb[i + 1] & 255) << 16 | (argb[i + 2] & 255) << 8 | argb[i + 3] & 255;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ItemTexture t && t.w == w && t.h == h && java.util.Arrays.equals(t.argb, argb);
        }

        @Override
        public int hashCode() {
            return (w * 31 + h) * 31 + java.util.Arrays.hashCode(argb);
        }
    }

    public static final Supplier<DataComponentType<ItemTexture>> ITEM_TEXTURE = COMPONENTS.register("item_texture",
            () -> DataComponentType.<ItemTexture>builder().persistent(ItemTexture.CODEC).networkSynchronized(ItemTexture.STREAM_CODEC).build());

    /**
     * Glow paint, at the infusion altar: which of an item's redrawn pixels (its ItemTexture, w x h) stay bright in the dark -
     * a bit each, row by row from the top.
     */
    public record PaintGlow(int w, int h, byte[] bits) {
        public static final com.mojang.serialization.Codec<PaintGlow> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("w").forGetter(PaintGlow::w),
                com.mojang.serialization.Codec.INT.fieldOf("h").forGetter(PaintGlow::h),
                com.mojang.serialization.Codec.BYTE_BUFFER.xmap(b -> {
                    byte[] a = new byte[b.remaining()];
                    b.duplicate().get(a);
                    return a;
                }, java.nio.ByteBuffer::wrap).fieldOf("bits").forGetter(PaintGlow::bits)).apply(i, PaintGlow::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, PaintGlow> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, PaintGlow::w,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, PaintGlow::h,
                        net.minecraft.network.codec.ByteBufCodecs.byteArray(64 * 64 / 8), PaintGlow::bits, PaintGlow::new);

        /** (None glowing: null.) */
        @org.jetbrains.annotations.Nullable
        public static PaintGlow of(int w, int h, boolean[] on) {
            byte[] b = new byte[(w * h + 7) / 8];
            boolean any = false;
            for (int i = 0; i < w * h && i < on.length; i++) {
                if (on[i]) {
                    b[i >> 3] |= (byte) (1 << (i & 7));
                    any = true;
                }
            }
            return any ? new PaintGlow(w, h, b) : null;
        }

        public boolean at(int x, int y) {
            int i = y * w + x;
            return x >= 0 && y >= 0 && x < w && y < h && (i >> 3) < bits.length && (bits[i >> 3] >> (i & 7) & 1) != 0;
        }

        public boolean[] on() {
            boolean[] out = new boolean[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out[y * w + x] = at(x, y);
            return out;
        }

        public boolean valid() {
            return w >= 1 && h >= 1 && w <= 64 && h <= 64 && bits.length == (w * h + 7) / 8;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof PaintGlow p && p.w == w && p.h == h && java.util.Arrays.equals(p.bits, bits);
        }

        @Override
        public int hashCode() {
            return (w * 31 + h) * 31 + java.util.Arrays.hashCode(bits);
        }
    }

    public static final Supplier<DataComponentType<PaintGlow>> PAINT_GLOW = COMPONENTS.register("paint_glow",
            () -> DataComponentType.<PaintGlow>builder().persistent(PaintGlow.CODEC).networkSynchronized(PaintGlow.STREAM_CODEC).build());

    /**
     * A piece of armour painted as it's worn, at the infusion altar: over its armour texture (the sheet the worn model
     * uses, w x h, row by row from the top), the skies on each pixel (2 bytes each, as ShaderPaint) and the pixels
     * redrawn (4 bytes each, ARGB, alpha 0: as it was; none at all: nothing redrawn). An armour piece without one wears
     * its icon's skies, spread over it (client/ArmorPaintRender).
     */
    public record ArmorPaint(int w, int h, byte[] skies, byte[] argb) {
        public static final int MAX = 256;
        public static final com.mojang.serialization.Codec<ArmorPaint> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("w").forGetter(ArmorPaint::w),
                com.mojang.serialization.Codec.INT.fieldOf("h").forGetter(ArmorPaint::h),
                com.mojang.serialization.Codec.BYTE_BUFFER.xmap(b -> {
                    byte[] a = new byte[b.remaining()];
                    b.duplicate().get(a);
                    return a;
                }, java.nio.ByteBuffer::wrap).fieldOf("skies").forGetter(ArmorPaint::skies),
                com.mojang.serialization.Codec.BYTE_BUFFER.xmap(b -> {
                    byte[] a = new byte[b.remaining()];
                    b.duplicate().get(a);
                    return a;
                }, java.nio.ByteBuffer::wrap).optionalFieldOf("argb", new byte[0]).forGetter(ArmorPaint::argb)).apply(i, ArmorPaint::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, ArmorPaint> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ArmorPaint::w,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ArmorPaint::h,
                        net.minecraft.network.codec.ByteBufCodecs.byteArray(MAX * MAX * 2), ArmorPaint::skies,
                        net.minecraft.network.codec.ByteBufCodecs.byteArray(MAX * MAX * 4), ArmorPaint::argb, ArmorPaint::new);

        /** styles: w x h (0: none); argb: w x h (alpha 0: as it was), or null (nothing redrawn). */
        public static ArmorPaint of(int w, int h, int[] styles, @org.jetbrains.annotations.Nullable int[] argb) {
            byte[] s = new byte[w * h * 2];
            for (int i = 0; i < w * h; i++) {
                s[i * 2] = (byte) (styles[i] >> 8);
                s[i * 2 + 1] = (byte) styles[i];
            }
            byte[] c = new byte[argb == null ? 0 : w * h * 4];
            if (argb != null) {
                for (int i = 0; i < w * h; i++) {
                    c[i * 4] = (byte) (argb[i] >>> 24);
                    c[i * 4 + 1] = (byte) (argb[i] >> 16);
                    c[i * 4 + 2] = (byte) (argb[i] >> 8);
                    c[i * 4 + 3] = (byte) argb[i];
                }
            }
            return new ArmorPaint(w, h, s, c);
        }

        /** Whether its sizes add up (w x h, both arrays the right length). */
        public boolean valid() {
            return w >= 1 && h >= 1 && w <= MAX && h <= MAX && skies.length == w * h * 2 && (argb.length == 0 || argb.length == w * h * 4);
        }

        public int sky(int x, int y) {
            int i = (y * w + x) * 2;
            if (x < 0 || y < 0 || x >= w || y >= h || i + 1 >= skies.length) {
                return 0;
            }
            return (skies[i] & 255) << 8 | skies[i + 1] & 255;
        }

        /** The pixel redrawn there (ARGB), or 0 (as it was). */
        public int colour(int x, int y) {
            int i = (y * w + x) * 4;
            if (x < 0 || y < 0 || x >= w || y >= h || i + 3 >= argb.length) {
                return 0;
            }
            return (argb[i] & 255) << 24 | (argb[i + 1] & 255) << 16 | (argb[i + 2] & 255) << 8 | argb[i + 3] & 255;
        }

        public boolean hasColours() {
            for (int i = 0; i + 3 < argb.length; i += 4) {
                if ((argb[i] & 255) > 16) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ArmorPaint p && p.w == w && p.h == h && java.util.Arrays.equals(p.skies, skies) && java.util.Arrays.equals(p.argb, argb);
        }

        @Override
        public int hashCode() {
            return ((w * 31 + h) * 31 + java.util.Arrays.hashCode(skies)) * 31 + java.util.Arrays.hashCode(argb);
        }
    }

    public static final Supplier<DataComponentType<ArmorPaint>> ARMOR_PAINT = COMPONENTS.register("armor_paint",
            () -> DataComponentType.<ArmorPaint>builder().persistent(ArmorPaint.CODEC).networkSynchronized(ArmorPaint.STREAM_CODEC).build());

    private ModComponents() {}
}
