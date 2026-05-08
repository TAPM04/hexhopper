package tapm.hexhopper.mixin;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.mojang.math.OctahedralGroup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tapm.hexhopper.block.ModBlockStateProperties;

import java.util.Map;
import java.util.function.Function;

@Mixin(net.minecraft.world.level.block.HopperBlock.class)
public abstract class HopperBlockMixin extends BaseEntityBlock {

    // --- Shadowed vanilla fields ---

    /** Originally FACING_HOPPER (5 dirs). We swap this to PUSH_FACING (6 dirs). */
    @Shadow @Final @Mutable
    private static EnumProperty<Direction> FACING;

    @Shadow @Final
    private static BooleanProperty ENABLED;

    /** Collision shapes per state. Final in vanilla — @Mutable so we can rebuild. */
    @Shadow @Final @Mutable
    private Function<BlockState, VoxelShape> shapes;

    /** Interaction shapes keyed by push direction. Final in vanilla — needs UP entry. */
    @Shadow @Final @Mutable
    private Map<Direction, VoxelShape> interactionShapes;

    // Dummy constructor required by Mixin when extending a class.
    protected HopperBlockMixin(Properties properties) {
        super(properties);
    }

    // -----------------------------------------------------------------------
    // 1 + 2) Replace FACING, register PULL_FACING
    // -----------------------------------------------------------------------

    /**
     * @author HexHopper
     * @reason Replace FACING_HOPPER (5 dirs) with PUSH_FACING (6 dirs), add PULL_FACING
     */
    @Overwrite
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        FACING = ModBlockStateProperties.PUSH_FACING;
        builder.add(FACING, ModBlockStateProperties.PULL_FACING, ENABLED);
    }

    // -----------------------------------------------------------------------
    // 3) Default state + rebuild shapes and interactionShapes
    // -----------------------------------------------------------------------

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hexhopper$setDefaultState(BlockBehaviour.Properties properties, CallbackInfo ci) {
        this.registerDefaultState(
                this.stateDefinition.any()
                        .setValue(FACING, Direction.DOWN)
                        .setValue(ModBlockStateProperties.PULL_FACING, Direction.UP)
                        .setValue(ENABLED, true)
        );

        // Rebuild collision shapes — vanilla only built them for 5 push directions.
        VoxelShape inside = Block.column(12.0, 11.0, 16.0);
        this.shapes = hexhopper$makeOmniShapes(inside);

        // Rebuild interaction shapes — vanilla was missing the UP entry.
        this.interactionShapes = hexhopper$makeOmniInteractionShapes(inside);
    }

    // -----------------------------------------------------------------------
    // 4) Placement logic
    // -----------------------------------------------------------------------

    /**
     * @author HexHopper
     * @reason Remove Y-axis restriction on push, add pull direction from player look
     */
    @Overwrite
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Push = opposite of the face the player clicked on. Facing the clicked block.
        // Vanilla would force DOWN when clicking top/bottom. We allow all 6.
        Direction push = context.getClickedFace().getOpposite();

        // Pull = direction the player looks at most closely, skipping push.
        Direction pull = Direction.UP;
        for (Direction nearest : Direction.orderedByNearest(context.getPlayer())) {
            Direction candidate = nearest.getOpposite();
            if (candidate != push) {
                pull = candidate;
                break;
            }
        }

        return this.defaultBlockState()
                .setValue(FACING, push)
                .setValue(ModBlockStateProperties.PULL_FACING, pull)
                .setValue(ENABLED, true);
    }

    // -----------------------------------------------------------------------
    // 5) VoxelShapes
    // -----------------------------------------------------------------------

    /**
     * Builds collision shapes for all 36 (facing × pull_facing) states.
     *
     * The model rotates the entire hopper (body + spout) as a unit based on
     * pull_facing. The VoxelShape must match.
     *
     * Strategy:
     *   1. Build 5 complete shapes (body + spout) for pull_facing=UP — one per
     *      push direction. These match vanilla exactly.
     *   2. For other pull_facing values, rotate the matching base shape around
     *      the block center. This keeps body and spout aligned.
     *
     * The rotation from pull=UP to another pull direction determines which
     * base push direction maps to which actual push direction. For example,
     * rotating x90 (UP→NORTH) turns the base "push=DOWN" shape into the
     * shape for "push=SOUTH, pull=NORTH" (because DOWN→SOUTH under x90).
     */
    private Function<BlockState, VoxelShape> hexhopper$makeOmniShapes(VoxelShape inside) {
        // Build the spoutless hopper body (intake=UP, the default orientation).
        VoxelShape spoutlessOutline = Shapes.or(
                Block.column(16.0, 10.0, 16.0),
                Block.column(8.0, 4.0, 10.0)
        );
        VoxelShape spoutlessHopper = Shapes.join(spoutlessOutline, inside, BooleanOp.ONLY_FIRST);

        // Spouts in all 6 directions, rotated around vanilla's spout center.
        Map<Direction, VoxelShape> spouts = Shapes.rotateAll(
                Block.boxZ(4.0, 4.0, 8.0, 0.0, 8.0),
                new Vec3(8.0, 6.0, 8.0).scale(0.0625)
        );

        // Build 5 complete base shapes for pull=UP (body + spout, clipped to block).
        // The 6th (push=UP) would mean push==pull, which is invalid, but we need
        // a shape for it anyway — reuse push=DOWN as a fallback.
        Map<Direction, VoxelShape> baseShapes = new java.util.EnumMap<>(Direction.class);
        for (Direction pushDir : Direction.values()) {
            VoxelShape spout = spouts.get(pushDir);
            baseShapes.put(pushDir, Shapes.or(
                    spoutlessHopper,
                    Shapes.join(spout, Shapes.block(), BooleanOp.AND)
            ));
        }

        // For each pull direction, define which OctahedralGroup rotation transforms
        // the pull=UP base into that orientation. The rotation maps directions:
        //   IDENTITY:    UP→UP     (pull=UP, no change)
        //   ROT_X_180:   UP→DOWN   (pull=DOWN)
        //   ROT_X_90:    UP→NORTH  (pull=NORTH)
        //   ROT_X_270:   UP→SOUTH  (pull=SOUTH)
        //   ROT_Z_270:   UP→EAST   (pull=EAST)
        //   ROT_Z_90:    UP→WEST   (pull=WEST)
        Map<Direction, OctahedralGroup> pullRotations = Map.of(
                Direction.UP,    OctahedralGroup.IDENTITY,
                Direction.DOWN,  OctahedralGroup.BLOCK_ROT_X_180,
                Direction.NORTH, OctahedralGroup.BLOCK_ROT_X_90,
                Direction.SOUTH, OctahedralGroup.BLOCK_ROT_X_270,
                Direction.EAST,  OctahedralGroup.BLOCK_ROT_Z_90,
                Direction.WEST,  OctahedralGroup.BLOCK_ROT_Z_270
        );

        // Inverse mapping: given a pull rotation, which base push direction
        // becomes which actual push direction after rotation?
        // We need: for a given (actualPush, pullDir), find which basePush to rotate.
        // That's the inverse: basePush = inverseRotate(actualPush).
        // OctahedralGroup.inverse() gives us the reverse transformation.

        return this.getShapeForEachState(
                state -> {
                    Direction pushDir = state.getValue(FACING);
                    Direction pullDir = state.getValue(ModBlockStateProperties.PULL_FACING);

                    OctahedralGroup rotation = pullRotations.get(pullDir);

                    if (rotation == OctahedralGroup.IDENTITY) {
                        // pull=UP: use base shape directly
                        return baseShapes.get(pushDir);
                    }

                    // Find which base push direction, when rotated, becomes pushDir.
                    // Apply the inverse rotation to pushDir to find the base direction.
                    Direction basePush = rotation.inverse().rotate(pushDir);

                    // Rotate the base shape to match the pull direction.
                    return Shapes.rotate(baseShapes.get(basePush), rotation);
                },
                ENABLED  // only ENABLED is irrelevant to shape
        );
    }

    /**
     * Vanilla only had 5 entries (4 horizontal + DOWN). We add UP using rotateAll
     * which produces all 6 directions.
     */
    private Map<Direction, VoxelShape> hexhopper$makeOmniInteractionShapes(VoxelShape inside) {
        // Vanilla's horizontal interaction shapes: inside + a side extension
        VoxelShape sideShape = Shapes.or(inside, Block.boxZ(4.0, 8.0, 10.0, 0.0, 4.0));

        // rotateAll gives us all 6 directions from a north-facing base shape.
        // For horizontal directions this matches vanilla. For UP/DOWN we get
        // rotated versions of the same shape, which is a reasonable approximation.
        Map<Direction, VoxelShape> allDirs = Shapes.rotateAll(sideShape);

        // Override DOWN with just the inside shape (matching vanilla behavior)
        // and set UP to the inside shape as well (symmetric funnel).
        return ImmutableMap.<Direction, VoxelShape>builderWithExpectedSize(6)
                .put(Direction.NORTH, allDirs.get(Direction.NORTH))
                .put(Direction.SOUTH, allDirs.get(Direction.SOUTH))
                .put(Direction.EAST, allDirs.get(Direction.EAST))
                .put(Direction.WEST, allDirs.get(Direction.WEST))
                .put(Direction.DOWN, inside)
                .put(Direction.UP, inside)
                .build();
    }

    // -----------------------------------------------------------------------
    // 6) Rotate / Mirror
    // -----------------------------------------------------------------------

    /**
     * @author HexHopper
     * @reason Also rotate PULL_FACING for structure placement and /rotate
     */
    @Overwrite
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state
                .setValue(FACING, rotation.rotate(state.getValue(FACING)))
                .setValue(ModBlockStateProperties.PULL_FACING,
                        rotation.rotate(state.getValue(ModBlockStateProperties.PULL_FACING)));
    }

    /**
     * @author HexHopper
     * @reason Also mirror PULL_FACING
     */
    @Overwrite
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
