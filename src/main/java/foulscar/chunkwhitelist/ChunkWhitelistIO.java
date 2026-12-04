package foulscar.chunkwhitelist;

import com.mojang.nbt.NbtIo;
import com.mojang.nbt.tags.CompoundTag;
import foulscar.chunkwhitelist.mixin.LevelStorageBaseAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.world.World;
import net.minecraft.core.world.save.LevelStorage;
import net.minecraft.core.world.save.LevelStorageBase;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ChunkWhitelistIO {
	private static final String FILE_NAME = "chunkwhitelist.dat";
	private static final String DEFAULT_DIRECTORY = "chunkwhitelist";
	private static final String DEFAULT_FILE_NAME = "default.dat";
	private static final String PERSONAL_DEFAULT_FILE_NAME = "personal.dat";

	private ChunkWhitelistIO() {
	}

	/**
	 * The whitelist file of a world's dimension, inside the dimension's own folder. Null if the dimension's chunks are
	 * not written to disk, in which case its whitelist is kept in memory only.
	 */
	static Path whitelistFileFor(World world) {
		Path directory = dimensionDirectory(world);
		return directory == null ? null : directory.resolve(FILE_NAME);
	}

	/**
	 * The optional default whitelist in the config folder, used for a dimension that has no whitelist yet. Personal
	 * realm dimensions use the personal default when Realms! Core is installed.
	 */
	static Path defaultWhitelistFileFor(int dimensionId) {
		boolean personal = ChunkWhitelistRealms.isInstalled() && ChunkWhitelistRealms.isPersonalDimension(dimensionId);
		return defaultWhitelistFile(personal);
	}

	/** The default whitelist file for personal realm dimensions, or for all other dimensions when personal is false. */
	static Path defaultWhitelistFile(boolean personal) {
		return FabricLoader.getInstance().getConfigDir()
			.resolve(DEFAULT_DIRECTORY)
			.resolve(personal ? PERSONAL_DEFAULT_FILE_NAME : DEFAULT_FILE_NAME);
	}

	/**
	 * The whitelist file in the template dimension a realm dimension was created from. Null if the dimension is not a
	 * realm dimension or has no template folder.
	 */
	static Path templateWhitelistFileFor(World world) {
		int dimensionId = world.dimension.id;
		if (!ChunkWhitelistRealms.isInstalled() || !ChunkWhitelistRealms.isRealmDimension(dimensionId)) {
			return null;
		}
		return ChunkWhitelistRealms.templateDirectory(dimensionId)
			.map(directory -> directory.resolve(FILE_NAME))
			.orElse(null);
	}

	/** The default whitelist for a world's dimension, or null when no default file exists. */
	static ChunkWhitelistData readDefaultWhitelist(World world) throws IOException {
		Path defaultFile = defaultWhitelistFileFor(world.dimension.id);
		return Files.isRegularFile(defaultFile) ? readWhitelist(defaultFile) : null;
	}

	private static Path dimensionDirectory(World world) {
		int dimensionId = world.dimension.id;
		if (ChunkWhitelistRealms.isInstalled() && ChunkWhitelistRealms.isRealmDimension(dimensionId)) {
			return ChunkWhitelistRealms.dimensionDirectory(dimensionId).orElse(null);
		}

		LevelStorage levelStorage = world.getLevelStorage();
		if (!(levelStorage instanceof LevelStorageBase)) {
			return null;
		}
		LevelStorageBaseAccessor accessor = (LevelStorageBaseAccessor) levelStorage;
		return accessor.chunkWhitelist$getSaveFormat()
			.getDimensionRootDir(accessor.chunkWhitelist$getWorldDirName(), world.dimension)
			.toPath()
			.toAbsolutePath()
			.normalize();
	}

	static ChunkWhitelistData readWhitelist(Path whitelistFile) throws IOException {
		try (InputStream input = Files.newInputStream(whitelistFile)) {
			return ChunkWhitelistData.fromTag(NbtIo.readCompressed(input));
		}
	}

	static void writeWhitelist(Path whitelistFile, ChunkWhitelistData whitelist) throws IOException {
		Path parent = whitelistFile.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}

		Path temporaryFile = whitelistFile.resolveSibling(whitelistFile.getFileName() + ".tmp");
		try {
			try (OutputStream output = Files.newOutputStream(temporaryFile,
				StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
				NbtIo.writeCompressed(whitelist.toTag(), output);
			}
			try {
				Files.move(temporaryFile, whitelistFile, StandardCopyOption.ATOMIC_MOVE,
					StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temporaryFile, whitelistFile, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporaryFile);
		}
	}

	/**
	 * Reads the pre-bitmap format (per-dimension CSV plus the shared dimensions.dat) so existing worlds keep their
	 * data. Returns null when the world has no legacy data. The legacy files are left in place.
	 */
	static ChunkWhitelistData readLegacyWhitelist(World world) throws IOException {
		Path directory = world.getLevelStorage().getDataFile("chunkwhitelist/legacy").toPath().getParent();
		String dimensionKey = Integer.toString(world.dimension.id);
		Path csvFile = directory.resolve(dimensionKey + ".csv");
		Map<String, Boolean> settings = readLegacyDimensionSettings(directory.resolve("dimensions.dat"));
		boolean csvExists = Files.exists(csvFile);
		if (!csvExists && !settings.containsKey(dimensionKey)) {
			return null;
		}

		boolean enabled = settings.getOrDefault(dimensionKey, true);
		ChunkWhitelistData whitelist = ChunkWhitelistData.empty(enabled);
		if (csvExists) {
			Set<Long> chunks = readLegacyChunks(csvFile);
			long[] packed = chunks.stream().mapToLong(Long::longValue).toArray();
			whitelist = whitelist.withChunks(packed, true);
		}
		return whitelist;
	}

	private static Set<Long> readLegacyChunks(Path csvFile) {
		Set<Long> whitelistedChunks = new HashSet<>();
		try {
			List<String> lines = Files.readAllLines(csvFile, StandardCharsets.UTF_8);
			for (int i = 0; i < lines.size(); i++) {
				String line = lines.get(i).trim();
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}

				String[] coordinates = line.split(",", -1);
				try {
					if (coordinates.length != 2) {
						throw new NumberFormatException("expected two coordinates");
					}
					int chunkX = Integer.parseInt(coordinates[0].trim());
					int chunkZ = Integer.parseInt(coordinates[1].trim());
					whitelistedChunks.add(ChunkWhitelistData.packChunkPosition(chunkX, chunkZ));
				} catch (NumberFormatException exception) {
					if (i == 0 && line.equalsIgnoreCase("chunk_x,chunk_z")) {
						continue;
					}
					ChunkWhitelist.LOGGER.warn("Ignoring invalid chunk whitelist entry at {}:{}: {}",
						csvFile, i + 1, line);
				}
			}
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to read chunk whitelist file {}", csvFile, exception);
			throw new UncheckedIOException("Unable to read chunk whitelist file " + csvFile, exception);
		}
		return whitelistedChunks;
	}

	private static Map<String, Boolean> readLegacyDimensionSettings(Path settingsFile) {
		if (!Files.exists(settingsFile)) {
			return Map.of();
		}

		try (InputStream input = Files.newInputStream(settingsFile)) {
			CompoundTag root = NbtIo.readCompressed(input);
			Map<String, Boolean> settings = new HashMap<>();
			for (String key : root.getValue().keySet()) {
				settings.put(key, root.getBoolean(key));
			}
			return settings;
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to read dimension whitelist settings {}", settingsFile, exception);
			throw new UncheckedIOException("Unable to read dimension whitelist settings " + settingsFile, exception);
		}
	}
}
