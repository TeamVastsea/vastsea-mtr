package org.mtr.mod.render;

import org.mtr.mod.Init;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Dedicated meshoptimizer JNI bridge; does not load or replace any LWJGL library. */
public final class MeshOptimizer {
	private static final boolean AVAILABLE = load();

	public static boolean isAvailable() {
		return AVAILABLE;
	}

	public static int[] simplify(float[] vertices, int[] indices, int target, float error, boolean prune) {
		if (!AVAILABLE || target >= indices.length) {
			return indices;
		}
		final int[] result = simplifyNative(vertices, indices, Math.max(3, target / 3 * 3), error, prune);
		return result == null || result.length == 0 ? indices : result;
	}

	private static native int[] simplifyNative(float[] vertices, int[] indices, int target, float error, boolean prune);

	private static boolean load() {
		final String osName = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		final String os = osName.contains("mac") ? "macos" : osName.contains("win") ? "windows" : "linux";
		final String archName = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
		final String arch = archName.equals("aarch64") || archName.equals("arm64") ? "arm64" : "x86_64";
		final String fileName = System.mapLibraryName("vastsea_meshoptimizer");
		final String resource = "/natives/meshoptimizer/" + os + "-" + arch + "/" + fileName;
		try (final InputStream input = MeshOptimizer.class.getResourceAsStream(resource)) {
			if (input == null) {
				Init.LOGGER.info("Meshoptimizer native library not bundled for {}-{}; using color-box LOD", os, arch);
				return false;
			}
			final Path directory = Files.createTempDirectory("mtr-meshoptimizer-");
			final Path file = directory.resolve(fileName);
			Files.copy(input, file);
			directory.toFile().deleteOnExit();
			file.toFile().deleteOnExit();
			System.load(file.toAbsolutePath().toString());
			Init.LOGGER.info("MTR meshoptimizer 1.3 loaded for {}-{}", os, arch);
			return true;
		} catch (IOException | LinkageError error) {
			Init.LOGGER.warn("Could not initialize MTR meshoptimizer", error);
			return false;
		}
	}

	private MeshOptimizer() {
	}
}
