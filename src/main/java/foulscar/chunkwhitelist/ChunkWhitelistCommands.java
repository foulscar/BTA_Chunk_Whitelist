package foulscar.chunkwhitelist;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.ArgumentTypeInteger;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import com.mojang.brigadier.builder.ArgumentBuilderRequired;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import foulscar.chunkwhitelist.ChunkCoordinateArgument.ChunkValue;
import foulscar.chunkwhitelist.mixin.PlayerInstanceAccessor;
import foulscar.chunkwhitelist.mixin.PlayerManagerAccessor;
import net.minecraft.core.net.command.CommandManager;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.core.net.command.arguments.ArgumentTypeBiome;
import net.minecraft.core.net.command.arguments.ArgumentTypeBlock;
import net.minecraft.core.net.command.helpers.BlockInput;
import net.minecraft.core.world.World;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.chunk.ChunkCoordinate;
import net.minecraft.core.world.pos.ChunkPos;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.net.PlayerHash;
import net.minecraft.server.net.command.ServerCommandSource;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

public final class ChunkWhitelistCommands {
	// A radius-35 circle has 3909 chunks with the quarter-chunk bias below;
	// radius 36 would exceed the 4096-chunk command limit.
	private static final int MAX_RADIUS = 35;
	private static final SimpleCommandExceptionType ERROR_NEEDS_PLAYER = new SimpleCommandExceptionType(
		new LiteralMessage("This command needs a player in game."));

	private ChunkWhitelistCommands() {
	}

	public static void registerCommands() {
		CommandManager.registerServerCommand(dispatcher ->
			dispatcher.register(ArgumentBuilderLiteral.<CommandSource>literal("chunk")
				.then(createTeleportCommand().requires(CommandSource::hasAdmin))
				.then(createThisCommand())
				.then(ArgumentBuilderLiteral.<CommandSource>literal("whitelist")
					.executes(ChunkWhitelistCommands::showUsage)
					.then(createCurrentDimensionCommand())
					.then(createDefaultsCommand())
					.then(createWhitelistDimensionCommand()))));
	}

	private static ArgumentBuilderLiteral<CommandSource> createCurrentDimensionCommand() {
		return addWhitelistActions(ArgumentBuilderLiteral.<CommandSource>literal("this"));
	}

	private static ArgumentBuilderRequired<CommandSource, Integer> createWhitelistDimensionCommand() {
		return addWhitelistActions(createDimensionArgument());
	}

	private static <T extends ArgumentBuilder<CommandSource, T>> T addWhitelistActions(T builder) {
		return builder
			.executes(ChunkWhitelistCommands::showWhitelistStatus)
			.then(createWhitelistEditCommand("add", WhitelistEditAction.ADD))
			.then(createWhitelistEditCommand("remove", WhitelistEditAction.REMOVE))
			.then(createWhitelistToggleCommand("enable", true))
			.then(createWhitelistToggleCommand("disable", false))
			.then(createSettingsCommand())
			.then(ArgumentBuilderLiteral.<CommandSource>literal("info")
				.executes(ChunkWhitelistCommands::showWhitelistStatus))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("list")
				.executes(ChunkWhitelistCommands::listSubscribedWhitelistedChunks));
	}

	private static ArgumentBuilderLiteral<CommandSource> createThisCommand() {
		return ArgumentBuilderLiteral.<CommandSource>literal("this")
			.executes(ChunkWhitelistCommands::showThisChunk)
			.then(ArgumentBuilderLiteral.<CommandSource>literal("info")
				.executes(ChunkWhitelistCommands::showThisChunk))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("whitelist")
				.executes(context -> showWhitelistStatus(context, currentDimension(context)))
				.then(ArgumentBuilderLiteral.<CommandSource>literal("add")
					.requires(CommandSource::hasAdmin)
					.executes(context -> changeCurrentChunk(context, WhitelistEditAction.ADD)))
				.then(ArgumentBuilderLiteral.<CommandSource>literal("remove")
					.requires(CommandSource::hasAdmin)
					.executes(context -> changeCurrentChunk(context, WhitelistEditAction.REMOVE)))
				.then(ArgumentBuilderLiteral.<CommandSource>literal("info")
					.executes(context -> showWhitelistStatus(context, currentDimension(context))))
				.then(ArgumentBuilderLiteral.<CommandSource>literal("enable")
					.requires(CommandSource::hasAdmin)
					.executes(context -> setWhitelistEnabled(context, currentDimension(context), true)))
				.then(ArgumentBuilderLiteral.<CommandSource>literal("disable")
					.requires(CommandSource::hasAdmin)
					.executes(context -> setWhitelistEnabled(context, currentDimension(context), false)))
				.then(createSettingsCommand()));
	}

	private static ArgumentBuilderLiteral<CommandSource> createWhitelistEditCommand(
		String name, WhitelistEditAction action) {
		ArgumentType<ChunkValue> coordinate = ChunkCoordinateArgument.chunkCoordinate();
		return ArgumentBuilderLiteral.<CommandSource>literal(name)
			.requires(CommandSource::hasAdmin)
			.then(ArgumentBuilderLiteral.<CommandSource>literal("single")
				.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("x", coordinate)
					.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkX)
					.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("z", coordinate)
						.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkZ)
						.executes(context -> changeSingleChunk(context, action)))))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("rect")
				.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("x1", coordinate)
					.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkX)
					.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("z1", coordinate)
						.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkZ)
						.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("x2", coordinate)
							.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkX)
							.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("z2", coordinate)
								.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkZ)
								.executes(context -> changeRectangle(context, action)))))))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("radius")
				.then(ArgumentBuilderRequired.<CommandSource, Integer>argument(
						"radius", ArgumentTypeInteger.integer(0))
					.executes(context -> changeRadiusAroundPlayer(context, action)))
				.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("x", coordinate)
					.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkX)
					.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("z", coordinate)
						.suggests(ChunkWhitelistCommandSuggestions::suggestCurrentChunkZ)
						.then(ArgumentBuilderRequired.<CommandSource, Integer>argument(
								"radius", ArgumentTypeInteger.integer(0))
							.executes(context -> changeRadiusAtChunk(context, action))))));
	}

	private static ArgumentBuilderLiteral<CommandSource> createTeleportCommand() {
		ArgumentType<ChunkValue> coordinate = ChunkCoordinateArgument.chunkCoordinate();
		return ArgumentBuilderLiteral.<CommandSource>literal("tp")
			.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("chunkX", coordinate)
				.suggests(ChunkWhitelistCommandSuggestions::suggestWhitelistedChunkX)
				.then(ArgumentBuilderRequired.<CommandSource, ChunkValue>argument("chunkZ", coordinate)
					.suggests(ChunkWhitelistCommandSuggestions::suggestWhitelistedChunkZ)
					.executes(ChunkWhitelistCommands::teleportToChunk)));
	}

	private static ArgumentBuilderLiteral<CommandSource> createWhitelistToggleCommand(String name, boolean enabled) {
		return ArgumentBuilderLiteral.<CommandSource>literal(name)
			.requires(CommandSource::hasAdmin)
			.executes(context -> setWhitelistEnabled(context, enabled));
	}

	private static ArgumentBuilderLiteral<CommandSource> createSettingsCommand() {
		return ArgumentBuilderLiteral.<CommandSource>literal("settings")
			.executes(ChunkWhitelistCommands::showSettings)
			.then(createFillerBlockCommand())
			.then(createFillerBiomeCommand())
			.then(createRenderDistanceCommand());
	}

	private static ArgumentBuilderLiteral<CommandSource> createFillerBlockCommand() {
		return ArgumentBuilderLiteral.<CommandSource>literal("fillerBlock")
			.requires(CommandSource::hasAdmin)
			.then(ArgumentBuilderRequired.<CommandSource, BlockInput>argument("block", ArgumentTypeBlock.block())
				.executes(context -> setFillerBlock(context, resolveDimension(context),
					context.getArgument("block", BlockInput.class).getBlockId())));
	}

	private static ArgumentBuilderLiteral<CommandSource> createFillerBiomeCommand() {
		return ArgumentBuilderLiteral.<CommandSource>literal("fillerBiome")
			.requires(CommandSource::hasAdmin)
			.then(ArgumentBuilderLiteral.<CommandSource>literal("reset")
				.executes(context -> setFillerBiome(context, resolveDimension(context), null)))
			.then(ArgumentBuilderRequired.<CommandSource, Biome>argument("biome", ArgumentTypeBiome.biome())
				.suggests(ChunkWhitelistCommandSuggestions::suggestBiomes)
				.executes(context -> setFillerBiome(context, resolveDimension(context),
					context.getArgument("biome", Biome.class))));
	}

	private static ArgumentBuilderLiteral<CommandSource> createRenderDistanceCommand() {
		return ArgumentBuilderLiteral.<CommandSource>literal("renderDistance")
			.requires(CommandSource::hasAdmin)
			.then(ArgumentBuilderRequired.<CommandSource, Integer>argument("distance",
				ArgumentTypeInteger.integer(ChunkWhitelistStorage.MIN_RENDER_DISTANCE,
					ChunkWhitelistStorage.MAX_RENDER_DISTANCE))
				.executes(context -> setRenderDistance(context, resolveDimension(context),
					context.getArgument("distance", Integer.class))));
	}

	private static ArgumentBuilderLiteral<CommandSource> createDefaultsCommand() {
		ArgumentBuilderLiteral<CommandSource> defaults = ArgumentBuilderLiteral.<CommandSource>literal("defaults")
			.executes(context -> {
				showDefaultStatus(context, false);
				if (ChunkWhitelistRealms.isInstalled()) {
					showDefaultStatus(context, true);
				}
				return 1;
			})
			.then(createDefaultOptionCommand("base", false));
		if (ChunkWhitelistRealms.isInstalled()) {
			defaults = defaults.then(createDefaultOptionCommand("personal", true));
		}
		return defaults;
	}

	private static ArgumentBuilderLiteral<CommandSource> createDefaultOptionCommand(String name, boolean personal) {
		return ArgumentBuilderLiteral.<CommandSource>literal(name)
			.executes(context -> showDefaultStatus(context, personal))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("info")
				.executes(context -> showDefaultStatus(context, personal)))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("save")
				.requires(CommandSource::hasAdmin)
				.then(createDimensionArgument().executes(context -> saveDefaultWhitelist(context, personal))))
			.then(ArgumentBuilderLiteral.<CommandSource>literal("clear")
				.requires(CommandSource::hasAdmin)
				.executes(context -> clearDefaultWhitelist(context, personal)));
	}

	private static ArgumentBuilderRequired<CommandSource, Integer> createDimensionArgument() {
		return ArgumentBuilderRequired.<CommandSource, Integer>argument("dimension", DimensionArgument.dimension())
			.suggests(ChunkWhitelistCommandSuggestions::suggestDimensionIds);
	}

	private static int showUsage(CommandContext<CommandSource> context) {
		String dimension = ChunkWhitelistRealms.isInstalled()
			? "<dimensionId|realm:dimension>" : "<dimensionId>";
		String defaults = ChunkWhitelistRealms.isInstalled() ? "base|personal" : "base";
		context.getSource().sendMessage("Usage: /chunk this [info]");
		context.getSource().sendMessage("       /chunk this whitelist add|remove|info|enable|disable");
		context.getSource().sendMessage("       /chunk this whitelist settings");
		context.getSource().sendMessage("       /chunk this whitelist settings fillerBlock <block>");
		context.getSource().sendMessage("       /chunk this whitelist settings fillerBiome <biome>|fillerBiome reset");
		context.getSource().sendMessage("       /chunk this whitelist settings renderDistance <"
			+ ChunkWhitelistStorage.MIN_RENDER_DISTANCE + "-" + ChunkWhitelistStorage.MAX_RENDER_DISTANCE + ">");
		context.getSource().sendMessage("Usage: /chunk tp <chunkX> <chunkZ>");
		context.getSource().sendMessage("Usage: /chunk whitelist this  (same subcommands as a dimension)");
		context.getSource().sendMessage("Usage: /chunk whitelist " + dimension + " add|remove single <x> <z>");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " add|remove rect <x1> <z1> <x2> <z2>");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " add|remove radius [<x> <z>] <number>");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " enable|disable|info|list");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " settings");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " settings fillerBlock <block>");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " settings fillerBiome <biome>|fillerBiome reset");
		context.getSource().sendMessage("       /chunk whitelist " + dimension + " settings renderDistance <"
			+ ChunkWhitelistStorage.MIN_RENDER_DISTANCE + "-" + ChunkWhitelistStorage.MAX_RENDER_DISTANCE + ">");
		context.getSource().sendMessage("Usage: /chunk whitelist defaults " + defaults);
		context.getSource().sendMessage("       /chunk whitelist defaults " + defaults + " save <dimension>");
		context.getSource().sendMessage("       /chunk whitelist defaults " + defaults + " clear");
		context.getSource().sendMessage("Chunk coordinates take ~ for your chunk, or a chunk offset such as ~2 or ~-3.");
		if (context.getSource() instanceof ServerCommandSource source && source.player != null) {
			context.getSource().sendMessage("Your chunk: "
				+ ChunkCoordinateArgument.currentChunk(source.player, true) + " "
				+ ChunkCoordinateArgument.currentChunk(source.player, false)
				+ " in dimension " + ChunkWhitelistRealms.describeDimension(source.player.dimension) + " (that is ~ ~).");
		}
		return 1;
	}

	private static int showThisChunk(CommandContext<CommandSource> context) throws CommandSyntaxException {
		ServerCommandSource source = requirePlayerSource(context);
		PlayerServer player = source.player;
		int chunkX = ChunkCoordinateArgument.currentChunk(player, true);
		int chunkZ = ChunkCoordinateArgument.currentChunk(player, false);
		String dimension = ChunkWhitelistRealms.describeDimension(player.dimension);
		context.getSource().sendMessage("Your chunk: " + chunkX + " " + chunkZ + " in dimension " + dimension + ".");

		WorldServer world = source.server.dimensionWorlds.get(player.dimension);
		if (world == null) {
			context.getSource().sendMessage("This dimension is not loaded, so its chunk whitelist is not known.");
			return 1;
		}
		context.getSource().sendMessage("Chunk whitelist is "
			+ (ChunkWhitelistStorage.isWhitelistEnabled(world) ? "enabled" : "disabled") + "; this chunk is "
			+ (ChunkWhitelistStorage.isChunkWhitelisted(world, chunkX, chunkZ) ? "whitelisted" : "not whitelisted")
			+ ". Use /chunk this whitelist add or remove to change it.");
		context.getSource().sendMessage(describeEmptyChunkSettings(world));
		return 1;
	}

	private static int teleportToChunk(CommandContext<CommandSource> context) throws CommandSyntaxException {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source) || source.player == null) {
			commandSource.sendMessage("/chunk tp can only be used by an operator in-game.");
			return 0;
		}

		World sourceWorld = source.getWorld();
		if (!(sourceWorld instanceof WorldServer world)) {
			commandSource.sendMessage("Could not access the current server dimension.");
			return 0;
		}

		int chunkX = resolveChunk(context, "chunkX", true);
		int chunkZ = resolveChunk(context, "chunkZ", false);
		world.getChunkProvider().prepareChunk(chunkX, chunkZ);
		int blockX = chunkX * 16 + 8;
		int blockZ = chunkZ * 16 + 8;
		int y = world.findTopSolidNonLiquidBlock(blockX, blockZ);
		if (y < 1) {
			commandSource.sendMessage("No safe floor in chunk " + chunkX + " " + chunkZ + ".");
			return 0;
		}
		source.player.teleport(blockX + 0.5, y, blockZ + 0.5, source.player.yRot, source.player.xRot);
		commandSource.sendMessage("Teleported to chunk " + chunkX + " " + chunkZ + ".");
		return 1;
	}

	private static int listSubscribedWhitelistedChunks(CommandContext<CommandSource> context)
		throws CommandSyntaxException {
		return listSubscribedWhitelistedChunks(context, resolveDimension(context));
	}

	private static int listSubscribedWhitelistedChunks(CommandContext<CommandSource> context, int dimensionId) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source) || source.player == null) {
			commandSource.sendMessage("/chunk whitelist list can only be used by a player.");
			return 0;
		}

		PlayerServer player = source.player;
		if (player.dimension != dimensionId) {
			commandSource.sendMessage("You must be in dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " to list its subscribed chunks.");
			return 0;
		}
		WorldServer world = getLoadedDimension(source, dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		PlayerManager playerManager = player.mcServer.playerList.getPlayerManager(dimensionId);
		if (playerManager == null) {
			commandSource.sendMessage("Could not read the chunk subscriptions for this dimension.");
			return 0;
		}

		PlayerManagerAccessor managerAccessor = (PlayerManagerAccessor) playerManager;
		PlayerHash chunkWatchers = managerAccessor.chunkWhitelist$getPlayerInstances();
		int playerChunkX = ChunkCoordinateArgument.currentChunk(player, true);
		int playerChunkZ = ChunkCoordinateArgument.currentChunk(player, false);
		int viewRadius = managerAccessor.chunkWhitelist$getViewRadius();
		TreeSet<ChunkCoordinate> subscribedWhitelistedChunks = new TreeSet<>(
			Comparator.comparingInt((ChunkCoordinate chunk) -> chunk.x).thenComparingInt(chunk -> chunk.z));
		for (int chunkX = playerChunkX - viewRadius; chunkX <= playerChunkX + viewRadius; chunkX++) {
			for (int chunkZ = playerChunkZ - viewRadius; chunkZ <= playerChunkZ + viewRadius; chunkZ++) {
				long watcherKey = ChunkWhitelistChunkRefresher.getChunkWatcherKey(chunkX, chunkZ);
				Object chunkWatcher = chunkWatchers.getValueByKey(watcherKey);
				if (chunkWatcher != null
					&& ((PlayerInstanceAccessor) chunkWatcher).chunkWhitelist$getPlayers().contains(player)
					&& ChunkWhitelistStorage.isChunkWhitelisted(world, chunkX, chunkZ)) {
					subscribedWhitelistedChunks.add(new ChunkCoordinate(chunkX, chunkZ));
				}
			}
		}
		commandSource.sendMessage("Subscribed to " + subscribedWhitelistedChunks.size()
			+ " whitelisted chunks in dimension " + ChunkWhitelistRealms.describeDimension(player.dimension) + ":");

		List<String> coordinates = new ArrayList<>(subscribedWhitelistedChunks.size());
		for (ChunkCoordinate chunk : subscribedWhitelistedChunks) {
			coordinates.add(chunk.x + "," + chunk.z);
		}
		for (int start = 0; start < coordinates.size(); start += 16) {
			int end = Math.min(start + 16, coordinates.size());
			commandSource.sendMessage(String.join("  ", coordinates.subList(start, end)));
		}
		return 1;
	}

	private static int setWhitelistEnabled(CommandContext<CommandSource> context, boolean enabled)
		throws CommandSyntaxException {
		return setWhitelistEnabled(context, resolveDimension(context), enabled);
	}

	private static int setWhitelistEnabled(CommandContext<CommandSource> context, int dimensionId, boolean enabled) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The chunk whitelist can only be changed on the server.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		boolean changed;
		try {
			changed = ChunkWhitelistStorage.setWhitelistEnabled(world, enabled);
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save the chunk whitelist setting for dimension {}",
				ChunkWhitelistRealms.describeDimension(world.dimension.id), exception);
			commandSource.sendMessage("Could not save the chunk whitelist setting. Check the server log for details.");
			return 0;
		}

		if (changed) {
			ChunkWhitelistChunkRefresher.refreshLoadedChunksForWhitelistState(world, enabled);
		}
		commandSource.sendMessage("Chunk whitelist is " + (enabled ? "enabled" : "disabled")
			+ " in dimension " + ChunkWhitelistRealms.describeDimension(world.dimension.id) + (changed ? "." : " (no change)."));
		return 1;
	}

	private static int showWhitelistStatus(CommandContext<CommandSource> context)
		throws CommandSyntaxException {
		return showWhitelistStatus(context, resolveDimension(context));
	}

	private static int showWhitelistStatus(CommandContext<CommandSource> context, int dimensionId) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("Could not read the chunk whitelist info on this source.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		commandSource.sendMessage("Chunk whitelist is "
			+ (ChunkWhitelistStorage.isWhitelistEnabled(world) ? "enabled" : "disabled")
			+ " in dimension " + ChunkWhitelistRealms.describeDimension(world.dimension.id) + ".");
		commandSource.sendMessage(describeEmptyChunkSettings(world));
		return 1;
	}

	private static int showSettings(CommandContext<CommandSource> context) throws CommandSyntaxException {
		return showSettings(context, resolveDimension(context));
	}

	private static int showSettings(CommandContext<CommandSource> context, int dimensionId) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("Could not read the chunk whitelist settings on this source.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		commandSource.sendMessage("Settings for dimension "
			+ ChunkWhitelistRealms.describeDimension(world.dimension.id) + ":");
		commandSource.sendMessage("fillerBlock: "
			+ ChunkWhitelistBlocks.displayName(ChunkWhitelistStorage.getFillerBlockId(world)));
		commandSource.sendMessage("fillerBiome: "
			+ ChunkWhitelistBiomes.displayName(ChunkWhitelistStorage.getFillerBiomeKey(world)));
		commandSource.sendMessage("renderDistance: " + ChunkWhitelistStorage.getRenderDistance(world)
			+ " chunks");
		return 1;
	}

	private static int setFillerBlock(CommandContext<CommandSource> context, int dimensionId, int blockId) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The fake chunk settings can only be changed on the server.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		boolean changed;
		try {
			changed = ChunkWhitelistStorage.setFillerBlockId(world, blockId);
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save the filler block for dimension {}",
				ChunkWhitelistRealms.describeDimension(dimensionId), exception);
			commandSource.sendMessage("Could not save the fake chunk setting. Check the server log for details.");
			return 0;
		}
		if (changed) {
			ChunkWhitelistChunkRefresher.refreshFillerChunkSettings(world);
		}
		commandSource.sendMessage("fillerBlock in dimension " + ChunkWhitelistRealms.describeDimension(dimensionId)
			+ " is " + ChunkWhitelistBlocks.displayName(blockId) + (changed ? "." : " (no change)."));
		return 1;
	}

	private static int setRenderDistance(CommandContext<CommandSource> context, int dimensionId,
		int renderDistance) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The fake chunk settings can only be changed on the server.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		boolean changed;
		try {
			changed = ChunkWhitelistStorage.setRenderDistance(world, renderDistance);
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save the render distance for dimension {}",
				ChunkWhitelistRealms.describeDimension(dimensionId), exception);
			commandSource.sendMessage("Could not save the render distance. Check the server log for details.");
			return 0;
		}
		commandSource.sendMessage("renderDistance in dimension " + ChunkWhitelistRealms.describeDimension(dimensionId)
			+ " is " + renderDistance + " chunks" + (changed ? "." : " (no change)."));
		return 1;
	}

	private static int setFillerBiome(CommandContext<CommandSource> context, int dimensionId, Biome biome) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The fake chunk settings can only be changed on the server.");
			return 0;
		}
		WorldServer world = source.server.dimensionWorlds.get(dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		String fillerBiomeKey = biome == null ? null : ChunkWhitelistBiomes.keyOf(biome);
		boolean changed;
		try {
			changed = ChunkWhitelistStorage.setFillerBiomeKey(world, fillerBiomeKey);
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save the filler biome for dimension {}",
				ChunkWhitelistRealms.describeDimension(dimensionId), exception);
			commandSource.sendMessage("Could not save the fake chunk setting. Check the server log for details.");
			return 0;
		}
		if (changed) {
			ChunkWhitelistChunkRefresher.refreshFillerChunkSettings(world);
		}
		String biomeName = biome == null ? "default" : ChunkWhitelistBiomes.displayName(biome);
		commandSource.sendMessage("fillerBiome in dimension " + ChunkWhitelistRealms.describeDimension(dimensionId)
			+ " is " + biomeName + (changed ? "." : " (no change)."));
		return 1;
	}

	private static String describeEmptyChunkSettings(World world) {
		return "fillerBlock: " + ChunkWhitelistBlocks.displayName(ChunkWhitelistStorage.getFillerBlockId(world))
			+ ", fillerBiome: "
			+ ChunkWhitelistBiomes.displayName(ChunkWhitelistStorage.getFillerBiomeKey(world))
			+ ", renderDistance: " + ChunkWhitelistStorage.getRenderDistance(world) + " chunks.";
	}

	private static int changeCurrentChunk(CommandContext<CommandSource> context, WhitelistEditAction action)
		throws CommandSyntaxException {
		ServerCommandSource source = requirePlayerSource(context);
		int chunkX = ChunkCoordinateArgument.currentChunk(source.player, true);
		int chunkZ = ChunkCoordinateArgument.currentChunk(source.player, false);
		return updateChunks(context, source.player.dimension, List.of(new ChunkPos(chunkX, chunkZ)), action);
	}

	private static int changeSingleChunk(CommandContext<CommandSource> context, WhitelistEditAction action)
		throws CommandSyntaxException {
		int dimensionId = resolveDimension(context);
		requirePlayerInDimensionIfRelative(context, dimensionId, "x", "z");
		int chunkX = resolveChunk(context, "x", true);
		int chunkZ = resolveChunk(context, "z", false);
		return updateChunks(context, dimensionId, List.of(new ChunkPos(chunkX, chunkZ)), action);
	}

	private static int changeRectangle(CommandContext<CommandSource> context, WhitelistEditAction action)
		throws CommandSyntaxException {
		int dimensionId = resolveDimension(context);
		requirePlayerInDimensionIfRelative(context, dimensionId, "x1", "z1", "x2", "z2");
		int firstX = resolveChunk(context, "x1", true);
		int firstZ = resolveChunk(context, "z1", false);
		int secondX = resolveChunk(context, "x2", true);
		int secondZ = resolveChunk(context, "z2", false);
		long minX = Math.min(firstX, secondX);
		long maxX = Math.max(firstX, secondX);
		long minZ = Math.min(firstZ, secondZ);
		long maxZ = Math.max(firstZ, secondZ);
		long width = maxX - minX + 1;
		long depth = maxZ - minZ + 1;
		if (width > ChunkWhitelistStorage.MAX_CHUNK_UPDATES_PER_COMMAND
			|| depth > ChunkWhitelistStorage.MAX_CHUNK_UPDATES_PER_COMMAND
			|| width * depth > ChunkWhitelistStorage.MAX_CHUNK_UPDATES_PER_COMMAND) {
			context.getSource().sendMessage("A whitelist command cannot change more than "
				+ ChunkWhitelistStorage.MAX_CHUNK_UPDATES_PER_COMMAND + " chunks.");
			return 0;
		}

		List<ChunkPos> chunks = new ArrayList<>((int) (width * depth));
		for (long chunkX = minX; chunkX <= maxX; chunkX++) {
			for (long chunkZ = minZ; chunkZ <= maxZ; chunkZ++) {
				chunks.add(new ChunkPos((int) chunkX, (int) chunkZ));
			}
		}
		return updateChunks(context, dimensionId, chunks, action);
	}

	private static int changeRadiusAroundPlayer(CommandContext<CommandSource> context, WhitelistEditAction action)
		throws CommandSyntaxException {
		int dimensionId = resolveDimension(context);
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source) || source.player == null) {
			commandSource.sendMessage("A radius without coordinates can only be used by a player in the target dimension.");
			return 0;
		}
		if (source.player.dimension != dimensionId) {
			commandSource.sendMessage("You must be in dimension "
				+ ChunkWhitelistRealms.describeDimension(dimensionId) + " to use a radius edit.");
			return 0;
		}
		int centerX = ChunkCoordinateArgument.currentChunk(source.player, true);
		int centerZ = ChunkCoordinateArgument.currentChunk(source.player, false);
		return changeRadius(context, dimensionId, centerX, centerZ, action);
	}

	private static int changeRadiusAtChunk(CommandContext<CommandSource> context, WhitelistEditAction action)
		throws CommandSyntaxException {
		int dimensionId = resolveDimension(context);
		requirePlayerInDimensionIfRelative(context, dimensionId, "x", "z");
		int centerX = resolveChunk(context, "x", true);
		int centerZ = resolveChunk(context, "z", false);
		return changeRadius(context, dimensionId, centerX, centerZ, action);
	}

	private static int changeRadius(CommandContext<CommandSource> context, int dimensionId,
		int centerX, int centerZ, WhitelistEditAction action) {
		int radius = context.getArgument("radius", Integer.class);
		if (radius > MAX_RADIUS) {
			context.getSource().sendMessage("Radius cannot exceed " + MAX_RADIUS
				+ " chunks (maximum " + ChunkWhitelistStorage.MAX_CHUNK_UPDATES_PER_COMMAND
				+ " chunks per command).");
			return 0;
		}
		// Bias the boundary outward by a quarter chunk so the cardinal points
		// are slightly wider and the sides are less pointy.
		long radiusSquared = (long) radius * radius + radius / 2;
		List<ChunkPos> chunks = new ArrayList<>();
		for (int offsetX = -radius; offsetX <= radius; offsetX++) {
			for (int offsetZ = -radius; offsetZ <= radius; offsetZ++) {
				if ((long) offsetX * offsetX + (long) offsetZ * offsetZ <= radiusSquared) {
					chunks.add(new ChunkPos(centerX + offsetX, centerZ + offsetZ));
				}
			}
		}
		return updateChunks(context, dimensionId, chunks, action);
	}

	private static int updateChunks(
		CommandContext<CommandSource> context, int dimensionId, List<ChunkPos> chunks, WhitelistEditAction action) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The chunk whitelist can only be changed on the server.");
			return 0;
		}

		WorldServer world = getLoadedDimension(source, dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		List<ChunkPos> changedChunks;
		try {
			changedChunks = action == WhitelistEditAction.ADD
				? ChunkWhitelistStorage.addChunks(world, chunks)
				: ChunkWhitelistStorage.removeChunks(world, chunks);
		} catch (IllegalArgumentException exception) {
			commandSource.sendMessage(exception.getMessage());
			return 0;
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save the chunk whitelist for dimension {}",
				ChunkWhitelistRealms.describeDimension(world.dimension.id), exception);
			commandSource.sendMessage("Could not save the chunk whitelist. Check the server log for details.");
			return 0;
		}

		if (ChunkWhitelistStorage.isWhitelistEnabled(world)) {
			if (changedChunks.isEmpty()) {
				ChunkWhitelistChunkRefresher.refreshStaleWhitelistedChunks(world, chunks);
			} else {
				ChunkWhitelistChunkRefresher.refreshChangedChunks(world, changedChunks);
			}
		}
		if (changedChunks.isEmpty()) {
			commandSource.sendMessage("No chunks changed in dimension "
				+ ChunkWhitelistRealms.describeDimension(dimensionId) + " (already up to date).");
		} else {
			commandSource.sendMessage((action == WhitelistEditAction.ADD ? "Added " : "Removed ") + changedChunks.size()
				+ " chunks in dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + ".");
		}
		return 1;
	}

	private static int resolveChunk(CommandContext<CommandSource> context, String name, boolean xAxis)
		throws CommandSyntaxException {
		ChunkValue coordinate = context.getArgument(name, ChunkValue.class);
		if (!coordinate.relative()) {
			return coordinate.value();
		}
		ServerCommandSource source = requirePlayerSource(context);
		return ChunkCoordinateArgument.currentChunk(source.player, xAxis) + coordinate.value();
	}

	private static void requirePlayerInDimensionIfRelative(
		CommandContext<CommandSource> context, int dimensionId, String... names) throws CommandSyntaxException {
		for (String name : names) {
			if (!context.getArgument(name, ChunkValue.class).relative()) {
				continue;
			}
			CommandSource commandSource = context.getSource();
			if (!(commandSource instanceof ServerCommandSource source) || source.player == null) {
				throw ChunkCoordinateArgument.ERROR_NEEDS_PLAYER.create();
			}
			if (source.player.dimension != dimensionId) {
				throw new SimpleCommandExceptionType(new LiteralMessage(
					"Relative chunk coordinates (~) need you to be in dimension "
						+ ChunkWhitelistRealms.describeDimension(dimensionId) + ".")).create();
			}
			return;
		}
	}

	private static ServerCommandSource requirePlayerSource(CommandContext<CommandSource> context)
		throws CommandSyntaxException {
		if (context.getSource() instanceof ServerCommandSource source && source.player != null) {
			return source;
		}
		throw ERROR_NEEDS_PLAYER.create();
	}

	private static int resolveDimension(CommandContext<CommandSource> context) throws CommandSyntaxException {
		try {
			return context.getArgument("dimension", Integer.class);
		} catch (IllegalArgumentException exception) {
			return currentDimension(context);
		}
	}

	private static int currentDimension(CommandContext<CommandSource> context) throws CommandSyntaxException {
		return requirePlayerSource(context).player.dimension;
	}

	private static int showDefaultStatus(CommandContext<CommandSource> context, boolean personal) {
		CommandSource commandSource = context.getSource();
		Path file = ChunkWhitelistIO.defaultWhitelistFile(personal);
		commandSource.sendMessage((personal ? "Personal realm" : "Base") + " default whitelist: "
			+ describeDefaultFile(file));
		commandSource.sendMessage(personal
			? "It applies to personal realm dimensions that have no whitelist file."
			: "It applies to dimensions that have no whitelist file, except personal realm dimensions.");
		commandSource.sendMessage("Use /chunk whitelist defaults " + (personal ? "personal" : "base")
			+ " save <dimension> to copy a loaded whitelist here.");
		return 1;
	}

	private static String describeDefaultFile(Path file) {
		if (!Files.isRegularFile(file)) {
			return "not set (" + file + ")";
		}
		try {
			ChunkWhitelistData whitelist = ChunkWhitelistIO.readWhitelist(file);
			return (whitelist.enabled() ? "enabled" : "disabled") + ", " + whitelist.packedChunks().length
				+ " chunks, fillerBlock " + ChunkWhitelistBlocks.displayName(whitelist.fillerBlockId())
				+ ", fillerBiome " + ChunkWhitelistBiomes.displayName(whitelist.fillerBiomeKey())
				+ ", renderDistance " + whitelist.renderDistance() + " (" + file + ")";
		} catch (IOException | RuntimeException exception) {
			ChunkWhitelist.LOGGER.error("Unable to read default chunk whitelist {}", file, exception);
			return "unreadable (" + file + ")";
		}
	}

	private static int saveDefaultWhitelist(CommandContext<CommandSource> context, boolean personal) {
		CommandSource commandSource = context.getSource();
		if (!(commandSource instanceof ServerCommandSource source)) {
			commandSource.sendMessage("The default chunk whitelist can only be saved on the server.");
			return 0;
		}

		int dimensionId = context.getArgument("dimension", Integer.class);
		WorldServer world = getLoadedDimension(source, dimensionId);
		if (world == null) {
			commandSource.sendMessage("Dimension " + ChunkWhitelistRealms.describeDimension(dimensionId) + " is not loaded.");
			return 0;
		}

		Path file = ChunkWhitelistIO.defaultWhitelistFile(personal);
		try {
			ChunkWhitelistStorage.saveDefaultWhitelist(world, personal);
		} catch (IOException | UncheckedIOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to save default chunk whitelist {}", file, exception);
			commandSource.sendMessage("Could not save the default chunk whitelist. Check the server log for details.");
			return 0;
		}

		commandSource.sendMessage("Saved the whitelist of dimension " + ChunkWhitelistRealms.describeDimension(dimensionId)
			+ " as the " + (personal ? "personal realm" : "base") + " default at " + file
			+ ". Existing dimension whitelists are not changed.");
		return 1;
	}

	private static int clearDefaultWhitelist(CommandContext<CommandSource> context, boolean personal) {
		CommandSource commandSource = context.getSource();
		Path file = ChunkWhitelistIO.defaultWhitelistFile(personal);
		try {
			boolean deleted = Files.deleteIfExists(file);
			commandSource.sendMessage(deleted
				? "Cleared the " + (personal ? "personal realm" : "base") + " default chunk whitelist at " + file + "."
				: "No " + (personal ? "personal realm" : "base") + " default chunk whitelist exists at " + file + ".");
			return 1;
		} catch (IOException exception) {
			ChunkWhitelist.LOGGER.error("Unable to delete default chunk whitelist {}", file, exception);
			commandSource.sendMessage("Could not clear the default chunk whitelist. Check the server log for details.");
			return 0;
		}
	}

	private static WorldServer getLoadedDimension(ServerCommandSource source, int dimensionId) {
		return source.server.dimensionWorlds.get(dimensionId);
	}

	private enum WhitelistEditAction {
		ADD,
		REMOVE
	}
}
