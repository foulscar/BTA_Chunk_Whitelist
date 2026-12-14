package foulscar.chunkwhitelist.mixin;

import foulscar.chunkwhitelist.ChunkWhitelistStorage;
import net.minecraft.core.block.entity.TileEntity;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.world.WorldServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(targets = "net.minecraft.server.player.PlayerManager$PlayerInstance")
public abstract class PlayerInstanceMixin {
	@Shadow @Final private int chunkX;
	@Shadow @Final private int chunkZ;
	@Shadow @Final private List<PlayerServer> players;
	@Shadow private int numBlocksToUpdate;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$dropUnlistedBlockUpdates(CallbackInfo callback) {
		if (players.isEmpty()) {
			return;
		}
		PlayerServer player = players.get(0);
		WorldServer world = player.mcServer.dimensionWorlds.get(player.dimension);
		if (world == null || ChunkWhitelistStorage.isChunkAllowed(world, chunkX, chunkZ)) {
			return;
		}
		numBlocksToUpdate = 0;
		callback.cancel();
	}

	@Inject(method = "updateTileEntity", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$dropUnlistedTileEntity(TileEntity tileEntity, CallbackInfo callback) {
		if (tileEntity == null || tileEntity.worldObj == null || tileEntity.tilePos == null
			|| ChunkWhitelistStorage.isChunkAllowed(tileEntity.worldObj,
				tileEntity.tilePos.x >> 4, tileEntity.tilePos.z >> 4)) {
			return;
		}
		callback.cancel();
	}
}
