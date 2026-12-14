package foulscar.chunkwhitelist;

import net.minecraft.core.block.Block;
import net.minecraft.core.block.Blocks;

final class ChunkWhitelistBlocks {
	private ChunkWhitelistBlocks() {
	}

	static String displayName(int blockId) {
		Block<?> block = Blocks.getBlock(blockId);
		return block == Blocks.AIR ? "air" : block.getKey();
	}
}
