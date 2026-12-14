package foulscar.chunkwhitelist;

import net.minecraft.core.block.Blocks;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.player.gamemode.Gamemodes;
import net.minecraft.core.world.World;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.pos.ChunkPos;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.pos.ChunkPosc;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.WorldServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class ChunkWhitelistStorage {
	static final int MAX_CHUNK_UPDATES_PER_COMMAND = 4096;
	public static final int MIN_RENDER_DISTANCE = ChunkWhitelistData.MIN_RENDER_DISTANCE;
	public static final int MAX_RENDER_DISTANCE = ChunkWhitelistData.MAX_RENDER_DISTANCE;
	public static final int DEFAULT_RENDER_DISTANCE = ChunkWhitelistData.DEFAULT_RENDER_DISTANCE;
	private static final int SPAWN_CHUNK_RADIUS = 15;
	private static final int PLAYER_REAL_CHUNK_RADIUS = 1;
	private static final long SPAWN_CHUNK = ChunkWhitelistData.packChunkPosition(0, 0);
	private static final Map<World, ChunkWhitelistData> WHITELIST_BY_WORLD =
		Collections.synchronizedMap(new WeakHashMap<>());

	private ChunkWhitelistStorage() {
	}

	public static boolean isChunkWhitelisted(World world, int chunkX, int chunkZ) {
		return getWhitelist(world).isWhitelisted(chunkX, chunkZ);
	}

	public static int getFillerBlockId(World world) {
		return getWhitelist(world).fillerBlockId();
	}

	public static String getFillerBiomeKey(World world) {
		return getWhitelist(world).fillerBiomeKey();
	}

	public static Biome getFillerBiome(World world) {
		return ChunkWhitelistBiomes.find(getWhitelist(world).fillerBiomeKey());
	}

	public static int getRenderDistance(World world) {
		return getWhitelist(world).renderDistance();
	}

	public static boolean isWhitelistEnabled(World world) {
		return getWhitelist(world).enabled();
	}

	public static boolean isChunkAllowed(World world, int chunkX, int chunkZ) {
		ChunkWhitelistData whitelist = getWhitelist(world);
		return !whitelist.enabled() || whitelist.isWhitelisted(chunkX, chunkZ);
	}

	public static boolean isChunkAllowed(World world, ChunkPosc chunkPos) {
		return isChunkAllowed(world, chunkPos.x(), chunkPos.z());
	}

	public static boolean isSpawnChunk(World world, ChunkPosc chunkPos) {
		return isSpawnChunk(world, chunkPos.x(), chunkPos.z());
	}

	public static boolean isSpawnChunk(World world, int chunkX, int chunkZ) {
		TilePos spawn = world.getSpawnPoint();
		int spawnChunkX = Math.floorDiv(spawn.x, 16);
		int spawnChunkZ = Math.floorDiv(spawn.z, 16);
		return Math.abs(chunkX - spawnChunkX) <= SPAWN_CHUNK_RADIUS
			&& Math.abs(chunkZ - spawnChunkZ) <= SPAWN_CHUNK_RADIUS;
	}

	public static boolean isPlayerNearChunk(World world, int chunkX, int chunkZ) {
		return isPlayerNearChunk(world, chunkX, chunkZ, null);
	}

	public static boolean isPlayerNearChunk(World world, int chunkX, int chunkZ, Player ignoredPlayer) {
		for (Player player : world.players) {
			if (player == ignoredPlayer) {
				continue;
			}
			int playerChunkX = (int) Math.floor(player.x / 16.0);
			int playerChunkZ = (int) Math.floor(player.z / 16.0);
			if (Math.abs(chunkX - playerChunkX) <= PLAYER_REAL_CHUNK_RADIUS
				&& Math.abs(chunkZ - playerChunkZ) <= PLAYER_REAL_CHUNK_RADIUS) {
				return true;
			}
		}
		return false;
	}

	public static boolean isRealChunkRequired(World world, ChunkPosc chunkPos) {
		return isRealChunkRequired(world, chunkPos, null);
	}

	public static boolean isRealChunkRequired(World world, ChunkPosc chunkPos, Player ignoredPlayer) {
		return isSpawnChunk(world, chunkPos)
			|| isPlayerNearChunk(world, chunkPos.x(), chunkPos.z(), ignoredPlayer);
	}

	public static boolean isChunkAllowedAt(World world, double x, double z) {
		return isChunkAllowed(world, (int) Math.floor(x / 16.0), (int) Math.floor(z / 16.0));
	}

	public static synchronized boolean setWhitelistEnabled(World world, boolean enabled) throws IOException {
		ChunkWhitelistData current = getWhitelist(world);
		if (current.enabled() == enabled) {
			return false;
		}

		save(world, current.withEnabled(enabled));
		return true;
	}

	public static synchronized boolean setFillerBlockId(World world, int fillerBlockId) throws IOException {
		if (fillerBlockId < 0 || Blocks.getBlock(fillerBlockId) == null) {
			throw new IllegalArgumentException("The filler block must be a valid block.");
		}
		ChunkWhitelistData current = getWhitelist(world);
		if (current.fillerBlockId() == fillerBlockId) {
			return false;
		}
		save(world, current.withFillerBlockId(fillerBlockId));
		return true;
	}

	public static synchronized boolean setFillerBiomeKey(World world, String fillerBiomeKey) throws IOException {
		ChunkWhitelistData current = getWhitelist(world);
		if (Objects.equals(current.fillerBiomeKey(), fillerBiomeKey)) {
			return false;
		}
		save(world, current.withFillerBiomeKey(fillerBiomeKey));
		return true;
	}

	public static synchronized boolean setRenderDistance(World world, int renderDistance) throws IOException {
		if (renderDistance < MIN_RENDER_DISTANCE || renderDistance > MAX_RENDER_DISTANCE) {
			throw new IllegalArgumentException("The render distance must be between "
				+ MIN_RENDER_DISTANCE + " and " + MAX_RENDER_DISTANCE + " chunks.");
		}
		ChunkWhitelistData current = getWhitelist(world);
		if (current.renderDistance() == renderDistance) {
			return false;
		}
		save(world, current.withRenderDistance(renderDistance));
		return true;
	}

	public static boolean isChunkWhitelisted(World world, ChunkPosc chunkPos) {
		return isChunkWhitelisted(world, chunkPos.x(), chunkPos.z());
	}

	public static boolean isChunkWhitelistedAt(World world, double x, double z) {
		return isChunkWhitelisted(world, (int) Math.floor(x / 16.0), (int) Math.floor(z / 16.0));
	}

	public static boolean canEnterUnwhitelistedChunks(Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}

		return player.getGamemode() == Gamemodes.CREATIVE || player.getGamemode() == Gamemodes.SPECTATOR;
	}

	public static synchronized void loadAllDimensionWhitelists(MinecraftServer server) {
		WHITELIST_BY_WORLD.clear();
		for (WorldServer world : server.dimensionWorlds.values()) {
			getWhitelist(world);
		}
	}

	public static synchronized void saveDefaultWhitelist(World world, boolean personal) throws IOException {
		ChunkWhitelistIO.writeWhitelist(ChunkWhitelistIO.defaultWhitelistFile(personal), getWhitelist(world));
	}

	public static synchronized List<ChunkPos> addChunks(World world, Collection<ChunkPos> chunkPositions)
		throws IOException {
		return updateChunks(world, chunkPositions, true);
	}

	public static synchronized List<ChunkPos> removeChunks(World world, Collection<ChunkPos> chunkPositions)
		throws IOException {
		return updateChunks(world, chunkPositions, false);
	}

	private static List<ChunkPos> updateChunks(
		World world, Collection<ChunkPos> chunkPositions, boolean addChunks) throws IOException {
		ChunkWhitelistData current = getWhitelist(world);
		Set<Long> changedChunks = new TreeSet<>();
		for (ChunkPos chunk : chunkPositions) {
			if (current.isWhitelisted(chunk.x(), chunk.z()) != addChunks) {
				changedChunks.add(ChunkWhitelistData.packChunkPosition(chunk.x(), chunk.z()));
			}
		}
		if (changedChunks.isEmpty()) {
			return List.of();
		}
		if (changedChunks.size() > MAX_CHUNK_UPDATES_PER_COMMAND) {
			throw new IllegalArgumentException(
				"A whitelist command cannot change more than " + MAX_CHUNK_UPDATES_PER_COMMAND + " chunks.");
		}

		long[] packedChanges = changedChunks.stream().mapToLong(Long::longValue).toArray();
		save(world, current.withChunks(packedChanges, addChunks));

		List<ChunkPos> changedPositions = new ArrayList<>(packedChanges.length);
		for (long packedPosition : packedChanges) {
			changedPositions.add(new ChunkPos(
				ChunkWhitelistData.unpackChunkX(packedPosition), ChunkWhitelistData.unpackChunkZ(packedPosition)));
		}
		return List.copyOf(changedPositions);
	}

	public static List<Integer> getWhitelistedChunkXCoordinates(World world) {
		Set<Integer> chunkXs = new TreeSet<>();
		for (long packedChunkPosition : getWhitelist(world).packedChunks()) {
			chunkXs.add(ChunkWhitelistData.unpackChunkX(packedChunkPosition));
		}
		return List.copyOf(chunkXs);
	}

	public static List<Integer> getWhitelistedChunkZCoordinates(World world, int chunkX) {
		Set<Integer> chunkZs = new TreeSet<>();
		for (long packedChunkPosition : getWhitelist(world).packedChunks()) {
			if (ChunkWhitelistData.unpackChunkX(packedChunkPosition) == chunkX) {
				chunkZs.add(ChunkWhitelistData.unpackChunkZ(packedChunkPosition));
			}
		}
		return List.copyOf(chunkZs);
	}

	private static void save(World world, ChunkWhitelistData whitelist) throws IOException {
		Path whitelistFile = ChunkWhitelistIO.whitelistFileFor(world);
		if (whitelistFile != null) {
			ChunkWhitelistIO.writeWhitelist(whitelistFile, whitelist);
		}
		WHITELIST_BY_WORLD.put(world, whitelist);
	}

	private static ChunkWhitelistData getWhitelist(World world) {
		ChunkWhitelistData whitelist = WHITELIST_BY_WORLD.get(world);
		if (whitelist != null) {
			return whitelist;
		}
		synchronized (ChunkWhitelistStorage.class) {
			whitelist = WHITELIST_BY_WORLD.get(world);
			if (whitelist == null) {
				try {
					whitelist = loadDimensionWhitelist(world);
				} catch (IOException exception) {
					ChunkWhitelist.LOGGER.error("Unable to read chunk whitelist for dimension {}",
						world.dimension.id, exception);
					throw new UncheckedIOException(
						"Unable to read chunk whitelist for dimension " + world.dimension.id, exception);
				}
				WHITELIST_BY_WORLD.put(world, whitelist);
			}
			return whitelist;
		}
	}

	private static ChunkWhitelistData loadDimensionWhitelist(World world) throws IOException {
		Path whitelistFile = ChunkWhitelistIO.whitelistFileFor(world);
		ChunkWhitelistData whitelist;
		if (whitelistFile != null && Files.exists(whitelistFile)) {
			whitelist = ChunkWhitelistIO.readWhitelist(whitelistFile);
		} else {
			ChunkWhitelistData initial = ChunkWhitelistIO.readLegacyWhitelist(world);
			String source = "legacy chunk whitelist";
			if (initial == null) {
				Path templateFile = ChunkWhitelistIO.templateWhitelistFileFor(world);
				if (templateFile != null && Files.isRegularFile(templateFile)) {
					initial = ChunkWhitelistIO.readWhitelist(templateFile);
					source = "template chunk whitelist " + templateFile;
				}
			}
			if (initial == null) {
				initial = ChunkWhitelistIO.readDefaultWhitelist(world);
				source = "default chunk whitelist " + ChunkWhitelistIO.defaultWhitelistFileFor(world.dimension.id);
			}
			whitelist = initial != null ? initial : ChunkWhitelistData.empty(false);
			if (initial != null && whitelistFile != null) {
				ChunkWhitelistIO.writeWhitelist(whitelistFile, initial);
				ChunkWhitelist.LOGGER.info("Created chunk whitelist for dimension {} at {} from {}",
					world.dimension.id, whitelistFile, source);
			}
		}
		if (!whitelist.isWhitelisted(0, 0)) {
			whitelist = whitelist.withChunks(new long[] {SPAWN_CHUNK}, true);
		}
		ChunkWhitelist.LOGGER.info("Loaded {} whitelisted chunks for dimension {} from {} (whitelist {})",
			whitelist.packedChunks().length, world.dimension.id,
			whitelistFile == null ? "memory only" : whitelistFile,
			whitelist.enabled() ? "enabled" : "disabled");
		return whitelist;
	}
}
