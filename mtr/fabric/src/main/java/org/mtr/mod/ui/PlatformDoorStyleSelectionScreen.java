package org.mtr.mod.ui;

import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.screen.MTRScreenBase;

import java.util.*;
import java.util.function.Consumer;

import static org.mtr.mod.ui.PlatformDoorConfigScreen.label;

/** Dedicated, searchable preset picker. Selecting a row changes the parent draft only. */
final class PlatformDoorStyleSelectionScreen extends MTRScreenBase {
	static final int WIDTH = 360, HEIGHT = 238;
	private final boolean apg;
	private final String previewVariant;
	private final String selected;
	private final int direction;
	private final float aspect;
	private final long platformId;
	private final Set<Long> routeIds;
	private final Consumer<String> choose;
	private String query = "";
	private int scroll;
	private Map<String, String> available;
	private PlatformStyleList filtered;
	private UiRuntime.PreparedPage prepared;
	private UiSurface<Void> surface;

	PlatformDoorStyleSelectionScreen(PlatformDoorConfigScreen previous, boolean apg, String previewVariant, String selected, int direction, float aspect, long platformId, Set<Long> routeIds, Consumer<String> choose) {
		super(previous);
		this.apg = apg;
		this.previewVariant = previewVariant;
		this.selected = selected;
		this.direction = direction;
		this.aspect = aspect;
		this.platformId = platformId;
		this.routeIds = routeIds;
		this.choose = choose;
		available = PlatformDoorConfigScreen.styles(apg, selected);
	}

	@Override
	protected void init2() {
		super.init2();
		final double scale = scale();
		final TextFieldWidgetExtension search = new TextFieldWidgetExtension(
				(int) Math.round(left() + 8 * scale), (int) Math.round(top() + 36 * scale),
				(int) Math.round(344 * scale), Math.max(10, (int) Math.round(20 * scale)),
				120, TextCase.DEFAULT, null, label("search"));
		search.setText2(query);
		search.setChangedListener2(text -> {
			query = text;
			filtered = null;
			scroll = 0;
		});
		addChild(new ClickableWidget(search));
	}

	private PlatformStyleList list() {
		if (filtered == null) filtered = new PlatformStyleList(available, query, label("builtin"), label("custom"));
		return filtered;
	}

	@Override
	public void render(GraphicsHolder graphics, int mouseX, int mouseY, float delta) {
		renderBackground(graphics);
		final UiRuntime.PreparedPage next = PlatformUiSystem.selectorPage();
		if (next != prepared) {
			if (surface != null) surface.remove(this);
			prepared = next;
			available = PlatformDoorConfigScreen.styles(apg, selected);
			filtered = null;
			surface = next == null ? null : next.createScreenSurface(WIDTH, HEIGHT);
		}
		final double scale = scale();
		final float x = (float) left(), y = (float) top();
		final String hover = surface == null ? null : surface.hit(this, (mouseX - x) / scale, (mouseY - y) / scale);
		final Identifier texture = surface == null ? null : surface.sample(this, WIDTH, MainRenderer.getTimerMillis(), (state, inputs) -> {
			final PlatformStyleList list = list();
			scroll = list.clamp(scroll);
			final Map<String, Object> selection = new HashMap<>();
			selection.put("title", label("selector_title"));
			selection.put("current", label("current") + " " + available.get(selected));
			selection.put("searchLabel", query.isEmpty() ? label("search") : query);
			selection.put("rows", list.rows(scroll, selected));
			selection.put("hover", hover == null ? "" : hover);
			selection.put("chooseLabel", label("choose"));
			selection.put("selectedLabel", label("selected"));
			selection.put("emptyLabel", label("empty"));
			selection.put("backLabel", label("back"));
			selection.put("scroll", (long) scroll);
			selection.put("maxScroll", (long) list.maxScroll());
			inputs.put("selection", selection);
		});
		if (texture != null) {
			drawTexture(graphics, texture, x, y, (float) (WIDTH * scale), (float) (HEIGHT * scale));
			final List<List<Object>> commands = surface.displayedCommands(this);
			for (List<Object> command : commands) {
				if (!"Hit".equals(command.get(0)) || !command.get(3).toString().startsWith("preview:")) continue;
				final String style = command.get(3).toString().substring("preview:".length());
				final int previewWidth = (int) command.get(4), previewHeight = (int) command.get(5);
				final int[] size = PlatformUiSystem.textureSize(previewVariant, platformId, aspect);
				final Identifier preview = platformId == 0 ? PlatformUiSystem.preview(style, previewVariant, direction, size[0], size[1]) :
						PlatformUiSystem.texture(style, previewVariant, platformId, routeIds, direction, aspect, size[0]);
				if (preview != null) {
					final float[] fitted = PlatformUiSystem.fitPreview(size[0], size[1], previewWidth, previewHeight);
					final float fittedWidth = fitted[0], fittedHeight = fitted[1];
					drawTexture(graphics, preview, x + ((int) command.get(1) + (previewWidth - fittedWidth) / 2) * (float) scale,
							y + ((int) command.get(2) + (previewHeight - fittedHeight) / 2) * (float) scale, fittedWidth * (float) scale, fittedHeight * (float) scale);
				}
			}
			UiNativeText.draw(graphics, commands, x, y, (float) scale);
		} else {
			graphics.drawCenteredText(label("loading"), width / 2, height / 2, 0xffffffff);
		}
		super.render(graphics, mouseX, mouseY, delta);
	}

	private static void drawTexture(GraphicsHolder graphics, Identifier texture, float x, float y, float w, float h) {
		final GuiDrawing drawing = new GuiDrawing(graphics);
		drawing.beginDrawingTexture(texture);
		drawing.drawTexture(x, y, x + w, y + h, 0, 0, 1, 1);
		drawing.finishDrawingTexture();
	}

	@Override
	public boolean mouseClicked2(double mouseX, double mouseY, int button) {
		if (button == 0 && surface != null) {
			final String action = surface.hit(this, (mouseX - left()) / scale(), (mouseY - top()) / scale());
			if (action != null) {
				if (action.equals("back")) {
					onClose2();
					return true;
				}
				if (action.equals("scroll_up") || action.equals("scroll_down")) {
					scroll = list().clamp(scroll + (action.equals("scroll_up") ? -1 : 1));
					return true;
				}
				if (action.startsWith("choose:") || action.startsWith("preview:")) {
					final String style = action.substring(action.indexOf(':') + 1);
					if (!style.equals(selected) && available.containsKey(style)) {
						choose.accept(style);
						onClose2();
					}
					return true;
				}
			}
		}
		return super.mouseClicked2(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled2(double mouseX, double mouseY, double amount) {
		final double x = (mouseX - left()) / scale(), y = (mouseY - top()) / scale();
		if (x >= 8 && x < 352 && y >= PlatformStyleList.LIST_Y && y < PlatformStyleList.LIST_Y + PlatformStyleList.LIST_HEIGHT) {
			scroll = list().clamp(scroll - (int) Math.signum(amount));
			return true;
		}
		return super.mouseScrolled2(mouseX, mouseY, amount);
	}

	@Override
	public void onClose2() {
		if (surface != null) surface.remove(this);
		super.onClose2();
	}

	@Override
	public boolean isPauseScreen2() {
		return false;
	}

	private double scale() {
		return Math.max(.1, Math.min(1, Math.min((width - 24D) / WIDTH, (height - 24D) / HEIGHT)));
	}

	private double left() {
		return (width - WIDTH * scale()) / 2;
	}

	private double top() {
		return (height - HEIGHT * scale()) / 2;
	}
}
