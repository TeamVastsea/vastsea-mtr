package org.mtr.mod.screen;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import net.minecraft.client.gui.components.AbstractWidget;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockTrainScheduleSensor;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateTrainScheduleSensorConfig;

public class TrainScheduleSensorScreen extends TrainSensorScreenBase {

	private final int seconds;
	private final boolean realtimeOnly;
	private final MtrCheckbox realtimeOnlyCheckbox;

	private static final int MAX_SECONDS_LENGTH = 5;
	private static final int DEFAULT_SECONDS = 10;

	public TrainScheduleSensorScreen(BlockPos pos, BlockTrainScheduleSensor.BlockEntity blockEntity) {
		super(pos, false, new ObjectObjectImmutablePair<>(new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_SECONDS_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d-]", null), TranslationProvider.GUI_MTR_TRAIN_SCHEDULE_SENSOR.getMutableText()));

		final ClientLevel clientWorld = Minecraft.getInstance().level;
		if (clientWorld == null) {
			seconds = DEFAULT_SECONDS;
			realtimeOnly = false;
		} else {
			seconds = blockEntity.getSeconds();
			realtimeOnly = blockEntity.getRealtimeOnly();
		}

		realtimeOnlyCheckbox = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		realtimeOnlyCheckbox.setMessage(TranslationProvider.GUI_MTR_REALTIME_ONLY.getText());
	}

	@Override
	protected void init() {
		super.init();
		textFields[0].setValue(String.valueOf(seconds));
		IDrawing.setPositionAndWidth(realtimeOnlyCheckbox, SQUARE_SIZE, SQUARE_SIZE * 2 + TEXT_HEIGHT + TEXT_PADDING + TEXT_FIELD_PADDING, PANEL_WIDTH);
		realtimeOnlyCheckbox.setChecked(realtimeOnly);
		addRenderableWidget(realtimeOnlyCheckbox);
	}

	@Override
	protected void sendUpdate(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly) {
		int secondsParsed = DEFAULT_SECONDS;
		try {
			secondsParsed = Integer.parseInt(textFields[0].getValue());
		} catch (Exception ignored) {
		}
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateTrainScheduleSensorConfig(blockPos, filterRouteIds, stoppedOnly, movingOnly, secondsParsed, realtimeOnlyCheckbox.selected()));
	}
}
