package com.snowyweather2;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.chicken.ChickenVariants;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.CowVariants;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.pig.PigVariants;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.variant.VariantUtils;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.WeatherData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Snowy Weather 2 - snow falls instead of rain in all Overworld biomes (including modded ones)
 * and open water freezes. See the biome tags {@code snowy_weather_2:support_biome_in_snow} and
 * {@code snowy_weather_2:exclude} and the thirteen config settings in {@link Config}.
 */
@Mod(SnowyWeather2.MODID)
public class SnowyWeather2 {
    public static final String MODID = "snowy_weather_2";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Serializers for our biome modifier types. */
    public static final DeferredRegister<MapCodec<? extends BiomeModifier>> BIOME_MODIFIER_SERIALIZERS = DeferredRegister
            .create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MODID);

    /** The {@code snowy_weather_2:snowy_climate} biome modifier serializer. */
    public static final DeferredHolder<MapCodec<? extends BiomeModifier>, MapCodec<SnowyClimateBiomeModifier>> SNOWY_CLIMATE_TYPE = BIOME_MODIFIER_SERIALIZERS
            .register("snowy_climate", () -> SnowyClimateBiomeModifier.CODEC);

    public SnowyWeather2(IEventBus modEventBus, ModContainer modContainer) {
        BIOME_MODIFIER_SERIALIZERS.register(modEventBus);

        // All thirteen settings in one common config file.
        modContainer.registerConfig(ModConfig.Type.LOCAL, Config.SPEC);
        // Keep the vanilla snow accumulation game rule in sync with the config.
        modEventBus.addListener(SnowyWeather2::onConfigReload);

        NeoForge.EVENT_BUS.register(ServerEvents.class);
    }

    private static void onConfigReload(ModConfigEvent.Reloading event) {
        onConfigChanged();
    }

    /**
     * Pushes the config values that have to reach the running game right away into it, so the
     * config screen of the mod can apply a change without waiting for a reload.
     */
    static void onConfigChanged() {
        Config.applyGameRules(ServerLifecycleHooks.getCurrentServer());
        // The freezing history belongs to the old settings: without it, ice that froze under
        // the old settings could be converted after the switch, and existing ice must stay.
        ServerEvents.resetFreezingScan();
    }

    /**
     * Game (NeoForge) bus events: game rule setup, the thunderstorm suppression of setting 10,
     * the snow accumulation, the freezing of open water, the snowy mob variants of the Overworld
     * and the player slowdown in snow layers.
     */
    public static class ServerEvents {
        /** Attribute modifier id of the slowdown of setting 11. */
        private static final Identifier SNOW_SLOWDOWN_ID = Identifier.fromNamespaceAndPath(SnowyWeather2.MODID, "snow_slowdown");

        /** Positions where a player has just placed a block, so their ice is never melted. */
        private static final LongOpenHashSet PLACED_BY_PLAYER = new LongOpenHashSet();

        /**
         * Water surfaces seen at the last freezing pass. A position of this set that has
         * turned into ice since has just been frozen by the game, so that fresh ice follows
         * the config while ice that was already there is never touched.
         */
        private static final LongOpenHashSet PREVIOUS_SURFACE_WATER = new LongOpenHashSet();

        /** Water surfaces seen while building {@link #PREVIOUS_SURFACE_WATER}. */
        private static final LongOpenHashSet CURRENT_SURFACE_WATER = new LongOpenHashSet();

        /** The biomes the mod keeps its hands off of - the underground biomes by default. */
        private static final TagKey<Biome> EXCLUDE = TagKey.create(Registries.BIOME,
                Identifier.fromNamespaceAndPath(SnowyWeather2.MODID, "exclude"));

        @SubscribeEvent
        public static void onServerStarted(ServerStartedEvent event) {
            PLACED_BY_PLAYER.clear();
            PREVIOUS_SURFACE_WATER.clear();
            CURRENT_SURFACE_WATER.clear();
            Config.applyGameRules(event.getServer());
        }

        /**
         * Remembers every ice block a player places in the Overworld, so that ice the player put
         * there on purpose is never melted away or turned into another ice type by the mod. The
         * marker is dropped again as soon as the position stops being a frozen surface.
         */
        @SubscribeEvent
        public static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
            if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
                return;
            }
            if (isFrozenSurface(event.getPlacedBlock())) {
                PLACED_BY_PLAYER.add(event.getPos().asLong());
            }
        }

        /**
         * Keeps the Overworld to the snowy mob variants: cows, pigs and chickens spawn with their
         * cold variant, skeletons spawn as strays and regular zombies spawn as frostbites. Only
         * freshly spawned entities are converted;
         * mobs loaded from an existing save keep their looks. While thunderstorms are disabled in
         * the config, no lightning bolt is ever added to the world. World generation feeds its
         * mobs through this same event with {@code loadedFromDisk} false, so new chunks get the
         * snowy variants as well.
         */
        @SubscribeEvent
        public static void onEntityJoin(EntityJoinLevelEvent event) {
            if (event.loadedFromDisk()) {
                return;
            }
            if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
                return;
            }

            Entity entity = event.getEntity();
            if (!Config.THUNDERSNOW.get() && entity.getType() == EntityTypes.LIGHTNING_BOLT) {
                event.setCanceled(true);
                return;
            }
            if (!Config.SNOWY_MOB_VARIANTS.get()) {
                return;
            }
            // The biomes of the exclude tag - the underground biomes by default - stay vanilla:
            // no winter variants spawn down there.
            if (isExcluded(level, entity.blockPosition())) {
                return;
            }

            if (entity instanceof Cow cow) {
                cow.setVariant(VariantUtils.getDefaultOrAny(level.registryAccess(), CowVariants.COLD));
            } else if (entity instanceof Chicken chicken) {
                chicken.setVariant(VariantUtils.getDefaultOrAny(level.registryAccess(), ChickenVariants.COLD));
            } else if (entity instanceof Pig pig) {
                pig.setComponent(DataComponents.PIG_VARIANT,
                        VariantUtils.getDefaultOrAny(level.registryAccess(), PigVariants.COLD));
            } else if (entity.getType() == EntityTypes.SKELETON && entity instanceof Skeleton skeleton
                    && skeleton.level() == level) {
                // The conversion keeps the equipment, the passengers and the riding of the skeleton,
                // so spider jockeys simply ride a stray instead.
                event.setCanceled(true);
                skeleton.convertTo(EntityTypes.STRAY, ConversionParams.single(skeleton, true, true), stray -> {});
            } else if (entity.getType() == EntityTypes.ZOMBIE && entity instanceof Zombie zombie
                    && zombie.level() == level) {
                // Regular zombies spawn as the frostbite variant introduced in 26.4. The type check
                // keeps husks, drowned and frostbites themselves out, so the conversion never loops.
                event.setCanceled(true);
                zombie.convertTo(EntityTypes.FROSTBITE, ConversionParams.single(zombie, true, true), frostbite -> {});
            }
        }

        /**
         * Slows the player down while they stand inside a snow layer (setting 11, off by default).
         * The modifier is transient, so it is never written to the save and is re-evaluated every tick.
         */
        @SubscribeEvent
        public static void onPlayerTick(PlayerTickEvent.Post event) {
            Player player = event.getEntity();
            if (player.level().isClientSide()) {
                return;
            }
            AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed == null) {
                return;
            }

            boolean slowed = Config.SNOW_SLOWDOWN.get()
                    && Config.SNOW_SLOWDOWN_STRENGTH.get() > 0.0D
                    && !player.isSpectator()
                    && !player.getAbilities().flying
                    && player.onGround()
                    && isDeepEnoughSnow(player);

            if (slowed) {
                double amount = -Config.SNOW_SLOWDOWN_STRENGTH.get();
                AttributeModifier current = speed.getModifier(SNOW_SLOWDOWN_ID);
                if (current == null || current.amount() != amount) {
                    speed.addOrUpdateTransientModifier(
                            new AttributeModifier(SNOW_SLOWDOWN_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
                }
            } else if (speed.hasModifier(SNOW_SLOWDOWN_ID)) {
                speed.removeModifier(SNOW_SLOWDOWN_ID);
            }
        }

        /** @return true when the snow layer the player stands in is at least as deep as configured */
        private static boolean isDeepEnoughSnow(Player player) {
            BlockState state = player.level().getBlockState(player.blockPosition());
            if (!state.is(Blocks.SNOW)) {
                return false;
            }
            int layers = state.getValue(SnowLayerBlock.LAYERS);
            return layers >= Math.min(Config.SNOW_SLOWDOWN_MIN_LAYERS.get(), 8);
        }

        @SubscribeEvent
        public static void onLevelTick(LevelTickEvent.Post event) {
            if (!(event.getLevel() instanceof ServerLevel level) || !event.hasTime()) {
                return;
            }

            MinecraftServer server = level.getServer();

            // Thunderstorms are kept out of the Overworld while they are disabled (setting 10).
            if (level.dimension() == Level.OVERWORLD && !Config.THUNDERSNOW.get()) {
                stripThunder(server);
            }

            int maxLayers = Config.SNOW_LAYERS.get();
            boolean controlFreezing = level.dimension() == Level.OVERWORLD && freezingNeedsControl();

            // Extra accumulation attempts on top of the vanilla rate (vanilla performs 3 attempts
            // of 1/48 per chunk per tick through random ticking and the max_snow_accumulation_height rule).
            int attempts = 0;
            boolean toSnowBlocks = false;
            if (maxLayers > 0) {
                attempts = switch (Config.ACCUMULATION_SPEED.get()) {
                    case SLOW -> 0;
                    case MEDIUM -> 3;
                    case FAST -> 9;
                };
                toSnowBlocks = Config.SNOW_BLOCKS.get() && maxLayers >= 8;
            }

            if (!controlFreezing && attempts == 0 && !toSnowBlocks) {
                return; // Nothing to do in this level.
            }

            LongOpenHashSet chunkKeys = collectTickingChunks(level);

            if (controlFreezing) {
                controlWaterFreezing(level, chunkKeys);
            }
            if (attempts > 0 || toSnowBlocks) {
                accumulateSnow(level, chunkKeys, attempts, Math.min(maxLayers, 8), toSnowBlocks);
            }
        }

        /**
         * Takes the thunder out of the weather of the Overworld while thunderstorms are disabled
         * in the config (setting 10): the sky stays bright and no lightning bolt spawns on its own.
         */
        private static void stripThunder(MinecraftServer server) {
            WeatherData weather = server.getWeatherData();
            if (weather.isThundering()) {
                server.setWeatherParameters(weather.getClearWeatherTime(), weather.getRainTime(),
                        weather.isRaining(), false);
            }
        }

        /**
         * Collects the chunks that are currently ticking around the players of this level plus
         * the force loaded ones. Both the snow accumulation and the freezing control work on them.
         */
        private static LongOpenHashSet collectTickingChunks(ServerLevel level) {
            MinecraftServer server = level.getServer();
            int radius = Math.max(server.getPlayerList().getViewDistance(),
                    server.getPlayerList().getSimulationDistance());

            LongOpenHashSet chunkKeys = new LongOpenHashSet();
            for (ServerPlayer player : level.players()) {
                ChunkPos center = player.chunkPosition();
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        chunkKeys.add(ChunkPos.pack(center.x() + dx, center.z() + dz));
                    }
                }
            }
            chunkKeys.addAll(level.getChunkSource().getForceLoadedChunks());
            return chunkKeys;
        }

        /** @return true while the mod has to interfere with the vanilla freezing of open water */
        private static boolean freezingNeedsControl() {
            return !Config.FREEZE_WATER.get()
                    || Config.FREEZE_SPEED.get() != Config.FreezeSpeed.SLOW
                    || Config.ICE_TYPE.get() != Config.IceType.NORMAL;
        }

        /**
         * Takes over the freezing of open water in the Overworld: with freezing disabled every
         * water surface that vanilla turned into ice is turned straight back into water, with a
         * configured ice type the ice vanilla froze is turned into that ice type instead, and
         * with a freezing speed above Slow extra freeze attempts are performed on top of the
         * vanilla rate.
         */
        private static void controlWaterFreezing(ServerLevel level, LongOpenHashSet chunkKeys) {
            if (!Config.FREEZE_WATER.get()) {
                updateFrozenWaterSurfaces(level, chunkKeys);
                return;
            }

            if (Config.ICE_TYPE.get() != Config.IceType.NORMAL) {
                updateFrozenWaterSurfaces(level, chunkKeys);
            }

            int attempts = switch (Config.FREEZE_SPEED.get()) {
                case SLOW -> 0;
                case MEDIUM -> 3;
                case FAST -> 9;
            };
            if (attempts == 0) {
                return;
            }

            RandomSource random = level.getRandom();
            for (long key : chunkKeys) {
                if (!level.getChunkSource().isPositionTicking(key)) {
                    continue;
                }
                int chunkX = ChunkPos.getX(key);
                int chunkZ = ChunkPos.getZ(key);
                for (int i = 0; i < attempts; i++) {
                    if (random.nextInt(48) == 0) {
                        tryFreezeWater(level, level.getBlockRandomPos(chunkX << 4, 0, chunkZ << 4, 15));
                    }
                }
            }
        }

        /** Mirrors the vanilla ice placement of {@code ServerLevel#tickPrecipitation}. */
        private static void tryFreezeWater(ServerLevel level, BlockPos randomPos) {
            BlockPos topPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, randomPos);
            if (isExcluded(level, topPos)) {
                return;
            }
            BlockPos belowPos = topPos.below();
            if (!level.isAreaLoaded(belowPos, 1)) {
                return;
            }
            Biome biome = level.getBiome(topPos).value();
            if (biome.shouldFreeze(level, belowPos)) {
                level.setBlockAndUpdate(belowPos, Config.ICE_TYPE.get().block().defaultBlockState());
            }
        }

        /**
         * Walks the surface of every ticking chunk around the players: a water surface that
         * has frozen since the last pass is turned into the configured ice type - and
         * straight back into water while freezing is disabled - so the game's own freezing
         * follows the config. Ice that is already on a position when it is first seen has not
         * frozen during this pass, so neither the ice of an existing world nor any other old
         * ice is ever converted. Ice a player has placed themselves is left alone as well.
         * Snow layers are stepped over, as they can sit right on top of the ice or the water
         * surface and would hide it.
         */
        private static void updateFrozenWaterSurfaces(ServerLevel level, LongOpenHashSet chunkKeys) {
            LongOpenHashSet previousWater = PREVIOUS_SURFACE_WATER;
            LongOpenHashSet currentWater = CURRENT_SURFACE_WATER;
            currentWater.clear();

            boolean freezeEnabled = Config.FREEZE_WATER.get();
            Block targetBlock = Config.ICE_TYPE.get().block();
            BlockState replacement = targetBlock.defaultBlockState();
            LongArrayList toMelt = new LongArrayList();
            LongArrayList toReplace = new LongArrayList();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

            for (long key : chunkKeys) {
                if (!level.getChunkSource().isPositionTicking(key)) {
                    continue;
                }
                int chunkX = ChunkPos.getX(key);
                int chunkZ = ChunkPos.getZ(key);
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                int baseX = chunkX << 4;
                int baseZ = chunkZ << 4;

                for (int localX = 0; localX < 16; localX++) {
                    for (int localZ = 0; localZ < 16; localZ++) {
                        // ChunkAccess#getHeight already reports the highest block of the column,
                        // which is the water surface or the ice standing on it.
                        int surfaceY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, localX, localZ);

                        // Step over the snow layers that cover the surface block underneath them.
                        for (int depth = 0; depth <= 8; depth++) {
                            int y = surfaceY - depth;
                            if (!level.isInsideBuildHeight(y)) {
                                break;
                            }
                            pos.set(baseX + localX, y, baseZ + localZ);
                            BlockState state = chunk.getBlockState(pos);
                            if (state.is(Blocks.SNOW)) {
                                continue;
                            }

                            long packed = pos.asLong();
                            if (isFrozenSurface(state)) {
                                if (PLACED_BY_PLAYER.contains(packed)) {
                                    // Ice the player placed themselves: untouched while it exists.
                                } else if (previousWater.contains(packed) && !isExcluded(level, pos)) {
                                    // Open water at the last pass, ice now: this ice has just
                                    // frozen, so it follows the config - while ice that has
                                    // been standing here longer is not part of this set and
                                    // stays.
                                    if (!freezeEnabled) {
                                        toMelt.add(packed);
                                    } else if (!state.is(targetBlock)) {
                                        toReplace.add(packed);
                                    }
                                }
                            } else {
                                PLACED_BY_PLAYER.remove(packed);
                                if (state.is(Blocks.WATER)) {
                                    currentWater.add(packed);
                                }
                            }
                            break;
                        }
                    }
                }
            }

            for (long packed : toMelt) {
                level.setBlockAndUpdate(BlockPos.of(packed), Blocks.WATER.defaultBlockState());
            }
            for (long packed : toReplace) {
                level.setBlockAndUpdate(BlockPos.of(packed), replacement);
            }

            previousWater.clear();
            previousWater.addAll(currentWater);
            currentWater.clear();
        }

        /**
         * Drops the remembered water surfaces when the config changes, so no ice that froze
         * under the old settings is converted afterwards. The markers of player placed ice
         * stay, as they protect that ice until it is gone.
         */
        private static void resetFreezingScan() {
            PREVIOUS_SURFACE_WATER.clear();
            CURRENT_SURFACE_WATER.clear();
        }

        /**
         * World generation freezes the surface of new lakes and oceans on its own - the
         * vanilla {@code freeze_top_layer} feature does it with plain ice. That ice takes the
         * configured ice type right where it is generated, so the surface water of new chunks
         * freezes into the configured type from the start. Ice structures (ice spikes,
         * icebergs, ice patches) are not the freezing of open water and stay vanilla, and ice
         * that already exists is never generated again, so old ice is never converted.
         *
         * @return the state that has to be placed instead of {@code state}
         */
        public static BlockState getWorldGenIceState(BlockState state) {
            if (Config.FREEZE_WATER.get() && state.is(Blocks.ICE)
                    && !state.is(Config.ICE_TYPE.get().block())) {
                return Config.ICE_TYPE.get().block().defaultBlockState();
            }
            return state;
        }

        /** @return whether the state is one of the ice blocks that a water surface can turn into */
        private static boolean isFrozenSurface(BlockState state) {
            return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE);
        }

        /** @return whether the biome at {@code pos} is listed in {@code snowy_weather_2:exclude} */
        private static boolean isExcluded(ServerLevel level, BlockPos pos) {
            return level.getBiome(pos).is(EXCLUDE);
        }

        /**
         * Performs extra snow accumulation attempts (and 8-layers-to-snow-block conversion) in the
         * chunks that are currently ticking around the players of this level.
         */
        private static void accumulateSnow(ServerLevel level, LongOpenHashSet chunkKeys, int attempts,
                int layerCap, boolean toSnowBlocks) {
            RandomSource random = level.getRandom();
            for (long key : chunkKeys) {
                if (!level.getChunkSource().isPositionTicking(key)) {
                    continue;
                }
                int chunkX = ChunkPos.getX(key);
                int chunkZ = ChunkPos.getZ(key);

                for (int i = 0; i < attempts; i++) {
                    if (random.nextInt(48) == 0) {
                        tryAccumulate(level, level.getBlockRandomPos(chunkX << 4, 0, chunkZ << 4, 15), layerCap);
                    }
                }
                if (toSnowBlocks && random.nextInt(48) == 0) {
                    tryConvertToSnowBlock(level, level.getBlockRandomPos(chunkX << 4, 0, chunkZ << 4, 15));
                }
            }
        }

        /** Mirrors the vanilla precipitation snow placement, but with the configured layer cap. */
        private static void tryAccumulate(ServerLevel level, BlockPos randomPos, int layerCap) {
            // Vanilla only accumulates snow while it is raining (ServerLevel#tickPrecipitation),
            // so a clear sky never brings new snow on its own.
            if (!level.isRaining()) {
                return;
            }
            BlockPos topPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, randomPos);
            if (isExcluded(level, topPos)) {
                return;
            }
            Biome biome = level.getBiome(topPos).value();
            if (!biome.shouldSnow(level, topPos)) {
                return;
            }

            BlockState state = level.getBlockState(topPos);
            if (state.is(Blocks.SNOW)) {
                int layers = state.getValue(SnowLayerBlock.LAYERS);
                if (layers < layerCap) {
                    BlockState newState = state.setValue(SnowLayerBlock.LAYERS, layers + 1);
                    net.minecraft.world.level.block.Block.pushEntitiesUp(state, newState, level, topPos);
                    level.setBlockAndUpdate(topPos, newState);
                }
            } else if (state.isAir()) {
                level.setBlockAndUpdate(topPos, Blocks.SNOW.defaultBlockState());
            }
        }

        /** Replaces a full 8-layer snow pile with a single solid snow block. */
        private static void tryConvertToSnowBlock(ServerLevel level, BlockPos randomPos) {
            BlockPos topPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, randomPos);
            BlockState state = level.getBlockState(topPos);
            if (state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS) >= 8) {
                BlockState snowBlock = Blocks.SNOW_BLOCK.defaultBlockState();
                if (snowBlock.canSurvive(level, topPos)) {
                    net.minecraft.world.level.block.Block.pushEntitiesUp(state, snowBlock, level, topPos);
                    level.setBlockAndUpdate(topPos, snowBlock);
                }
            }
        }
    }
}
