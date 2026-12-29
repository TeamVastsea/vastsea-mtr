package org.mtr.mod.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.sounds.SoundManager;

public class WidgetSilentImageButton extends MtrTexturedButton {

	private final boolean playSound;

	public WidgetSilentImageButton(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, Button.OnPress onPress, boolean playSound) {
		super(x, y, width, height, normalTexture, highlightedTexture, normalTexture, onPress);
		this.playSound = playSound;
	}

	@Override
	public void playDownSound(SoundManager soundManager) {
		if (playSound) {
			super.playDownSound(soundManager);
		}
	}
}
