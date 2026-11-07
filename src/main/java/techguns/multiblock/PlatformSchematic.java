package techguns.multiblock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * A flat rectangular platform of one part block, {@code width} x {@code depth} blocks on the controller's level. The
 * controller stands outside the platform, centered on its front edge: formed from a horizontal side, the platform lies
 * behind the controller. Any size works (Vehicle Bay 3x3 now, larger bays later); for an even width the extra column
 * is on the controller's left as seen from the used side.
 */
public final class PlatformSchematic implements MultiblockSchematic {
    private final Supplier<? extends Block> part;
    private final int width;
    private final int depth;
    private final MultiblockPart.Connector connector;

    public PlatformSchematic(Supplier<? extends Block> part, int width, int depth, MultiblockPart.Connector connector) {
        if (width < 1 || depth < 1) {
            throw new IllegalArgumentException("Platform size must be positive: " + width + "x" + depth);
        }
        this.part = part;
        this.width = width;
        this.depth = depth;
        this.connector = connector;
    }

    public int width() {
        return width;
    }

    public int depth() {
        return depth;
    }

    @Override
    public boolean canFormFromSide(Direction side) {
        return side.getAxis().isHorizontal();
    }

    @Override
    public List<MultiblockPart> parts(Level level, BlockPos master, Direction direction) {
        Block block = part.get();
        List<MultiblockPart> parts = new ArrayList<>(width * depth);
        for (BlockPos pos : positions(master, direction)) {
            parts.add(new MultiblockPart(pos, block, connector));
        }
        return parts;
    }

    /** The platform positions for a controller at {@code master} formed from {@code direction}, front row first. */
    public List<BlockPos> positions(BlockPos master, Direction direction) {
        Direction back = direction.getOpposite();
        Direction left = direction.getClockWise();
        int firstColumn = -(width - 1) / 2;
        List<BlockPos> positions = new ArrayList<>(width * depth);
        for (int row = 1; row <= depth; row++) {
            BlockPos rowStart = master.relative(back, row);
            for (int column = firstColumn; column < firstColumn + width; column++) {
                positions.add(rowStart.relative(left, column));
            }
        }
        return positions;
    }
}
