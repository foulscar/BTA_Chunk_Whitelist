package foulscar.chunkwhitelist.mixin;

import foulscar.chunkwhitelist.ChunkWhitelistStorage;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.net.packet.Packet;
import net.minecraft.core.net.packet.PacketRemoveEntity;
import net.minecraft.server.entity.EntityTrackerEntryImpl;
import net.minecraft.server.entity.player.PlayerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Set;

@Mixin(EntityTrackerEntryImpl.class)
public abstract class EntityTrackerEntryImplMixin {
	@Shadow public Entity trackedEntity;
	@Shadow public Set<PlayerServer> trackedPlayers;
	@Shadow public boolean playerEntitiesUpdated;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$hideUnlistedEntity(List<Player> players, CallbackInfo callback) {
		if (!chunkwhitelist$isUnlisted()) {
			return;
		}
		playerEntitiesUpdated = false;
		for (PlayerServer player : List.copyOf(trackedPlayers)) {
			trackedPlayers.remove(player);
			player.playerNetServerHandler.sendPacket(new PacketRemoveEntity(trackedEntity.id));
		}
		callback.cancel();
	}

	@Inject(method = "updatePlayerEntity", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$hideUnlistedEntityFromPlayer(Player player, CallbackInfo callback) {
		if (!chunkwhitelist$isUnlisted()) {
			return;
		}
		if (player instanceof PlayerServer serverPlayer && trackedPlayers.remove(serverPlayer)) {
			serverPlayer.playerNetServerHandler.sendPacket(new PacketRemoveEntity(trackedEntity.id));
		}
		callback.cancel();
	}

	@Inject(method = "sendPacketToTrackedPlayers", at = @At("HEAD"), cancellable = true)
	private void chunkwhitelist$dropUnlistedEntityPacket(Packet packet, CallbackInfo callback) {
		if (!(packet instanceof PacketRemoveEntity) && chunkwhitelist$isUnlisted()) {
			callback.cancel();
		}
	}

	private boolean chunkwhitelist$isUnlisted() {
		return trackedEntity != null && trackedEntity.world != null
			&& !ChunkWhitelistStorage.isChunkAllowedAt(trackedEntity.world, trackedEntity.x, trackedEntity.z);
	}
}
