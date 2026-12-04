package foulscar.chunkwhitelist;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.ArgumentTypeInteger;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

/**
 * A dimension argument that parses to the runtime dimension ID. Without Realms! Core it is the numeric ID, as before.
 * With Realms! Core it is a {@code realm:dimension} name, so numeric IDs, which can be reused between runs, are rejected.
 */
final class DimensionArgument implements ArgumentType<Integer> {
	private static final ArgumentType<Integer> NUMBER = ArgumentTypeInteger.integer();

	static DimensionArgument dimension() {
		return new DimensionArgument();
	}

	@Override
	public Integer parse(StringReader reader) throws CommandSyntaxException {
		if (!ChunkWhitelistRealms.isInstalled()) {
			return NUMBER.parse(reader);
		}
		int start = reader.getCursor();
		while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
			reader.skip();
		}
		String name = reader.getString().substring(start, reader.getCursor());
		int runtimeDimensionId = ChunkWhitelistRealms.dimensionIdOf(name);
		if (runtimeDimensionId < 0) {
			throw new SimpleCommandExceptionType(new LiteralMessage("Unknown or unloaded dimension " + name
				+ ". Use a realm:dimension name, such as DEFAULT:overworld.")).create();
		}
		return runtimeDimensionId;
	}
}
