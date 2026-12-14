package foulscar.chunkwhitelist;

import com.mojang.nbt.tags.CompoundTag;
import com.mojang.nbt.tags.ListTag;
import net.minecraft.core.block.Blocks;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

final class ChunkWhitelistData {
	static final int MIN_RENDER_DISTANCE = 3;
	static final int MAX_RENDER_DISTANCE = 32;
	static final int DEFAULT_RENDER_DISTANCE = 10;
	private static final int REGION_SIZE = 32;
	private static final int BITS_PER_REGION = REGION_SIZE * REGION_SIZE;
	private static final int WORDS_PER_REGION = BITS_PER_REGION / 64;
	private static final int BYTES_PER_REGION = BITS_PER_REGION / 8;
	private static final int FORMAT_VERSION = 1;

	private final boolean enabled;
	private final int fillerBlockId;
	private final String fillerBiomeKey;
	private final int renderDistance;
	private final long[] regionKeys;
	private final long[][] regionBits;

	private ChunkWhitelistData(boolean enabled, int fillerBlockId, String fillerBiomeKey,
		int renderDistance, long[] regionKeys, long[][] regionBits) {
		this.enabled = enabled;
		this.fillerBlockId = fillerBlockId;
		this.fillerBiomeKey = fillerBiomeKey;
		this.renderDistance = renderDistance;
		this.regionKeys = regionKeys;
		this.regionBits = regionBits;
	}

	static ChunkWhitelistData empty(boolean enabled) {
		return new ChunkWhitelistData(enabled, 0, null, DEFAULT_RENDER_DISTANCE,
			new long[0], new long[0][]);
	}

	private static ChunkWhitelistData of(boolean enabled, int fillerBlockId, String fillerBiomeKey,
		int renderDistance, Map<Long, long[]> regions) {
		TreeMap<Long, long[]> sorted = new TreeMap<>(regions);
		long[] keys = new long[sorted.size()];
		long[][] bits = new long[sorted.size()][];
		int index = 0;
		for (Map.Entry<Long, long[]> entry : sorted.entrySet()) {
			keys[index] = entry.getKey();
			bits[index++] = entry.getValue();
		}
		return new ChunkWhitelistData(enabled, fillerBlockId, fillerBiomeKey, renderDistance, keys, bits);
	}

	boolean enabled() {
		return enabled;
	}

	int fillerBlockId() {
		return fillerBlockId;
	}

	String fillerBiomeKey() {
		return fillerBiomeKey;
	}

	int renderDistance() {
		return renderDistance;
	}

	ChunkWhitelistData withFillerBlockId(int fillerBlockId) {
		return new ChunkWhitelistData(enabled, fillerBlockId, fillerBiomeKey, renderDistance,
			regionKeys, regionBits);
	}

	ChunkWhitelistData withFillerBiomeKey(String fillerBiomeKey) {
		return new ChunkWhitelistData(enabled, fillerBlockId, fillerBiomeKey, renderDistance,
			regionKeys, regionBits);
	}

	ChunkWhitelistData withRenderDistance(int renderDistance) {
		return new ChunkWhitelistData(enabled, fillerBlockId, fillerBiomeKey, renderDistance,
			regionKeys, regionBits);
	}

	ChunkWhitelistData withEnabled(boolean enabled) {
		return new ChunkWhitelistData(enabled, fillerBlockId, fillerBiomeKey, renderDistance,
			regionKeys, regionBits);
	}

	boolean isWhitelisted(int chunkX, int chunkZ) {
		int index = Arrays.binarySearch(regionKeys, regionKey(chunkX, chunkZ));
		if (index < 0) {
			return false;
		}
		int bit = bitIndex(chunkX, chunkZ);
		return (regionBits[index][bit >>> 6] & (1L << (bit & 63))) != 0;
	}

	ChunkWhitelistData withChunks(long[] packedChunks, boolean add) {
		Map<Long, long[]> regions = new TreeMap<>();
		for (int i = 0; i < regionKeys.length; i++) {
			regions.put(regionKeys[i], regionBits[i]);
		}
		for (long packedChunk : packedChunks) {
			int chunkX = unpackChunkX(packedChunk);
			int chunkZ = unpackChunkZ(packedChunk);
			long key = regionKey(chunkX, chunkZ);
			long[] existing = regions.get(key);
			long[] bits = existing == null ? new long[WORDS_PER_REGION] : existing.clone();
			int bit = bitIndex(chunkX, chunkZ);
			if (add) {
				bits[bit >>> 6] |= 1L << (bit & 63);
			} else {
				bits[bit >>> 6] &= ~(1L << (bit & 63));
			}
			if (isEmpty(bits)) {
				regions.remove(key);
			} else {
				regions.put(key, bits);
			}
		}
		return of(enabled, fillerBlockId, fillerBiomeKey, renderDistance, regions);
	}

	long[] packedChunks() {
		int count = 0;
		for (long[] bits : regionBits) {
			for (long word : bits) {
				count += Long.bitCount(word);
			}
		}

		long[] packed = new long[count];
		int index = 0;
		for (int region = 0; region < regionKeys.length; region++) {
			int originX = unpackChunkX(regionKeys[region]) * REGION_SIZE;
			int originZ = unpackChunkZ(regionKeys[region]) * REGION_SIZE;
			for (int bit = 0; bit < BITS_PER_REGION; bit++) {
				if ((regionBits[region][bit >>> 6] & (1L << (bit & 63))) != 0) {
					packed[index++] = packChunkPosition(originX + (bit & 31), originZ + (bit >>> 5));
				}
			}
		}
		return packed;
	}

	CompoundTag toTag() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("version", FORMAT_VERSION);
		tag.putBoolean("enabled", enabled);
		tag.putInt("fillerBlock", fillerBlockId);
		tag.putInt("renderDistance", renderDistance);
		if (fillerBiomeKey != null) {
			tag.putString("fillerBiome", fillerBiomeKey);
		}
		ListTag regions = new ListTag();
		for (int region = 0; region < regionKeys.length; region++) {
			CompoundTag entry = new CompoundTag();
			entry.putInt("x", unpackChunkX(regionKeys[region]));
			entry.putInt("z", unpackChunkZ(regionKeys[region]));
			entry.putByteArray("bits", toBytes(regionBits[region]));
			regions.addTag(entry);
		}
		tag.putList("regions", regions);
		return tag;
	}

	static ChunkWhitelistData fromTag(CompoundTag tag) throws IOException {
		int version = tag.getIntegerOrDefault("version", -1);
		if (version != FORMAT_VERSION) {
			throw new IOException("unsupported chunk whitelist version " + version);
		}
		if (!tag.containsKey("regions")) {
			throw new IOException("chunk whitelist file is missing its region data");
		}

		boolean enabled = tag.getBoolean("enabled");
		int fillerBlockId = tag.getIntegerOrDefault("fillerBlock", 0);
		if (fillerBlockId < 0 || Blocks.getBlock(fillerBlockId) == null) {
			throw new IOException("invalid filler block id " + fillerBlockId);
		}
		String fillerBiomeKey = tag.containsKey("fillerBiome") ? tag.getString("fillerBiome")
			: tag.containsKey("biome") ? tag.getString("biome") : null;
		if (fillerBiomeKey != null && fillerBiomeKey.isEmpty()) {
			fillerBiomeKey = null;
		}
		int renderDistance = tag.getIntegerOrDefault("renderDistance", DEFAULT_RENDER_DISTANCE);
		renderDistance = Math.max(MIN_RENDER_DISTANCE, Math.min(MAX_RENDER_DISTANCE, renderDistance));
		ListTag list = tag.getList("regions");
		Map<Long, long[]> regions = new TreeMap<>();
		for (int i = 0; i < list.tagCount(); i++) {
			if (!(list.tagAt(i) instanceof CompoundTag entry) || !entry.containsKey("x")
				|| !entry.containsKey("z") || !entry.containsKey("bits")) {
				throw new IOException("chunk whitelist region entry " + i + " is malformed");
			}
			byte[] bytes = entry.getByteArray("bits");
			if (bytes.length != BYTES_PER_REGION) {
				throw new IOException("chunk whitelist region data is truncated");
			}
			long key = packChunkPosition(entry.getInteger("x"), entry.getInteger("z"));
			if (regions.put(key, fromBytes(bytes)) != null) {
				throw new IOException("duplicate chunk whitelist region " + entry.getInteger("x") + ","
					+ entry.getInteger("z"));
			}
		}
		return of(enabled, fillerBlockId, fillerBiomeKey, renderDistance, regions);
	}

	private static byte[] toBytes(long[] words) {
		ByteBuffer buffer = ByteBuffer.allocate(BYTES_PER_REGION).order(ByteOrder.LITTLE_ENDIAN);
		buffer.asLongBuffer().put(words);
		return buffer.array();
	}

	private static long[] fromBytes(byte[] bytes) {
		long[] words = new long[WORDS_PER_REGION];
		ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asLongBuffer().get(words);
		return words;
	}

	private static long regionKey(int chunkX, int chunkZ) {
		return packChunkPosition(chunkX >> 5, chunkZ >> 5);
	}

	private static int bitIndex(int chunkX, int chunkZ) {
		return ((chunkZ & 31) << 5) | (chunkX & 31);
	}

	private static boolean isEmpty(long[] bits) {
		for (long word : bits) {
			if (word != 0) {
				return false;
			}
		}
		return true;
	}

	static long packChunkPosition(int chunkX, int chunkZ) {
		return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
	}

	static int unpackChunkX(long packedChunkPosition) {
		return (int) (packedChunkPosition >> 32);
	}

	static int unpackChunkZ(long packedChunkPosition) {
		return (int) packedChunkPosition;
	}
}
