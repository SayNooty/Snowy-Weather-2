package com.snowyweather2.client.mixin;

import com.snowyweather2.client.SnowyWeather2Client;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives the vegetation its snowy look while the setting is on (setting 4): the tint of every
 * frostable block (leaves, grass, ...) is faded towards plain white, so the grey textures of
 * the vegetation show through unchanged and turn frost white. Every other block keeps the
 * colour of its own tint source. Blocks without a tint source keep their texture as well:
 * for them the white is the same "no tint" colour the vanilla lookup returns.
 *
 * <p>The colour is taken from the vanilla lookup first and then blended towards white with
 * the fade of {@link SnowyWeather2Client}, so a change of the setting colours the world in
 * over a second instead of all at once.</p>
 */
@Mixin(BlockColors.class)
public class BlockColorsMixin {

    @Inject(method = "getColor(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;I)I",
            at = @At("RETURN"), cancellable = true)
    private void snowyweather2$snowyTint(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex,
            CallbackInfoReturnable<Integer> cir) {
        float blend = SnowyWeather2Client.getVegetationBlend();
        if (blend > 0.0F && SnowyWeather2Client.isSnowyVegetation(state)) {
            cir.setReturnValue(SnowyWeather2Client.frostTint(cir.getReturnValue(), blend));
        }
    }

    @Inject(method = "getColor(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private void snowyweather2$snowyTintInLevel(BlockState state, Level level, BlockPos pos,
            CallbackInfoReturnable<Integer> cir) {
        float blend = SnowyWeather2Client.getVegetationBlend();
        if (blend > 0.0F && SnowyWeather2Client.isSnowyVegetation(state)) {
            cir.setReturnValue(SnowyWeather2Client.frostTint(cir.getReturnValue(), blend));
        }
    }
}
