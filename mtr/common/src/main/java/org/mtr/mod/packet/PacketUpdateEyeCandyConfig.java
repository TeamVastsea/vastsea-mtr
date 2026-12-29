package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockEyeCandy;

import javax.annotation.Nullable;

public final class PacketUpdateEyeCandyConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final String modelId;
	private final float translateX, translateY, translateZ;
	private final float rotateX, rotateY, rotateZ;
	private final boolean fullLight;

	public PacketUpdateEyeCandyConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		modelId = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		translateX = packetBufferReceiver.readFloat();
		translateY = packetBufferReceiver.readFloat();
		translateZ = packetBufferReceiver.readFloat();
		rotateX = packetBufferReceiver.readFloat();
		rotateY = packetBufferReceiver.readFloat();
		rotateZ = packetBufferReceiver.readFloat();
		fullLight = packetBufferReceiver.readBoolean();
	}

	public PacketUpdateEyeCandyConfig(BlockPos blockPos, @Nullable String modelId, float translateX, float translateY, float translateZ, float rotateX, float rotateY, float rotateZ, boolean fullLight) {
		this.blockPos = blockPos;
		this.modelId = modelId == null ? "" : modelId;
		this.translateX = translateX;
		this.translateY = translateY;
		this.translateZ = translateZ;
		this.rotateX = rotateX;
		this.rotateY = rotateY;
		this.rotateZ = rotateZ;
		this.fullLight = fullLight;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeUtf(modelId, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeFloat(translateX);
		packetBufferSender.writeFloat(translateY);
		packetBufferSender.writeFloat(translateZ);
		packetBufferSender.writeFloat(rotateX);
		packetBufferSender.writeFloat(rotateY);
		packetBufferSender.writeFloat(rotateZ);
		packetBufferSender.writeBoolean(fullLight);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockEyeCandy.BlockEntity) {
			((BlockEyeCandy.BlockEntity) entity).setData(modelId, translateX, translateY, translateZ, rotateX, rotateY, rotateZ, fullLight);
		}
	}
}
