package foulscar.chunkwhitelist;

import net.minecraft.core.data.registry.Registries;
import net.minecraft.core.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;

final class ChunkWhitelistBiomes {
	private ChunkWhitelistBiomes() {
	}

	static String keyOf(Biome biome) {
		return Registries.BIOMES.getKey(biome);
	}

	static String displayName(Biome biome) {
		return displayName(keyOf(biome));
	}

	static String displayName(String biomeKey) {
		if (biomeKey == null) {
			return "default";
		}
		int colon = biomeKey.indexOf(':');
		return colon < 0 ? biomeKey : biomeKey.substring(colon + 1);
	}

	static Biome find(String biomeKey) {
		if (biomeKey == null) {
			return null;
		}
		Biome biome = Registries.BIOMES.getItem(biomeKey);
		if (biome != null) {
			return biome;
		}
		String path = displayName(biomeKey);
		for (Biome candidate : Registries.BIOMES) {
			String candidateKey = Registries.BIOMES.getKey(candidate);
			if (biomeKey.equals(candidate.getRegistryKey()) || path.equals(displayName(candidateKey))
				|| path.equals(displayName(candidate.getRegistryKey()))) {
				return candidate;
			}
		}
		return null;
	}

	static List<String> keys() {
		List<String> keys = new ArrayList<>();
		for (Biome biome : Registries.BIOMES) {
			String key = displayName(biome);
			if (!"default".equals(key)) {
				keys.add(key);
			}
		}
		return keys;
	}
}
