package foulscar.chunkwhitelist;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;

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

	@SuppressWarnings("unchecked")
	static Optional<Path> dimensionDirectory(int runtimeDimensionId) {
		try {
			return (Optional<Path>) realmsMethod("getDimensionStorageDirectory", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	@SuppressWarnings("unchecked")
	static Optional<Path> templateDirectory(int runtimeDimensionId) {
		try {
			return (Optional<Path>) realmsMethod("getDimensionSourceDirectory", int.class)
				.invoke(null, runtimeDimensionId);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Realms! Core API is unavailable", exception);
		}
	}

	static String describeDimension(int runtimeDimensionId) {
		return dimensionName(runtimeDimensionId).orElse(Integer.toString(runtimeDimensionId));
	}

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
