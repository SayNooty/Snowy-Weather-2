package com.snowyweather2.client.mixin;

import com.snowyweather2.client.SnowyWeather2Client;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fades the rain fog of a snowfall out at the end of the atmospheric fog setup: the clear
 * weather view distance is blended back in, so a snowfall never hides the world behind a haze.
 * The equivalent of the NeoForge render fog event; fog that does not come from the weather
 * (darkness, blindness, water, the boss bar) is left alone.
 */
@Mixin(AtmosphericFogEnvironment.class)
public abstract class AtmosphericFogEnvironmentMixin {

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void snowyweather2$fadeSnowfallFog(FogData fogData, Camera camera, ClientLevel level,
            float partialTick, DeltaTracker deltaTracker, CallbackInfo ci) {
        SnowyWeather2Client.fadeSnowfallFog(fogData, camera, deltaTracker);
    }
}
