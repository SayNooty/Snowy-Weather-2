package com.snowyweather2;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * All mod settings — exactly thirteen options.
 *
 * <p>The values are held in memory and stored as JSON in {@code config/snowy_weather_2.json}:
 * server side values (layers, temperature, freezing...) are read from the local config file
 * of whichever side runs the logic. The file is written when the config screen is closed.</p>
 */
public final class Config {
    private Config() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("snowy_weather_2.json");

    /** Setting 1: snow layering amount, 0 to 8. */
    public static int snowLayers = 8;

    /** Setting 2: replace 8 snow layers with 1 snow block. */
    public static boolean snowBlocks = false;

    /** Setting 3: snow accumulation speed. */
    public static AccumulationSpeed accumulationSpeed = AccumulationSpeed.MEDIUM;

    /** Setting 4: snowy tint of the vegetation. */
    public static boolean snowyVegetation = true;

    /** Setting 5: temperature adjustment. */
    public static double temperatureAdjustment = 0.0D;

    /** Setting 6: only snowy mob variants spawn in the Overworld. */
    public static boolean snowyMobVariants = true;

    /** Setting 7: let open water freeze into ice. */
    public static boolean freezeWater = true;

    /** Setting 8: how fast open water freezes. */
    public static FreezeSpeed freezeSpeed = FreezeSpeed.SLOW;

    /** Setting 9: which block the surface of open water freezes into. */
    public static IceType iceType = IceType.NORMAL;

    /** Setting 10: thunderstorms (dark sky, lightning, thunder) during snowy weather. */
    public static boolean thundersnow = true;

    /** Setting 11: slow the player down while standing in a snow layer. Off by default. */
    public static boolean snowSlowdown = false;

    /** Setting 12: how strongly the player is slowed down in a snow layer. */
    public static double snowSlowdownStrength = 0.3D;

    /** Setting 13: how deep the snow has to be before the player is slowed down. */
    public static int snowSlowdownMinLayers = 1;

    /**
     * Reads the config file, keeping the defaults for everything that is missing or broken,
     * and writes the file first when it does not exist yet.
     */
    public static void load() {
        if (Files.exists(FILE)) {
            try {
                JsonObject json = GSON.fromJson(Files.readString(FILE), JsonObject.class);
                if (json != null) {
                    read(json);
                }
            } catch (Exception exception) {
                SnowyWeather2.LOGGER.warn("Could not read {}, using the default settings", FILE, exception);
            }
        }
        clamp();
        if (!Files.exists(FILE)) {
            save();
        }
    }

    /** Writes the current settings to the config file. */
    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(json()));
        } catch (Exception exception) {
            SnowyWeather2.LOGGER.warn("Could not write {}", FILE, exception);
        }
    }

    /** Reads the thirteen settings out of the file, one by one. */
    private static void read(JsonObject json) {
        snowLayers = getInt(json, "snowLayers", snowLayers);
        snowBlocks = getBool(json, "snowBlocks", snowBlocks);
        accumulationSpeed = getEnum(json, "accumulationSpeed", accumulationSpeed);
        snowyVegetation = getBool(json, "snowyVegetation", snowyVegetation);
        temperatureAdjustment = getDouble(json, "temperatureAdjustment", temperatureAdjustment);
        snowyMobVariants = getBool(json, "snowyMobVariants", snowyMobVariants);
        freezeWater = getBool(json, "freezeWater", freezeWater);
        freezeSpeed = getEnum(json, "freezeSpeed", freezeSpeed);
        iceType = getEnum(json, "iceType", iceType);
        thundersnow = getBool(json, "thundersnow", thundersnow);
        snowSlowdown = getBool(json, "snowSlowdown", snowSlowdown);
        snowSlowdownStrength = getDouble(json, "snowSlowdownStrength", snowSlowdownStrength);
        snowSlowdownMinLayers = getInt(json, "snowSlowdownMinLayers", snowSlowdownMinLayers);
    }

    /** Builds the JSON of the thirteen settings in the order of the config screen. */
    private static JsonObject json() {
        JsonObject json = new JsonObject();
        json.addProperty("snowLayers", snowLayers);
        json.addProperty("snowBlocks", snowBlocks);
        json.addProperty("accumulationSpeed", accumulationSpeed.name());
        json.addProperty("snowyVegetation", snowyVegetation);
        json.addProperty("temperatureAdjustment", temperatureAdjustment);
        json.addProperty("snowyMobVariants", snowyMobVariants);
        json.addProperty("freezeWater", freezeWater);
        json.addProperty("freezeSpeed", freezeSpeed.name());
        json.addProperty("iceType", iceType.name());
        json.addProperty("thundersnow", thundersnow);
        json.addProperty("snowSlowdown", snowSlowdown);
        json.addProperty("snowSlowdownStrength", snowSlowdownStrength);
        json.addProperty("snowSlowdownMinLayers", snowSlowdownMinLayers);
        return json;
    }

    /** Keeps every setting inside the range its slider shows. */
    private static void clamp() {
        snowLayers = Math.max(0, Math.min(8, snowLayers));
        temperatureAdjustment = Math.max(-2.0D, Math.min(0.14D, temperatureAdjustment));
        snowSlowdownStrength = Math.max(0.0D, Math.min(1.0D, snowSlowdownStrength));
        snowSlowdownMinLayers = Math.max(1, Math.min(8, snowSlowdownMinLayers));
    }

    private static int getInt(JsonObject json, String key, int fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                ? element.getAsInt()
                : fallback;
    }

    private static double getDouble(JsonObject json, String key, double fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                ? element.getAsDouble()
                : fallback;
    }

    private static boolean getBool(JsonObject json, String key, boolean fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
                ? element.getAsBoolean()
                : fallback;
    }

    /** @return the enum constant named in the file, or {@code fallback} for an unknown name */
    private static <T extends Enum<T>> T getEnum(JsonObject json, String key, T fallback) {
        JsonElement element = json.get(key);
        if (element != null && element.isJsonPrimitive()) {
            try {
                return Enum.valueOf(fallback.getDeclaringClass(), element.getAsString().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                // An unknown value in the file: keep the default of the setting.
            }
        }
        return fallback;
    }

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
        server.getGameRules().set(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT, snowLayers, server);
    }
}