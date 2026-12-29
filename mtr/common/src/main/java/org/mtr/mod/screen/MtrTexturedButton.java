package org.mtr.mod.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.GuiBatch;

public class MtrTexturedButton extends MtrButton {
	private final ResourceLocation normalTexture;
	private final ResourceLocation highlightedTexture;
	private final ResourceLocation disabledTexture;

	public MtrTexturedButton(int x, int y, int width, int height, ResourceLocation normal, ResourceLocation highlighted, ResourceLocation disabled, OnPress onPress) {
		this(x, y, width, height, normal, highlighted, disabled, onPress, Component.empty());
	}

	public MtrTexturedButton(int x, int y, int width, int height, ResourceLocation normal, ResourceLocation highlighted, ResourceLocation disabled, OnPress onPress, String message) {
		this(x, y, width, height, normal, highlighted, disabled, onPress, Component.literal(message));
	}

	public MtrTexturedButton(int x, int y, int width, int height, ResourceLocation normal, ResourceLocation highlighted, ResourceLocation disabled, OnPress onPress, Component message) {
		super(x, y, width, height, message, onPress);
		normalTexture = normal;
		highlightedTexture = highlighted;
		disabledTexture = disabled;
	}

	@Override
	public void render(GraphicsContext graphics, int mouseX, int mouseY, float delta) {
		final GuiBatch batch = new GuiBatch(graphics);
		batch.beginDrawingTexture(active ? isHovered() ? highlightedTexture : normalTexture : disabledTexture);
		batch.drawTexture(getX(), getY(), getX() + width, getY() + height, 0, 0, 1, 1);
		batch.finishDrawingTexture();
	}
}
