package foulscar.chunkwhitelist;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The only class that refers to Realms! Core. It is reached through reflection so Chunk Whitelist builds and runs
 * without Realms! Core. Callers must check {@link #isInstalled()} first, except {@link #describeDimension(int)},
 * which is safe to call either way.
 */
final class ChunkWhitelistRealms {
	private static final String MOD_ID = "realmscore";
	private static final String REALMS_CLASS = "realms.core.Realms";

	private ChunkWhitelistRealms() {
	}

	static boolean isInstalled() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	static boolean isRealmDimension(int runtimeDimensionId) {
		try {
			return (Boolean) realmsMethod("isRealmDimension", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	static boolean isPersonalDimension(int runtimeDimensionId) {
		try {
			return (Boolean) realmsMethod("isPersonalDimension", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	/** The folder for a realm dimension's whitelist: its saved data folder, or its temporary folder if it is not saved. */
	@SuppressWarnings("unchecked")
	static Optional<Path> dimensionDirectory(int runtimeDimensionId) {
		try {
			return (Optional<Path>) realmsMethod("getDimensionStorageDirectory", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	/** The folder of the template dimension a realm dimension was created from, if it has one. */
	@SuppressWarnings("unchecked")
	static Optional<Path> templateDirectory(int runtimeDimensionId) {
		try {
			return (Optional<Path>) realmsMethod("getDimensionSourceDirectory", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	/**
	 * The {@code realm:dimension} name of a dimension when Realms! Core is installed, otherwise its numeric ID. Used in
	 * messages and logs so people see the same name that commands accept.
	 */
	static String describeDimension(int runtimeDimensionId) {
		return dimensionName(runtimeDimensionId).orElse(Integer.toString(runtimeDimensionId));
	}

	/** The {@code realm:dimension} name of a loaded dimension, or empty when Realms! Core is absent or does not know it. */
	static Optional<String> dimensionName(int runtimeDimensionId) {
		if (!isInstalled()) {
			return Optional.empty();
		}
		try {
			return Optional.ofNullable((String) realmsMethod("getDimensionName", int.class)
				.invoke(null, runtimeDimensionId));
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	/** The runtime ID of a {@code realm:dimension} name, or -1 if there is no such loaded dimension. */
	static int dimensionIdOf(String name) {
		try {
			return (int) realmsMethod("getRuntimeDimensionId", String.class)
				.invoke(null, name);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	private static Method realmsMethod(String name, Class<?> parameterType) throws ReflectiveOperationException {
		return Class.forName(REALMS_CLASS).getMethod(name, parameterType);
	}
}
