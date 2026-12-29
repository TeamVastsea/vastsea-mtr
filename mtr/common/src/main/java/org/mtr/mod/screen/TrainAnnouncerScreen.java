package org.mtr.mod.screen;

import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GuiBatch;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockTrainAnnouncer;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateTrainAnnouncerConfig;
import org.mtr.mod.resource.CustomResourceTools;

import java.util.Collections;

public class TrainAnnouncerScreen extends TrainSensorScreenBase {

	private final String initialMessage;
	private final String initialSoundId;
	private final int initialDelay;
	private final DashboardList availableSoundsList;

	private static final int MAX_MESSAGE_LENGTH = 256;
	private static final int MAX_DELAY_LENGTH = 3;

	public TrainAnnouncerScreen(BlockPos pos, BlockTrainAnnouncer.BlockEntity blockEntity) {
		super(pos, true,
				new ObjectObjectImmutablePair<>(new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_MESSAGE_LENGTH, ValidatedEditBox.TextCase.DEFAULT, null, null), TranslationProvider.GUI_MTR_ANNOUNCEMENT_MESSAGE.getMutableText()),
				new ObjectObjectImmutablePair<>(new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_MESSAGE_LENGTH, ValidatedEditBox.TextCase.DEFAULT, null, null), TranslationProvider.GUI_MTR_SOUND_FILE.getMutableText()),
				new ObjectObjectImmutablePair<>(new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_DELAY_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "\\D", null), TranslationProvider.GUI_MTR_ANNOUNCEMENT_DELAY.getMutableText())
		);

		final ClientLevel clientWorld = Minecraft.getInstance().level;
		if (clientWorld != null) {
			initialMessage = blockEntity.getMessage();
			initialSoundId = blockEntity.getSoundId();
			initialDelay = blockEntity.getDelay();
		} else {
			initialMessage = "";
			initialSoundId = "";
			initialDelay = 0;
		}

		availableSoundsList = new DashboardList((data, color) -> {
			final String soundId = CustomResourceTools.formatIdentifierString(data.getName(true));
			if (!soundId.isEmpty() && clientWorld != null && Minecraft.getInstance().player != null) {
				clientWorld.playLocalSound(pos, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new ResourceLocation(soundId)), SoundSource.BLOCKS, 1000000, 1, false);
			}
		}, null, null, null, (data, color) -> {
			textFields[1].setValue(data.getName(true));
			setListVisibility(false);
		}, null, null, () -> "", text -> {
		}, false);

		final ObjectArrayList<DashboardListItem> soundIds = new ObjectArrayList<>();
		Minecraft.getInstance().getSoundManager().getAvailableSounds().forEach(identifier -> soundIds.add(new DashboardListItem(0, identifier.toString(), ARGB_BACKGROUND)));
		Collections.sort(soundIds);
		availableSoundsList.setData(soundIds, true, false, false, false, true, false);
	}

	@Override
	protected void init() {
		super.init();
		textFields[0].setValue(initialMessage);
		textFields[1].setValue(initialSoundId);
		textFields[2].setValue(String.valueOf(initialDelay));

		setListVisibility(false);
		availableSoundsList.y = SQUARE_SIZE * 2 + TEXT_HEIGHT + TEXT_PADDING + TEXT_FIELD_PADDING;
		availableSoundsList.height = height - availableSoundsList.y - SQUARE_SIZE;
		availableSoundsList.width = (width - SQUARE_SIZE * 2) * 2 / 3;
		availableSoundsList.init(this::addRenderableWidget);
	}

	@Override
	public void tick() {
		super.tick();
		availableSoundsList.tick();
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			if (Utilities.isBetween(mouseX, textFields[1].getX(), textFields[1].getX() + textFields[1].getWidth()) && Utilities.isBetween(mouseY, textFields[1].getY(), textFields[1].getY() + textFields[1].getHeight())) {
				setListVisibility(true);
			} else if (!Utilities.isBetween(mouseX, availableSoundsList.x, availableSoundsList.x + availableSoundsList.width) || !Utilities.isBetween(mouseY, availableSoundsList.y, availableSoundsList.y + availableSoundsList.height)) {
				setListVisibility(false);
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		availableSoundsList.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		availableSoundsList.mouseScrolled(mouseX, mouseY, amount);
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	protected void renderAdditional(GraphicsContext graphicsHolder) {
		final GuiBatch guiDrawing = new GuiBatch(graphicsHolder);
		guiDrawing.beginDrawingRectangle();
		guiDrawing.drawRectangle(availableSoundsList.x, availableSoundsList.y, availableSoundsList.x + availableSoundsList.width, availableSoundsList.y + availableSoundsList.height, ARGB_BACKGROUND);
		guiDrawing.finishDrawingRectangle();
		availableSoundsList.render(graphicsHolder);
	}

	@Override
	protected void sendUpdate(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly) {
		int delay = 0;
		try {
			delay = Integer.parseInt(textFields[2].getValue());
		} catch (Exception ignored) {
		}
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateTrainAnnouncerConfig(blockPos, filterRouteIds, stoppedOnly, movingOnly, textFields[0].getValue(), textFields[1].getValue(), delay));
	}

	private void setListVisibility(boolean visible) {
		availableSoundsList.x = visible ? (width - SQUARE_SIZE * 2) / 3 + SQUARE_SIZE : width;
	}
}
