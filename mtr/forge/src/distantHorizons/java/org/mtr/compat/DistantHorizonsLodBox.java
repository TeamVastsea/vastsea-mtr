package org.mtr.compat;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.Box;

import java.awt.Color;

/** Oriented on the native OpenGL path, with an enclosing box for DH's generic renderer. */
final class DistantHorizonsLodBox extends DhApiRenderableBox {

	final double yaw;
	final double pitch;
	final int[] faceColors;

	DistantHorizonsLodBox(Vector center, double halfWidth, double halfHeight, double halfLength, double yaw, double pitch, Color color, EDhApiBlockMaterial material) {
		this(center, halfWidth, halfHeight, halfLength, yaw, pitch, color, material, new int[]{color.getRGB() & 0xFFFFFF, color.getRGB() & 0xFFFFFF, color.getRGB() & 0xFFFFFF, color.getRGB() & 0xFFFFFF, color.getRGB() & 0xFFFFFF, color.getRGB() & 0xFFFFFF});
	}

	private DistantHorizonsLodBox(Vector center, double halfWidth, double halfHeight, double halfLength, double yaw, double pitch, Color color, EDhApiBlockMaterial material, int[] faceColors) {
		super(new DhApiVec3d(center.x - halfWidth, center.y - halfHeight, center.z - halfLength),
				new DhApiVec3d(center.x + halfWidth, center.y + halfHeight, center.z + halfLength), color, material);
		this.yaw = yaw;
		this.pitch = pitch;
		this.faceColors = faceColors;
	}

	static DistantHorizonsLodBox fromModel(Box part, double yaw, double pitch, int[] colors, int averageColor) {
		final Vector center = new Vector((part.getMinXMapped() + part.getMaxXMapped()) / 2,
				(part.getMinYMapped() + part.getMaxYMapped()) / 2, (part.getMinZMapped() + part.getMaxZMapped()) / 2)
				.rotateX(pitch).rotateY(yaw);
		final int fallback = averageColor < 0 ? 0x999999 : averageColor;
		final int[] faceColors = colors.clone();
		for (int i = 0; i < faceColors.length; i++) {
			if (faceColors[i] < 0) faceColors[i] = fallback;
		}
		return new DistantHorizonsLodBox(center, Math.max(0.015, (part.getMaxXMapped() - part.getMinXMapped()) / 2),
				Math.max(0.015, (part.getMaxYMapped() - part.getMinYMapped()) / 2),
				Math.max(0.015, (part.getMaxZMapped() - part.getMinZMapped()) / 2), yaw, pitch, new Color(fallback), EDhApiBlockMaterial.METAL, faceColors);
	}

	DhApiRenderableBox enclosingBox() {
		final double cosPitch = Math.abs(Math.cos(pitch));
		final double sinPitch = Math.abs(Math.sin(pitch));
		final double cosYaw = Math.abs(Math.cos(yaw));
		final double sinYaw = Math.abs(Math.sin(yaw));
		final double halfWidth = (maxPos.x - minPos.x) / 2;
		final double halfHeight = (maxPos.y - minPos.y) / 2;
		final double halfLength = (maxPos.z - minPos.z) / 2;
		final double z = halfLength * cosPitch + halfHeight * sinPitch;
		final double dx = halfWidth * cosYaw + z * sinYaw;
		final double dy = halfHeight * cosPitch + halfLength * sinPitch;
		final double dz = halfWidth * sinYaw + z * cosYaw;
		final double x = (maxPos.x + minPos.x) / 2;
		final double y = (maxPos.y + minPos.y) / 2;
		final double centerZ = (maxPos.z + minPos.z) / 2;
		final DhApiRenderableBox bounds = new DhApiRenderableBox(new DhApiVec3d(x - dx, y - dy, centerZ - dz),
				new DhApiVec3d(x + dx, y + dy, centerZ + dz), color, EDhApiBlockMaterial.UNKNOWN);
		bounds.material = material;
		return bounds;
	}
}
