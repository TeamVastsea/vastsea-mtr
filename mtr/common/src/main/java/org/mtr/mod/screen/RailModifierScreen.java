package org.mtr.mod.screen;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.render.engine.GuiBatch;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Rail;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.packet.PacketUpdateLastRailStyles;

import java.util.stream.Collectors;

public class RailModifierScreen extends MTRScreenBase implements IGui {

	private Rail.Shape shape;
	private double radius;
	private final int buttonsWidth;

	private final Rail rail;
	private final double maxRadius;
	private final MtrButton buttonShape;
	private final MtrButton buttonStyle;
	private final MtrButton buttonStyleFlip;
	private final MtrButton buttonMinus2;
	private final MtrButton buttonMinus1;
	private final MtrButton buttonMinus0;
	private final MtrButton buttonPlus0;
	private final MtrButton buttonPlus1;
	private final MtrButton buttonPlus2;
	private final ValidatedEditBox textFieldRadius;
	private final MutableComponent shapeText = TranslationProvider.GUI_MTR_RAIL_SHAPE.getMutableText();
	private final MutableComponent styleText = TranslationProvider.GUI_MTR_RAIL_STYLES.getMutableText();
	private final MutableComponent radiusText = TranslationProvider.GUI_MTR_RAIL_RADIUS.getMutableText();
	private final int xStart;

	public RailModifierScreen(String railId) {
		super();
		rail = MinecraftClientData.getInstance().railIdMap.get(railId);
		shape = rail == null ? Rail.Shape.QUADRATIC : rail.railMath.getShape();
		radius = rail == null ? 0 : rail.railMath.getVerticalRadius();
		maxRadius = rail == null ? 0 : rail.railMath.getMaxVerticalRadius();

		buttonShape = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal(""), button -> {
			shape = shape == Rail.Shape.QUADRATIC ? Rail.Shape.TWO_RADII : Rail.Shape.QUADRATIC;
			update(radius, true);
		});
		buttonStyle = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.translatable("selectWorld.edit"), button -> {
			if (rail != null) {
				net.minecraft.client.Minecraft.getInstance().setScreen(RailStyleSelectorScreen.create(rail));
			}
		});
		buttonStyleFlip = new MtrButton(0, 0, 0, SQUARE_SIZE, TranslationProvider.GUI_MTR_FLIP_STYLES.getMutableText(), button -> {
			if (rail != null) {
				final ObjectArrayList<String> styles = rail.getStyles().stream().map(style -> {
					final boolean isForwards = style.endsWith("_1");
					final boolean isBackwards = style.endsWith("_2");
					if (isForwards || isBackwards) {
						return style.substring(0, style.length() - 1) + (isForwards ? "2" : "1");
					} else {
						return style;
					}
				}).collect(Collectors.toCollection(ObjectArrayList::new));
				PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getInstance()).addRail(Rail.copy(rail, styles))));
				final LocalPlayer clientPlayerEntity = Minecraft.getInstance().player;
				if (clientPlayerEntity != null) {
					PacketNetwork.Client.sendPacketToServer(new PacketUpdateLastRailStyles(clientPlayerEntity.getUUID(), rail.getTransportMode(), styles));
				}
				net.minecraft.client.Minecraft.getInstance().setScreen(null);
			}
		});
		buttonMinus2 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-10"), button -> update(radius - 10, true));
		buttonMinus1 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-1"), button -> update(radius - 1, true));
		buttonMinus0 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-0.1"), button -> update(radius - 0.1, true));
		buttonPlus0 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+0.1"), button -> update(radius + 0.1, true));
		buttonPlus1 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+1"), button -> update(radius + 1, true));
		buttonPlus2 = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+10"), button -> update(radius + 10, true));
		textFieldRadius = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 256, ValidatedEditBox.TextCase.DEFAULT, "[^\\d\\.]", "0");
		xStart = Math.max(GraphicsContext.getTextWidth(shapeText), GraphicsContext.getTextWidth(radiusText)) + TEXT_PADDING * 2;
		buttonsWidth = SQUARE_SIZE * 12 + GraphicsContext.getTextWidth(styleText) + TEXT_PADDING * 2;
	}

	@Override
	protected void init() {
		super.init();

		IDrawing.setPositionAndWidth(buttonShape, xStart, 0, SQUARE_SIZE * 6);
		IDrawing.setPositionAndWidth(buttonStyle, xStart + buttonsWidth - SQUARE_SIZE * 6, 0, SQUARE_SIZE * 3);
		IDrawing.setPositionAndWidth(buttonStyleFlip, xStart + buttonsWidth - SQUARE_SIZE * 3, 0, SQUARE_SIZE * 3);
		IDrawing.setPositionAndWidth(buttonMinus2, xStart, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(buttonMinus1, xStart + SQUARE_SIZE * 2, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(buttonMinus0, xStart + SQUARE_SIZE * 4, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(buttonPlus0, xStart + buttonsWidth - SQUARE_SIZE * 6, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(buttonPlus1, xStart + buttonsWidth - SQUARE_SIZE * 4, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(buttonPlus2, xStart + buttonsWidth - SQUARE_SIZE * 2, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(textFieldRadius, 0, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, buttonsWidth - SQUARE_SIZE * 12 - TEXT_FIELD_PADDING);

		addRenderableWidget(buttonShape);
		addRenderableWidget(buttonStyle);
		addRenderableWidget(buttonStyleFlip);
		addRenderableWidget(buttonMinus2);
		addRenderableWidget(buttonMinus1);
		addRenderableWidget(buttonMinus0);
		addRenderableWidget(buttonPlus0);
		addRenderableWidget(buttonPlus1);
		addRenderableWidget(buttonPlus2);
		addRenderableWidget(textFieldRadius);

		textFieldRadius.setValue(String.valueOf(radius));
		textFieldRadius.setResponder(text -> {
			try {
				update(Double.parseDouble(text), true);
			} catch (Exception ignored) {
			}
		});
		update(radius, false);
	}

	@Override
	public void tick() {
		super.tick();
		textFieldRadius.tick();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		final GuiBatch guiDrawing = new GuiBatch(graphicsHolder);
		guiDrawing.beginDrawingRectangle();
		guiDrawing.drawRectangle(0, 0, width, shape == Rail.Shape.QUADRATIC ? SQUARE_SIZE : SQUARE_SIZE * 2 + TEXT_FIELD_PADDING, ARGB_BACKGROUND);
		guiDrawing.finishDrawingRectangle();
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawText(shapeText, TEXT_PADDING, TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(styleText, xStart + SQUARE_SIZE * 6 + TEXT_PADDING, TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		if (shape != Rail.Shape.QUADRATIC) {
			graphicsHolder.drawText(radiusText, TEXT_PADDING, SQUARE_SIZE + TEXT_PADDING + TEXT_FIELD_PADDING / 2, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void update(double newRadius, boolean sendPacket) {
		buttonShape.setMessage((shape == Rail.Shape.QUADRATIC ? TranslationProvider.GUI_MTR_RAIL_SHAPE_QUADRATIC : TranslationProvider.GUI_MTR_RAIL_SHAPE_TWO_RADII).getText());
		radius = Utilities.clamp(Utilities.round(newRadius, 2), 0, maxRadius);
		textFieldRadius.setX((shape == Rail.Shape.QUADRATIC ? width : xStart + SQUARE_SIZE * 6) + TEXT_FIELD_PADDING / 2);
		buttonMinus2.visible = shape != Rail.Shape.QUADRATIC;
		buttonMinus1.visible = shape != Rail.Shape.QUADRATIC;
		buttonMinus0.visible = shape != Rail.Shape.QUADRATIC;
		buttonPlus0.visible = shape != Rail.Shape.QUADRATIC;
		buttonPlus1.visible = shape != Rail.Shape.QUADRATIC;
		buttonPlus2.visible = shape != Rail.Shape.QUADRATIC;
		buttonMinus2.active = radius > 0;
		buttonMinus1.active = radius > 0;
		buttonMinus0.active = radius > 0;
		buttonPlus0.active = radius < maxRadius;
		buttonPlus1.active = radius < maxRadius;
		buttonPlus2.active = radius < maxRadius;

		try {
			if (Double.parseDouble(textFieldRadius.getValue()) != radius) {
				textFieldRadius.setValue(String.valueOf(radius));
			}
		} catch (Exception ignored) {
		}
		if (sendPacket) {
			PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getInstance()).addRail(Rail.copy(rail, shape, radius))));
		}
	}
}
