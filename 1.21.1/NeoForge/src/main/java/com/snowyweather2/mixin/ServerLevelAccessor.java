package com.snowyweather2.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives the mod access to the weather state of a level - the rain and clear weather timers
 * that the thunder suppression of setting 10 has to keep when it stops a thunderstorm.
 */
@Mixin(ServerLevel.class)
public interface ServerLevelAccessor {

    @Accessor("serverLevelData")
    ServerLevelData snowyweather2$getServerLevelData();
}
