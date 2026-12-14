package foulscar.chunkwhitelist;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import foulscar.chunkwhitelist.ChunkCoordinateArgument.ChunkValue;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.core.world.World;
import net.minecraft.server.net.command.ServerCommandSource;
import net.minecraft.server.world.WorldServer;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class ChunkWhitelistCommandSuggestions {
	private ChunkWhitelistCommandSuggestions() {
	}

	static CompletableFuture<Suggestions> suggestBiomes(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		for (String key : ChunkWhitelistBiomes.keys()) {
			builder.suggest(key, new LiteralMessage("Biome " + key));
		}
		return builder.buildFuture();
	}

	static CompletableFuture<Suggestions> suggestDimensionIds(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		if (context.getSource() instanceof ServerCommandSource source) {
			source.server.dimensionWorlds.int2ObjectEntrySet().forEach(entry -> {
				String translatedName = entry.getValue().dimension.getTranslatedName();
				builder.suggest(entry.getIntKey(), new LiteralMessage(
					"Dimension ID " + entry.getIntKey() + " (" + translatedName + ")"));
				if (ChunkWhitelistRealms.isInstalled()) {
					ChunkWhitelistRealms.dimensionName(entry.getIntKey())
						.ifPresent(name -> builder.suggest(name, new LiteralMessage(translatedName)));
				}
			});
		}
		return builder.buildFuture();
	}

	static CompletableFuture<Suggestions> suggestWhitelistedChunkX(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		Set<Integer> chunkXs = new LinkedHashSet<>();
		World world = context.getSource().getWorld();
		if (world instanceof WorldServer) {
			chunkXs.addAll(ChunkWhitelistStorage.getWhitelistedChunkXCoordinates(world));
		}
		suggestChunkCoordinate(context, builder, chunkXs, true);
		return builder.buildFuture();
	}

	static CompletableFuture<Suggestions> suggestWhitelistedChunkZ(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		Set<Integer> chunkZs = new LinkedHashSet<>();
		World world = context.getSource().getWorld();
		if (world instanceof WorldServer) {
			try {
				ChunkValue chunkX = context.getArgument("chunkX", ChunkValue.class);
				if (!chunkX.relative()) {
					chunkZs.addAll(ChunkWhitelistStorage.getWhitelistedChunkZCoordinates(world, chunkX.value()));
				} else if (context.getSource() instanceof ServerCommandSource source && source.player != null) {
					chunkZs.addAll(ChunkWhitelistStorage.getWhitelistedChunkZCoordinates(
						world, ChunkCoordinateArgument.currentChunk(source.player, true) + chunkX.value()));
				}
			} catch (IllegalArgumentException exception) {
			}
		}
		suggestChunkCoordinate(context, builder, chunkZs, false);
		return builder.buildFuture();
	}

	static CompletableFuture<Suggestions> suggestCurrentChunkX(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		suggestChunkCoordinate(context, builder, Set.of(), true);
		return builder.buildFuture();
	}

	static CompletableFuture<Suggestions> suggestCurrentChunkZ(
		CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		suggestChunkCoordinate(context, builder, Set.of(), false);
		return builder.buildFuture();
	}

	private static void suggestChunkCoordinate(
		CommandContext<CommandSource> context, SuggestionsBuilder builder, Set<Integer> whitelisted,
		boolean xAxis) {
		Integer currentChunk = null;
		if (context.getSource() instanceof ServerCommandSource source && source.player != null) {
			currentChunk = ChunkCoordinateArgument.currentChunk(source.player, xAxis);
		}

		Set<Integer> values = new LinkedHashSet<>();
		if (currentChunk != null) {
			values.add(currentChunk);
		}
		values.addAll(whitelisted);
		String axis = xAxis ? "X" : "Z";
		for (int value : values) {
			String hint = currentChunk != null && value == currentChunk
				? "Your current chunk " + axis + " (" + value + "), the same as ~"
				: "Whitelisted chunk " + axis;
			builder.suggest(Integer.toString(value), new LiteralMessage(hint));
		}

		if (currentChunk != null) {
			builder.suggest("~", new LiteralMessage("Your current chunk " + axis + ": " + currentChunk));
		}
	}
}
