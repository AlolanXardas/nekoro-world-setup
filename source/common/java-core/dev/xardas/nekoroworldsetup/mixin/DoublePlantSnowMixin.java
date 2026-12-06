package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.Snow;

/** A tall plant whose lower half is kept inside a snow layer keeps its upper half above the snow. */
@Mixin(DoublePlantBlock.class)
public abstract class DoublePlantSnowMixin {
    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void nekoroworldsetup$snow(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos,
                                       BlockPos neighborPos, CallbackInfoReturnable<BlockState> cir) {
        if (direction == Direction.DOWN && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER
                && Snow.holdsUpperHalf(level, neighborPos, neighbor, state)) {
            cir.setReturnValue(state);
        }
    }

    @Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true)
    private void nekoroworldsetup$snowSurvive(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER
                && Snow.holdsUpperHalf(level, pos.below(), level.getBlockState(pos.below()), state)) {
            cir.setReturnValue(true);
        }
    }
}
