package foulscar.chunkwhitelist;

import net.minecraft.core.block.Blocks;
import net.minecraft.core.enums.LightLayer;
import net.minecraft.core.world.World;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.chunk.Chunk;
import net.minecraft.core.world.chunk.ChunkSection;
import net.minecraft.core.world.pos.ChunkPos;
import net.minecraft.core.util.helper.LightIndexHelper;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class WhitelistFakeChunkTemplate {
	private static final int MAX_TEMPLATES = 8;
	private static final Map<Key, Template> TEMPLATES = new LinkedHashMap<>(16, 0.75f, true);

	private WhitelistFakeChunkTemplate() {
	}

	static Template get(World world, int fillerBlockId, Biome biome) {
		String biomeKey = biome == null ? null : ChunkWhitelistBiomes.keyOf(biome);
		Key key = new Key(fillerBlockId, biomeKey, world.getWorldType().hasCeiling());
		synchronized (TEMPLATES) {
			Template template = TEMPLATES.get(key);
			if (template == null) {
				template = create(world, fillerBlockId, biome);
				TEMPLATES.put(key, template);
				if (TEMPLATES.size() > MAX_TEMPLATES) {
					Iterator<Key> iterator = TEMPLATES.keySet().iterator();
					if (iterator.hasNext()) {
						iterator.next();
						iterator.remove();
					}
				}
			}
			return template;
		}
	}

	private static Template create(World world, int fillerBlockId, Biome biome) {
		Chunk templateChunk = new Chunk(world, new ChunkPos(0, 0));
		templateChunk.init();
		int blockLight = fillerBlockId >= 0 && fillerBlockId < Blocks.lightEmission.length
			? Blocks.lightEmission[fillerBlockId] : 0;
		for (ChunkSection section : templateChunk.getSectionsDirect()) {
			section.init();
			if (fillerBlockId != 0) {
				section.blocks = new short[4096];
				Arrays.fill(section.blocks, (short) fillerBlockId);
			}
			Arrays.fill(section.lightData, (byte) 0);
			if (blockLight != 0) {
				for (int index = 0; index < section.lightData.length; index++) {
					section.lightData[index] = LightIndexHelper.setBlockLight((byte) 0, blockLight);
				}
			}
			if (biome == null) {
				Arrays.fill(section.biome, (byte) -1);
			} else {
				section.setSectionBiome(biome);
			}
		}
		Arrays.fill(templateChunk.temperature, 0.5);
		Arrays.fill(templateChunk.humidity, 0.5);
		Arrays.fill(templateChunk.variety, 0.5);
		templateChunk.recalcHeightmapAndLightmap();
		if (fillerBlockId >= 0 && fillerBlockId < Blocks.lightBlock.length
			&& Blocks.lightBlock[fillerBlockId] == 0) {
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					templateChunk.setBrightness(LightLayer.Sky, x, 0, z, 15);
				}
			}
		}
		return new Template(templateChunk);
	}

	static final class Template {
		private final Chunk chunk;
		private final ChunkSection[] sections;
		private final short[] heightMap;
		private final double[] temperature;
		private final double[] humidity;
		private final double[] variety;
		private final int averageBlockHeight;

		private Template(Chunk chunk) {
			this.chunk = chunk;
			this.sections = chunk.getSectionsDirect();
			this.heightMap = chunk.heightMap;
			this.temperature = chunk.temperature;
			this.humidity = chunk.humidity;
			this.variety = chunk.variety;
			this.averageBlockHeight = chunk.averageBlockHeight;
		}

		ChunkSection[] sections() {
			return sections;
		}

		short[] heightMap() {
			return heightMap;
		}

		double[] temperature() {
			return temperature;
		}

		double[] humidity() {
			return humidity;
		}

		double[] variety() {
			return variety;
		}

		int averageBlockHeight() {
			return averageBlockHeight;
		}
	}

	private record Key(int fillerBlockId, String biomeKey, boolean ceiling) {
	}
}
