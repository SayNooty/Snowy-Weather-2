package com.snowyweather2.client;

import com.snowyweather2.Config;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/**
 * The client half of the mod: the frost white tint of the vegetation (setting 4) and the fade
 * of the vanilla rain fog while it snows, so a snowfall never hides the world behind a haze.
 *
 * <p>This class only loads on the physical client, the same as on NeoForge.</p>
 */
public final class SnowyWeather2Client implements ClientModInitializer {

    /**
     * Smoothed strength with which the vanilla rain fog is faded out while it is snowing at
     * the camera: 0.0 while dry, 1.0 while snowing. The smoothing keeps the view distance
     * from jumping when a snowfall starts or ends.
     */
    private static float snowStrength;

    /**
     * Blend with which the vegetation tint of setting 4 is currently faded towards frost
     * white: 0.0 while the vegetation keeps its vanilla colours, 1.0 while it is white.
     */
    private static float vegetationBlend;

    /**
     * Portion of the whole colour distance the vegetation tint covers in one tick: a fade
     * over one second at the twenty ticks a second of the game.
     */
    private static final float VEGETATION_FADE_STEP = 0.05F;

    @Override
    public void onInitializeClient() {
        // The vegetation gets a frosty white tint while the setting is on (setting 4).
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> registerSnowyTints());
        // Suppressing the vanilla rain fog while it snows, so a snowfall never hides the world.
        ClientTickEvents.END_CLIENT_TICK.register(client -> updateSnowfallFog());
        // Fading the vegetation tint of setting 4 towards its new colour instead of jumping.
        ClientTickEvents.END_CLIENT_TICK.register(client -> updateVegetationTint());
    }

    /**
     * Wraps the tint source of every tinted block so that the vegetation can be turned frost
     * white. The wrapping itself is harmless for all other blocks: the white tint is only
     * applied to the blocks of {@link #isSnowyVegetation(BlockState)}.
     *
     * <p>The vanilla tint sources are already built by the time the client has started, so the
     * wrapped list simply takes their place - exactly what the NeoForge colour registration does.</p>
     */
    private static void registerSnowyTints() {
        BlockColors blockColors = Minecraft.getInstance().getBlockColors();
        for (Block block : BuiltInRegistries.BLOCK) {
            List<BlockTintSource> existing = blockColors.getTintSources(block.defaultBlockState());
            if (existing.isEmpty()) {
                continue; // For example cherry leaves, which are coloured by their texture.
            }
            List<BlockTintSource> wrapped = new ArrayList<>(existing.size());
            for (BlockTintSource source : existing) {
                wrapped.add(new SnowyVegetationTint(source));
            }
            BlockColorRegistry.register(wrapped, block);
        }
    }

    private static void updateSnowfallFog() {
        boolean snowfall = isSnowfallAtCamera();

        // The suppression fades in and out over half a second instead of switching abruptly
        // when the player walks into or out of a snowfall (across a biome border).
        snowStrength = approach(snowStrength, snowfall ? 1.0F : 0.0F, 0.1F);
    }

    /**
     * Fades the vegetation tint of setting 4 towards the colour the setting asks for over a
     * second, and rebuilds the visible chunk sections while it moves, so the colour of the
     * grass and the leaves changes smoothly instead of chunk by chunk.
     */
    private static void updateVegetationTint() {
        Minecraft minecraft = Minecraft.getInstance();
        float target = Config.snowyVegetation ? 1.0F : 0.0F;
        if (minecraft.level == null) {
            // Nothing to tint outside a world: take the setting as it is, so the chunks built
            // after joining already have the colour the player wants.
            vegetationBlend = target;
            return;
        }

        float previous = vegetationBlend;
        vegetationBlend = approach(previous, target, VEGETATION_FADE_STEP);
        if (vegetationBlend != previous) {
            rebuildVisibleVegetation();
        }
    }

    /**
     * Marks every visible chunk section that holds vegetation for rebuilding, so the colour
     * baked into its mesh follows the fade. Only the sections of the render distance around
     * the camera are touched; empty sections and sections without vegetation are skipped.
     */
    private static void rebuildVisibleVegetation() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Vec3 position = minecraft.gameRenderer.mainCamera().position();
        int cameraSectionX = SectionPos.blockToSectionCoord(Mth.floor(position.x));
        int cameraSectionZ = SectionPos.blockToSectionCoord(Mth.floor(position.z));
        int renderDistance = minecraft.options.getEffectiveRenderDistance();
        int minSectionY = level.getMinSectionY();

        for (int x = cameraSectionX - renderDistance; x <= cameraSectionX + renderDistance; x++) {
            for (int z = cameraSectionZ - renderDistance; z <= cameraSectionZ + renderDistance; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int index = 0; index < sections.length; index++) {
                    LevelChunkSection section = sections[index];
                    if (section.hasOnlyAir() || !section.maybeHas(SnowyWeather2Client::isSnowyVegetation)) {
                        continue;
                    }
                    minecraft.levelExtractor.setSectionDirty(x, minSectionY + index, z);
                }
            }
        }
    }

    /**
     * @param color the colour the block had before the fade
     * @param blend how far the colour is faded towards frost white, 0.0 to 1.0
     * @return the colour blended towards fully opaque white
     */
    private static int frostTint(int color, float blend) {
        int red = (int) Mth.lerp(blend, (color >> 16) & 0xFF, 0xFF);
        int green = (int) Mth.lerp(blend, (color >> 8) & 0xFF, 0xFF);
        int blue = (int) Mth.lerp(blend, color & 0xFF, 0xFF);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    /**
     * @return true when it is snowing at the camera position (raining and a biome where
     *         precipitation falls as snow)
     */
    private static boolean isSnowfallAtCamera() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !level.isRaining()) {
            return false;
        }

        Vec3 position = minecraft.gameRenderer.mainCamera().position();
        BlockPos pos = BlockPos.containing(position.x, position.y, position.z);

        // No snow weather while the camera is inside a fluid or powder snow.
        if (!level.getFluidState(pos).isEmpty() || level.getBlockState(pos).is(Blocks.POWDER_SNOW)) {
            return false;
        }

        Biome biome = level.getBiome(pos).value();
        return biome.getPrecipitationAt(pos, level.getSeaLevel()) == Biome.Precipitation.SNOW;
    }

    /** Moves {@code current} one step closer to {@code target}. */
    private static float approach(float current, float target, float step) {
        float difference = target - current;
        return current + Math.max(-step, Math.min(step, difference));
    }

    /**
     * Takes the fog that the vanilla weather adds while it is snowing away again: the clear
     * weather view distance is blended back in, so a snowfall never hides the world behind
     * a haze and the screen stays clear even under a roof. Fog that does not come from the
     * weather (darkness, blindness, water, the fade at the very edge of the render distance)
     * is left alone. Called by the {@code AtmosphericFogEnvironment} mixin at the end of its
     * fog setup, the equivalent of the NeoForge render fog event.
     *
     * <p>The clear weather values of the camera are what the vanilla rain fog is applied on
     * top of, so blending towards them fades exactly the weather fog out.</p>
     */
    public static void fadeSnowfallFog(FogData fogData, Camera camera, DeltaTracker deltaTracker) {
        if (snowStrength <= 0.001F) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.hud.getBossOverlay().shouldCreateWorldFog()) {
            return; // The boss bar wants its own fog: do not touch it.
        }

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        EnvironmentAttributeProbe probe = camera.attributeProbe();
        float clearNear = probe.getValue(EnvironmentAttributes.FOG_START_DISTANCE, partialTick);
        float clearFar = probe.getValue(EnvironmentAttributes.FOG_END_DISTANCE, partialTick);

        fogData.environmentalStart = Mth.lerp(snowStrength, fogData.environmentalStart, clearNear);
        fogData.environmentalEnd = Mth.lerp(snowStrength, fogData.environmentalEnd, clearFar);
    }

    /** @return true when the state is one of the vegetation that turns frost white */
    private static boolean isSnowyVegetation(BlockState state) {
        return state.is(BlockTags.LEAVES)
                || state.getBlock() instanceof LeavesBlock
                || state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN)
                || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.LEAF_LITTER)
                || state.is(Blocks.BUSH)
                || state.is(Blocks.VINE);
    }

    /**
     * Tint source decorator that gives the vegetation its snowy look while the setting is on
     * (setting 4). The textures of grass blocks, leaves and the like are grey, so a white tint
     * turns them frost white; every other block keeps the colour of its own tint source.
     */
    private record SnowyVegetationTint(BlockTintSource delegate) implements BlockTintSource {
        @Override
        public int color(BlockState state) {
            return snowTint(state, this.delegate.color(state));
        }

        @Override
        public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return snowTint(state, this.delegate.colorInWorld(state, level, pos));
        }

        @Override
        public int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return snowTint(state, this.delegate.colorAsTerrainParticle(state, level, pos));
        }

        @Override
        public Set<Property<?>> relevantProperties() {
            return this.delegate.relevantProperties();
        }

        /** @return the white tint of the vegetation, or the colour the block had before */
        private static int snowTint(BlockState state, int base) {
            if (vegetationBlend <= 0.0F || !isSnowyVegetation(state)) {
                return base;
            }
            return frostTint(base, vegetationBlend);
        }
    }
}
