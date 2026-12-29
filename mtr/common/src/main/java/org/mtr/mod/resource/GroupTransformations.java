package org.mtr.mod.resource;

import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.render.engine.MtrModelPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.render.StoredMatrixTransformations;

public final class GroupTransformations {

	private final ObjectArrayList<GroupTransformation> groupTransformationList = new ObjectArrayList<>();

	public GroupTransformations() {
	}

	public GroupTransformations(GroupTransformations groupTransformations, DoubleArrayList origin, DoubleArrayList rotation) {
		groupTransformationList.addAll(groupTransformations.groupTransformationList);
		groupTransformationList.add(new GroupTransformation(
				-Utilities.getElement(origin, 0, 0D).floatValue(),
				-Utilities.getElement(origin, 1, 0D).floatValue(),
				Utilities.getElement(origin, 2, 0D).floatValue(),
				(float) Math.toRadians(-Utilities.getElement(rotation, 0, 0D)),
				(float) Math.toRadians(-Utilities.getElement(rotation, 1, 0D)),
				(float) Math.toRadians(Utilities.getElement(rotation, 2, 0D))
		));
	}

	public MtrModelPart create(MtrModelPart rootModelPart, float modelYOffset) {
		MtrModelPart modelPart = rootModelPart;
		float combinedPivotX = 0;
		float combinedPivotY = 0;
		float combinedPivotZ = 0;
		float offset = modelYOffset * 16;
		for (final GroupTransformation groupTransformation : groupTransformationList) {
			modelPart.setPivot(groupTransformation.pivotX - combinedPivotX, groupTransformation.pivotY - combinedPivotY - offset, groupTransformation.pivotZ - combinedPivotZ);
			modelPart.setRotation(groupTransformation.rotateX, groupTransformation.rotateY, groupTransformation.rotateZ);
			combinedPivotX += groupTransformation.pivotX;
			combinedPivotY += groupTransformation.pivotY;
			combinedPivotZ += groupTransformation.pivotZ;
			modelPart = modelPart.addChild();
			offset = 0;
		}
		return modelPart;
	}

	public void create(StoredMatrixTransformations storedMatrixTransformations, float modelYOffset) {
		float combinedPivotX = 0;
		float combinedPivotY = 0;
		float combinedPivotZ = 0;
		float offset = modelYOffset * 16;
		for (final GroupTransformation groupTransformation : groupTransformationList) {
			float newCombinedPivotX = (groupTransformation.pivotX - combinedPivotX) / 16;
			float newCombinedPivotY = (groupTransformation.pivotY - combinedPivotY - offset) / 16;
			float newCombinedPivotZ = (groupTransformation.pivotZ - combinedPivotZ) / 16;
			storedMatrixTransformations.add(graphicsHolder -> {
				graphicsHolder.translate(newCombinedPivotX, newCombinedPivotY, newCombinedPivotZ);
				graphicsHolder.rotateZRadians(groupTransformation.rotateZ);
				graphicsHolder.rotateYRadians(groupTransformation.rotateY);
				graphicsHolder.rotateXRadians(groupTransformation.rotateX);
			});
			combinedPivotX += groupTransformation.pivotX;
			combinedPivotY += groupTransformation.pivotY;
			combinedPivotZ += groupTransformation.pivotZ;
			offset = 0;
		}
	}

	AABB getLodBounds(float x, float y, float z, float width, float height, float length, double inflate, float modelYOffset) {
		final Vec3[] translations = new Vec3[groupTransformationList.size()];
		double combinedX = 0;
		double combinedY = 0;
		double combinedZ = 0;
		for (int i = 0; i < translations.length; i++) {
			final GroupTransformation transform = groupTransformationList.get(i);
			translations[i] = new Vec3(transform.pivotX - combinedX, transform.pivotY - combinedY - (i == 0 ? modelYOffset * 16 : 0), transform.pivotZ - combinedZ);
			combinedX += transform.pivotX;
			combinedY += transform.pivotY;
			combinedZ += transform.pivotZ;
		}
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
		for (int corner = 0; corner < 8; corner++) {
			Vec3 point = new Vec3(x + ((corner & 1) == 0 ? -inflate : width + inflate),
					y + ((corner & 2) == 0 ? -inflate : height + inflate), z + ((corner & 4) == 0 ? -inflate : length + inflate));
			for (int i = translations.length - 1; i >= 0; i--) {
				final GroupTransformation transform = groupTransformationList.get(i);
				point = point.xRot(-transform.rotateX).yRot(transform.rotateY).zRot(-transform.rotateZ).add(translations[i]);
			}
			// Use the same axes and units as BlockbenchElement's part bounds.
			final double pointX = -point.x / 16;
			final double pointY = -point.y / 16;
			final double pointZ = -point.z / 16;
			minX = Math.min(minX, pointX);
			minY = Math.min(minY, pointY);
			minZ = Math.min(minZ, pointZ);
			maxX = Math.max(maxX, pointX);
			maxY = Math.max(maxY, pointY);
			maxZ = Math.max(maxZ, pointZ);
		}
		return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
	}

	private static class GroupTransformation {

		private final float pivotX;
		private final float pivotY;
		private final float pivotZ;
		private final float rotateX;
		private final float rotateY;
		private final float rotateZ;

		private GroupTransformation(float pivotX, float pivotY, float pivotZ, float rotateX, float rotateY, float rotateZ) {
			this.pivotX = pivotX;
			this.pivotY = pivotY;
			this.pivotZ = pivotZ;
			this.rotateX = rotateX;
			this.rotateY = rotateY;
			this.rotateZ = rotateZ;
		}
	}
}
