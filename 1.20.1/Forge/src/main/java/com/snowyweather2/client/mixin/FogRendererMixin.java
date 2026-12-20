package com.snowyweather2.client.mixin;

import com.snowyweather2.client.SnowyWeather2Client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fades the grey haze that the vanilla weather mixes into the fog colour while it snows: the
 * rain level the fog colour is built from is scaled down by the strength of the snowfall at
 * the camera, so a snowfall never hides the world behind a haze. The fade is smoothed over
 * half a second by the client tick handler. Fog that does not come from the weather
 * (darkness, blindness, water, the boss bar) is left alone - the boss bar wants its own fog
 * and the other kinds never touch the rain level.
 */
@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Redirect(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private static float snowyweather2$fadeSnowfallFog(ClientLevel level, float partialTick) {
        float rainLevel = level.getRainLevel(partialTick);
        float strength = SnowyWeather2Client.getSnowStrength();
        if (strength <= 0.001F || Minecraft.getInstance().gui.getBossOverlay().shouldCreateWorldFog()) {
            return rainLevel;
        }
        return rainLevel * (1.0F - strength);
    }
}
