package org.mtr.mod.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.mtr.mod.render.engine.GraphicsContext;

public class MtrButton extends Button {
	public MtrButton(int x, int y, int width, int height, OnPress onPress) {
		this(x, y, width, height, Component.empty(), onPress);
	}

	public MtrButton(int x, int y, int width, int height, String message, OnPress onPress) {
		this(x, y, width, height, Component.literal(message), onPress);
	}

	public MtrButton(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	public void render(GraphicsContext graphics, int mouseX, int mouseY, float delta) {
		super.renderWidget(graphics.guiGraphics(), mouseX, mouseY, delta);
	}

	@Override
	public final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		GraphicsContext.createInstanceSafe(graphics, context -> render(context, mouseX, mouseY, delta));
	}
}
