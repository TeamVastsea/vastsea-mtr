package org.mtr.mod.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/** Conservative device-space damage. Changes in clip/rotation scope count as changes to their descendants. */
final class UiDirtyRegion {
	private static final class Draw {
		final List<Object> command;
		final List<List<Object>> scope;
		final AffineTransform transform;

		Draw(List<Object> command, Deque<List<Object>> scope, AffineTransform transform) {
			this.command = command;
			this.scope = new ArrayList<>(scope);
			this.transform = new AffineTransform(transform);
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Draw && command.equals(((Draw) other).command) && scope.equals(((Draw) other).scope);
		}

		@Override
		public int hashCode() {
			return Objects.hash(command, scope);
		}

		Rectangle bounds(Graphics2D graphics) {
			final int x = (int) command.get(1), y = (int) command.get(2);
			final Rectangle2D local;
			switch ((String) command.get(0)) {
				case "Rect":
				case "Image":
					local = new Rectangle2D.Double(x, y, Math.max(0, (int) command.get(4)), Math.max(0, (int) command.get(5)));
					break;
				case "Polygon":
					final Polygon polygon = new Polygon();
					final List<?> coords = (List<?>) command.get(4);
					for (int i = 0; i < coords.size(); i += 2) polygon.addPoint((int) coords.get(i), (int) coords.get(i + 1));
					local = polygon.getBounds2D();
					break;
				case "String":
					final String text = (String) command.get(4);
					if (text.isEmpty()) return new Rectangle();
					graphics.setTransform(transform);
					graphics.setFont(UiPage.font(command));
					final FontMetrics metrics = graphics.getFontMetrics();
					final int width = metrics.stringWidth(text);
					final int offset = UiPage.textOffset(command, width);
					final int maxWidth = command.size() > 9 ? (int) command.get(9) : 0;
					final double scale = maxWidth > 0 && width > maxWidth ? (double) maxWidth / width : 1;
					// Include logical ascent/descent as well as shaped glyph overhang.
					final Rectangle2D visual = new TextLayout(text, graphics.getFont(), graphics.getFontRenderContext()).getBounds();
					final double left = Math.min(0, visual.getX()), right = Math.max(width, visual.getMaxX());
					final double top = Math.min(-metrics.getMaxAscent(), visual.getY()), bottom = Math.max(metrics.getMaxDescent(), visual.getMaxY());
					local = new Rectangle2D.Double(x + (left - offset) * scale, y + top, (right - left) * scale, bottom - top);
					break;
				default:
					throw new IllegalArgumentException("Unknown UI draw command " + command.get(0));
			}
			final Rectangle result = transform.createTransformedShape(local).getBounds();
			result.grow(3, 3); // Fractional transforms, antialiasing and font rasterization.
			return result;
		}
	}

	static Rectangle between(List<List<Object>> previous, List<List<Object>> next, int width, int height) {
		final Rectangle canvas = new Rectangle(0, 0, width, height);
		if (previous == null) return canvas;
		if (previous.equals(next)) return new Rectangle();
		final List<Draw> before = draws(previous), after = draws(next);
		int prefix = 0;
		while (prefix < before.size() && prefix < after.size() && before.get(prefix).equals(after.get(prefix))) prefix++;
		int oldEnd = before.size(), newEnd = after.size();
		while (oldEnd > prefix && newEnd > prefix && before.get(oldEnd - 1).equals(after.get(newEnd - 1))) {
			oldEnd--;
			newEnd--;
		}
		final Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try {
			UiPage.configureGraphics(graphics);
			// Match unchanged draw operations in order, including after conditional insertions.
			// Only unmatched operations can expose or overwrite pixels. Replaying the entire
			// display within the damage rectangle restores overlapping unchanged content.
			final Map<Draw, Deque<Integer>> positions = new HashMap<>();
			for (int i = prefix; i < newEnd; i++) positions.computeIfAbsent(after.get(i), key -> new ArrayDeque<>()).add(i);
			Rectangle result = null;
			int cursor = prefix;
			for (int i = prefix; i < oldEnd; i++) {
				final Draw old = before.get(i);
				final Deque<Integer> matches = positions.get(old);
				if (matches != null) while (!matches.isEmpty() && matches.peekFirst() < cursor) matches.removeFirst();
				if (matches == null || matches.isEmpty()) {
					result = union(result, old.bounds(graphics).intersection(canvas));
				} else {
					final int match = matches.removeFirst();
					while (cursor < match) result = union(result, after.get(cursor++).bounds(graphics).intersection(canvas));
					cursor++;
				}
				if (large(result, canvas)) return canvas;
			}
			while (cursor < newEnd) {
				result = union(result, after.get(cursor++).bounds(graphics).intersection(canvas));
				if (large(result, canvas)) return canvas;
			}
			return result == null ? new Rectangle() : result;
		} catch (RuntimeException ignored) {
			// An uncertain bound must never leave stale pixels on the display.
			return canvas;
		} finally {
			graphics.dispose();
		}
	}

	private static boolean large(Rectangle damage, Rectangle canvas) {
		return damage != null && (long) damage.width * damage.height * 4 >= (long) canvas.width * canvas.height * 3;
	}

	private static Rectangle union(Rectangle accumulator, Rectangle next) {
		if (next.isEmpty()) return accumulator;
		return accumulator == null ? next : accumulator.union(next);
	}

	private static List<Draw> draws(List<List<Object>> commands) {
		final List<Draw> result = new ArrayList<>();
		final Deque<List<Object>> scopes = new ArrayDeque<>();
		final Deque<AffineTransform> transforms = new ArrayDeque<>();
		AffineTransform transform = new AffineTransform();
		for (List<Object> command : commands) {
			switch ((String) command.get(0)) {
				case "Hit":
					break;
				case "Rotate":
				case "Clip":
					scopes.push(command);
					transforms.push(new AffineTransform(transform));
					if ("Rotate".equals(command.get(0))) transform.rotate(Math.toRadians((double) command.get(3)), (int) command.get(1), (int) command.get(2));
					break;
				case "EndClip":
					scopes.pop();
					transform = transforms.pop();
					break;
				default:
					result.add(new Draw(command, scopes, transform));
			}
		}
		return result;
	}

	private UiDirtyRegion() {}
}
