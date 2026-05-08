package tapm.hexhopper.event;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import tapm.hexhopper.block.ModBlockStateProperties;

public final class HopperCompassHandler {

    private static final Direction[][] PERPENDICULAR_CYCLES = new Direction[3][];
    static {
        PERPENDICULAR_CYCLES[Direction.Axis.X.ordinal()] = new Direction[]{
                Direction.UP, Direction.NORTH, Direction.DOWN, Direction.SOUTH
        };
        PERPENDICULAR_CYCLES[Direction.Axis.Y.ordinal()] = new Direction[]{
                Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
        };
        PERPENDICULAR_CYCLES[Direction.Axis.Z.ordinal()] = new Direction[]{
                Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST
        };
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            if (!player.getMainHandItem().is(Items.COMPASS)) return InteractionResult.PASS;

            BlockState state = level.getBlockState(hitResult.getBlockPos());
            if (!(state.getBlock() instanceof HopperBlock)) return InteractionResult.PASS;

            Direction push = state.getValue(HopperBlock.FACING);
            Direction pull = state.getValue(ModBlockStateProperties.PULL_FACING);

            Direction newPull = cycleDirection(pull, push);

            BlockState newState = state.setValue(ModBlockStateProperties.PULL_FACING, newPull);
            level.setBlock(hitResult.getBlockPos(), newState, 3);

            level.playSound(null, hitResult.getBlockPos(), SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
            ((ServerPlayer) player).sendSystemMessage(
                    Component.translatable("hexhopper.pull_direction",
                            Component.translatable("hexhopper.direction." + newPull.getSerializedName())),
                    true
            );

            return InteractionResult.SUCCESS;
        });
    }

    public static Direction cycleDirection(Direction current, Direction fixedDir) {
        Direction.Axis axis = fixedDir.getAxis();
        Direction[] perp = PERPENDICULAR_CYCLES[axis.ordinal()];
        Direction opposite = fixedDir.getOpposite();

        for (int i = 0; i < perp.length; i++) {
            if (perp[i] == current) {
                if (i + 1 < perp.length) {
                    return perp[i + 1];
                } else {
                    return opposite;
                }
            }
        }

        return perp[0];
    }

    private HopperCompassHandler() {}
}
