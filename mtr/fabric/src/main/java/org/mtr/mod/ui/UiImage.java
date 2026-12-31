package org.mtr.mod.ui;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;

/** Image crops and nine-slices use logical atlas coordinates, including higher-resolution resource packs. */
final class UiImage {
	static void append(List<List<Object>> commands, BufferedImage image, int x, int y, int width, int height,
					   int[] area, int[] atlas, int[] slice) {
		if (area.length != 4 || atlas.length != 2 || slice.length != 2 || atlas[0] <= 0 || atlas[1] <= 0 ||
				area[0] < 0 || area[1] < 0 || area[2] <= 0 || area[3] <= 0 ||
				(long) area[0] + area[2] > atlas[0] || (long) area[1] + area[3] > atlas[1]) {
			throw new IllegalArgumentException("Invalid image source area");
		}
		final int border = slice[0], middleHeight = slice[1];
		if (border < 0 || middleHeight < 0 || 2L * border > area[2] || 2L * border > area[3] || (long) border + middleHeight > area[3]) {
			throw new IllegalArgumentException("Invalid image slice");
		}
		if (border == 0) {
			crop(commands, image, x, y, width, height, area[0], area[1], area[2], area[3], atlas);
			return;
		}

		final int b = Math.min(border, Math.min(width / 2, height / 2));
		final int[] xs = {x, x + b, x + width - b, x + width};
		final int[] ys = {y, y + b, y + height - b, y + height};
		final int[] us = {area[0], area[0] + border, area[0] + area[2] - border};
		final int[] vs = {area[1], area[1] + border, area[1] + area[3] - border};
		for (int column = 0; column < 3; column++) {
			for (int row = 0; row < 3; row++) {
				final int w = column == 1 ? area[2] - border * 2 : border;
				final int h = row == 1 ? middleHeight : border;
				crop(commands, image, xs[column], ys[row], xs[column + 1] - xs[column], ys[row + 1] - ys[row], us[column], vs[row], w, h, atlas);
			}
		}
	}

	private static void crop(List<List<Object>> commands, BufferedImage image, int x, int y, int width, int height,
							 int u, int v, int sourceWidth, int sourceHeight, int[] atlas) {
		if (width <= 0 || height <= 0 || sourceWidth <= 0 || sourceHeight <= 0) return;
		final double sx = (double) image.getWidth() / atlas[0], sy = (double) image.getHeight() / atlas[1];
		commands.add(Arrays.asList("Image", x, y, image, width, height,
				(int) Math.round(u * sx), (int) Math.round(v * sy),
				(int) Math.round((u + sourceWidth) * sx), (int) Math.round((v + sourceHeight) * sy)));
	}

	private UiImage() {}
}
