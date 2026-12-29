package org.mtr.mod.render.engine.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import org.lwjgl.opengl.GL33;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import org.mtr.mod.render.engine.OptimizedModel;
import org.mtr.mod.render.engine.RenderLayerHelper;
import org.mtr.mod.render.engine.vertex.VertexAttributeState;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Properties regarding material. Set during model loading. Affects batching.
 */
public final class MaterialProperties {

	/**
	 * The texture to use. Null disables texture.
	 */
	private ResourceLocation texture;
	/**
	 * Name of the shader program. Must be loaded in ShaderManager.
	 */
	public final OptimizedModel.ShaderType shaderType;
	/**
	 * The vertex attribute values to use for those specified with VertAttrSrc MATERIAL.
	 */
	public final VertexAttributeState vertexAttributeState;
	/**
	 * If blending should be set up. True for entity_translucent_* and beacon_beam when translucent is true.
	 */
	public final boolean translucent;
	/**
	 * If depth buffer should be written to. False for beacon_beam when translucent is true, true for everything else.
	 */
	public final boolean writeDepthBuf;
	public final boolean cutoutHack;

	private static final Function<ResourceLocation, RenderType> ENTITY_TRANSLUCENT_CULL = Util.memoize((texture) -> RenderLayerHelper.createTriangles(
			"entity_translucent_cull_triangles",
			DefaultVertexFormat.NEW_ENTITY,
			256,
			true,
			true,
			RenderType.entityTranslucentCull(texture)
	));
	private static final BiFunction<ResourceLocation, Boolean, RenderType> BEACON_BEAM = Util.memoize((texture, translucent) -> RenderLayerHelper.createTriangles(
			"beacon_beam_triangles",
			DefaultVertexFormat.NEW_ENTITY,
			256,
			false,
			translucent,
			RenderType.beaconBeam(texture, translucent)
	));
	private static final Function<ResourceLocation, RenderType> ENTITY_CUTOUT = Util.memoize((texture) -> RenderLayerHelper.createTriangles(
			"entity_cutout_triangles",
			DefaultVertexFormat.NEW_ENTITY,
			256,
			true,
			false,
			RenderType.entityCutout(texture)
	));

	public MaterialProperties(OptimizedModel.ShaderType shaderType, ResourceLocation texture, @Nullable Integer color) {
		this.shaderType = shaderType;
		this.texture = texture;
		switch (shaderType) {
			default:
				translucent = false;
				writeDepthBuf = true;
				cutoutHack = false;
				vertexAttributeState = new VertexAttributeState(color, null);
				break;
			case TRANSLUCENT:
				translucent = true;
				writeDepthBuf = true;
				cutoutHack = false;
				vertexAttributeState = new VertexAttributeState(color, null);
				break;
			case CUTOUT_BRIGHT:
				translucent = false;
				writeDepthBuf = true;
				cutoutHack = false;
				vertexAttributeState = new VertexAttributeState(color, 15 << 4 | 15 << 20);
				break;
			case TRANSLUCENT_BRIGHT:
				translucent = true;
				writeDepthBuf = true;
				cutoutHack = false;
				vertexAttributeState = new VertexAttributeState(color, 15 << 4 | 15 << 20);
				break;
			case CUTOUT_GLOWING:
				translucent = false;
				writeDepthBuf = true;
				cutoutHack = true;
				vertexAttributeState = new VertexAttributeState(color, null);
				break;
			case TRANSLUCENT_GLOWING:
				translucent = true;
				writeDepthBuf = false;
				cutoutHack = false;
				vertexAttributeState = new VertexAttributeState(color, null);
				break;
		}
	}

	public void setupCompositeState() {
		RenderSystem.setShaderTexture(0, texture);

		// HACK: To make cutout transparency on beacon_beam work
		if (translucent || cutoutHack) {
			RenderSystem.enableBlend(); // TransparentState
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		} else {
			RenderSystem.disableBlend();
		}

		RenderSystem.enableDepthTest(); // DepthTestState
		RenderSystem.depthFunc(GL33.GL_LEQUAL);
		RenderSystem.enableCull();
		Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer(); // LightmapState
		Minecraft.getInstance().gameRenderer.overlayTexture().setupOverlayColor(); // OverlayState
		RenderSystem.depthMask(writeDepthBuf); // WriteMaskState
	}

	public RenderType getBlazeRenderType() {
		switch (shaderType) {
			case TRANSLUCENT:
			case TRANSLUCENT_BRIGHT:
				return ENTITY_TRANSLUCENT_CULL.apply(texture);
			case CUTOUT_GLOWING:
			case TRANSLUCENT_GLOWING:
				return BEACON_BEAM.apply(texture, translucent);
			default:
				return ENTITY_CUTOUT.apply(texture);
		}
	}

	public ResourceLocation getTexture() {
		return texture;
	}

	public void setTexture(ResourceLocation texture) {
		this.texture = texture;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof MaterialProperties)) {
			return false;
		}
		final MaterialProperties materialProperties = (MaterialProperties) object;
		return shaderType == materialProperties.shaderType &&
				Objects.equals(texture, materialProperties.texture) &&
				Objects.equals(vertexAttributeState, materialProperties.vertexAttributeState) &&
				translucent == materialProperties.translucent &&
				writeDepthBuf == materialProperties.writeDepthBuf &&
				cutoutHack == materialProperties.cutoutHack;
	}

	@Override
	public int hashCode() {
		return Objects.hash(shaderType, texture, vertexAttributeState, translucent, writeDepthBuf, cutoutHack);
	}
}
