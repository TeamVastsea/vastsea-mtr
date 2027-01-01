package org.mtr.mod.ui;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.holder.ClientWorld;
import org.mtr.mapping.holder.Direction;
import org.mtr.mapping.mapper.DirectionHelper;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.block.PlatformDoorSettings;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.screen.DashboardListItem;
import org.mtr.mod.screen.DashboardListSelectorScreen;
import org.mtr.mod.data.IGui;
import org.mtr.core.data.Platform;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mod.packet.PacketUpdatePlatformDoorSettings;
import org.mtr.mod.render.MainRenderer;

import java.util.*;

/** The layout, labels and hit regions live in settings.mtrui. Java only supplies data and actions. */
public final class PlatformDoorConfigScreen extends ScreenExtension {
	static final int WIDTH = 320, HEIGHT = 230;
	private final BlockPos pos;
	private final boolean apg;
	private final String previewVariant;
	private String style;
	private int direction;
	private long platformId;
	private final LongAVLTreeSet routeIds;
	private UiRuntime.PreparedPage prepared;
	private UiSurface<Void> surface;

	public PlatformDoorConfigScreen(BlockPos pos, String style, int direction, boolean apg, String previewVariant, long platformId, Set<Long> routeIds) {
		this.pos = pos;
		this.style = style;
		this.direction = Math.max(0, Math.min(3, direction));
		this.apg = apg;
		this.previewVariant = previewVariant;
		this.platformId = platformId;
		this.routeIds = new LongAVLTreeSet(routeIds);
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
			settings.put("platformLabel", label("platform"));
			settings.put("routeLabel", label("routes"));
			final Platform platform = MinecraftClientData.getInstance().platformIdMap.get(platformId);
			settings.put("platformSelection", platformId == 0 ? label("automatic") : platform == null ? Long.toString(platformId) : platformName(platform));
			settings.put("routeSelection", routeIds.isEmpty() ? label("all_routes") : label("selected") + " " + routeIds.size());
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
				MinecraftClient.getInstance().openScreen(new Screen(new PlatformDoorStyleSelectionScreen(this, apg, previewVariant, style, direction, previewAspect(), previewPlatform(), new TreeSet<>(routeIds), selected -> style = selected)));
				break;
			case "choose_platform":
				choosePlatform();
				break;
			case "choose_routes":
				chooseRoutes();
				break;
			case "none": direction = 0; break;
			case "left": direction = 1; break;
			case "right": direction = 2; break;
			case "both": direction = 3; break;
			case "save":
				InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdatePlatformDoorSettings(pos, style, direction, platformId, new TreeSet<>(routeIds)));
				onClose2();
				break;
			case "cancel": onClose2(); break;
			default: return false;
		}
		return true;
	}

	private float previewAspect() {
		final ClientWorld clientWorld = MinecraftClient.getInstance().getWorldMapped();
		if (clientWorld == null) return 4F;
		final World world = new World(clientWorld.data);
		final Direction facing = IBlock.getStatePropertySafe(world.getBlockState(pos), DirectionHelper.FACING);
		final int blocks = 1 + PlatformDoorSettings.span(world, pos, facing, true) + PlatformDoorSettings.span(world, pos, facing, false);
		return apg ? Math.max(1, blocks - 1) / .25F : (blocks - .25F / 16) / (7F / 16);
	}

	private long previewPlatform() {
		if (platformId != 0) return platformId;
		final ClientWorld clientWorld = MinecraftClient.getInstance().getWorldMapped();
		if (clientWorld == null) return 0;
		final World world = new World(clientWorld.data);
		final Direction facing = IBlock.getStatePropertySafe(world.getBlockState(pos), DirectionHelper.FACING);
		final int left = PlatformDoorSettings.span(world, pos, facing, true), right = PlatformDoorSettings.span(world, pos, facing, false);
		final long[] detected = {0};
		PlatformUiSystem.findPlatform(pos.offset(facing.rotateYClockwise(), (left + right) / 2 - left).down(apg ? 2 : 3), 0, platform -> detected[0] = platform.getId());
		return detected[0];
	}

	private static String platformName(Platform platform) {
		return IGui.formatStationName(platform.getStationName()) + " " + platform.getName();
	}

	private void choosePlatform() {
		final ObjectArrayList<DashboardListItem> platforms = new ObjectArrayList<>();
		MinecraftClientData.getInstance().platformIdMap.values().forEach(platform ->
				platforms.add(new DashboardListItem(platform.getId(), platformName(platform), 0)));
		if (platformId != 0 && platforms.stream().noneMatch(item -> item.id == platformId)) {
			platforms.add(new DashboardListItem(platformId, Long.toString(platformId), 0));
		}
		Collections.sort(platforms);
		final LongAVLTreeSet selected = new LongAVLTreeSet();
		if (platformId != 0) selected.add(platformId);
		surface.remove(this);
		MinecraftClient.getInstance().openScreen(new Screen(new DashboardListSelectorScreen(() -> {
			final long next = selected.isEmpty() ? 0 : selected.firstLong();
			if (next != platformId) routeIds.clear();
			platformId = next;
		}, new ObjectImmutableList<>(platforms), selected, true, false, this)));
	}

	private void chooseRoutes() {
		final ObjectArrayList<DashboardListItem> routes = new ObjectArrayList<>();
		MinecraftClientData.getInstance().simplifiedRoutes.stream()
				.filter(route -> platformId == 0 || route.getPlatformIndex(platformId) >= 0 || routeIds.contains(route.getId()))
				.sorted().forEach(route -> {
					final String destination = route.getPlatforms().isEmpty() ? "" : route.getPlatforms().get(route.getPlatforms().size() - 1).getStationName();
					routes.add(new DashboardListItem(route.getId(), IGui.formatStationName(route.getName() + " · " + destination), route.getColor()));
				});
		for (long id : routeIds) {
			if (routes.stream().noneMatch(item -> item.id == id)) routes.add(new DashboardListItem(id, Long.toString(id), 0));
		}
		surface.remove(this);
		MinecraftClient.getInstance().openScreen(new Screen(new DashboardListSelectorScreen(new ObjectImmutableList<>(routes), routeIds, false, false, this)));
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
