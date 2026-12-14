package foulscar.chunkwhitelist.mixin;

import foulscar.chunkwhitelist.ChunkWhitelistChunkRefresher;
import foulscar.chunkwhitelist.ChunkWhitelistStorage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(PlayerManager.class)
public abstract class PlayerManagerMixin {
	@Shadow @Final @Mutable private int viewRadius;
	@Shadow @Final private MinecraftServer server;
	@Shadow @Final private int dimension;
	@Shadow @Final public List<PlayerServer> players;

	@Inject(method = "addPlayer", at = @At("HEAD"))
	private void chunkwhitelist$applyRenderDistanceOnAdd(PlayerServer player, CallbackInfo callback) {
		viewRadius = chunkwhitelist$targetRenderDistance();
	}

	@Inject(method = "onPlayerMoved", at = @At("HEAD"))
	private void chunkwhitelist$applyRenderDistanceOnMove(PlayerServer player, CallbackInfo callback) {
		WorldServer world = chunkwhitelist$world();
		if (world != null) {
			ChunkWhitelistChunkRefresher.releaseUnneededRealChunks(world,
				(int) Math.floor(player.viewingX / 16.0), (int) Math.floor(player.viewingZ / 16.0));
		}
	}

	@Inject(method = "removePlayer", at = @At("RETURN"))
	private void chunkwhitelist$releasePlayerAreaOnRemove(PlayerServer player, CallbackInfo callback) {
		WorldServer world = chunkwhitelist$world();
		if (world != null) {
			ChunkWhitelistChunkRefresher.releaseUnneededRealChunks(world,
				(int) Math.floor(player.viewingX / 16.0), (int) Math.floor(player.viewingZ / 16.0), player);
		}
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void chunkwhitelist$applyRenderDistanceOnTick(CallbackInfo callback) {
		int targetRenderDistance = chunkwhitelist$targetRenderDistance();
		if (viewRadius == targetRenderDistance) {
			return;
		}

		int previousRenderDistance = viewRadius;
		for (PlayerServer player : List.copyOf(players)) {
			viewRadius = previousRenderDistance;
			((PlayerManager) (Object) this).removePlayer(player);
			viewRadius = targetRenderDistance;
			((PlayerManager) (Object) this).addPlayer(player);
		}
		viewRadius = targetRenderDistance;
	}

	private int chunkwhitelist$targetRenderDistance() {
		WorldServer world = chunkwhitelist$world();
		if (world == null || !ChunkWhitelistStorage.isWhitelistEnabled(world)) {
			return server.viewDistance;
		}
		return ChunkWhitelistStorage.getRenderDistance(world);
	}

	private WorldServer chunkwhitelist$world() {
		return server.dimensionWorlds.get(dimension);
	}

}
