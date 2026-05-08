package tapm.hexhopper.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tapm.hexhopper.access.HexHopperAccess;
import tapm.hexhopper.block.ModBlockStateProperties;

import java.util.List;


@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin extends RandomizableContainerBlockEntity
        implements HexHopperAccess {

    @Shadow
    private Direction facing;

    @Shadow
    private static int[] getSlots(Container container, Direction direction) {
        throw new AssertionError();
    }

    @Shadow
    private static boolean tryTakeInItemFromSlot(Hopper hopper, Container container, int slot, Direction direction) {
        throw new AssertionError();
    }

    @Shadow
    public static boolean addItem(Container container, ItemEntity entity) {
        throw new AssertionError();
    }

    @Shadow
    public static List<ItemEntity> getItemsAtAndAbove(Level level, Hopper hopper) {
        throw new AssertionError();
    }

    @Shadow
    private static Container getContainerAt(Level level, BlockPos pos, BlockState state,
                                            double x, double y, double z) {
        throw new AssertionError();
    }
    @Unique
    private Direction pullFacing = Direction.UP;

    protected HopperBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public Direction hexhopper$getPullFacing() {
        return this.pullFacing;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hexhopper$initPullFacing(BlockPos pos, BlockState state, CallbackInfo ci) {
        this.pullFacing = state.getValue(ModBlockStateProperties.PULL_FACING);
    }

    @Inject(method = "setBlockState", at = @At("TAIL"))
    private void hexhopper$syncPullFacing(BlockState blockState, CallbackInfo ci) {
        this.pullFacing = blockState.getValue(ModBlockStateProperties.PULL_FACING);
    }

    @Inject(method = "suckInItems", at = @At("HEAD"), cancellable = true)
    private static void hexhopper$redirectSuckInItems(Level level, Hopper hopper,
                                                        CallbackInfoReturnable<Boolean> cir) {
        Direction pullDir = hexhopper$resolvePullDirection(hopper);
        BlockPos hopperPos = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY(), hopper.getLevelZ());
        BlockPos sourcePos = hopperPos.relative(pullDir);

        BlockState blockState = level.getBlockState(sourcePos);
        Container container = hexhopper$getSourceContainerOmni(level, hopper, sourcePos, blockState);
        if (container != null) {
            Direction sourceFace = pullDir.getOpposite();

            for (int slot : getSlots(container, sourceFace)) {
                if (tryTakeInItemFromSlot(hopper, container, slot, sourceFace)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            cir.setReturnValue(false);
        } else {
            boolean isBlocked = hopper.isGridAligned()
                    && blockState.isCollisionShapeFullBlock(level, sourcePos)
                    && !blockState.is(BlockTags.DOES_NOT_BLOCK_HOPPERS);
            if (!isBlocked) {
                for (ItemEntity entity : getItemsAtAndAbove(level, hopper)) {
                    if (addItem(hopper, entity)) {
                        cir.setReturnValue(true);
                        return;
                    }
                }
            }
            cir.setReturnValue(false);
        }
    }

    @Unique
    private static Container hexhopper$getSourceContainerOmni(Level level, Hopper hopper,
                                                                BlockPos pos, BlockState state) {
        return getContainerAt(level, pos, state,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public AABB getSuckAabb() {
        return hexhopper$buildSuckAabb(this.pullFacing);
    }

    @Unique
    private static AABB hexhopper$buildSuckAabb(Direction dir) {
        double inner = 11.0 / 16.0;  // 0.6875 — how far inside the block the pickup starts
        double outer = 32.0 / 16.0;  // 2.0    — how far outward the pickup extends

        return switch (dir) {
            case UP    -> new AABB(0, inner, 0, 1, outer, 1);
            case DOWN  -> new AABB(0, 1.0 - outer, 0, 1, 1.0 - inner, 1);
            case SOUTH -> new AABB(0, 0, inner, 1, 1, outer);
            case NORTH -> new AABB(0, 0, 1.0 - outer, 1, 1, 1.0 - inner);
            case EAST  -> new AABB(inner, 0, 0, outer, 1, 1);
            case WEST  -> new AABB(1.0 - outer, 0, 0, 1.0 - inner, 1, 1);
        };
    }
    @Unique
    private static Direction hexhopper$resolvePullDirection(Hopper hopper) {
        if (hopper instanceof HexHopperAccess access) {
            return access.hexhopper$getPullFacing();
        }
        return Direction.UP;
    }
}
