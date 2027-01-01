package org.mtr.mod.render;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.DirectionHelper;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.block.BlockPSDTop;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.block.PlatformDoorSettings;
import org.mtr.mod.ui.PlatformUiSystem;
import org.mtr.mod.client.DynamicTextureCache;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;

import java.util.Set;

public abstract class RenderRouteBase<T extends BlockPSDTop.BlockEntityBase> extends BlockEntityRenderer<T> implements IGui, IBlock {

	protected final float topPadding;
	protected final float bottomPadding;
	protected final float sidePadding;
	private final float z;
	private final boolean transparentWhite;
	private final int platformSearchYOffset;
	private final IntegerProperty arrowDirectionProperty;

	public RenderRouteBase(Argument dispatcher, float z, float topPadding, float bottomPadding, float sidePadding, boolean transparentWhite, int platformSearchYOffset, IntegerProperty arrowDirectionProperty) {
		super(dispatcher);
		this.z = z / 16;
		this.topPadding = topPadding / 16;
		this.bottomPadding = bottomPadding / 16;
		this.sidePadding = sidePadding / 16;
		this.transparentWhite = transparentWhite;
		this.platformSearchYOffset = platformSearchYOffset;
		this.arrowDirectionProperty = arrowDirectionProperty;
	}

	@Override
	public final void render(T entity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
		final World world = entity.getWorld2();
		if (world == null) {
			return;
		}

		final BlockPos blockPos = entity.getPos2();
		final BlockState state = world.getBlockState(blockPos);
		final Direction facing = IBlock.getStatePropertySafe(state, DirectionHelper.FACING);

		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(0.5 + entity.getPos2().getX(), entity.getPos2().getY(), 0.5 + entity.getPos2().getZ());
		storedMatrixTransformations.add(graphicsHolderNew -> graphicsHolderNew.rotateYDegrees(-facing.asRotation()));

		renderAdditionalUnmodified(storedMatrixTransformations.copy(), state, facing, light);

		final int leftBlocks = PlatformDoorSettings.span(world, blockPos, facing, true);
		final int rightBlocks = PlatformDoorSettings.span(world, blockPos, facing, false);
		final BlockPos anchor = blockPos.offset(facing.rotateYCounterclockwise(), leftBlocks);
		final BlockState anchorState = world.getBlockState(anchor);
		final String style = PlatformDoorSettings.style(world, anchor);
		final Set<Long> routeIds = PlatformDoorSettings.routeIds(world, anchor);
		final Vector3d camera = MinecraftClient.getInstance().getGameRendererMapped().getCamera().getPos();
		final double distance = Math.sqrt(Math.pow(camera.getXMapped() - blockPos.getX() - .5, 2) + Math.pow(camera.getYMapped() - blockPos.getY() - .5, 2) + Math.pow(camera.getZMapped() - blockPos.getZ() - .5, 2));
		final double projected = Math.max(1, MinecraftClient.getInstance().getWindow().getFramebufferHeight()) * (1 - topPadding - bottomPadding) / Math.max(.1, distance);
		PlatformUiSystem.findPlatform(anchor.offset(facing.rotateYClockwise(), (leftBlocks + rightBlocks) / 2).down(platformSearchYOffset), PlatformDoorSettings.platformId(world, anchor), platform -> {
			final long platformId = platform.getId();

			storedMatrixTransformations.add(graphicsHolderNew -> {
				graphicsHolderNew.translate(0, 1, 0);
				graphicsHolderNew.rotateZDegrees(180);
				graphicsHolderNew.translate(-0.5, -getAdditionalOffset(state), z);
			});

			final int color = getShadingColor(facing, ARGB_WHITE);
			final PlatformDoorSettings.DisplayType renderType = PlatformDoorSettings.displayType(world, anchor, anchorState);

			if ((renderType == PlatformDoorSettings.DisplayType.ARROW || renderType == PlatformDoorSettings.DisplayType.ROUTE) && leftBlocks + rightBlocks > 0) {
				final float width = leftBlocks + rightBlocks + 1 - sidePadding * 2;
				final float height = 1 - topPadding - bottomPadding;
				final int arrowDirection = IBlock.getStatePropertySafe(anchorState, arrowDirectionProperty);

				final Identifier identifier;
				final String variant = renderType.variant(!transparentWhite);
				if (PlatformUiSystem.hasDisplay(style, variant)) {
					identifier = PlatformUiSystem.texture(style, variant, platformId, routeIds, arrowDirection, width / height, projected);
				} else if (renderType == PlatformDoorSettings.DisplayType.ARROW) {
					identifier = DynamicTextureCache.instance.getDirectionArrow(platformId, (arrowDirection & 0b01) > 0, (arrowDirection & 0b10) > 0, HorizontalAlignment.CENTER, true, 0.25F, width / height, ARGB_WHITE, ARGB_BLACK, transparentWhite ? ARGB_WHITE : 0, routeIds).identifier;
				} else {
					identifier = DynamicTextureCache.instance.getRouteMap(platformId, false, arrowDirection == 2, width / height, transparentWhite, routeIds).identifier;
				}

				if (identifier != null) MainRenderer.scheduleRender(identifier, false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
					storedMatrixTransformations.transform(graphicsHolderNew, offset);
					IDrawing.drawTexture(graphicsHolderNew, leftBlocks == 0 ? sidePadding : 0, topPadding, 0, 1 - (rightBlocks == 0 ? sidePadding : 0), 1 - bottomPadding, 0, (leftBlocks - (leftBlocks == 0 ? 0 : sidePadding)) / width, 0, (width - rightBlocks + (rightBlocks == 0 ? 0 : sidePadding)) / width, 1, facing.getOpposite(), color, light);
					graphicsHolderNew.pop();
				});
			}

			renderAdditional(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing.getOpposite(), color, light, style, routeIds, projected);
		});
	}

	@Override
	public boolean rendersOutsideBoundingBox2(T blockEntity) {
		return true;
	}

	protected void renderAdditionalUnmodified(StoredMatrixTransformations storedMatrixTransformations, BlockState state, Direction facing, int light) {
	}

	protected float getAdditionalOffset(BlockState state) {
		return 0;
	}

	protected boolean isLeft(BlockState state) {
		return IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.LEFT;
	}

	protected boolean isRight(BlockState state) {
		return IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.RIGHT;
	}


	protected abstract void renderAdditional(StoredMatrixTransformations storedMatrixTransformations, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light, String style, Set<Long> routeIds, double projected);

	public static int getShadingColor(Direction facing, int grayscaleColorByte) {
		final int colorByte = Math.round((grayscaleColorByte & 0xFF) * (facing.getAxis() == Axis.X ? 0.75F : 1));
		return ARGB_BLACK | ((colorByte << 16) + (colorByte << 8) + colorByte);
	}

}
