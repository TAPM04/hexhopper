package tapm.hexhopper.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tapm.hexhopper.block.ModBlockStateProperties;
import tapm.hexhopper.event.HopperCompassHandler;

@Mixin(ServerPlayerGameMode.class)
public class ServerPlayerGameModeMixin {

    @Shadow @Final
    protected ServerPlayer player;

    @Shadow
    protected ServerLevel level;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void hexhopper$handleCompassPush(BlockPos pos,
                                               ServerboundPlayerActionPacket.Action action,
                                               Direction direction, int maxY, int sequence,
                                               CallbackInfo ci) {
        if (action != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) return;

        if (!this.player.getMainHandItem().is(Items.COMPASS)) return;

        BlockState state = this.level.getBlockState(pos);
        if (!(state.getBlock() instanceof HopperBlock)) return;

        Direction push = state.getValue(HopperBlock.FACING);
        Direction pull = state.getValue(ModBlockStateProperties.PULL_FACING);

        Direction newPush = HopperCompassHandler.cycleDirection(push, pull);

        BlockState newState = state.setValue(HopperBlock.FACING, newPush);
        this.level.setBlock(pos, newState, 3);

        this.level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
        this.player.sendSystemMessage(
                Component.translatable("hexhopper.push_direction",
                        Component.translatable("hexhopper.direction." + newPush.getSerializedName())),
                true
        );

        ci.cancel();
    }
}
