package com.snowyweather2;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biome.TemperatureModifier;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ClimateSettingsBuilder;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

/**
 * Biome modifier (JSON: {@code data/snowy_weather_2/neoforge/biome_modifier/snowy_climate.json})
 * that makes the mod's rules apply to every biome from {@code #snowy_weather_2:support_biome_in_snow}
 * (which includes {@code #minecraft:is_overworld} by default), except biomes listed in
 * {@code #snowy_weather_2:exclude}.
 *
 * <p>It forces precipitation on and cools the biome down to the configured maximum temperature,
 * so snow falls instead of rain and open water freezes.</p>
 *
 * <p>Json format:</p>
 * <pre>
 * {
 *   "type": "snowy_weather_2:snowy_climate",
 *   "biomes": "#snowy_weather_2:support_biome_in_snow", // biome id, list of ids, or #tag
 *   "exclude": "#snowy_weather_2:exclude"              // optional
 * }
 * </pre>
 */
public record SnowyClimateBiomeModifier(HolderSet<Biome> biomes, Optional<HolderSet<Biome>> exclude)
        implements BiomeModifier {
    public static final MapCodec<SnowyClimateBiomeModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(
                    Biome.LIST_CODEC.fieldOf("biomes").forGetter(SnowyClimateBiomeModifier::biomes),
                    Biome.LIST_CODEC.optionalFieldOf("exclude").forGetter(SnowyClimateBiomeModifier::exclude))
            .apply(instance, SnowyClimateBiomeModifier::new));

    @Override
    public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase,
            ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || !this.biomes.contains(biome)) {
            return;
        }
        if (this.exclude.isPresent() && this.exclude.get().contains(biome)) {
            return;
        }

        // Climate: always precipitation, cold enough for snow, no warm patches (vanilla FROZEN
        // modifier can raise the temperature above the snow threshold, which would let rain through).
        ClimateSettingsBuilder climate = builder.getClimateSettings();
        climate.setHasPrecipitation(true);
        climate.setTemperature(Math.min(climate.getTemperature(), Config.TEMPERATURE_ADJUSTMENT.get().floatValue()));
        climate.setTemperatureModifier(TemperatureModifier.NONE);
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return SnowyWeather2.SNOWY_CLIMATE_TYPE.get();
    }
}
