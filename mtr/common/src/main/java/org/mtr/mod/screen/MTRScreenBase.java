package org.mtr.mod.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.mtr.mod.render.engine.GraphicsContext;

import javax.annotation.Nullable;

public class MTRScreenBase extends Screen {

	@Nullable
	private final Screen previousScreen;

	public MTRScreenBase(@Nullable Screen previousScreen) {
		super(Component.empty());
		this.previousScreen = previousScreen;
	}

	public MTRScreenBase() {
		this(null);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().setScreen(previousScreen);
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		GraphicsContext.createInstanceSafe(graphics, context -> render(context, mouseX, mouseY, delta));
	}

	// Custom geometry and text share the scoped native GUI rendering context.
	public void render(GraphicsContext graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics.guiGraphics(), mouseX, mouseY, delta);
	}

	protected final void renderBackground(GraphicsContext graphics) {
		super.renderBackground(graphics.guiGraphics());
	}
}
