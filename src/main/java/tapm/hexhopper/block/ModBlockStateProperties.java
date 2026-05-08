package tapm.hexhopper.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.EnumProperty;

public final class ModBlockStateProperties {

    public static final EnumProperty<Direction> PUSH_FACING =
            EnumProperty.create("facing", Direction.class);

    public static final EnumProperty<Direction> PULL_FACING =
            EnumProperty.create("pull_facing", Direction.class);

    private ModBlockStateProperties() {}
}
