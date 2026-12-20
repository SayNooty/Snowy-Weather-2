package com.snowyweather2.client;

import com.mojang.logging.LogUtils;
import com.snowyweather2.Config;
import com.snowyweather2.ConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import org.slf4j.Logger;

/**
 * The client half of the mod: the frost white tint of the vegetation (setting 4) and the fade
 * of the vanilla rain fog while it snows, so a snowfall never hides the world behind a haze.
 *
 * <p>The tint itself is applied by the {@code BlockColors} mixin with the blend that is
 * smoothed here, the fog fade by the {@code FogRenderer} mixin with the snowfall strength
 * that is smoothed here.</p>
 *
 * <p>This class only loads on the physical client: the main mod class reaches it through
 * {@link net.minecraftforge.fml.DistExecutor}.</p>
 */
public final class SnowyWeather2Client {
    private static final Logger LOGGER = LogUtils.getLogger();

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

    private SnowyWeather2Client() {}

    /**
     * Client only setup: the config screen for the mods list (Mods screen &gt; this mod &gt;
     * config button) and the tick handler that smooths the snowfall fog fade.
     */
    public static void init() {
        // Allows Forge to create a config screen for this mod's configs.
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, modsScreen) -> new ConfigScreen(modsScreen)));

        MinecraftForge.EVENT_BUS.register(ClientEvents.class);
        LOGGER.debug("Snowy Weather 2 client setup complete");
    }

    /** @return the smoothed strength of the snowfall at the camera, for the fog mixin */
    public static float getSnowStrength() {
        return snowStrength;
    }

    /** @return the blend with which the vegetation tint is currently faded, for the colour mixin */
    public static float getVegetationBlend() {
        return vegetationBlend;
    }

    /**
     * Fades the vegetation tint of setting 4 towards the colour the setting asks for over a
     * second, and rebuilds the visible chunk sections while it moves, so the colour of the
     * grass and the leaves changes smoothly instead of chunk by chunk.
     */
    private static void updateVegetationTint() {
        Minecraft minecraft = Minecraft.getInstance();
        float target = Config.SNOWY_VEGETATION.get() ? 1.0F : 0.0F;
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
        Vec3 position = minecraft.gameRenderer.getMainCamera().getPosition();
        int cameraSectionX = SectionPos.blockToSectionCoord(Mth.floor(position.x));
        int cameraSectionZ = SectionPos.blockToSectionCoord(Mth.floor(position.z));
        int renderDistance = minecraft.options.getEffectiveRenderDistance();
        int minSectionY = level.getMinSection();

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
                    minecraft.levelRenderer.setSectionDirty(x, minSectionY + index, z);
                }
            }
        }
    }

    /**
     * @param color the colour the block had before the fade
     * @param blend how far the colour is faded towards frost white, 0.0 to 1.0
     * @return the colour blended towards fully opaque white
     */
    public static int frostTint(int color, float blend) {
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

        Vec3 position = minecraft.gameRenderer.getMainCamera().getPosition();
        BlockPos pos = BlockPos.containing(position.x, position.y, position.z);

        // No snow weather while the camera is inside a fluid or powder snow.
        if (!level.getFluidState(pos).isEmpty() || level.getBlockState(pos).is(Blocks.POWDER_SNOW)) {
            return false;
        }

        Biome biome = level.getBiome(pos).value();
        return biome.getPrecipitationAt(pos) == Biome.Precipitation.SNOW;
    }

    /** Moves {@code current} one step closer to {@code target}. */
    private static float approach(float current, float target, float step) {
        return current + Mth.clamp(target - current, -step, step);
    }

    /** @return true when the state is one of the vegetation that turns frost white */
    public static boolean isSnowyVegetation(BlockState state) {
        return state.is(BlockTags.LEAVES)
                || state.getBlock() instanceof LeavesBlock
                || state.is(Blocks.GRASS_BLOCK)
                // In this Minecraft version the short grass block is still called "grass".
                || state.is(Blocks.GRASS)
                || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN)
                || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.VINE);
    }

    /**
     * Client side behaviour: fading the rain fog of a snowfall out so the world stays clear.
     */
    public static class ClientEvents {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            boolean snowfall = isSnowfallAtCamera();

            // The suppression fades in and out over half a second instead of switching abruptly
            // when the player walks into or out of a snowfall (across a biome border).
            snowStrength = approach(snowStrength, snowfall ? 1.0F : 0.0F, 0.1F);

            // Fading the vegetation tint of setting 4 towards its new colour instead of jumping.
            updateVegetationTint();
        }
    }
}
