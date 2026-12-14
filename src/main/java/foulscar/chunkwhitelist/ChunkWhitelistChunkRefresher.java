package foulscar.chunkwhitelist;

import foulscar.chunkwhitelist.mixin.ChunkProviderServerAccessor;
import foulscar.chunkwhitelist.mixin.PlayerInstanceAccessor;
import foulscar.chunkwhitelist.mixin.PlayerManagerAccessor;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.chunk.Chunk;
import net.minecraft.core.world.chunk.ChunkCoordinate;
import net.minecraft.core.world.pos.ChunkPos;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.net.PlayerHash;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ChunkWhitelistChunkRefresher {
	private ChunkWhitelistChunkRefresher() {
	}

	static void refreshLoadedChunksForWhitelistState(WorldServer world, boolean enabled) {
		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		List<ChunkPos> chunksToRefresh = new ArrayList<>();
		for (Chunk chunk : List.copyOf(provider.chunkwhitelist$getLoadedChunks())) {
			ChunkPos chunkPos = new ChunkPos(chunk.pos);
			if (enabled) {
				if (!(chunk instanceof WhitelistEmptyChunk)
					&& !ChunkWhitelistStorage.isChunkWhitelisted(world, chunk.pos)) {
					provider.chunkwhitelist$saveChunkToFile(chunk);
					world.getChunkProvider().prepareChunk(chunkPos, true);
					chunksToRefresh.add(chunkPos);
				}
			} else if (chunk instanceof WhitelistEmptyChunk
				|| ChunkWhitelistStorage.isSpawnChunk(world, chunk.pos)) {
				world.getChunkProvider().prepareChunk(chunkPos, true);
				chunksToRefresh.add(chunkPos);
			}
		}
		queueChunkRefresh(world, chunksToRefresh);
	}

	static void refreshFillerChunkSettings(WorldServer world) {
		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		int fillerBlockId = ChunkWhitelistStorage.getFillerBlockId(world);
		Biome fillerBiome = ChunkWhitelistStorage.getFillerBiome(world);
		List<ChunkPos> chunksToRefresh = new ArrayList<>();
		for (Chunk chunk : List.copyOf(provider.chunkwhitelist$getLoadedChunks())) {
			if (chunk instanceof WhitelistEmptyChunk emptyChunk) {
				emptyChunk.applyFillerSettings(fillerBlockId, fillerBiome);
				chunksToRefresh.add(new ChunkPos(chunk.pos));
			} else if (ChunkWhitelistStorage.isSpawnChunk(world, chunk.pos)
				&& !ChunkWhitelistStorage.isChunkAllowed(world, chunk.pos)) {
				chunksToRefresh.add(new ChunkPos(chunk.pos));
			}
		}
		queueChunkRefresh(world, chunksToRefresh);
	}

	static void refreshChangedChunks(WorldServer world, List<ChunkPos> changedChunks) {
		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		Set<Long> changedPositions = new HashSet<>();
		for (ChunkPos chunk : changedChunks) {
			changedPositions.add(getChunkWatcherKey(chunk.x, chunk.z));
		}

		for (Chunk loadedChunk : List.copyOf(provider.chunkwhitelist$getLoadedChunks())) {
			if (!changedPositions.contains(getChunkWatcherKey(loadedChunk.pos.x, loadedChunk.pos.z))) {
				continue;
			}
			ChunkPos chunkPos = new ChunkPos(loadedChunk.pos);
			if (!ChunkWhitelistStorage.isChunkAllowed(world, chunkPos)) {
				if (!(loadedChunk instanceof WhitelistEmptyChunk)) {
					provider.chunkwhitelist$saveChunkToFile(loadedChunk);
				}
				world.getChunkProvider().prepareChunk(chunkPos, true);
			} else if (loadedChunk instanceof WhitelistEmptyChunk) {
				world.getChunkProvider().prepareChunk(chunkPos, true);
			}
		}
		queueChunkRefresh(world, changedChunks);
	}

	static void refreshStaleWhitelistedChunks(WorldServer world, Collection<ChunkPos> chunkPositions) {
		if (!ChunkWhitelistStorage.isWhitelistEnabled(world)) {
			return;
		}
		Set<Long> positions = new HashSet<>();
		for (ChunkPos chunk : chunkPositions) {
			positions.add(getChunkWatcherKey(chunk.x, chunk.z));
		}

		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		List<ChunkPos> staleChunks = new ArrayList<>();
		for (Chunk loadedChunk : List.copyOf(provider.chunkwhitelist$getLoadedChunks())) {
			if (!(loadedChunk instanceof WhitelistEmptyChunk)
				|| !positions.contains(getChunkWatcherKey(loadedChunk.pos.x, loadedChunk.pos.z))
				|| !ChunkWhitelistStorage.isChunkAllowed(world, loadedChunk.pos)) {
				continue;
			}
			ChunkPos chunkPos = new ChunkPos(loadedChunk.pos);
			world.getChunkProvider().prepareChunk(chunkPos, true);
			staleChunks.add(chunkPos);
		}
		queueChunkRefresh(world, staleChunks);
	}

	public static void releaseAllUnneededRealChunks(WorldServer world) {
		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		Map<ChunkPos, Chunk> chunkMap = provider.chunkwhitelist$getChunkMap();
		List<ChunkPos> chunksToRefresh = new ArrayList<>();
		for (Chunk chunk : List.copyOf(provider.chunkwhitelist$getLoadedChunks())) {
			ChunkPos chunkPos = new ChunkPos(chunk.pos);
			if (chunk instanceof WhitelistEmptyChunk || ChunkWhitelistStorage.isChunkAllowed(world, chunkPos)
				|| ChunkWhitelistStorage.isRealChunkRequired(world, chunkPos)) {
				continue;
			}
			provider.chunkwhitelist$saveChunkToFile(chunk);
			chunkMap.remove(chunkPos);
			provider.chunkwhitelist$getLoadedChunks().remove(chunk);
			chunk.onUnload();
			chunksToRefresh.add(chunkPos);
		}
		queueChunkRefresh(world, chunksToRefresh);
	}

	public static void releaseUnneededRealChunks(WorldServer world, int chunkX, int chunkZ) {
		releaseUnneededRealChunks(world, chunkX, chunkZ, null);
	}

	public static void releaseUnneededRealChunks(WorldServer world, int chunkX, int chunkZ,
		PlayerServer ignoredPlayer) {
		ChunkProviderServerAccessor provider = (ChunkProviderServerAccessor) world.getChunkProvider();
		Map<ChunkPos, Chunk> chunkMap = provider.chunkwhitelist$getChunkMap();
		List<ChunkPos> chunksToRefresh = new ArrayList<>();
		for (int offsetX = -1; offsetX <= 1; offsetX++) {
			for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
				ChunkPos chunkPos = new ChunkPos(chunkX + offsetX, chunkZ + offsetZ);
				if (ChunkWhitelistStorage.isChunkAllowed(world, chunkPos)
					|| ChunkWhitelistStorage.isRealChunkRequired(world, chunkPos, ignoredPlayer)) {
					continue;
				}
				Chunk chunk = chunkMap.get(chunkPos);
				if (chunk == null || chunk instanceof WhitelistEmptyChunk) {
					continue;
				}
				provider.chunkwhitelist$saveChunkToFile(chunk);
				chunkMap.remove(chunkPos);
				provider.chunkwhitelist$getLoadedChunks().remove(chunk);
				chunk.onUnload();
				chunksToRefresh.add(chunkPos);
			}
		}
		queueChunkRefresh(world, chunksToRefresh);
	}

	public static void queueChunkRefresh(WorldServer world, ChunkPos chunkPos) {
		queueChunkRefresh(world, List.of(chunkPos));
	}

	private static void queueChunkRefresh(WorldServer world, List<ChunkPos> chunksToRefresh) {
		if (world.mcServer == null || world.mcServer.playerList == null) {
			return;
		}
		PlayerManager playerManager = world.mcServer.playerList.getPlayerManager(world.dimension.id);
		if (playerManager == null || chunksToRefresh.isEmpty()) {
			return;
		}

		PlayerManagerAccessor managerAccessor = (PlayerManagerAccessor) playerManager;
		Map<PlayerServer, List<ChunkCoordinate>> playerChunks = new HashMap<>();
		Map<PlayerServer, Set<Long>> playerChunkKeys = new HashMap<>();
		for (ChunkPos chunk : chunksToRefresh) {
			Object chunkWatcher = managerAccessor.chunkWhitelist$getPlayerInstances()
				.getValueByKey(getChunkWatcherKey(chunk.x, chunk.z));
			if (chunkWatcher == null) {
				continue;
			}

			for (PlayerServer player : ((PlayerInstanceAccessor) chunkWatcher).chunkWhitelist$getPlayers()) {
				List<ChunkCoordinate> chunks = playerChunks.computeIfAbsent(player, ignored -> new ArrayList<>());
				Set<Long> chunkKeys = playerChunkKeys.computeIfAbsent(player, ignored -> new HashSet<>());
				if (chunkKeys.add(getChunkWatcherKey(chunk.x, chunk.z))) {
					chunks.add(new ChunkCoordinate(chunk.x, chunk.z));
				}
			}
		}

		for (Map.Entry<PlayerServer, List<ChunkCoordinate>> entry : playerChunks.entrySet()) {
			PlayerServer player = entry.getKey();
			List<ChunkCoordinate> chunks = entry.getValue();
			int playerChunkX = (int) player.x >> 4;
			int playerChunkZ = (int) player.z >> 4;
			chunks.sort(Comparator
				.comparingLong((ChunkCoordinate chunk) ->
					Math.abs((long) chunk.x - playerChunkX) + Math.abs((long) chunk.z - playerChunkZ))
				.thenComparingInt(chunk -> chunk.x)
				.thenComparingInt(chunk -> chunk.z));

			Set<Long> chunkKeys = playerChunkKeys.get(player);
			player.loadedChunks.removeIf(queued -> chunkKeys.contains(getChunkWatcherKey(queued.x, queued.z)));
			player.loadedChunks.addAll(0, chunks);
		}
	}

	static long getChunkWatcherKey(int chunkX, int chunkZ) {
		return (((long) chunkZ + Integer.MAX_VALUE) << 32) | ((long) chunkX + Integer.MAX_VALUE);
	}
}
