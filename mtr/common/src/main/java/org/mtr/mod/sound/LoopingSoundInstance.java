package org.mtr.mod.sound;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.util.RandomSource;
import org.mtr.mod.Init;

public class LoopingSoundInstance extends AbstractSoundInstance implements TickableSoundInstance {

	private static final int MAX_DISTANCE = 32;

	public LoopingSoundInstance(String soundId) {
		super(SoundEvent.createVariableRangeEvent(new ResourceLocation(Init.MOD_ID, soundId)), SoundSource.BLOCKS, RandomSource.create());
		looping = true;
	}

	public boolean isDone() {
		return false;
	}

	@Override
	public boolean isStopped() {
		return isDone();
	}

	@Override
	public void tick() {
	}

	public void setPos(BlockPos blockPos, boolean isRemoved) {
		if (isRemoved) {
			if (x == blockPos.getX() && y == blockPos.getY() && z == blockPos.getZ()) {
				x = 0;
				y = Integer.MAX_VALUE;
				z = 0;
			}
		} else {
			final LocalPlayer clientPlayerEntity = Minecraft.getInstance().player;
			if (clientPlayerEntity == null) {
				return;
			}

			final BlockPos playerPos = clientPlayerEntity.blockPosition();
			final int distance = playerPos.distManhattan(blockPos);

			if (distance <= MAX_DISTANCE) {
				final int currentDistance = playerPos.distManhattan(new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z)));

				if (distance < currentDistance) {
					x = blockPos.getX();
					y = blockPos.getY();
					z = blockPos.getZ();
				}

				final SoundManager soundManager = Minecraft.getInstance().getSoundManager();
				if (!soundManager.isActive(this)) {
					soundManager.play(this);
				}
			}
		}
	}
}
