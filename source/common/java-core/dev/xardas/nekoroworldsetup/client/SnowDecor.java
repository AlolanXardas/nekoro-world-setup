package dev.xardas.nekoroworldsetup.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;
import dev.xardas.nekoroworldsetup.WsConfig;

/**
 * Snow that is only drawn, never placed (snow.json "snowy_leaves", "snow_caps"): leaves in snowy biomes and under snow are
 * drawn white (one white leaves texture for every kind of leaves), and stairs, slabs, fences and walls under the open sky
 * in snowy biomes get the snow texture on their upper faces and a snowy edge on their sides, like snowy grass. The
 * loaders wrap the block models (SnowDecorModel).
 */
public final class SnowDecor {
    public enum Kind { LEAVES, CAP }

    private static final ResourceLocation LEAVES = ResourceLocation.fromNamespaceAndPath(NekoroWorldSetup.MOD_ID, "block/snowy_leaves");
    private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("block/snow");

    private static final Map<BlockState, Map<BakedQuad, List<BakedQuad>>> SNOWY = new ConcurrentHashMap<>();
    private static final Map<BakedQuad, BakedQuad> WHITE = new ConcurrentHashMap<>();
    private static volatile TextureAtlasSprite cachedSnow;
    private static volatile TextureAtlasSprite cachedLeaves;

    private SnowDecor() { }

    /** Which models get snow drawn on them, from the block of the model. */
    public static @Nullable Kind kindOf(Block block) {
        if (block instanceof LeavesBlock) return Kind.LEAVES;
        if (block instanceof StairBlock || block instanceof SlabBlock || block instanceof FenceBlock || block instanceof WallBlock) return Kind.CAP;
        return null;
    }

    /** Whether the block at pos gets its snow now. */
    public static boolean active(Kind kind, BlockAndTintGetter level, BlockPos pos) {
        WsConfig.Snow c = WsConfig.get().snow;
        BlockPos above = pos.above();
        // every leaf in a snowy biome, and any leaf with snow on it
        if (kind == Kind.LEAVES) return c.snowyLeaves && (level.getBlockState(above).getBlock() instanceof SnowLayerBlock || cold(pos));
        if (!c.snowCaps || !level.getBlockState(above).isAir() || level.getBrightness(LightLayer.SKY, above) < 15) return false;
        return cold(pos);
    }

    private static boolean cold(BlockPos pos) {
        ClientLevel client = Minecraft.getInstance().level;
        return client != null && client.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    /** After a resource reload the sprites are new: the quads are made again. */
    private static void checkAtlas() {
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite snow = atlas.getSprite(SNOW);
        if (snow != cachedSnow) {
            SNOWY.clear();
            WHITE.clear();
            cachedLeaves = atlas.getSprite(LEAVES);
            cachedSnow = snow;
        }
    }

    /** A leaf quad drawn with the white snowy leaves texture instead of its own, without the biome color. */
    public static BakedQuad whiteLeaf(BakedQuad quad) {
        checkAtlas();
        return WHITE.computeIfAbsent(quad, q -> retexture(q, cachedLeaves));
    }

    /** The white leaves texture, for loaders that change the quads as they are drawn (Fabric). */
    public static TextureAtlasSprite leavesSprite() {
        checkAtlas();
        return cachedLeaves;
    }

    public static float relU(TextureAtlasSprite sprite, float u) {
        return clamp((u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()));
    }

    public static float relV(TextureAtlasSprite sprite, float v) {
        return clamp((v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()));
    }

    /**
     * One quad of a stairs, slab, fence or wall model as it looks under snow: faces pointing up get the snow texture,
     * side faces a snowy edge along their top with a jagged lower border (only where nothing of the block stands on
     * that edge), faces pointing down stay. The shape stays the same: no snow is added on top.
     */
    public static List<BakedQuad> snowy(BlockState state, BakedQuad quad) {
        checkAtlas();
        return SNOWY.computeIfAbsent(state, s -> new ConcurrentHashMap<>()).computeIfAbsent(quad, q -> make(state, q));
    }

    private static List<BakedQuad> make(BlockState state, BakedQuad quad) {
        Direction dir = quad.getDirection();
        if (dir == Direction.UP) return List.of(retexture(quad, cachedSnow));
        if (dir.getAxis() == Direction.Axis.Y) return List.of(quad);
        int[] v = quad.getVertices();
        boolean alongX = dir.getAxis() == Direction.Axis.Z;
        float hMin = 1, hMax = 0, yMin = 1, yMax = 0, depth = 0;
        for (int i = 0; i < 4; i++) {
            float h = Float.intBitsToFloat(v[i * 8 + (alongX ? 0 : 2)]);
            float y = Float.intBitsToFloat(v[i * 8 + 1]);
            depth = Float.intBitsToFloat(v[i * 8 + (alongX ? 2 : 0)]);
            hMin = Math.min(hMin, h);
            hMax = Math.max(hMax, h);
            yMin = Math.min(yMin, y);
            yMax = Math.max(yMax, y);
        }
        float height = (yMax - yMin) * 16;
        int band = height >= 6 ? 3 : height >= 2.5F ? 1 : 0;
        if (band == 0 || hMax - hMin < 1E-4F) return List.of(quad);
        // a point just inside the face, just above its top: is a part of the block there?
        float inward = depth + (dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? -1 : 1) / 32F;
        List<AABB> boxes = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
        List<BakedQuad> out = new ArrayList<>();
        float edge = yMax - band / 16F;
        // the part below the deepest snow stays as it is
        if (edge > yMin + 1E-4F) out.add(part(quad, alongX, depth, hMin, hMax, yMin, yMax, hMin, hMax, yMin, edge, null));
        int first = (int) Math.floor(hMin * 16 + 1E-4F), last = (int) Math.ceil(hMax * 16 - 1E-4F) - 1;
        int[] snowAt = new int[Math.max(0, last - first + 1)];
        for (int p = first; p <= last; p++) {
            double h = (p + 0.5) / 16, y = yMax + 1 / 32.0;
            double px = alongX ? h : inward, pz = alongX ? inward : h;
            boolean covered = false;
            for (AABB box : boxes) {
                if (px > box.minX && px < box.maxX && y > box.minY && y < box.maxY && pz > box.minZ && pz < box.maxZ) covered = true;
            }
            snowAt[p - first] = covered ? 0 : Math.min(band, EDGE[p & 15]);
        }
        // columns of the same snow depth make one strip: the face above the edge, then the snow
        for (int p = first; p <= last; ) {
            int d = snowAt[p - first], q = p;
            while (q < last && snowAt[q + 1 - first] == d) q++;
            float a = Math.max(hMin, p / 16F), b = Math.min(hMax, (q + 1) / 16F);
            float snowLow = yMax - d / 16F;
            if (snowLow > edge + 1E-4F) out.add(part(quad, alongX, depth, hMin, hMax, yMin, yMax, a, b, Math.max(edge, yMin), snowLow, null));
            if (d > 0) out.add(part(quad, alongX, depth, hMin, hMax, yMin, yMax, a, b, snowLow, yMax, cachedSnow));
            p = q + 1;
        }
        return List.copyOf(out);
    }

    /** Snow depth in pixels along a side edge, per pixel column: a jagged border like snowy grass. */
    private static final int[] EDGE = {3, 2, 3, 3, 2, 1, 2, 3, 3, 2, 2, 3, 2, 1, 2, 3};

    /**
     * The rectangle a..b (along the face) x lo..hi of a side quad, as its own quad with the corners in the same order;
     * with the quad's own texture (snow null) or the snow texture without tint.
     */
    private static BakedQuad part(BakedQuad quad, boolean alongX, float depth, float hMin, float hMax, float yMin, float yMax,
                                  float a, float b, float lo, float hi, @Nullable TextureAtlasSprite snow) {
        int[] v = quad.getVertices();
        int[] data = v.clone();
        // texture coordinates are a linear function of the position on the face
        int i00 = -1, i10 = -1, i01 = -1;
        float hMid = (hMin + hMax) / 2, yMid = (yMin + yMax) / 2;
        for (int i = 0; i < 4; i++) {
            boolean right = Float.intBitsToFloat(v[i * 8 + (alongX ? 0 : 2)]) > hMid;
            boolean top = Float.intBitsToFloat(v[i * 8 + 1]) > yMid;
            if (!right && !top) i00 = i;
            if (right && !top) i10 = i;
            if (!right && top) i01 = i;
        }
        for (int i = 0; i < 4; i++) {
            int o = i * 8;
            boolean right = Float.intBitsToFloat(v[o + (alongX ? 0 : 2)]) > hMid;
            boolean top = Float.intBitsToFloat(v[o + 1]) > yMid;
            float h = right ? b : a, y = top ? hi : lo;
            data[o + (alongX ? 0 : 2)] = Float.floatToRawIntBits(h);
            data[o + 1] = Float.floatToRawIntBits(y);
            data[o + (alongX ? 2 : 0)] = Float.floatToRawIntBits(depth);
            float u, w;
            if (snow != null) {
                u = snow.getU(clamp(h));
                w = snow.getV(clamp(1 - y));
            } else {
                float fh = (h - hMin) / (hMax - hMin), fy = (y - yMin) / (yMax - yMin);
                u = uv(v, i00, 4) + fh * (uv(v, i10, 4) - uv(v, i00, 4)) + fy * (uv(v, i01, 4) - uv(v, i00, 4));
                w = uv(v, i00, 5) + fh * (uv(v, i10, 5) - uv(v, i00, 5)) + fy * (uv(v, i01, 5) - uv(v, i00, 5));
            }
            data[o + 4] = Float.floatToRawIntBits(u);
            data[o + 5] = Float.floatToRawIntBits(w);
        }
        return snow != null ? new BakedQuad(data, -1, quad.getDirection(), snow, quad.isShade())
                : new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
    }

    private static float uv(int[] v, int vertex, int index) {
        return Float.intBitsToFloat(v[vertex * 8 + index]);
    }

    /** The quad with the given texture in place of its own, without tint. */
    private static BakedQuad retexture(BakedQuad q, TextureAtlasSprite to) {
        TextureAtlasSprite from = q.getSprite();
        int[] data = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int o = i * 8;
            data[o + 4] = Float.floatToRawIntBits(to.getU(relU(from, Float.intBitsToFloat(data[o + 4]))));
            data[o + 5] = Float.floatToRawIntBits(to.getV(relV(from, Float.intBitsToFloat(data[o + 5]))));
        }
        return new BakedQuad(data, -1, q.getDirection(), to, q.isShade());
    }

    private static float clamp(float f) {
        return Math.max(0, Math.min(1, f));
    }
}
