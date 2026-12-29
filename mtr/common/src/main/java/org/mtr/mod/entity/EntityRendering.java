package org.mtr.mod.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.EntityTypes;
import org.mtr.mod.Init;

public class EntityRendering extends Entity {

	public EntityRendering(EntityType<?> type, Level level) {
		super(type, level);
	}

	public EntityRendering(Level level) {
		this(EntityTypes.RENDERING.get(), level);
	}

	@Override
	protected void defineSynchedData() {
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	public void tick() {
		if (level().isClientSide) {
			update(true);
		} else {
			kill();
			Init.LOGGER.warn("Killed rendering entity at {}, {}, {} as it should not exist on the server!", getX(), getY(), getZ());
		}
	}

	public void update() {
		update(false);
	}

	private void update(boolean skipDistanceCheck) {
		final Minecraft minecraft = Minecraft.getInstance();
		final Vec3 position = minecraft.gameRenderer.getMainCamera().getPosition();
		if (skipDistanceCheck || position.distanceToSqr(position()) > 1 || minecraft.isPaused()) {
			setPos(position.x, position.y, position.z);
		}
	}
}
