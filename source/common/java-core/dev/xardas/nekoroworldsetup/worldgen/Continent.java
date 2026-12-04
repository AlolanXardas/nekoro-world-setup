package dev.xardas.nekoroworldsetup.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

import dev.xardas.nekoroworldsetup.WsConfig;

/**
 * The continent world shape (worldgen.json "continent", or the "Continent" world type). The overworld's
 * continentalness (minecraft:overworld/continents, read by the terrain height and by the biome choice alike) is
 * replaced: inland everywhere within land_radius, deep ocean from ocean_radius on, with a coast in between. Climate
 * zones (temperature and vegetation noise) can be made smaller, so every biome fits on the continent, and the
 * temperature can run from cold on one side to warm on the other.
 */
public final class Continent {
    /** Set while the random state of a world with the "Continent" world type is built. */
    private static final ThreadLocal<Boolean> PRESET = ThreadLocal.withInitial(() -> false);
    /** Guards the recursive mapAll in the climate scaling. */
    public static final ThreadLocal<Boolean> MAPPING = ThreadLocal.withInitial(() -> false);

    private Continent() { }

    public static boolean active() {
        return PRESET.get() || WsConfig.get().worldgen.continent;
    }

    public static <T> T withPreset(boolean preset, java.util.function.Supplier<T> build) {
        boolean old = PRESET.get();
        PRESET.set(preset || old);
        try {
            return build.get();
        } finally {
            PRESET.set(old);
        }
    }

    /** The overworld continentalness (normal and large biomes). */
    private static final Set<ResourceLocation> CONTINENTS = Set.of(
            ResourceLocation.withDefaultNamespace("overworld/continents"),
            ResourceLocation.withDefaultNamespace("overworld_large_biomes/continents"));

    /**
     * The continent shape or more_land around a continentalness function, or null when this id is not one or both
     * are off. Used for the router's own reference (biomes) and for the spline coordinates of offset, factor and
     * jaggedness (terrain height), which read the function directly; terrain and biomes must see the same value.
     */
    public static DensityFunction replaceContinents(ResourceLocation id, DensityFunction original) {
        if (!CONTINENTS.contains(id)) return null;
        if (active()) return Shape.of(original);
        double moreLand = WsConfig.get().worldgen.moreLand;
        // more_land: the whole continentalness moves up (more inland) or down (more ocean)
        return moreLand == 0 ? null : DensityFunctions.add(original, DensityFunctions.constant(moreLand));
    }

    /** How much smaller the climate zones are sampled: biome_size everywhere, climate_scale on top on a continent. */
    public static double climateScale() {
        WsConfig.Worldgen w = WsConfig.get().worldgen;
        return (active() ? w.climateScale : 1.0) / w.biomeSize;
    }

    /**
     * Continentalness inside the continent: the whole vanilla range squeezed onto inland values (from mid inland up),
     * so no low basins fill with water and no ocean or coast biomes appear inside.
     */
    static double landValue(double c) {
        return 0.03 + (Mth.clamp(c, -1.2, 1.0) + 1.2) / 2.2 * 0.97;
    }

    /** Continentalness beyond it: deep ocean, never land. */
    static double oceanValue(double c) {
        return Math.min(c, -0.6);
    }

    /**
     * Wraps the original continentalness. Land up to land_radius; the coast starts somewhere between land_radius and
     * ocean_radius - coast_width (the original value moves it in and out, so the shore is not a circle), and from
     * ocean_radius on there is only ocean.
     */
    public record Shape(DensityFunction inner, double centerX, double centerZ, double land, double ocean, double coast)
            implements DensityFunction {

        public static Shape of(DensityFunction inner) {
            WsConfig cfg = WsConfig.get();
            WsConfig.Worldgen w = cfg.worldgen;
            return new Shape(inner, cfg.world.centerX, cfg.world.centerZ, w.continentLand, w.continentOcean, w.continentCoast);
        }

        @Override
        public double compute(FunctionContext context) {
            double c = inner.compute(context);
            double dx = context.blockX() - centerX;
            double dz = context.blockZ() - centerZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            double wander = Mth.clamp((c + 1) / 2, 0.0, 1.0);
            double coastStart = land + wander * Math.max(0, ocean - coast - land);
            double t = Mth.clamp((distance - coastStart) / coast, 0.0, 1.0);
            t = t * t * (3 - 2 * t);
            return Mth.lerp(t, landValue(c), oceanValue(c));
        }

        @Override
        public void fillArray(double[] values, ContextProvider provider) {
            provider.fillAllDirectly(values, this);
        }

        @Override
        public DensityFunction mapAll(Visitor visitor) {
            return visitor.apply(new Shape(inner.mapAll(visitor), centerX, centerZ, land, ocean, coast));
        }

        @Override
        public double minValue() {
            return Math.min(inner.minValue(), -0.6);
        }

        @Override
        public double maxValue() {
            return Math.max(inner.maxValue(), 1.0);
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            // never written to a file; built only while a world's terrain is wired up
            return KeyDispatchDataCodec.of(MapCodec.unit(this));
        }
    }

    /** Whether the temperature of this world gets the cold-to-warm gradient. */
    public static boolean gradient() {
        WsConfig.Worldgen w = WsConfig.get().worldgen;
        return active() && w.climateGradient && w.gradientStrength > 0;
    }

    /**
     * Temperature with a gradient: colder toward the "cold" side, warmer toward the other, the usual noise mixed in
     * by 1 - strength. The gradient runs from -1 to 1 across the land and stays there over the ocean.
     */
    public record Gradient(DensityFunction inner, double center, double span, int axis, double sign, double strength)
            implements DensityFunction {

        public static Gradient of(DensityFunction inner) {
            WsConfig cfg = WsConfig.get();
            WsConfig.Worldgen w = cfg.worldgen;
            String cold = w.gradientCold;
            boolean alongX = cold.equals("west") || cold.equals("east");
            // cold toward north (-z) or west (-x): the value rises with the coordinate
            double sign = cold.equals("north") || cold.equals("west") ? 1 : -1;
            return new Gradient(inner, alongX ? cfg.world.centerX : cfg.world.centerZ, w.continentLand, alongX ? 0 : 1,
                    sign, w.gradientStrength);
        }

        @Override
        public double compute(FunctionContext context) {
            double pos = axis == 0 ? context.blockX() : context.blockZ();
            double g = Mth.clamp(sign * (pos - center) / span, -1.0, 1.0);
            return Mth.lerp(strength, inner.compute(context), g);
        }

        @Override
        public void fillArray(double[] values, ContextProvider provider) {
            provider.fillAllDirectly(values, this);
        }

        @Override
        public DensityFunction mapAll(Visitor visitor) {
            return visitor.apply(new Gradient(inner.mapAll(visitor), center, span, axis, sign, strength));
        }

        @Override
        public double minValue() {
            return Math.min(inner.minValue(), -1.0);
        }

        @Override
        public double maxValue() {
            return Math.max(inner.maxValue(), 1.0);
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return KeyDispatchDataCodec.of(MapCodec.unit(this));
        }
    }

    /** Samples the wrapped function at x * scale, z * scale: the same pattern, smaller. */
    public record ScaleXZ(DensityFunction inner, double scale) implements DensityFunction {
        @Override
        public double compute(FunctionContext context) {
            return inner.compute(new SinglePointContext(
                    Mth.floor(context.blockX() * scale), context.blockY(), Mth.floor(context.blockZ() * scale)));
        }

        @Override
        public void fillArray(double[] values, ContextProvider provider) {
            provider.fillAllDirectly(values, this);
        }

        @Override
        public DensityFunction mapAll(Visitor visitor) {
            return visitor.apply(new ScaleXZ(inner.mapAll(visitor), scale));
        }

        @Override
        public double minValue() {
            return inner.minValue();
        }

        @Override
        public double maxValue() {
            return inner.maxValue();
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return KeyDispatchDataCodec.of(MapCodec.unit(this));
        }
    }
}
