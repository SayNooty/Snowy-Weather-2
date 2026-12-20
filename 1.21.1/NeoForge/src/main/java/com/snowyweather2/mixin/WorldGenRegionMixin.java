package com.snowyweather2.mixin;

import com.snowyweather2.SnowyWeather2;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Catches the ice that world generation places: the vanilla {@code freeze_top_layer} feature
 * freezes the surface of new lakes and oceans with plain ice, and that surface water takes
 * the configured ice type (setting 9) right where the chunk is generated. Ice structures
 * (ice spikes, icebergs, ice patches) are not plain ice and stay vanilla, and ice that
 * already exists is never generated again, so old ice is never converted.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void snowyweather2$convertGeneratedIce(BlockPos pos, BlockState state, int flags, int maxDepth,
            CallbackInfoReturnable<Boolean> cir) {
        BlockState converted = SnowyWeather2.ServerEvents.getWorldGenIceState(state);
        if (converted != state) {
            // Places the converted state instead: the nested call converts nothing further
            // (by then the state is the configured type) and vanilla does the actual write.
            WorldGenRegion self = (WorldGenRegion) (Object) this;
            cir.setReturnValue(self.setBlock(pos, converted, flags, maxDepth));
        }
    }
}
