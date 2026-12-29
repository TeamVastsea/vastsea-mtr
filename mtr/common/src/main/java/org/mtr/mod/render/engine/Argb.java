package org.mtr.mod.render.engine;

final class Argb {
	private Argb() {}

	static void unpack(int color, Channels channels) {
		channels.accept(color >>> 24, (color >>> 16) & 255, (color >>> 8) & 255, color & 255);
	}

	@FunctionalInterface
	interface Channels {
		void accept(int alpha, int red, int green, int blue);
	}
}
