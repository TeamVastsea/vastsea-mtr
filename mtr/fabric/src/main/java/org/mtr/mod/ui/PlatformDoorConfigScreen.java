package org.mtr.mod.ui;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.InitClient;
import org.mtr.mod.packet.PacketUpdatePlatformDoorSettings;
import org.mtr.mod.render.MainRenderer;

import java.util.*;

/** The layout, labels and hit regions live in settings.mtrui. Java only supplies data and actions. */
public final class PlatformDoorConfigScreen extends ScreenExtension {
	static final int WIDTH = 320, HEIGHT = 158;
	private final BlockPos pos;
	private final boolean apg;
	private String style;
	private int direction;
	private UiRuntime.PreparedPage prepared;
	private UiSurface<Void> surface;

	public PlatformDoorConfigScreen(BlockPos pos, String style, int direction, boolean apg) {
		this.pos = pos;
		this.style = style;
		this.direction = Math.max(0, Math.min(3, direction));
		this.apg = apg;
	}

	@Override
	public void render(GraphicsHolder graphics, int mouseX, int mouseY, float delta) {
		renderBackground(graphics);
		final UiRuntime.PreparedPage next = PlatformUiSystem.settingsPage();
		if (next != prepared) {
			if (surface != null) surface.remove(this);
			prepared = next;
			surface = next == null ? null : next.createScreenSurface(WIDTH, HEIGHT);
		}
		final double scale = scale();
		final float x = (float) ((width - WIDTH * scale) / 2), y = (float) ((height - HEIGHT * scale) / 2);
		final String hover = surface == null ? null : surface.hit(this, (mouseX - x) / scale, (mouseY - y) / scale);
		final Identifier texture = surface == null ? null : surface.sample(this, WIDTH, MainRenderer.getTimerMillis(), (state, inputs) -> {
			final Map<String, String> available = styles(apg, style);
			final Map<String, Object> settings = new HashMap<>();
			settings.put("apg", apg);
			settings.put("hover", hover == null ? "" : hover);
			settings.put("title", label(apg ? "apg" : "psd"));
			settings.put("styleLabel", label("style"));
			settings.put("directionLabel", label("direction"));
			settings.put("choices", Arrays.asList(label("none"), label("left"), label("right"), label("both")));
			settings.put("saveLabel", label("apply"));
			settings.put("cancelLabel", label("cancel"));
			settings.put("chooseLabel", label("choose"));
			settings.put("style", available.get(style));
			settings.put("styleId", style);
			settings.put("index", (long) new ArrayList<>(available.keySet()).indexOf(style) + 1);
			settings.put("count", (long) available.size());
			settings.put("direction", (long) direction);
			inputs.put("settings", settings);
		});
		if (texture == null) {
			graphics.drawCenteredText(label("loading"), width / 2, height / 2, 0xffffffff);
			return;
		}
		final GuiDrawing drawing = new GuiDrawing(graphics);
		drawing.beginDrawingTexture(texture);
		drawing.drawTexture(x, y, x + (float) (WIDTH * scale), y + (float) (HEIGHT * scale), 0, 0, 1, 1);
		drawing.finishDrawingTexture();
		UiNativeText.draw(graphics, surface.displayedCommands(this), x, y, (float) scale);
	}

	@Override
	public boolean mouseClicked2(double mouseX, double mouseY, int button) {
		if (button != 0 || surface == null) return false;
		final double scale = scale();
		final String action = surface.hit(this, (mouseX - (width - WIDTH * scale) / 2) / scale, (mouseY - (height - HEIGHT * scale) / 2) / scale);
		if (action == null) return false;
		switch (action) {
			case "choose_style":
				surface.remove(this);
				MinecraftClient.getInstance().openScreen(new Screen(new PlatformDoorStyleSelectionScreen(this, apg, style, direction, selected -> style = selected)));
				break;
			case "none": direction = 0; break;
			case "left": direction = 1; break;
			case "right": direction = 2; break;
			case "both": direction = 3; break;
			case "save":
				InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdatePlatformDoorSettings(pos, style, direction));
				onClose2();
				break;
			case "cancel": onClose2(); break;
			default: return false;
		}
		return true;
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

	static Map<String, String> styles(boolean apg, String style) {
		final Map<String, String> available = PlatformUiSystem.availableStyles(apg);
		if (!available.containsKey(style)) available.put(style, label("missing"));
		available.computeIfPresent(org.mtr.mod.block.PlatformDoorSettings.DEFAULT_STYLE, (id, name) -> label("default"));
		return available;
	}

	static String label(String id) {
		return TextHelper.translatable("gui.mtr.platform_door." + id).getString();
	}

	private double scale() {
		return Math.max(.1, Math.min(1, Math.min((width - 24D) / WIDTH, (height - 42D) / HEIGHT)));
	}
}
