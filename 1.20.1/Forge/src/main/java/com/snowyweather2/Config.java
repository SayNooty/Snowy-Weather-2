package com.snowyweather2;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * All mod settings — exactly thirteen options.
 *
 * <p>The config is registered as {@link net.minecraftforge.fml.config.ModConfig.Type#COMMON}:
 * server-side values (layers, temperature, freezing...) are read from the local config
 * file of whichever side runs the logic.</p>
 */
public final class Config {
    private Config() {}

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    /** Setting 1: snow layering amount, 0 to 8. */
    public static final ForgeConfigSpec.IntValue SNOW_LAYERS = BUILDER
            .comment(
                    "Maximum snow layering amount (0-8). 0 means snow does not accumulate at all.",
                    "This is applied through the vanilla max_snow_accumulation_height game rule.")
            .defineInRange("snowLayers", 8, 0, 8);

    /** Setting 2: replace 8 snow layers with 1 snow block. */
    public static final ForgeConfigSpec.BooleanValue SNOW_BLOCKS = BUILDER
            .comment(
                    "When a snow pile reaches 8 layers, it is replaced with one solid snow block,",
                    "so deep snowpacks can build up over time. Has an effect only with snowLayers set to 8.")
            .define("snowBlocks", false);

    /** Setting 3: snow accumulation speed. */
    public static final ForgeConfigSpec.EnumValue<AccumulationSpeed> ACCUMULATION_SPEED = BUILDER
            .comment(
                    "How fast snow piles up: Slow (vanilla rate), Medium (2x), Fast (4x).")
            .defineEnum("accumulationSpeed", AccumulationSpeed.MEDIUM);

    /** Setting 4: snowy tint of the vegetation. */
    public static final ForgeConfigSpec.BooleanValue SNOWY_VEGETATION = BUILDER
            .comment(
                    "Give the vegetation a frosty white look: grass blocks, leaves, grass, ferns,",
                    "and similar plants are tinted white all the time.",
                    "When disabled, the vegetation keeps its usual colours.")
            .define("snowyVegetation", true);

    /** Setting 5: temperature adjustment. */
    public static final ForgeConfigSpec.DoubleValue TEMPERATURE_ADJUSTMENT = BUILDER
            .comment(
                    "Maximum temperature of snowy biomes (-2.0 to 0.14).",
                    "Biomes from #snowy_weather_2:support_biome_in_snow that are warmer than this value are",
                    "cooled down to it, so snow always falls instead of rain and open water freezes.",
                    "Requires a world restart to apply.")
            .worldRestart()
            .defineInRange("temperatureAdjustment", 0.0D, -2.0D, 0.14D);

    /** Setting 6: only snowy mob variants spawn in the Overworld. */
    public static final ForgeConfigSpec.BooleanValue SNOWY_MOB_VARIANTS = BUILDER
            .comment(
                    "Keep the Overworld to the snowy mob variants: skeletons spawn as strays.",
                    "Only freshly spawned mobs are converted, mobs of an existing save keep their looks.")
            .define("snowyMobVariants", true);

    /** Setting 7: let open water freeze into ice. */
    public static final ForgeConfigSpec.BooleanValue FREEZE_WATER = BUILDER
            .comment(
                    "Let the surface of open water freeze into ice.",
                    "When disabled, water never freezes on its own; ice that already exists stays.",
                    "Ice placed by a player is never melted again.")
            .define("freezeWater", true);

    /** Setting 8: how fast open water freezes. */
    public static final ForgeConfigSpec.EnumValue<FreezeSpeed> FREEZE_SPEED = BUILDER
            .comment(
                    "How fast open water freezes: Slow (vanilla rate), Medium (2x), Fast (4x).",
                    "Only has an effect while freezeWater is enabled.")
            .defineEnum("freezeSpeed", FreezeSpeed.SLOW);

    /** Setting 9: which block the surface of open water freezes into. */
    public static final ForgeConfigSpec.EnumValue<IceType> ICE_TYPE = BUILDER
            .comment(
                    "Which block the surface of open water freezes into: Normal ice, Packed ice or Blue ice.",
                    "Only has an effect while freezeWater is enabled.")
            .defineEnum("iceType", IceType.NORMAL);

    /** Setting 10: thunderstorms (dark sky, lightning, thunder) during snowy weather. */
    public static final ForgeConfigSpec.BooleanValue THUNDERSNOW = BUILDER
            .comment(
                    "Let thunderstorms happen during snowy weather (darker sky, lightning and thunder).",
                    "When disabled, thunder is stripped from the Overworld every tick,",
                    "so the sky stays bright and no lightning bolt is ever added to the world.")
            .define("thundersnow", true);

    /** Setting 11: slow the player down while standing in a snow layer. Off by default. */
    public static final ForgeConfigSpec.BooleanValue SNOW_SLOWDOWN = BUILDER
            .comment(
                    "Slow the player down while they stand inside a snow layer.",
                    "Disabled by default; the strength and the required snow depth can be tuned",
                    "with the two settings below.")
            .define("snowSlowdown", false);

    /** Setting 12: how strongly the player is slowed down in a snow layer. */
    public static final ForgeConfigSpec.DoubleValue SNOW_SLOWDOWN_STRENGTH = BUILDER
            .comment(
                    "How strongly the player is slowed down while standing in a snow layer (0.0 to 1.0),",
                    "as a fraction of the movement speed: 0.3 means 30% slower.")
            .defineInRange("snowSlowdownStrength", 0.3D, 0.0D, 1.0D);

    /** Setting 13: how deep the snow has to be before the player is slowed down. */
    public static final ForgeConfigSpec.IntValue SNOW_SLOWDOWN_MIN_LAYERS = BUILDER
            .comment(
                    "Minimum amount of snow layers (1-8) under the player before the slowdown applies.",
                    "1 means every snow layer counts, 4 means only half deep snow and deeper slows you down.")
            .defineInRange("snowSlowdownMinLayers", 1, 1, 8);

    static final ForgeConfigSpec SPEC = BUILDER.build();

    /** Implemented by the enum settings, so the config screen can name them. */
    public interface TranslatableEnum {
        Component getTranslatedName();
    }

    /** How often snow piles up. */
    public enum AccumulationSpeed implements TranslatableEnum {
        SLOW,
        MEDIUM,
        FAST;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(
                    "snowy_weather_2.configuration.accumulationSpeed." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** How fast open water freezes into ice. */
    public enum FreezeSpeed implements TranslatableEnum {
        SLOW,
        MEDIUM,
        FAST;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(
                    "snowy_weather_2.configuration.freezeSpeed." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** Which block the surface of open water freezes into. */
    public enum IceType implements TranslatableEnum {
        NORMAL,
        PACKED,
        BLUE;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(
                    "snowy_weather_2.configuration.iceType." + name().toLowerCase(Locale.ROOT));
        }

        /** @return the block that a frozen water surface is turned into */
        public Block block() {
            return switch (this) {
                case NORMAL -> Blocks.ICE;
                case PACKED -> Blocks.PACKED_ICE;
                case BLUE -> Blocks.BLUE_ICE;
            };
        }
    }

    /**
     * Pushes the configured snow layering amount into the vanilla game rule that
     * controls snow accumulation, so vanilla and mod logic always agree on the cap.
     */
    public static void applyGameRules(MinecraftServer server) {
        if (server == null) {
            return;
        }
        server.getGameRules().getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT).set(SNOW_LAYERS.get(), server);
    }
}
