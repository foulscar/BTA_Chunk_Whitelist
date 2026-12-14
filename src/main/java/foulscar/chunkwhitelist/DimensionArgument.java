package foulscar.chunkwhitelist;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.ArgumentTypeInteger;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

final class DimensionArgument implements ArgumentType<Integer> {
	private static final ArgumentType<Integer> NUMBER = ArgumentTypeInteger.integer();

	static DimensionArgument dimension() {
		return new DimensionArgument();
	}

	@Override
	public Integer parse(StringReader reader) throws CommandSyntaxException {
		if (!reader.canRead()) {
			return NUMBER.parse(reader);
		}
		char first = reader.peek();
		if (first == '-' || Character.isDigit(first)) {
			return NUMBER.parse(reader);
		}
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
				+ ". Use a dimension ID or a realm:dimension name, such as DEFAULT:overworld.")).create();
		}
		return runtimeDimensionId;
	}
}
