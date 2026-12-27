package com.goodcontent.oredeposits.mixin;

import com.goodcontent.oredeposits.salience.OreSalienceEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(ServerPlayerGameMode.class)
abstract class OreRemovalSalienceMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    // Forge's private helper runs after BreakEvent, tool vetoes and the actual block removal.
    @Inject(method = "removeBlock(Lnet/minecraft/core/BlockPos;Z)Z", at = @At("RETURN"),
            locals = LocalCapture.CAPTURE_FAILHARD, remap = false)
    private void oreDeposits$observeRemoval(BlockPos pos, boolean canHarvest, CallbackInfoReturnable<Boolean> cir,
                                             BlockState removed) {
        if (cir.getReturnValueZ() && removed.getBlock() != level.getBlockState(pos).getBlock())
            OreSalienceEvents.afterRemoval(player, pos, removed);
    }
}
