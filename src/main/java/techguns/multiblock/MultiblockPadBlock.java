package techguns.multiblock;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A flat multiblock part (platform floors such as the Vehicle Bay pad): {@code height} pixels high, formed or not, for
 * both outline and collision. Formed it keeps its own model; the structure needs no renderer.
 */
public class MultiblockPadBlock extends MultiblockPartBlock {
    private final MapCodec<MultiblockPadBlock> codec;
    private final VoxelShape shape;

    public MultiblockPadBlock(Properties properties, int height) {
        super(properties);
        this.codec = simpleCodec(p -> new MultiblockPadBlock(p, height));
        this.shape = Block.box(0, 0, 0, 16, height, 16);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
