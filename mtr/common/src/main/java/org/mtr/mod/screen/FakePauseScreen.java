package org.mtr.mod.screen;

import net.minecraft.client.Minecraft;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public class FakePauseScreen extends MTRScreenBase implements IGui {

	private long textCooldown;
	private final String dismissPauseScreenText = TranslationProvider.GUI_MTR_DISMISS_PAUSE_SCREEN.getString();
	private final int textWidth = GraphicsContext.getTextWidth(dismissPauseScreenText);

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		if (System.currentTimeMillis() < textCooldown) {
			graphicsHolder.push();
			final float newWidth = textWidth + TEXT_PADDING * 2F;
			final float newHeight = TEXT_HEIGHT + TEXT_PADDING * 2F;
			graphicsHolder.translate(width / 2F - newWidth / 2F, height / 2F - newHeight / 2F, 0);
			graphicsHolder.scale(newWidth / width, newHeight / height, 1);
			renderBackground(graphicsHolder);
			graphicsHolder.pop();
			graphicsHolder.drawCenteredText(dismissPauseScreenText, width / 2, height / 2 - TEXT_HEIGHT / 2, ARGB_WHITE);
		}
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		net.minecraft.client.Minecraft.getInstance().setScreen(null);
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		textCooldown = System.currentTimeMillis() + 1000;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
