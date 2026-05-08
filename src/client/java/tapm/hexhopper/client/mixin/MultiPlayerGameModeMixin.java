package tapm.hexhopper.client.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.Minecraft;


@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {

    @Shadow
    private Minecraft minecraft;

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void hexhopper$preventCompassBreak(BlockPos pos,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (this.minecraft.player == null) return;
        if (!this.minecraft.player.getMainHandItem().is(Items.COMPASS)) return;

        BlockState state = this.minecraft.level.getBlockState(pos);
        if (state.getBlock() instanceof HopperBlock) {
            cir.setReturnValue(false);
        }
    }
}
