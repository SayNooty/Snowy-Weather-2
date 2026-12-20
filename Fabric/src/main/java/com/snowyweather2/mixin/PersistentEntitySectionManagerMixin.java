package com.snowyweather2.mixin;

import com.snowyweather2.SnowyWeather2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Catches every entity that enters a level through the entity section manager - above all the
 * mobs that world generation spawns when a chunk is finished, which never pass the
 * {@code ServerLevel#addFreshEntity} mixin and would therefore keep their biome variant.
 * This is the Fabric equivalent of the {@code EntityJoinLevelEvent} that NeoForge fires from
 * the same place. Entities loaded from a save arrive with the loaded flag and keep their looks,
 * just like on NeoForge.
 */
@Mixin(PersistentEntitySectionManager.class)
public class PersistentEntitySectionManagerMixin {

    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void snowyweather2$onEntityJoin(EntityAccess entity, boolean loaded,
            CallbackInfoReturnable<Boolean> cir) {
        if (loaded || !(entity instanceof Entity real) || !(real.level() instanceof ServerLevel level)) {
            return;
        }
        if (SnowyWeather2.onEntityJoin(real, level)) {
            cir.setReturnValue(false);
        }
    }
}
