package org.mtr.mod.screen;

import net.minecraft.client.Minecraft;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public class ReloadCustomResourcesScreen extends MTRScreenBase implements IGui {

	int i = 0;

	private final Runnable task;
	private final String resourceReloadingInProgressText = TranslationProvider.GUI_MTR_RESOURCE_RELOADING_IN_PROGRESS.getString();

	public ReloadCustomResourcesScreen(Runnable task) {
		this.task = task;
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		graphicsHolder.drawCenteredText(resourceReloadingInProgressText, width / 2, height / 2 - TEXT_HEIGHT / 2, ARGB_WHITE);
		super.render(graphicsHolder, mouseX, mouseY, delta);

		if (i > 10) {
			i = -1;
			task.run();
		} else if (i < 0) {
			net.minecraft.client.Minecraft.getInstance().setScreen(null);
		} else {
			i++;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
