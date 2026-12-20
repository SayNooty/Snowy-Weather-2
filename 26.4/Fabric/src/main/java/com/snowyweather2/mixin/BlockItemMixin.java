package com.snowyweather2.mixin;

import com.snowyweather2.SnowyWeather2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Remembers the ice a player places themselves, so the freezing control of the mod never melts
 * it away or turns it into another ice type - the equivalent of the NeoForge block place event.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

    @Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("RETURN"))
    private void snowyweather2$onPlace(BlockPlaceContext context, CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (!cir.getReturnValue().consumesAction()) {
            return;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState state = level.getBlockState(context.getClickedPos());
        SnowyWeather2.onBlockPlaced(level, state, context.getClickedPos());
    }
}
