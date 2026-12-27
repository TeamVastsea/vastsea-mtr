package org.mtr.mod.render;

import java.nio.file.Path;

/** Standalone JNI smoke test for the platform release build, without Minecraft or LWJGL. */
public final class MeshOptimizer {
	private static native int[] simplifyNative(float[] vertices, int[] indices, int target, float error, boolean prune);

	public static void main(String[] args) {
		System.load(Path.of(args[0]).toAbsolutePath().toString());
		final int side = 16;
		final float[] vertices = new float[(side + 1) * (side + 1) * 8];
		final int[] indices = new int[side * side * 6];
		for (int y = 0; y <= side; y++) {
			for (int x = 0; x <= side; x++) {
				final int offset = (y * (side + 1) + x) * 8;
				vertices[offset] = x;
				vertices[offset + 1] = y;
				vertices[offset + 5] = 1;
				vertices[offset + 6] = (float) x / side;
				vertices[offset + 7] = (float) y / side;
			}
		}
		int offset = 0;
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				final int a = y * (side + 1) + x;
				final int b = a + side + 1;
				indices[offset++] = a;
				indices[offset++] = a + 1;
				indices[offset++] = b;
				indices[offset++] = a + 1;
				indices[offset++] = b + 1;
				indices[offset++] = b;
			}
		}
		final int[] result = simplifyNative(vertices, indices, indices.length / 2, 0.01F, false);
		if (result == null || result.length == 0 || result.length >= indices.length || result.length % 3 != 0) {
			throw new AssertionError("Native meshoptimizer failed to simplify the test grid");
		}
		for (final int index : result) {
			if (index < 0 || index >= vertices.length / 8) throw new AssertionError("Invalid vertex index");
		}
		System.out.printf("Native meshoptimizer: %d -> %d triangles on %s%n", indices.length / 3, result.length / 3, System.getProperty("os.arch"));
	}
}
