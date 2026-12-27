package org.mtr.mod.screen;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.mapper.*;
import org.mtr.mod.Init;
import org.mtr.mod.Keys;
import org.mtr.mod.Patreon;
import org.mtr.mod.client.DynamicTextureCache;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.config.Client;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.render.DistantHorizonsCompat;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

public class ConfigScreen extends MTRScreenBase implements IGui {

	private final Client client = Config.getClient();
	@Nullable
	private final DistantHorizonsCompat distantHorizons = DistantHorizonsCompat.instance;

	private final ButtonWidgetExtension buttonDistantHorizons;
	private final ButtonWidgetExtension buttonShowAnnouncementMessages;
	private final ButtonWidgetExtension buttonUseTTSAnnouncements;
	private final ButtonWidgetExtension buttonHideTranslucentParts;
	private final ButtonWidgetExtension buttonLanguageOptions;
	private final WidgetShorterSlider sliderDynamicTextureResolution;
	private final WidgetShorterSlider sliderTrainOscillationMultiplier;
	private final ButtonWidgetExtension buttonDefaultRail3D;
	private final ButtonWidgetExtension buttonEnableGpuObjInstancing;
	private final ButtonWidgetExtension buttonEnableGpuObjVehicleInstancing;
	private final ButtonWidgetExtension buttonUseMTRFont;
	private final ButtonWidgetExtension buttonDisableShadowsForShaders;
	private final ButtonWidgetExtension buttonSupportPatreon;

	private final List<Option> options = new ArrayList<>();
	private int scrollOffset;
	private int contentHeight;
	private boolean draggingScrollbar;

	private static final int CONTENT_TOP = 46;
	private static final int SCROLLBAR_WIDTH = 6;
	private static final Identifier HEADER_LOGO = new Identifier("mtr:textures/block/sign/logo.png");
	private static final int HEADER_LOGO_SIZE = 40;
	private static final int BUTTON_WIDTH = 60;
	private static final int BUTTON_HEIGHT = TEXT_HEIGHT * 2;

	public ConfigScreen(@Nullable Screen previousScreen) {
		super(previousScreen);

		buttonDistantHorizons = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.translatable("menu.options"), button -> {
			if (distantHorizons != null) {
				saveSliderValues();
				MinecraftClient.getInstance().openScreen(new Screen(new DistantHorizonsConfigScreen(this, distantHorizons)));
			}
		});
		buttonShowAnnouncementMessages = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleChatAnnouncements();
			setButtonText(button, client.getChatAnnouncements());
		});
		buttonUseTTSAnnouncements = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleTextToSpeechAnnouncements();
			setButtonText(button, client.getTextToSpeechAnnouncements());
		});
		buttonHideTranslucentParts = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleHideTranslucentParts();
			setButtonText(button, client.getHideTranslucentParts());
		});
		buttonLanguageOptions = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.cycleLanguageDisplay();
			button.setMessage(client.getLanguageDisplay().translationKey.getText());
		});
		sliderDynamicTextureResolution = new WidgetShorterSlider(0, 0, Client.DYNAMIC_RESOLUTION_COUNT - 1, String::valueOf, null);
		sliderTrainOscillationMultiplier = new WidgetShorterSlider(0, 0, Client.TRAIN_OSCILLATION_COUNT, i -> (i * 10) + "%", null);
		buttonDefaultRail3D = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleDefaultRail3D();
			setButtonText(button, client.getDefaultRail3D());
		});
		buttonEnableGpuObjInstancing = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleEnableGpuObjInstancing();
			setButtonText(button, client.getEnableGpuObjInstancing());
		});
		buttonEnableGpuObjVehicleInstancing = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleEnableGpuObjVehicleInstancing();
			setButtonText(button, client.getEnableGpuObjVehicleInstancing());
		});
		buttonUseMTRFont = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleUseMTRFont();
			setButtonText(button, client.getUseMTRFont());
		});
		buttonDisableShadowsForShaders = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleDisableShadowsForShaders();
			setButtonText(button, client.getDisableShadowsForShaders());
		});
		buttonSupportPatreon = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> Util.getOperatingSystem().open("https://www.patreon.com/minecraft_transit_railway"));
	}

	@Override
	protected void init2() {
		super.init2();

		options.clear();
		int startY = CONTENT_TOP - BUTTON_HEIGHT;
		int i = 1;
		if (distantHorizons != null) {
			IDrawing.setPositionAndWidth(buttonDistantHorizons, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
			options.add(new Option(new ClickableWidget(buttonDistantHorizons), buttonDistantHorizons::setY2));
		}
		IDrawing.setPositionAndWidth(buttonShowAnnouncementMessages, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonUseTTSAnnouncements, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonHideTranslucentParts, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonLanguageOptions, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(sliderDynamicTextureResolution, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH - TEXT_PADDING - GraphicsHolder.getTextWidth("100%"));
		IDrawing.setPositionAndWidth(sliderTrainOscillationMultiplier, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH - TEXT_PADDING - GraphicsHolder.getTextWidth("100%"));
		IDrawing.setPositionAndWidth(buttonDefaultRail3D, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjVehicleInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonUseMTRFont, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonDisableShadowsForShaders, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * (i++), BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonSupportPatreon, width - SQUARE_SIZE - BUTTON_WIDTH, startY + BUTTON_HEIGHT * i, BUTTON_WIDTH);
		setButtonText(new ButtonWidget(buttonShowAnnouncementMessages), client.getChatAnnouncements());
		setButtonText(new ButtonWidget(buttonUseTTSAnnouncements), client.getTextToSpeechAnnouncements());
		setButtonText(new ButtonWidget(buttonHideTranslucentParts), client.getHideTranslucentParts());
		setButtonText(new ButtonWidget(buttonDefaultRail3D), client.getDefaultRail3D());
		setButtonText(new ButtonWidget(buttonEnableGpuObjInstancing), client.getEnableGpuObjInstancing());
		setButtonText(new ButtonWidget(buttonEnableGpuObjVehicleInstancing), client.getEnableGpuObjVehicleInstancing());
		setButtonText(new ButtonWidget(buttonUseMTRFont), client.getUseMTRFont());
		setButtonText(new ButtonWidget(buttonDisableShadowsForShaders), client.getDisableShadowsForShaders());
		buttonLanguageOptions.setMessage2(client.getLanguageDisplay().translationKey.getText());
		sliderDynamicTextureResolution.setHeight(BUTTON_HEIGHT);
		sliderDynamicTextureResolution.setValue(client.getDynamicTextureResolution());
		sliderTrainOscillationMultiplier.setHeight(BUTTON_HEIGHT);
		sliderTrainOscillationMultiplier.setValue((int) (client.getVehicleOscillationMultiplier() * 10));
		buttonDefaultRail3D.active = OptimizedRenderer.hasOptimizedRendering();
		buttonEnableGpuObjInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		buttonEnableGpuObjVehicleInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		buttonSupportPatreon.setMessage2(TranslationProvider.GUI_MTR_SUPPORT.getText());

		options.add(new Option(new ClickableWidget(buttonShowAnnouncementMessages), buttonShowAnnouncementMessages::setY2));
		options.add(new Option(new ClickableWidget(buttonUseTTSAnnouncements), buttonUseTTSAnnouncements::setY2));
		options.add(new Option(new ClickableWidget(buttonHideTranslucentParts), buttonHideTranslucentParts::setY2));
		options.add(new Option(new ClickableWidget(buttonLanguageOptions), buttonLanguageOptions::setY2));
		options.add(new Option(new ClickableWidget(sliderDynamicTextureResolution), sliderDynamicTextureResolution::setY2));
		options.add(new Option(new ClickableWidget(sliderTrainOscillationMultiplier), sliderTrainOscillationMultiplier::setY2));
		options.add(new Option(new ClickableWidget(buttonDefaultRail3D), buttonDefaultRail3D::setY2));
		options.add(new Option(new ClickableWidget(buttonEnableGpuObjInstancing), buttonEnableGpuObjInstancing::setY2));
		options.add(new Option(new ClickableWidget(buttonEnableGpuObjVehicleInstancing), buttonEnableGpuObjVehicleInstancing::setY2));
		options.add(new Option(new ClickableWidget(buttonUseMTRFont), buttonUseMTRFont::setY2));
		options.add(new Option(new ClickableWidget(buttonDisableShadowsForShaders), buttonDisableShadowsForShaders::setY2));
		options.add(new Option(new ClickableWidget(buttonSupportPatreon), buttonSupportPatreon::setY2));
		for (final Option option : options) {
			addChild(option.widget);
		}
		contentHeight = options.size() * BUTTON_HEIGHT + BUTTON_HEIGHT * 2 + getPatreonHeight();
		setScrollOffset(scrollOffset);
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		try {
			renderBackground(graphicsHolder);

			drawHeader(graphicsHolder);

			final int yStart1 = CONTENT_TOP - BUTTON_HEIGHT + TEXT_PADDING / 2 - scrollOffset;
			int i = 1;
			if (distantHorizons != null) {
				drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			}
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_SHOW_ANNOUNCEMENT_MESSAGES.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_USE_TTS_ANNOUNCEMENTS.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_HIDE_TRANSLUCENT_PARTS.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_LANGUAGE_OPTIONS.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_DYNAMIC_TEXTURE_RESOLUTION.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_VEHICLE_OSCILLATION_MULTIPLIER.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_DEFAULT_RAIL_3D.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_INSTANCING.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_VEHICLE_INSTANCING.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_USE_MTR_FONT.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_DISABLE_SHADOWS_FOR_SHADERS.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			drawVisibleText(graphicsHolder, TranslationProvider.OPTIONS_MTR_SUPPORT_PATREON.getMutableText(), SQUARE_SIZE, BUTTON_HEIGHT * (i++) + yStart1, 0xFFFFFF66, false, GraphicsHolder.getDefaultLight());

			final int yStart2 = BUTTON_HEIGHT * (i + 1) + yStart1;
			String tierTitle = "";
			int y = 0;
			int x = 0;
			int maxWidth = 0;
			for (final Patreon patreon : Patreon.PATREON_LIST) {
				if (!patreon.tierTitle.equals(tierTitle)) {
					x += maxWidth + TEXT_PADDING;
					y = 0;
					final MutableText text = TextHelper.literal(patreon.tierTitle);
					maxWidth = GraphicsHolder.getTextWidth(text);
					drawVisibleText(graphicsHolder, text, SQUARE_SIZE - TEXT_PADDING + x, yStart2, patreon.tierColor, false, GraphicsHolder.getDefaultLight());
				}

				tierTitle = patreon.tierTitle;
				final MutableText text = patreon.tierAmount < 1000 ? TranslationProvider.OPTIONS_MTR_ANONYMOUS.getMutableText() : TextHelper.literal(patreon.name);
				maxWidth = Math.max(maxWidth, GraphicsHolder.getTextWidth(text));
				drawVisibleText(graphicsHolder, text, SQUARE_SIZE - TEXT_PADDING + x, yStart2 + y + TEXT_HEIGHT + TEXT_PADDING, ARGB_LIGHT_GRAY, false, GraphicsHolder.getDefaultLight());
				y += TEXT_HEIGHT + 2;
			}

			super.render(graphicsHolder, mouseX, mouseY, delta);
			drawScrollbar(graphicsHolder);
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
	}

	@Override
	public void onClose2() {
		super.onClose2();
		saveSliderValues();
		DynamicTextureCache.instance.refresh();
		Config.save();
	}

	private record Option(ClickableWidget widget, IntConsumer setY) { }

	private int getPatreonHeight() {
		int maximum = 0;
		int rows = 0;
		String tier = "";
		for (final Patreon patreon : Patreon.PATREON_LIST) {
			if (!patreon.tierTitle.equals(tier)) rows = 0;
			tier = patreon.tierTitle;
			maximum = Math.max(maximum, ++rows);
		}
		return (maximum + 1) * (TEXT_HEIGHT + 2);
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - Math.max(BUTTON_HEIGHT, height - CONTENT_TOP - TEXT_PADDING));
	}

	private void setScrollOffset(int offset) {
		scrollOffset = Math.max(0, Math.min(maxScroll(), offset));
		for (int index = 0; index < options.size(); index++) {
			final Option option = options.get(index);
			final int y = CONTENT_TOP + index * BUTTON_HEIGHT - scrollOffset;
			option.setY.accept(y);
			option.widget.setVisibleMapped(y >= CONTENT_TOP && y + BUTTON_HEIGHT <= height - TEXT_PADDING);
		}
	}

	private void drawVisibleText(GraphicsHolder graphicsHolder, MutableText text, int x, int y, int color, boolean shadow, int light) {
		if (y >= CONTENT_TOP && y + TEXT_HEIGHT <= height - TEXT_PADDING) {
			graphicsHolder.drawText(text, x, y, color, shadow, light);
		}
	}

	private int scrollbarHeight() {
		final int viewport = Math.max(1, height - CONTENT_TOP - TEXT_PADDING);
		return Math.min(viewport, Math.max(20, viewport * viewport / Math.max(1, contentHeight)));
	}

	private void drawScrollbar(GraphicsHolder graphicsHolder) {
		if (maxScroll() == 0) return;
		final int bottom = height - TEXT_PADDING;
		final int thumbHeight = scrollbarHeight();
		final int top = CONTENT_TOP + (bottom - CONTENT_TOP - thumbHeight) * scrollOffset / maxScroll();
		final GuiDrawing drawing = new GuiDrawing(graphicsHolder);
		drawing.beginDrawingRectangle();
		drawing.drawRectangle(width - SCROLLBAR_WIDTH - 2, CONTENT_TOP, width - 2, bottom, ARGB_BLACK_TRANSLUCENT);
		drawing.drawRectangle(width - SCROLLBAR_WIDTH - 2, top, width - 2, top + thumbHeight, ARGB_LIGHT_GRAY);
		drawing.finishDrawingRectangle();
	}

	@Override
	public boolean mouseScrolled2(double mouseX, double mouseY, double amount) {
		setScrollOffset(scrollOffset - (int) Math.round(amount * BUTTON_HEIGHT * 2));
		return true;
	}

	@Override
	public boolean mouseClicked2(double mouseX, double mouseY, int button) {
		if (button == 0 && maxScroll() > 0 && mouseX >= width - SCROLLBAR_WIDTH - 4 && mouseY >= CONTENT_TOP && mouseY < height - TEXT_PADDING) {
			draggingScrollbar = true;
			scrollToMouse(mouseY);
			return true;
		}
		return super.mouseClicked2(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged2(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		if (draggingScrollbar && button == 0) {
			scrollToMouse(mouseY);
			return true;
		}
		return super.mouseDragged2(mouseX, mouseY, button, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased2(double mouseX, double mouseY, int button) {
		draggingScrollbar = false;
		return super.mouseReleased2(mouseX, mouseY, button);
	}

	private void scrollToMouse(double mouseY) {
		final int travel = height - TEXT_PADDING - CONTENT_TOP - scrollbarHeight();
		setScrollOffset((int) Math.round((mouseY - CONTENT_TOP - scrollbarHeight() / 2.0) * maxScroll() / Math.max(1, travel)));
	}

	private void saveSliderValues() {
		client.setDynamicTextureResolution(sliderDynamicTextureResolution.getIntValue());
		client.setVehicleOscillationMultiplier(sliderTrainOscillationMultiplier.getIntValue() / 10.0);
	}

	private void drawHeader(GraphicsHolder graphicsHolder) {
		MutableText titleText = TranslationProvider.GUI_MTR_BRAND.getMutableText();

		// Logo
		graphicsHolder.push();
		graphicsHolder.translate((getWidthMapped() - (GraphicsHolder.getTextWidth(titleText) * 1.5f) - HEADER_LOGO_SIZE - TEXT_PADDING) / 2, 0, 0);
		GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
		guiDrawing.beginDrawingTexture(HEADER_LOGO);
		guiDrawing.drawTexture(0, 0, HEADER_LOGO_SIZE, HEADER_LOGO_SIZE, 0, 0, 1, 1);
		guiDrawing.finishDrawingTexture();

		graphicsHolder.translate(HEADER_LOGO_SIZE, 0, 0);
		graphicsHolder.translate(TEXT_PADDING, 0, 0);

		// Brand Name
		graphicsHolder.push();
		graphicsHolder.scale(1.5f, 1.5f, 1.5f);
		graphicsHolder.drawText(titleText, 0, TEXT_PADDING, ARGB_WHITE, true, GraphicsHolder.getDefaultLight());
		graphicsHolder.pop();

		// Version
		graphicsHolder.drawText(Keys.MOD_VERSION, 0, (TEXT_PADDING * 4), ARGB_WHITE, true, GraphicsHolder.getDefaultLight());
		graphicsHolder.pop();
	}

	private static void setButtonText(ButtonWidget button, boolean state) {
		button.setMessage((state ? TranslationProvider.OPTIONS_MTR_ON : TranslationProvider.OPTIONS_MTR_OFF).getText());
	}
}
