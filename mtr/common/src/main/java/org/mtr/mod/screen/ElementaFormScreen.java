package org.mtr.mod.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import gg.essential.elementa.ElementaVersion;
import gg.essential.elementa.UIComponent;
import gg.essential.elementa.components.*;
import gg.essential.elementa.components.input.UITextInput;
import gg.essential.elementa.constraints.*;
import gg.essential.universal.UMatrixStack;
import kotlin.Unit;
import org.lwjgl.glfw.GLFW;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.GuiBatch;
import org.mtr.mod.data.IGui;

import java.awt.Color;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Elementa window hosted by the mapping screen, so existing dashboard return paths still work. */
public abstract class ElementaFormScreen extends MTRScreenBase implements IGui {

	private static final Color TITLE_COLOR = new Color(0x404040);
	private static final ResourceLocation INVENTORY = new ResourceLocation("textures/gui/container/generic_54.png");
	private static final ResourceLocation TABS = new ResourceLocation("textures/gui/container/creative_inventory/tabs.png");
	private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
	private static final ResourceLocation CHECKBOX = new ResourceLocation("textures/gui/checkbox.png");
	protected static final String GENERAL_ICON = "textures/item/brush.png";
	protected static final String COLOR_ICON = "textures/block/poppy.png";
	protected static final String EXITS_ICON = "textures/item/iron_door.png";
	protected static final String SCHEDULE_ICON = "textures/item/clock_00.png";
	protected static final String VEHICLE_ICON = "textures/item/minecart.png";
	protected static final String MANUAL_ICON = "textures/item/redstone.png";

	private final List<UIContainer> pages = new ArrayList<>();
	private final List<Skin> tabButtons = new ArrayList<>();
	private final List<String> tabNames = new ArrayList<>();
	private Window window;
	private Skin panel;
	private UIText title;
	private GraphicsContext graphics;
	private int selectedTab;

	protected ElementaFormScreen(Screen previousScreen) {
		super(previousScreen);
	}

	protected abstract void buildForm();

	protected boolean inventoryStyle() {
		return true;
	}

	private Color labelColor() {
		return inventoryStyle() ? TITLE_COLOR : Color.WHITE;
	}

	protected final UIContainer addFullPage() {
		final UIContainer page = new UIContainer();
		page.setChildOf(panel).setX(new PixelConstraint(4)).setY(new PixelConstraint(4))
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(8)))
				.setHeight(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(34)));
		return page;
	}

	protected final ScrollComponent scrollPanel(UIComponent parent) {
		final UIContainer scrollPanel = new UIContainer();
		scrollPanel.setChildOf(parent).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new FillConstraint(false));
		final ScrollComponent scroll = new ScrollComponent();
		scroll.setChildOf(scrollPanel).setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(5))).setHeight(new RelativeConstraint());
		final UIBlock scrollbar = new UIBlock(new Color(0x777777));
		scrollbar.setChildOf(scrollPanel).setX(new PixelConstraint(0, true)).setWidth(new PixelConstraint(4));
		scroll.setVerticalScrollBarComponent(scrollbar, true);
		return scroll;
	}

	@Override
	protected final void init() {
		super.init();
		if (window == null) {
			window = new Window(ElementaVersion.V10);
			panel = new Skin(inventoryStyle() ? SkinType.PANEL : SkinType.FULL_PANEL, null);
			panel.setChildOf(window).setX(new CenterConstraint()).setY(new CenterConstraint());
			title = new UIText("", false);
			title.setChildOf(panel).setX(new PixelConstraint(8)).setY(new PixelConstraint(8)).setColor(TITLE_COLOR);
			buildForm();
			final Skin done = new Skin(SkinType.BUTTON, null);
			done.setChildOf(panel).setX(new CenterConstraint()).setY(new PixelConstraint(7, true)).setWidth(new RelativeConstraint(0.45F)).setHeight(new PixelConstraint(20));
			centerText(done, Component.translatable("gui.done").getString(), Color.WHITE);
			done.onMouseClickConsumer(event -> {
				if (event.getMouseButton() == 0) onClose();
			});
			if (!pages.isEmpty()) selectTab(0);
		}
		final int panelWidth = inventoryStyle() ? Math.min(320, Math.max(100, width - 24)) : width;
		final int panelHeight = inventoryStyle() ? Math.min(240, Math.max(64, height - 42)) : height;
		final int panelY = inventoryStyle() ? Math.max(32, (height - panelHeight) / 2) : 0;
		panel.setWidth(new PixelConstraint(panelWidth)).setHeight(new PixelConstraint(panelHeight)).setY(new PixelConstraint(panelY));
		for (int i = 0; i < tabButtons.size(); i++) {
			tabButtons.get(i).setX(new PixelConstraint((width - panelWidth) / 2F + 4 + i * 26))
					.setY(new PixelConstraint(panelY - 27));
		}
	}

	protected final ScrollComponent addTab(String name, String icon) {
		final int index = pages.size();
		final Skin tab = new Skin(SkinType.TAB, icon);
		// Tabs precede the inventory panel so the panel covers their lower edge.
		window.insertChildBefore(tab, panel);
		tab.setWidth(new PixelConstraint(26)).setHeight(new PixelConstraint(30));
		tab.onMouseClickConsumer(event -> {
			if (event.getMouseButton() == 0) selectTab(index);
		});
		tabButtons.add(tab);
		tabNames.add(name);

		final UIContainer page = new UIContainer();
		page.setChildOf(panel).setX(new PixelConstraint(8)).setY(new PixelConstraint(22))
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(16)))
				.setHeight(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(54)));
		pages.add(page);
		final ScrollComponent scroll = new ScrollComponent();
		scroll.setChildOf(page).setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(6)))
				.setHeight(new RelativeConstraint());
		final UIBlock scrollbar = new UIBlock(new Color(0x777777));
		scrollbar.setChildOf(page).setX(new PixelConstraint(0, true)).setWidth(new PixelConstraint(4));
		scroll.setVerticalScrollBarComponent(scrollbar, true);
		return scroll;
	}

	private void selectTab(int index) {
		window.unfocus();
		selectedTab = index;
		for (int i = 0; i < pages.size(); i++) {
			tabButtons.get(i).selected = i == index;
			final UIContainer page = pages.get(i);
			final boolean visible = panel.getChildren().contains(page);
			if (i == index && !visible) page.unhide(true);
			else if (i != index && visible) page.hide(true);
		}
		title.setText(tabNames.get(index));
	}

	protected final void setTabTitle(int tab, String name) {
		tabNames.set(tab, name);
		if (tab == selectedTab) title.setText(name);
	}

	protected final UIWrappedText label(UIComponent parent, String value) {
		final UIWrappedText label = new UIWrappedText(value, false);
		label.setChildOf(parent).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setColor(labelColor());
		if (inventoryStyle()) label.setTextScale(new PixelConstraint(0.8F));
		return label;
	}

	protected final UIContainer row(UIComponent parent) {
		final UIContainer row = new UIContainer();
		row.setChildOf(parent).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new PixelConstraint(20));
		return row;
	}

	protected final UITextInput field(UIComponent parent, String value, String placeholder) {
		final UIContainer row = row(parent);
		return fieldIn(row, value, placeholder, 1F);
	}

	protected final UITextInput fieldIn(UIComponent row, String value, String placeholder, float fraction) {
		final Skin border = new Skin(SkinType.FIELD, null);
		border.setChildOf(row).setX(new SiblingConstraint()).setWidth(new RelativeConstraint(fraction)).setHeight(new RelativeConstraint());
		final UITextInput input = new UITextInput(placeholder);
		input.setChildOf(border).setX(new PixelConstraint(5)).setY(new CenterConstraint())
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(10)));
		input.setText(value);
		border.onMouseClickConsumer(event -> {
			if (event.getMouseButton() == 0) input.grabWindowFocus();
		});
		return input;
	}

	protected final UITextInput labeledField(UIComponent parent, String label, String value) {
		label(parent, label);
		return field(parent, value, "");
	}

	protected final UITextInput numberField(UIComponent parent, String label, double value, double step, double min, double max) {
		label(parent, label);
		final UIContainer row = row(parent);
		final UITextInput input = fieldIn(row, decimal(value), "", 0.7F);
		buttonIn(row, "−", 0.15F, () -> changeNumber(input, value, -step, min, max));
		buttonIn(row, "+", 0.15F, () -> changeNumber(input, value, step, min, max));
		return input;
	}

	private static void changeNumber(UITextInput field, double fallback, double delta, double min, double max) {
		final BigDecimal current = BigDecimal.valueOf(number(field, fallback, min, max));
		final double updated = current.add(BigDecimal.valueOf(delta)).doubleValue();
		field.setText(decimal(Math.max(min, Math.min(max, updated))));
	}

	private static String decimal(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}

	protected final void button(UIComponent parent, String text, Runnable action) {
		buttonIn(row(parent), text, 1F, action);
	}

	protected final Skin buttonIn(UIComponent row, String text, float fraction, Runnable action) {
		final Skin button = new Skin(SkinType.BUTTON, null);
		button.setChildOf(row).setX(new SiblingConstraint()).setWidth(new RelativeConstraint(fraction)).setHeight(new RelativeConstraint());
		button.caption = centerText(button, text, Color.WHITE);
		button.onMouseClickConsumer(event -> {
			if (event.getMouseButton() == 0 && button.enabled) action.run();
		});
		return button;
	}

	protected final CheckControl checkbox(UIComponent parent, String text, boolean checked, Consumer<Boolean> changed) {
		final UIContainer row = row(parent);
		final Skin box = new Skin(SkinType.CHECKBOX, null);
		box.selected = checked;
		box.setChildOf(row).setWidth(new PixelConstraint(20)).setHeight(new PixelConstraint(20));
		new UIWrappedText(text, false).setChildOf(row).setX(new PixelConstraint(24)).setY(new CenterConstraint())
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(24))).setColor(TITLE_COLOR);
		final CheckControl control = new CheckControl(box);
		row.onMouseClickConsumer(event -> {
			if (event.getMouseButton() == 0) {
				control.setChecked(!control.isChecked());
				changed.accept(control.isChecked());
			}
		});
		return control;
	}

	protected final void colorTab(String name, int initialColor, Consumer<Integer> changed) {
		final ScrollComponent page = addTab(name, COLOR_ICON);
		final UIContainer colorRow = row(page);
		final UIBlock preview = new UIBlock(new Color(initialColor & 0xFFFFFF));
		preview.setChildOf(colorRow).setWidth(new RelativeConstraint(0.25F)).setHeight(new RelativeConstraint());
		final UITextInput hex = fieldIn(colorRow, String.format("%06X", initialColor & 0xFFFFFF), "#RRGGBB", 0.75F);
		final float[] hsb = Color.RGBtoHSB((initialColor >> 16) & 255, (initialColor >> 8) & 255, initialColor & 255, null);
		final Runnable applyPicker = () -> {
			final int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xFFFFFF;
			hex.setText(String.format("%06X", rgb));
			preview.setColor(new Color(rgb));
			changed.accept(rgb);
		};
		hex.onUpdate(value -> {
			try {
				final int rgb = Integer.parseInt(value.replace("#", ""), 16);
				if (rgb >= 0 && rgb <= 0xFFFFFF) {
					Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, hsb);
					preview.setColor(new Color(rgb));
					changed.accept(rgb);
				}
			} catch (NumberFormatException ignored) { }
			return Unit.INSTANCE;
		});
		final ColorPicker hue = new ColorPicker(hsb, true, applyPicker);
		hue.setChildOf(page).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new PixelConstraint(14));
		final ColorPicker saturation = new ColorPicker(hsb, false, applyPicker);
		saturation.setChildOf(page).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new PixelConstraint(80));

	}

	protected static double number(UITextInput field, double fallback, double min, double max) {
		try {
			final double value = Double.parseDouble(field.getText());
			return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
		} catch (NumberFormatException ignored) {
			return fallback;
		}
	}

	protected static String tr(String key) {
		return Component.translatable(key).getString();
	}

	private static UIWrappedText centerText(UIComponent parent, String text, Color color) {
		final UIWrappedText caption = new UIWrappedText(text, true, null, true, true);
		caption.setChildOf(parent).setX(new CenterConstraint()).setY(new CenterConstraint())
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(8))).setColor(color);
		return caption;
	}

	@Override
	public final void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		if (window != null) {
			graphics = graphicsHolder;
			try {
				window.draw(new UMatrixStack());
			} finally {
				graphics = null;
			}
		}
	}

	@Override
	public boolean mouseClicked(double x, double y, int button) {
		if (window != null) window.mouseClick(x, y, button);
		return true;
	}

	@Override
	public boolean mouseReleased(double x, double y, int button) {
		if (window != null) window.mouseRelease();
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double amount) {
		window.mouseScroll(Math.max(-1, Math.min(1, amount)));
		return true;
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (key == GLFW.GLFW_KEY_ESCAPE) onClose();
		else window.keyType((char) 0, key);
		return true;
	}

	@Override
	public boolean charTyped(char character, int modifiers) {
		window.keyType(character, 0);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		if (window != null) window.unfocus();
		super.onClose();
	}

	protected static final class CheckControl {
		private final Skin box;

		private CheckControl(Skin box) {
			this.box = box;
		}

		public boolean isChecked() {
			return box.selected;
		}

		public void setChecked(boolean checked) {
			box.selected = checked;
		}
	}

	private final class ColorPicker extends UIComponent {
		private final float[] hsb;
		private final boolean hue;
		private final Runnable changed;
		private boolean dragging;

		private ColorPicker(float[] hsb, boolean hue, Runnable changed) {
			this.hsb = hsb;
			this.hue = hue;
			this.changed = changed;
			onMouseClickConsumer(event -> {
				if (event.getMouseButton() == 0) {
					dragging = true;
					update(event.getRelativeX(), event.getRelativeY());
				}
			});
			onMouseReleaseRunnable(() -> dragging = false);
			onMouseDragConsumer((x, y, button) -> {
				if (dragging && button == 0) update(x, y);
			});
		}

		private void update(float x, float y) {
			final float horizontal = Math.max(0, Math.min(1, x / Math.max(1, getWidth())));
			final float vertical = Math.max(0, Math.min(1, y / Math.max(1, getHeight())));
			if (hue) hsb[0] = horizontal;
			else {
				hsb[1] = horizontal;
				hsb[2] = 1 - vertical;
			}
			changed.run();
		}

		@Override
		public void draw(UMatrixStack matrixStack) {
			beforeDrawCompat(matrixStack);
			if (graphics != null) {
				final GuiBatch drawing = new GuiBatch(graphics);
				final float x = getLeft(), y = getTop(), w = getWidth(), h = getHeight();
				final int rows = hue ? 1 : 48;
				final int columns = 96;
				drawing.beginDrawingRectangle();
				for (int i = 0; i < columns; i++) {
					for (int j = 0; j < rows; j++) {
						final int rgb = hue ? Color.HSBtoRGB((float) i / columns, 1, 1) :
								Color.HSBtoRGB(hsb[0], (float) i / columns, 1 - (float) j / rows);
						drawing.drawRectangle(x + w * i / columns, y + h * j / rows,
								x + w * (i + 1) / columns, y + h * (j + 1) / rows, rgb);
					}
				}
				final float cursorX = x + w * (hue ? hsb[0] : hsb[1]);
				final float cursorY = hue ? y + h / 2 : y + h * (1 - hsb[2]);
				drawing.drawRectangle(cursorX - 2, cursorY - 2, cursorX + 3, cursorY + 3, ARGB_BLACK);
				drawing.drawRectangle(cursorX - 1, cursorY - 1, cursorX + 2, cursorY + 2, ARGB_WHITE);
				drawing.finishDrawingRectangle();
			}
			super.draw(matrixStack);
		}
	}

	private enum SkinType { PANEL, FULL_PANEL, TAB, BUTTON, FIELD, CHECKBOX }

	protected final class Skin extends UIComponent {
		private final SkinType type;
		private final String icon;
		private boolean selected, hovered, enabled = true;
		private UIWrappedText caption;

		private Skin(SkinType type, String icon) {
			this.type = type;
			this.icon = icon;
			onMouseEnterRunnable(() -> hovered = true);
			onMouseLeaveRunnable(() -> hovered = false);
		}

		public void setText(String text) {
			if (caption != null) caption.setText(text);
		}

		public void setEnabled(boolean enabled) {
			this.enabled = enabled;
		}

		@Override
		public void draw(UMatrixStack matrixStack) {
			beforeDrawCompat(matrixStack);
			final int x = Math.round(getLeft());
			final int y = Math.round(getTop());
			final int w = Math.round(getWidth());
			final int h = Math.round(getHeight());
			if (graphics != null && w > 0 && h > 0) {
				final GuiBatch drawing = new GuiBatch(graphics);
				switch (type) {
					case PANEL:
						drawNineSlice(drawing, INVENTORY, x, y, w, h, 0, 0, 176, 222, 6, 10);
						break;
					case FULL_PANEL:
						drawing.beginDrawingRectangle();
						drawing.drawRectangle(x, y, x + w, y + h, 0xFF111111);
						drawing.finishDrawingRectangle();
						break;
					case BUTTON:
						drawNineSlice(drawing, WIDGETS, x, y, w, h, 0, !enabled ? 46 : hovered ? 86 : 66, 200, 20, 3, 14);
						break;
					case TAB:
						texture(drawing, TABS, x, y, w, h, 0, selected ? 32 : 0, 26, 32, 256, 256);
						texture(drawing, new ResourceLocation(icon), x + 5, y + 6, 16, 16, 0, 0, 16, 16, 16, 16);
						break;
					case CHECKBOX:
						texture(drawing, CHECKBOX, x, y, w, h, hovered ? 20 : 0, selected ? 20 : 0, 20, 20, 64, 64);
						break;
					case FIELD:
						drawing.beginDrawingRectangle();
						drawing.drawRectangle(x, y, x + w, y + h, hovered ? ARGB_WHITE : ARGB_GRAY);
						drawing.drawRectangle(x + 1, y + 1, x + w - 1, y + h - 1, ARGB_BLACK);
						drawing.finishDrawingRectangle();
						break;
				}
			}
			super.draw(matrixStack);
		}
	}

	private static void texture(GuiBatch drawing, ResourceLocation texture, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
		drawing.beginDrawingTexture(texture);
		IGui.drawTexture(drawing, x, y, w, h, (float) u, (float) v, uw, vh, tw, th);
		drawing.finishDrawingTexture();
	}

	private static void drawNineSlice(GuiBatch drawing, ResourceLocation texture, int x, int y, int w, int h, int u, int v, int sourceW, int sourceH, int border, int middleH) {
		final int b = Math.min(border, Math.min(w / 2, h / 2));
		final int[] xs = {x, x + b, x + w - b, x + w};
		final int[] ys = {y, y + b, y + h - b, y + h};
		final int[] us = {u, u + border, u + sourceW - border};
		final int[] vs = {v, v + border, v + sourceH - border};
		drawing.beginDrawingTexture(texture);
		for (int col = 0; col < 3; col++) {
			for (int row = 0; row < 3; row++) {
				final int uw = col == 1 ? sourceW - border * 2 : border;
				final int vh = row == 1 ? middleH : border;
				if (xs[col + 1] > xs[col] && ys[row + 1] > ys[row]) {
					IGui.drawTexture(drawing, xs[col], ys[row], xs[col + 1] - xs[col], ys[row + 1] - ys[row], (float) us[col], (float) vs[row], uw, vh, 256, 256);
				}
			}
		}
		drawing.finishDrawingTexture();
	}
}
