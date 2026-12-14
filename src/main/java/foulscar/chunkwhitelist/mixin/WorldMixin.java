package foulscar.chunkwhitelist.mixin;

import foulscar.chunkwhitelist.ChunkWhitelistChunkRefresher;
import foulscar.chunkwhitelist.ChunkWhitelistStorage;
import foulscar.chunkwhitelist.WhitelistEmptyChunk;
import net.minecraft.core.block.Block;
import net.minecraft.core.block.entity.TileEntity;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.world.World;
import net.minecraft.core.world.pos.ChunkPos;
import net.minecraft.core.world.pos.TilePosc;
import net.minecraft.server.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
	@Unique
	private boolean chunkwhitelist$spawnCleanupDone;

	@Inject(method = "tick", at = @At("RETURN"))
	private void chunkwhitelist$releaseSpawnGenerationChunks(CallbackInfo callback) {
		if (chunkwhitelist$spawnCleanupDone || !((Object) this instanceof WorldServer world)
			|| world.findingSpawnPoint || !ChunkWhitelistStorage.isWhitelistEnabled(world)) {
			return;
		}
		chunkwhitelist$spawnCleanupDone = true;
		ChunkWhitelistChunkRefresher.releaseAllUnneededRealChunks(world);
	}

	@Inject(method = "getChunkData", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$fakeUnlistedChunkPacket(int x, int y, int z, int xSize, int ySize, int zSize,
		CallbackInfoReturnable<byte[]> callback) {
		if (!((Object) this instanceof WorldServer world)) {
			return;
		}
		if (xSize != 16 || zSize != 16 || Math.floorMod(x, 16) != 0 || Math.floorMod(z, 16) != 0) {
			return;
		}
		int chunkX = Math.floorDiv(x, 16);
		int chunkZ = Math.floorDiv(z, 16);
		if (ChunkWhitelistStorage.isChunkAllowed(world, chunkX, chunkZ)) {
			return;
		}
		byte[] data = new byte[xSize * ySize * zSize * 8];
		WhitelistEmptyChunk fakeChunk = WhitelistEmptyChunk.create(world, new ChunkPos(chunkX, chunkZ));
		fakeChunk.getChunkData(data, 0, y, 0, 16, y + ySize, 16, 0);
		callback.setReturnValue(data);
	}

	@Inject(method = "entityJoinedWorld", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$rejectEntitiesInUnlistedChunks(Entity entity, CallbackInfoReturnable<Boolean> callback) {
		World world = (World) (Object) this;
		if (!world.isClientSide && !ChunkWhitelistStorage.canEnterUnwhitelistedChunks(entity)
			&& !ChunkWhitelistStorage.isChunkAllowedAt(world, entity.x, entity.z)) {
			callback.setReturnValue(false);
		}
	}

	@Inject(method = "setBlockTypeData", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$preventUnlistedBlockChanges(TilePosc position, Block<?> block, int metadata,
		CallbackInfoReturnable<Boolean> callback) {
		chunkwhitelist$preventUnlistedBlockChange(position, callback);
	}

	@Inject(method = "setBlockType", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$preventUnlistedBlockTypeChanges(TilePosc position, Block<?> block,
		CallbackInfoReturnable<Boolean> callback) {
		chunkwhitelist$preventUnlistedBlockChange(position, callback);
	}

	@Inject(method = "setBlockTypeDataEntity", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$preventUnlistedBlockEntityChanges(TilePosc position, Block<?> block, int metadata,
		TileEntity tileEntity, CallbackInfoReturnable<Boolean> callback) {
		chunkwhitelist$preventUnlistedBlockChange(position, callback);
	}

	@Inject(method = "setBlockTypeDataRaw", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$preventUnlistedRawBlockChanges(TilePosc position, Block<?> block, int metadata,
		CallbackInfoReturnable<Boolean> callback) {
		chunkwhitelist$preventUnlistedBlockChange(position, callback);
	}

	@Inject(method = "setBlockData", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$preventUnlistedBlockDataChanges(TilePosc position, int metadata,
		CallbackInfoReturnable<Boolean> callback) {
		chunkwhitelist$preventUnlistedBlockChange(position, callback);
	}

	private void chunkwhitelist$preventUnlistedBlockChange(
		TilePosc position, CallbackInfoReturnable<Boolean> callback) {
		World world = (World) (Object) this;
		if (!world.isClientSide
			&& !ChunkWhitelistStorage.isChunkAllowed(world, position.x() >> 4, position.z() >> 4)) {
			callback.setReturnValue(false);
		}
	}
}
