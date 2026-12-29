package org.mtr.mod.render.engine;

import net.minecraft.client.renderer.RenderType;

import com.mojang.blaze3d.vertex.VertexFormat;

public final class RenderLayerHelper {

	public static RenderType createTriangles(String name, VertexFormat vertexFormat, int expectedBufferSize, boolean hasCrumbling, boolean translucent, RenderType renderLayerForPhase) {
		return RenderType.create(
				name,
				vertexFormat,
				com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES,
				expectedBufferSize,
				hasCrumbling,
				translucent,
				((RenderType.CompositeRenderType) renderLayerForPhase).state
		);
	}

	public static RenderType createQuads(String name, VertexFormat vertexFormat, int expectedBufferSize, boolean hasCrumbling, boolean translucent, RenderType renderLayerForPhase) {
		return RenderType.create(
				name,
				vertexFormat,
				com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
				expectedBufferSize,
				hasCrumbling,
				translucent,
				((RenderType.CompositeRenderType) renderLayerForPhase).state
		);
	}
}
