package org.mtr.mod.screen;

import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GuiBatch;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.core.tool.Utilities;
import org.mtr.mod.Init;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.IGui;

public class BetaWarningScreen extends MTRScreenBase implements IGui, Utilities {

	private final MtrButton buttonPatreon;
	private final MtrButton buttonYouTube;

	private static long openTime;
	private static long lastMillis;
	private static final int BUTTON_WIDTH = SQUARE_SIZE * 8;
	private static final int FORCE_OPEN_DURATION = 20000;

	public BetaWarningScreen() {
		super();
		buttonPatreon = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("Support this mod on Patreon"), button -> Util.getPlatform().openUri("https://www.patreon.com/minecraft_transit_railway"));
		buttonYouTube = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("Subscribe on YouTube"), button -> Util.getPlatform().openUri("https://www.youtube.com/@JonathanHo33"));
	}

	@Override
	protected void init() {
		super.init();
		IDrawing.setPositionAndWidth(buttonPatreon, width / 2 - SQUARE_SIZE / 2 - BUTTON_WIDTH, height - SQUARE_SIZE * 2, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonYouTube, width / 2 + SQUARE_SIZE / 2, height - SQUARE_SIZE * 2, BUTTON_WIDTH);
		addRenderableWidget(buttonPatreon);
		addRenderableWidget(buttonYouTube);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);

		graphicsHolder.push();
		graphicsHolder.translate(width / 2F, SQUARE_SIZE, 0);
		graphicsHolder.scale(2, 2, 1);
		graphicsHolder.drawCenteredText("Minecraft Transit Railway 4.0.0", 0, 0, ARGB_WHITE);
		graphicsHolder.pop();

		int i = SQUARE_SIZE * 2;
		graphicsHolder.drawCenteredText("Please back up your worlds before continuing!", width / 2, i += TEXT_HEIGHT, System.currentTimeMillis() % 1000 < 500 ? 0xFFFF00 : 0xFF9900);
		i = wrapAndRender(graphicsHolder, "- We are very close to the official release of 4.0.0. Please report any bugs you find!", i + SQUARE_SIZE);
		i = wrapAndRender(graphicsHolder, "- If you find any issues with the Resource Pack Creator, please let me know.", i);
		i = wrapAndRender(graphicsHolder, "- Manual driving still has NOT been implemented yet!", i);
		graphicsHolder.drawCenteredText("Thank you and enjoy :)", width / 2, i, ARGB_WHITE);

		graphicsHolder.push();
		graphicsHolder.translate(width / 2F, i + TEXT_HEIGHT + TEXT_PADDING / 2F, 0);
		graphicsHolder.scale(0.5F, 0.5F, 1);
		graphicsHolder.drawCenteredText(openTime < FORCE_OPEN_DURATION ? String.format("Please read the above carefully to continue! (%s)", (FORCE_OPEN_DURATION - openTime) / MILLIS_PER_SECOND) : "Press ESC to continue", 0, 0, ARGB_WHITE);
		graphicsHolder.pop();

		final GuiBatch guiDrawing = new GuiBatch(graphicsHolder);
		guiDrawing.beginDrawingTexture(new ResourceLocation(Init.MOD_ID, "textures/gui/patreon.png"));
		guiDrawing.drawTexture(width / 2F - BUTTON_WIDTH / 2F - SQUARE_SIZE, height - SQUARE_SIZE * 3 - TEXT_PADDING, width / 2F - BUTTON_WIDTH / 2F, height - SQUARE_SIZE * 2 - TEXT_PADDING, 0, 0, 1, 1);
		guiDrawing.finishDrawingTexture();
		guiDrawing.beginDrawingTexture(new ResourceLocation(Init.MOD_ID, "textures/gui/youtube.png"));
		final float youTubeIconPadding = SQUARE_SIZE * (90F / 64 - 1) / 2;
		guiDrawing.drawTexture(width / 2F + BUTTON_WIDTH / 2F - youTubeIconPadding, height - SQUARE_SIZE * 3 - TEXT_PADDING, width / 2F + BUTTON_WIDTH / 2F + SQUARE_SIZE + youTubeIconPadding, height - SQUARE_SIZE * 2 - TEXT_PADDING, 0, 0, 1, 1);
		guiDrawing.finishDrawingTexture();
	}

	@Override
	public void tick() {
		super.tick();
		if (openTime < FORCE_OPEN_DURATION) {
			final long currentMillis = System.currentTimeMillis();
			if (lastMillis > 0) {
				openTime += currentMillis - lastMillis;
			}
			lastMillis = currentMillis;
		}
	}

	@Override
	public void onClose() {
		if (openTime >= FORCE_OPEN_DURATION) {
			Config.getClient().hideBetaWarningScreen();
			Config.save();
			super.onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int wrapAndRender(GraphicsContext graphicsHolder, String text, int y) {
		final int textWidth = Math.min(512, width - SQUARE_SIZE * 2);
		final int[] newY = {y};
		GraphicsContext.wrapLines(Component.literal(text), textWidth).forEach(orderedText -> {
			graphicsHolder.drawText(orderedText, (width - textWidth) / 2 + (newY[0] == y ? 0 : 10), newY[0], ARGB_LIGHT_GRAY, true, GraphicsContext.getDefaultLight());
			newY[0] += TEXT_HEIGHT + TEXT_PADDING / 2;
		});
		return newY[0] + TEXT_PADDING * 3 / 2;
	}

	public static void handle() {
		if (openTime < FORCE_OPEN_DURATION && Config.getClient().showBetaWarningScreen()) {
			final Screen screen = net.minecraft.client.Minecraft.getInstance().screen;
			if (screen != null && screen.getTitle().toString().contains("narrator.screen.title")) {
				net.minecraft.client.Minecraft.getInstance().setScreen(new BetaWarningScreen());
			}
		} else {
			openTime = FORCE_OPEN_DURATION;
		}
	}
}
