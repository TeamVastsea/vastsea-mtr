package org.mtr.mod.ui;

import org.mtr.mapping.mapper.GraphicsHolder;

import java.awt.Color;
import java.util.List;

/** A screen host can draw text overlays with Minecraft's actual font and GUI text metrics. */
final class UiNativeText {
	static boolean isNative(List<Object> command) {
		return "String".equals(command.get(0)) && command.size() > 10 && Boolean.TRUE.equals(command.get(10));
	}

	static void draw(GraphicsHolder graphics, List<List<Object>> commands, float originX, float originY, float scale) {
		graphics.push();
		try {
			graphics.translate(originX, originY, 0);
			graphics.scale(scale, scale, 1);
			for (List<Object> command : commands) {
				if (!isNative(command)) continue;
				final String text = (String) command.get(4);
				if (text.isEmpty()) continue;
				final float textScale = "".equals(command.get(5)) ? 16F / 9 : Math.max(1, Float.parseFloat(command.get(5).toString())) / 9;
				final int textWidth = GraphicsHolder.getTextWidth(text);
				final int maxWidth = (int) command.get(9);
				final float horizontalScale = maxWidth > 0 && textWidth * textScale > maxWidth ? maxWidth / (float) textWidth : textScale;
				final float left = (int) command.get(1) - UiPage.textOffset(command, textWidth) * horizontalScale;
				final float top = (int) command.get(2) - 8 * textScale;
				final String color = command.get(3).toString();
				final int rgb = ("white".equals(color) || color.isEmpty() ? Color.WHITE : "black".equals(color) ? Color.BLACK : Color.decode(color)).getRGB();
				graphics.push();
				try {
					graphics.translate(left, top, 0);
					graphics.scale(horizontalScale, textScale, 1);
					graphics.drawText(text, 0, 0, rgb, Boolean.TRUE.equals(command.get(11)), GraphicsHolder.getDefaultLight());
				} finally {
					graphics.pop();
				}
			}
		} finally {
			graphics.pop();
		}
	}

	private UiNativeText() {}
}
