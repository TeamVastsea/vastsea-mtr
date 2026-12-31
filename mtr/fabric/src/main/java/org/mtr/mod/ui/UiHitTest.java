package org.mtr.mod.ui;

import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Hit regions follow the same transform and clip stack as the UI rasterizer. */
final class UiHitTest {
	static String action(List<List<Object>> commands, double x, double y, int width, int height) {
		final Deque<AffineTransform> transforms = new ArrayDeque<>();
		final Deque<Area> clips = new ArrayDeque<>();
		AffineTransform transform = new AffineTransform();
		Area clip = new Area(new Rectangle2D.Double(0, 0, width, height));
		String result = null;
		for (List<Object> command : commands) {
			switch ((String) command.get(0)) {
				case "Rotate":
					transforms.push(new AffineTransform(transform));
					clips.push(new Area(clip));
					transform.rotate(Math.toRadians((double) command.get(3)), (int) command.get(1), (int) command.get(2));
					break;
				case "Clip":
					transforms.push(new AffineTransform(transform));
					clips.push(new Area(clip));
					clip.intersect(new Area(transform.createTransformedShape(new Rectangle2D.Double((int) command.get(1), (int) command.get(2), (int) command.get(3), (int) command.get(4)))));
					break;
				case "EndClip":
					transform = transforms.pop();
					clip = clips.pop();
					break;
				case "Hit":
					if (clip.contains(x, y) && transform.createTransformedShape(new Rectangle2D.Double((int) command.get(1), (int) command.get(2), (int) command.get(4), (int) command.get(5))).contains(x, y)) {
						result = (String) command.get(3);
					}
					break;
				default:
					break;
			}
		}
		return result;
	}

	private UiHitTest() {}
}
