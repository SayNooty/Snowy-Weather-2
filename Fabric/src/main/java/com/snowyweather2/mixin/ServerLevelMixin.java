package com.snowyweather2.mixin;

import com.snowyweather2.SnowyWeather2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Catches every entity that is freshly added to a level - natural spawns, breeding, /summon
 * and the lightning of a thunderstorm - to suppress lightning while thunderstorms are off
 * (setting 10) and to keep the Overworld to the snowy mob variants (setting 6).
 * Entities loaded from a save travel a different path and are left alone, just like on NeoForge.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void snowyweather2$onEntityJoin(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (SnowyWeather2.onEntityJoin(entity, level)) {
            cir.setReturnValue(false);
        }
    }
}
