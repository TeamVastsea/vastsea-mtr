package org.mtr.mod.client;

import org.mtr.core.tool.Utilities;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.RenderVehicleHelper;

public class GangwayMovementPositions {

	private double xMin;
	private double xMax;
	private double xMinClamped;
	private double xMaxClamped;
	private double y;
	private double z;
	private final PositionAndRotation positionAndRotation;
	private final boolean getMax;

	public GangwayMovementPositions(PositionAndRotation positionAndRotation, boolean getMax) {
		this.positionAndRotation = positionAndRotation;
		this.getMax = getMax;
	}

	public void check(AABB box) {
		if (getMax) {
			if (box.maxZ > z) {
				xMin = box.minX;
				xMinClamped = xMin + RenderVehicleHelper.HALF_PLAYER_WIDTH;
				xMax = box.maxX;
				xMaxClamped = xMax - RenderVehicleHelper.HALF_PLAYER_WIDTH;
				y = box.maxY;
				z = box.maxZ;
			}
		} else {
			if (box.minZ < z) {
				xMin = box.minX;
				xMinClamped = xMin + RenderVehicleHelper.HALF_PLAYER_WIDTH;
				xMax = box.maxX;
				xMaxClamped = xMax - RenderVehicleHelper.HALF_PLAYER_WIDTH;
				y = box.maxY;
				z = box.minZ;
			}
		}
	}

	public AABB getBox() {
		return new AABB(xMin, y, z, xMax, y, z + (getMax ? 1 : -1) * RenderVehicleHelper.HALF_PLAYER_WIDTH);
	}

	public double getPercentageX(double x) {
		return (Utilities.clamp(x, xMinClamped, xMaxClamped) - xMinClamped) / (xMaxClamped - xMinClamped);
	}

	public double getPercentageZ(double z) {
		if (getMax) {
			return Utilities.clamp(z - this.z, 0, 1);
		} else {
			return Utilities.clamp(z - this.z, -1, 0) + 1;
		}
	}

	public double getX(double percentageX) {
		return (xMaxClamped - xMinClamped) * percentageX + xMinClamped;
	}

	public double getZ() {
		return z;
	}

	public Vec3 getMinWorldPosition() {
		return positionAndRotation.transformForwards(new Vec3(xMinClamped, y, z), Vec3::xRot, Vec3::yRot, Vec3::add);
	}

	public Vec3 getMaxWorldPosition() {
		return positionAndRotation.transformForwards(new Vec3(xMaxClamped, y, z), Vec3::xRot, Vec3::yRot, Vec3::add);
	}
}
