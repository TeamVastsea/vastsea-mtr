package org.mtr.mod.render.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

public final class GraphicsContext {

	VertexConsumer vertexConsumer;
	private int matrixPushes;

	final PoseStack matrixStack;
	final MultiBufferSource vertexConsumerProvider;
	final GuiGraphics drawContext;

	public GuiGraphics guiGraphics() {
		return drawContext;
	}

	public static int getDefaultLight() {
		return 0xF000F0;
	}

	public static void createInstanceSafe(@Nullable PoseStack matrixStack, @Nullable MultiBufferSource vertexConsumerProvider, Consumer<GraphicsContext> consumer) {
		createInstanceSafe(new GraphicsContext(matrixStack, vertexConsumerProvider), consumer);
	}

	public static void createInstanceSafe(GuiGraphics drawContext, Consumer<GraphicsContext> consumer) {
		createInstanceSafe(new GraphicsContext(drawContext), consumer);
	}

	private static void createInstanceSafe(GraphicsContext graphicsHolder, Consumer<GraphicsContext> consumer) {
		try {
			consumer.accept(graphicsHolder);
		} catch (Exception e) {
			RenderEngineLog.error(e);
		} finally {
			while (graphicsHolder.matrixPushes > 0) graphicsHolder.pop();
		}
	}

	private GraphicsContext(@Nullable PoseStack matrixStack, @Nullable MultiBufferSource vertexConsumerProvider) {
		this.matrixStack = matrixStack;
		this.vertexConsumerProvider = vertexConsumerProvider;
		drawContext = null;
		push();
	}

	private GraphicsContext(GuiGraphics drawContext) {
		this.matrixStack = drawContext.pose();
		this.vertexConsumerProvider = drawContext.bufferSource();
		this.drawContext = drawContext;
		push();
	}

	public void push() {
		if (matrixStack != null) {
			matrixStack.pushPose();
			matrixPushes++;
		}
	}

	public void pop() {
		if (matrixStack != null && matrixPushes > 0) {
			matrixStack.popPose();
			matrixPushes--;
		}
	}

	public void translate(double x, double y, double z) {
		if (matrixStack != null) {
			matrixStack.translate(x, y, z);
		}
	}

	public void scale(float x, float y, float z) {
		if (matrixStack != null) {
			matrixStack.scale(x, y, z);
		}
	}

	public void rotateXRadians(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.XP.rotation(angle));
		}
	}

	public void rotateYRadians(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.YP.rotation(angle));
		}
	}

	public void rotateZRadians(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.ZP.rotation(angle));
		}
	}

	public void rotateXDegrees(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.XP.rotationDegrees(angle));
		}
	}

	public void rotateYDegrees(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.YP.rotationDegrees(angle));
		}
	}

	public void rotateZDegrees(float angle) {
		if (matrixStack != null) {
			matrixStack.mulPose(Axis.ZP.rotationDegrees(angle));
		}
	}

	public Matrix4f copyPositionMatrix() {
		return matrixStack == null ? new Matrix4f() : new Matrix4f(matrixStack.last().pose());
	}

	public void drawText(Component mutableText, int x, int y, int color, boolean shadow, int light) {
		if (matrixStack != null) {
			final MultiBufferSource.BufferSource immediate = drawContext == null ? MultiBufferSource.immediate(Tesselator.getInstance().getBuilder()) : drawContext.bufferSource();
			getInstance().font.drawInBatch(mutableText, x, y, color, shadow, matrixStack.last().pose(), immediate, Font.DisplayMode.NORMAL, 0, light);
			if (drawContext == null) {
				immediate.endBatch();
			} else {
				drawContext.flush();
			}
		}
	}

	public void drawText(FormattedCharSequence orderedText, int x, int y, int color, boolean shadow, int light) {
		if (matrixStack != null) {
			final MultiBufferSource.BufferSource immediate = drawContext == null ? MultiBufferSource.immediate(Tesselator.getInstance().getBuilder()) : drawContext.bufferSource();
			getInstance().font.drawInBatch(orderedText, x, y, color, shadow, matrixStack.last().pose(), immediate, Font.DisplayMode.NORMAL, 0, light);
			if (drawContext == null) {
				immediate.endBatch();
			} else {
				drawContext.flush();
			}
		}
	}

	public void drawText(String text, int x, int y, int color, boolean shadow, int light) {
		if (matrixStack != null) {
			final MultiBufferSource.BufferSource immediate = drawContext == null ? MultiBufferSource.immediate(Tesselator.getInstance().getBuilder()) : drawContext.bufferSource();
			getInstance().font.drawInBatch(text, x, y, color, shadow, matrixStack.last().pose(), immediate, Font.DisplayMode.NORMAL, 0, light);
			if (drawContext == null) {
				immediate.endBatch();
			} else {
				drawContext.flush();
			}
		}
	}

	public void drawCenteredText(String text, int centerX, int y, int color) {
		if (drawContext != null) {
			drawContext.drawCenteredString(getInstance().font, text, centerX, y, color);
		}
	}

	public void drawCenteredText(Component text, int centerX, int y, int color) {
		if (drawContext != null) {
			drawContext.drawCenteredString(getInstance().font, text, centerX, y, color);
		}
	}

	public static int getTextWidth(Component mutableText) {
		return getInstance().font.width(mutableText);
	}

	public static int getTextWidth(FormattedCharSequence orderedText) {
		return getInstance().font.width(orderedText);
	}

	public static int getTextWidth(String text) {
		return getInstance().font.width(text);
	}

	public static List<FormattedCharSequence> wrapLines(Component mutableText, int width) {
		return getInstance().font.split(mutableText, width);
	}

	private static Minecraft getInstance() {
		return Minecraft.getInstance();
	}

	/**
	 * Always call before drawing lines or textures in the world.
	 */
	public void createVertexConsumer(RenderType renderLayer) {
		if (vertexConsumerProvider != null) {
			vertexConsumer = vertexConsumerProvider.getBuffer(renderLayer);
		}
	}

	/**
	 * Always call {@link GraphicsContext#createVertexConsumer(RenderType)} beforehand.
	 */
	public void drawLineInWorld(float x1, float y1, float z1, float x2, float y2, float z2, int color) {
		if (matrixStack != null && vertexConsumer != null) {
			Argb.unpack(color, (a, r, g, b) -> {
				final PoseStack.Pose entry = matrixStack.last();
				final Matrix4f matrix4f = entry.pose();
				final Matrix3f matrix3f = entry.normal();

				vertexConsumer.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).normal(matrix3f, 0, 1, 0).endVertex();
				vertexConsumer.vertex(matrix4f, x2, y2, z2).color(r, g, b, a).normal(matrix3f, 0, 1, 0).endVertex();
			});
		}
	}

	/**
	 * Always call {@link GraphicsContext#createVertexConsumer(RenderType)} beforehand.
	 */
	public void drawTextureInWorld(float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, float u1, float v1, float u2, float v2, Direction facing, int color, int light) {
		if (matrixStack != null && vertexConsumer != null) {
			Argb.unpack(color, (a, r, g, b) -> {
				final Vec3i vector3i = facing.getNormal();
				final int x = vector3i.getX();
				final int y = vector3i.getY();
				final int z = vector3i.getZ();

				final PoseStack.Pose entry = matrixStack.last();
				final Matrix4f matrix4f = entry.pose();
				final Matrix3f matrix3f = entry.normal();

				vertexConsumer.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).uv(u1, v2).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(matrix3f, x, y, z).endVertex();
				vertexConsumer.vertex(matrix4f, x2, y2, z2).color(r, g, b, a).uv(u2, v2).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(matrix3f, x, y, z).endVertex();
				vertexConsumer.vertex(matrix4f, x3, y3, z3).color(r, g, b, a).uv(u2, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(matrix3f, x, y, z).endVertex();
				vertexConsumer.vertex(matrix4f, x4, y4, z4).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(matrix3f, x, y, z).endVertex();
			});
		}
	}

	public void renderEntity(Entity entity, double x, double y, double z, float yaw, float tickDelta, int light) {
		if (matrixStack != null && vertexConsumerProvider != null) {
			getInstance().getEntityRenderDispatcher().render(entity, x, y, z, yaw, tickDelta, matrixStack, vertexConsumerProvider, light);
		}
	}
}
