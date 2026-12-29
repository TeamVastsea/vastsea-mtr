package org.mtr.mod.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.mtr.mod.render.engine.GraphicsContext;

public abstract class MtrMapWidget extends AbstractWidget {
	protected MtrMapWidget(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty());
	}

	public abstract void render(GraphicsContext graphics, int mouseX, int mouseY, float delta);

	@Override
	protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		GraphicsContext.createInstanceSafe(graphics, context -> render(context, mouseX, mouseY, delta));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
