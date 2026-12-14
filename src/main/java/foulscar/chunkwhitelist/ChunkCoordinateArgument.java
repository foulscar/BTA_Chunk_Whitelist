package foulscar.chunkwhitelist;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.server.entity.player.PlayerServer;

import java.util.Collection;
import java.util.List;

final class ChunkCoordinateArgument implements ArgumentType<ChunkCoordinateArgument.ChunkValue> {
	static final SimpleCommandExceptionType ERROR_NEEDS_PLAYER = new SimpleCommandExceptionType(
		new LiteralMessage("Relative chunk coordinates (~) need a player in game."));

	record ChunkValue(int value, boolean relative) {
	}

	static ChunkCoordinateArgument chunkCoordinate() {
		return new ChunkCoordinateArgument();
	}

	static int currentChunk(PlayerServer player, boolean xAxis) {
		return (int) Math.floor((xAxis ? player.x : player.z) / 16.0);
	}

	@Override
	public ChunkValue parse(StringReader reader) throws CommandSyntaxException {
		if (!reader.canRead()) {
			throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerExpectedInt().createWithContext(reader);
		}
		if (reader.peek() != '~') {
			return new ChunkValue(reader.readInt(), false);
		}
		reader.skip();
		int offset = reader.canRead() && reader.peek() != ' ' ? reader.readInt() : 0;
		return new ChunkValue(offset, true);
	}

	@Override
	public Collection<String> getExamples() {
		return List.of("0", "12", "~", "~2", "~-3");
	}
}
