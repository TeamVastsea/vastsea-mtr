package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import org.mtr.core.data.AreaBase;
import org.mtr.core.data.SavedRailBase;
import org.mtr.core.data.TransportMode;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Init;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public abstract class SavedRailScreenBase<T extends SavedRailBase<T, U>, U extends AreaBase<U, T>> extends MTRScreenBase implements IGui {

	protected final T savedRailBase;
	protected int textWidth;
	private final int preferredTextWidth;
	protected final boolean showScheduleControls;
	protected final WidgetShorterSlider sliderDwellTimeMin;
	protected final WidgetShorterSlider sliderDwellTimeSec;

	private final ValidatedEditBox textFieldSavedRailNumber;

	private final MutableComponent savedRailNumberText;

	protected static final int SECONDS_PER_MINUTE = 60;
	private static final int MAX_DWELL_TIME = 1200;
	private static final int MAX_SAVED_RAIL_NUMBER_LENGTH = 10;

	public SavedRailScreenBase(T savedRailBase, TransportMode transportMode, Screen previousScreen, MutableComponent... additionalTexts) {
		super(previousScreen);
		this.savedRailBase = savedRailBase;
		showScheduleControls = !transportMode.continuousMovement;
		savedRailNumberText = getNumberStringKey().getMutableText();

		textFieldSavedRailNumber = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_SAVED_RAIL_NUMBER_LENGTH, ValidatedEditBox.TextCase.DEFAULT, null, "1");

		int additionalTextWidths = 0;
		for (final MutableComponent additionalText : additionalTexts) {
			additionalTextWidths = Math.max(additionalTextWidths, GraphicsContext.getTextWidth(additionalText));
		}
		preferredTextWidth = Math.max(GraphicsContext.getTextWidth(savedRailNumberText), additionalTextWidths) + TEXT_PADDING;

		sliderDwellTimeMin = new WidgetShorterSlider(0, 0, (int) Math.floor(MAX_DWELL_TIME / 2F / SECONDS_PER_MINUTE), TranslationProvider.GUI_MTR_ARRIVAL_MIN::getString, null);
		sliderDwellTimeSec = new WidgetShorterSlider(0, 0, SECONDS_PER_MINUTE * 2 - 1, 10, 2, value -> TranslationProvider.GUI_MTR_ARRIVAL_SEC.getString(value / 2F), null);
	}

	@Override
	protected void init() {
		super.init();
		textWidth = Math.min(preferredTextWidth, Math.max(30, (width - SQUARE_SIZE * 2) / 2));

		IDrawing.setPositionAndWidth(textFieldSavedRailNumber, SQUARE_SIZE + textWidth + TEXT_FIELD_PADDING / 2, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, width - textWidth - SQUARE_SIZE * 2 - TEXT_FIELD_PADDING);
		textFieldSavedRailNumber.setValue(savedRailBase.getName());
		textFieldSavedRailNumber.setResponder(text -> savedRailBase.setName(textFieldSavedRailNumber.getValue()));

		final int sliderTextWidth = Math.max(GraphicsContext.getTextWidth(TranslationProvider.GUI_MTR_ARRIVAL_MIN.getMutableText("88")), GraphicsContext.getTextWidth(TranslationProvider.GUI_MTR_ARRIVAL_SEC.getString("88.8"))) + TEXT_PADDING;
		sliderDwellTimeMin.setX(SQUARE_SIZE + textWidth);
		sliderDwellTimeMin.setHeight(SQUARE_SIZE / 2);
		sliderDwellTimeMin.setWidth(Math.max(10, width - textWidth - SQUARE_SIZE * 2 - sliderTextWidth));

		sliderDwellTimeSec.setX(SQUARE_SIZE + textWidth);
		sliderDwellTimeSec.setHeight(SQUARE_SIZE / 2);
		sliderDwellTimeSec.setWidth(Math.max(10, width - textWidth - SQUARE_SIZE * 2 - sliderTextWidth));

		addRenderableWidget(textFieldSavedRailNumber);
		if (showScheduleControls) {
			addRenderableWidget(sliderDwellTimeMin);
			addRenderableWidget(sliderDwellTimeSec);
		}
	}

	@Override
	public void tick() {
		textFieldSavedRailNumber.tick();
		textFieldSavedRailNumber.setX(SQUARE_SIZE + textWidth + TEXT_FIELD_PADDING / 2);

		final int maxMin = (int) Math.floor(MAX_DWELL_TIME / 2F / SECONDS_PER_MINUTE);
		if (sliderDwellTimeMin.getIntValue() == 0 && sliderDwellTimeSec.getIntValue() == 0) {
			sliderDwellTimeSec.setValue(1);
		}
		if (sliderDwellTimeMin.getIntValue() == maxMin && sliderDwellTimeSec.getIntValue() > MAX_DWELL_TIME % (SECONDS_PER_MINUTE * 2)) {
			sliderDwellTimeSec.setValue(MAX_DWELL_TIME % (SECONDS_PER_MINUTE * 2));
		}
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		try {
			renderBackground(graphicsHolder);
			drawSavedRailLabel(graphicsHolder, savedRailNumberText, SQUARE_SIZE + TEXT_FIELD_PADDING / 2 + TEXT_PADDING);
			super.render(graphicsHolder, mouseX, mouseY, delta);
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	protected void drawSavedRailLabel(GraphicsContext graphicsHolder, MutableComponent label, int y) {
		final int labelWidth = GraphicsContext.getTextWidth(label);
		graphicsHolder.push();
		graphicsHolder.translate(SQUARE_SIZE, 0, 0);
		graphicsHolder.scale(Math.min(1F, (float) Math.max(1, textWidth - TEXT_PADDING) / Math.max(1, labelWidth)), 1, 1);
		graphicsHolder.drawText(label, 0, y, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.pop();
	}

	protected abstract TranslationProvider.TranslationHolder getNumberStringKey();
}
