package org.mtr.mod.render;

import net.minecraft.world.phys.HitResult;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

import org.mtr.core.data.Lift;
import org.mtr.core.data.LiftDirection;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArraySet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockLiftButtons;
import org.mtr.mod.block.BlockLiftTrackFloor;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.item.ItemLiftButtonsLinkModifier;

import java.util.Comparator;

public class RenderLiftButtons implements BlockEntityRenderer<BlockLiftButtons.BlockEntity>, IGui, IBlock {

	private static final int HOVER_COLOR = 0xFFFFAAAA;
	private static final int PRESSED_COLOR = 0xFFFF0000;
	private static final ResourceLocation BUTTON_TEXTURE = new ResourceLocation(Init.MOD_ID, "textures/block/lift_button.png");

	public RenderLiftButtons(BlockEntityRendererProvider.Context dispatcher) {
	}

	@Override
	public void render(BlockLiftButtons.BlockEntity blockEntity, float tickDelta, PoseStack matrices, MultiBufferSource buffers, int light, int overlay) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder1 -> render(blockEntity, tickDelta, graphicsHolder1, light, overlay));
	}

	public void render(BlockLiftButtons.BlockEntity blockEntity, float tickDelta, GraphicsContext graphicsHolder1, int light, int overlay) {
		final Level world = (blockEntity.getLevel() == null ? null : blockEntity.getLevel());
		if (world == null) {
			return;
		}

		final LocalPlayer clientPlayerEntity = Minecraft.getInstance().player;
		if (clientPlayerEntity == null) {
			return;
		}

		final BlockPos blockPos = blockEntity.getBlockPos();
		final BlockState blockState = world.getBlockState(blockPos);
		final Direction facing = (IBlock.getStatePropertySafe(blockState, IBlock.FACING));
		final boolean holdingLinker = org.mtr.mod.client.ClientRenderUtil.isHolding(clientPlayerEntity, item -> item instanceof ItemLiftButtonsLinkModifier || Block.byItem(item) instanceof BlockLiftButtons);

		final StoredMatrixTransformations storedMatrixTransformations1 = new StoredMatrixTransformations(blockPos.getX() + 0.5, blockPos.getY(), blockPos.getZ() + 0.5);

		// Array order: has down button, has up button, pressed down button, pressed up button
		final boolean[] buttonStates = {false, false, false, false};
		final ObjectArrayList<ObjectObjectImmutablePair<BlockPos, Lift>> sortedPositionsAndLifts = new ObjectArrayList<>();

		blockEntity.forEachTrackPosition(nativeTrackPosition -> {
			final BlockPos trackPosition = nativeTrackPosition;
			// Render track link if holding linker item
			if (world.getBlockState(trackPosition).getBlock() instanceof BlockLiftTrackFloor) {
				final Direction trackFacing = (IBlock.getStatePropertySafe(world, trackPosition, IBlock.FACING));
				renderLiftObjectLink(
						storedMatrixTransformations1, world,
						new Vec3(facing.getStepX() / 2F, 0.5, facing.getStepZ() / 2F),
						new Vec3(trackPosition.getX() - blockPos.getX() + trackFacing.getStepX() / 2F, trackPosition.getY() - blockPos.getY() + 0.5, trackPosition.getZ() - blockPos.getZ() + trackFacing.getStepZ() / 2F),
						holdingLinker
				);
			}

			// Figure out whether the up and down buttons should be rendered
			BlockLiftButtons.hasButtonsClient(trackPosition, buttonStates, (floorIndex, lift) -> {
				sortedPositionsAndLifts.add(new ObjectObjectImmutablePair<>(trackPosition, lift));
				final ObjectArraySet<LiftDirection> instructionDirections = lift.hasInstruction(floorIndex);
				instructionDirections.forEach(liftDirection -> {
					switch (liftDirection) {
						case DOWN:
							buttonStates[2] = true;
							break;
						case UP:
							buttonStates[3] = true;
							break;
					}
				});
			});
		});

		// Sort list and only render the two closest lifts
		sortedPositionsAndLifts.sort(Comparator.comparingInt(sortedPositionAndLift -> blockPos.distManhattan(sortedPositionAndLift.left())));

		// Check whether the player is looking at the top or bottom button
		final HitResult hitResult = Minecraft.getInstance().hitResult;
		final boolean lookingAtTopHalf;
		final boolean lookingAtBottomHalf;
		if (clientPlayerEntity.isSpectator() || hitResult == null || !IBlock.getStatePropertySafe(blockState, BlockLiftButtons.UNLOCKED)) {
			lookingAtTopHalf = false;
			lookingAtBottomHalf = false;
		} else {
			final Vec3 hitLocation = hitResult.getLocation();
			final double hitY = Mth.frac(hitLocation.y);
			final boolean inBlock = hitY < 0.5 && Init.newBlockPos(hitLocation.x, hitLocation.y, hitLocation.z).equals(blockPos);
			lookingAtTopHalf = inBlock && (!buttonStates[0] || hitY > 0.25);
			lookingAtBottomHalf = inBlock && (!buttonStates[1] || hitY < 0.25);
		}

		final StoredMatrixTransformations storedMatrixTransformations2 = storedMatrixTransformations1.copy();
		storedMatrixTransformations2.add(graphicsHolder -> {
			graphicsHolder.rotateYDegrees(-facing.toYRot());
			graphicsHolder.translate(0, 0, 0.4375 - SMALL_OFFSET);
		});

		// Render buttons
		if (buttonStates[0]) {
			MainRenderer.scheduleRender(BUTTON_TEXTURE, false, buttonStates[2] || lookingAtBottomHalf ? QueuedRenderLayer.LIGHT_TRANSLUCENT : QueuedRenderLayer.EXTERIOR, (graphicsHolder, offset) -> {
				storedMatrixTransformations2.transform(graphicsHolder, offset);
				IDrawing.drawTexture(graphicsHolder, -1.5F / 16, (buttonStates[1] ? 0.5F : 2.5F) / 16, 3F / 16, 3F / 16, 0, 0, 1, 1, facing, buttonStates[2] ? PRESSED_COLOR : lookingAtBottomHalf ? HOVER_COLOR : ARGB_GRAY, light);
				graphicsHolder.pop();
			});
		}
		if (buttonStates[1]) {
			MainRenderer.scheduleRender(BUTTON_TEXTURE, false, buttonStates[3] || lookingAtTopHalf ? QueuedRenderLayer.LIGHT_TRANSLUCENT : QueuedRenderLayer.EXTERIOR, (graphicsHolder, offset) -> {
				storedMatrixTransformations2.transform(graphicsHolder, offset);
				IDrawing.drawTexture(graphicsHolder, -1.5F / 16, (buttonStates[0] ? 4.5F : 2.5F) / 16, 3F / 16, 3F / 16, 0, 1, 1, 0, facing, buttonStates[3] ? PRESSED_COLOR : lookingAtTopHalf ? HOVER_COLOR : ARGB_GRAY, light);
				graphicsHolder.pop();
			});
		}

		// Render the floor display
		if (!sortedPositionsAndLifts.isEmpty()) {
			final int count = Math.min(2, sortedPositionsAndLifts.size());
			final float width = count == 1 ? 0.25F : 0.375F;

			final StoredMatrixTransformations storedMatrixTransformations3 = storedMatrixTransformations2.copy();
			storedMatrixTransformations3.add(graphicsHolder -> {
				graphicsHolder.rotateZDegrees(180);
				graphicsHolder.translate(-width / 2, 0, 0);
			});

			// Render the black background
			MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/black.png"), false, QueuedRenderLayer.EXTERIOR, (graphicsHolder, offset) -> {
				storedMatrixTransformations3.transform(graphicsHolder, offset);
				IDrawing.drawTexture(graphicsHolder, 0, -0.9375F, width, 0.40625F, Direction.UP, light);
				graphicsHolder.pop();
			});

			// Check if the two closest lifts are visually in order, based on the direction the buttons are facing
			final boolean reverseRendering = count > 1 && reverseRendering(facing.getCounterClockWise(), sortedPositionsAndLifts.get(0).left(), sortedPositionsAndLifts.get(1).left());
			for (int i = 0; i < count; i++) {
				final double x = ((reverseRendering ? count - i - 1 : i) + 0.5) * width / count;
				final StoredMatrixTransformations storedMatrixTransformations4 = storedMatrixTransformations3.copy();
				storedMatrixTransformations4.add(graphicsHolder -> graphicsHolder.translate(x, -0.875, -SMALL_OFFSET));
				RenderLifts.renderLiftDisplay(storedMatrixTransformations4, world, sortedPositionsAndLifts.get(i).right(), width / count, 0.3125F);
			}
		}
	}

	public static void renderLiftObjectLink(StoredMatrixTransformations storedMatrixTransformations, Level world, Vec3 position1, Vec3 position2, boolean holdingLinker) {
		if (holdingLinker) {
			MainRenderer.scheduleRender(QueuedRenderLayer.LINES, (graphicsHolder, offset) -> {
				storedMatrixTransformations.transform(graphicsHolder, offset);
				graphicsHolder.drawLineInWorld(
						(float) position1.x,
						(float) position1.y,
						(float) position1.z,
						(float) position2.x,
						(float) position2.y,
						(float) position2.z,
						ARGB_WHITE
				);
				graphicsHolder.pop();
			});
		}
	}

	private static boolean reverseRendering(Direction direction, BlockPos blockPos1, BlockPos blockPos2) {
		if (direction.getStepX() != 0) {
			return Math.signum(blockPos2.getX() - blockPos1.getX()) == direction.getStepX();
		} else if (direction.getStepZ() != 0) {
			return Math.signum(blockPos2.getZ() - blockPos1.getZ()) == direction.getStepZ();
		} else {
			return false;
		}
	}
}
