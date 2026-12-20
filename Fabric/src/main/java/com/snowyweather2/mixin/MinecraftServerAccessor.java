package com.snowyweather2.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Gives the mod access to the private {@code haveTime()} check of the server, so the level tick
 * of the mod runs with the same doDaylightCycle / doWeatherCycle guards as the vanilla tick.
 */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {

    @Invoker("haveTime")
    boolean snowyweather2$hasTime();
}
