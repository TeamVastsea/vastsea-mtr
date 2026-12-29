package org.mtr.mod.render.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import net.minecraft.resources.ResourceLocation;

public final class GuiBatch {

	private VertexConsumer vertexConsumer;
	private GuiGraphics drawContext;
	private BufferBuilder bufferBuilder;
	private Matrix4f matrix;
	private final GraphicsContext graphicsHolder;

	public GuiBatch(GraphicsContext graphicsHolder) {
		this.graphicsHolder = graphicsHolder;
	}

	public void beginDrawingRectangle() {
		matrix = graphicsHolder.matrixStack == null ? null : graphicsHolder.matrixStack.last().pose();
		vertexConsumer = graphicsHolder.vertexConsumerProvider == null ? null : graphicsHolder.vertexConsumerProvider.getBuffer(RenderType.gui());
		drawContext = graphicsHolder.drawContext;
	}

	public void drawRectangle(double x1, double y1, double x2, double y2, int color) {
		if (matrix != null && vertexConsumer != null && drawContext != null) {
			Argb.unpack(color, (a, r, g, b) -> {
				vertexConsumer.vertex(matrix, (float) x1, (float) y1, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x1, (float) y2, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x2, (float) y2, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x2, (float) y1, 0).color(r, g, b, a).endVertex();
			});
		}
	}

	public void drawRectangle(double x1, double y1, double x2, double y2, double x3, double y3, double x4, double y4, int color) {
		if (matrix != null && vertexConsumer != null && drawContext != null) {
			Argb.unpack(color, (a, r, g, b) -> {
				vertexConsumer.vertex(matrix, (float) x1, (float) y1, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x2, (float) y2, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x3, (float) y3, 0).color(r, g, b, a).endVertex();
				vertexConsumer.vertex(matrix, (float) x4, (float) y4, 0).color(r, g, b, a).endVertex();
			});
		}
	}

	public void finishDrawingRectangle() {
		if (vertexConsumer != null && drawContext != null) {
			drawContext.flush();
		}
	}

	public void beginDrawingTexture(ResourceLocation identifier) {
		matrix = graphicsHolder.matrixStack == null ? null : graphicsHolder.matrixStack.last().pose();
		bufferBuilder = Tesselator.getInstance().getBuilder();
		RenderSystem.setShaderTexture(0, identifier);
		RenderSystem.enableDepthTest();
		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		bufferBuilder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
	}

	public void drawTexture(double x1, double y1, double x2, double y2, float u1, float v1, float u2, float v2) {
		if (matrix != null && bufferBuilder != null) {
			bufferBuilder.vertex(matrix, (float) x1, (float) y1, 0).uv(u1, v1).endVertex();
			bufferBuilder.vertex(matrix, (float) x1, (float) y2, 0).uv(u1, v2).endVertex();
			bufferBuilder.vertex(matrix, (float) x2, (float) y2, 0).uv(u2, v2).endVertex();
			bufferBuilder.vertex(matrix, (float) x2, (float) y1, 0).uv(u2, v1).endVertex();
		}
	}

	public void finishDrawingTexture() {
		BufferUploader.drawWithShader(bufferBuilder.end());
	}
}
