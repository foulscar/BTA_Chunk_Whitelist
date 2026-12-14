package foulscar.chunkwhitelist;

import net.minecraft.core.world.World;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.chunk.Chunk;
import net.minecraft.core.world.chunk.ChunkSection;
import net.minecraft.core.world.pos.ChunkPosc;

public final class WhitelistEmptyChunk extends Chunk {
	public WhitelistEmptyChunk(World world, ChunkPosc chunkPos) {
		super(world, chunkPos);
	}

	public static WhitelistEmptyChunk create(World world, ChunkPosc chunkPos) {
		WhitelistEmptyChunk chunk = new WhitelistEmptyChunk(world, chunkPos);
		chunk.init();
		chunk.applyFillerSettings(
			ChunkWhitelistStorage.getFillerBlockId(world), ChunkWhitelistStorage.getFillerBiome(world));
		return chunk;
	}

	public void applyFillerSettings(int fillerBlockId, Biome biome) {
		WhitelistFakeChunkTemplate.Template template =
			WhitelistFakeChunkTemplate.get(world, fillerBlockId, biome);
		ChunkSection[] sections = getSectionsDirect();
		System.arraycopy(template.sections(), 0, sections, 0, sections.length);
		heightMap = template.heightMap();
		temperature = template.temperature();
		humidity = template.humidity();
		variety = template.variety();
		averageBlockHeight = template.averageBlockHeight();
	}

	@Override
	public boolean isChunkEmpty() {
		return true;
	}

	@Override
	public void onLoad() {
		isLoaded = true;
	}

	@Override
	public void onUnload() {
		isLoaded = false;
	}
}
