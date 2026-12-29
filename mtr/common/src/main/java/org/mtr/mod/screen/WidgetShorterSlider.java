package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.GuiBatch;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.GuiGraphics;
import org.mtr.mod.data.IGui;

import javax.annotation.Nullable;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

public class WidgetShorterSlider extends AbstractSliderButton implements IGui {

	private final int maxValue;
	private final int markerFrequency;
	private final int markerDisplayedRatio;
	private final IntFunction<String> setMessage;
	private final IntConsumer shiftClickAction;

	private static final int SLIDER_WIDTH = 6;
	private static final int TICK_HEIGHT = SQUARE_SIZE / 2;

	public WidgetShorterSlider(int x, int width, int maxValue, int markerFrequency, int markerDisplayedRatio, IntFunction<String> setMessage, @Nullable IntConsumer shiftClickAction) {
		super(x, 0, width, 0, Component.empty(), 0);
		this.maxValue = Math.max(maxValue, 1);
		this.setMessage = setMessage;
		this.shiftClickAction = shiftClickAction;
		this.markerFrequency = markerFrequency;
		this.markerDisplayedRatio = markerDisplayedRatio;
	}

	public WidgetShorterSlider(int x, int width, int maxValue, IntFunction<String> setMessage, @Nullable IntConsumer shiftClickAction) {
		this(x, width, maxValue, 0, 0, setMessage, shiftClickAction);
	}

	@Override
	public void onClick(double d, double e) {
		super.onClick(d, e);
		checkShiftClick();
	}

	@Override
	public void setWidth(int width) {
		super.setWidth(Math.min(width, 380));
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.literal(setMessage.apply(getIntValue())));
	}

	@Override
	protected void onDrag(double d, double e, double f, double g) {
		super.onDrag(d, e, f, g);
		checkShiftClick();
	}

	@Override
	protected void applyValue() {
	}

	@Override
	public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		GraphicsContext.createInstanceSafe(graphics, context -> renderSlider(context, mouseX, mouseY, delta));
	}

	private void renderSlider(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		if (!visible) return;
		final boolean isHovered = isHovered();

		final GuiBatch guiDrawing = new GuiBatch(graphicsHolder);
		guiDrawing.beginDrawingTexture(new ResourceLocation(String.format("textures/gui/sprites/widget/slider%s.png", isHovered ? "_highlighted" : "")));
		IGui.drawTexture(guiDrawing, getX(), getY(), 0F, 0, width / 2, height / 2, 200, 20);
		IGui.drawTexture(guiDrawing, getX(), getY() + height / 2, 0F, 20 - height / 2F, width / 2, height / 2, 200, 20);
		IGui.drawTexture(guiDrawing, getX() + width / 2, getY(), 200F - width / 2F, 0, width / 2, height / 2, 200, 20);
		IGui.drawTexture(guiDrawing, getX() + width / 2, getY() + height / 2, 200F - width / 2F, 20 - height / 2F, width / 2, height / 2, 200, 20);
		guiDrawing.finishDrawingTexture();

		guiDrawing.beginDrawingTexture(new ResourceLocation(String.format("textures/gui/sprites/widget/slider_handle%s.png", isHovered ? "_highlighted" : "")));
		final int xOffset = (width - SLIDER_WIDTH) * getIntValue() / maxValue;
		IGui.drawTexture(guiDrawing, getX() + xOffset, getY(), 0F, 0, SLIDER_WIDTH / 2, height / 2, 8, 20);
		IGui.drawTexture(guiDrawing, getX() + xOffset, getY() + height / 2, 0, 20 - height / 2F, SLIDER_WIDTH / 2, height / 2, 8, 20);
		IGui.drawTexture(guiDrawing, getX() + xOffset + SLIDER_WIDTH / 2, getY(), 200F - SLIDER_WIDTH / 2F, 0, SLIDER_WIDTH / 2, height / 2, 8, 20);
		IGui.drawTexture(guiDrawing, getX() + xOffset + SLIDER_WIDTH / 2, getY() + height / 2, 200F - SLIDER_WIDTH / 2F, 20 - height / 2F, SLIDER_WIDTH / 2, height / 2, 8, 20);
		guiDrawing.finishDrawingTexture();

		graphicsHolder.drawText(getMessage().getString(), getX() + width + TEXT_PADDING, getY() + (height - TEXT_HEIGHT) / 2, ARGB_WHITE, false, GraphicsContext.getDefaultLight());

		if (markerFrequency > 0) {
			for (int i = 1; i <= maxValue / markerFrequency; i++) {
				final int xOffset1 = (width - SLIDER_WIDTH) * i * markerFrequency / maxValue;
				final int x = getX() + xOffset1 + SLIDER_WIDTH / 3;
				final int y = getY() + height;
				guiDrawing.beginDrawingRectangle();
				guiDrawing.drawRectangle(x, y, x + 2, y + TICK_HEIGHT, ARGB_GRAY);
				guiDrawing.finishDrawingRectangle();
				graphicsHolder.drawCenteredText(String.valueOf(i * markerFrequency / markerDisplayedRatio), getX() + xOffset1 + SLIDER_WIDTH / 2, getY() + height + TICK_HEIGHT + 2, ARGB_WHITE);
			}
		}
	}

	public void setHeight(int height) { this.height = height; }

	public void setValue(int valueInt) {
		value = (double) valueInt / maxValue;
		updateMessage();
	}

	public int getIntValue() {
		return (int) Math.round(value * maxValue);
	}

	private void checkShiftClick() {
		if (shiftClickAction != null && Screen.hasShiftDown()) {
			shiftClickAction.accept(getIntValue());
		}
	}
}
