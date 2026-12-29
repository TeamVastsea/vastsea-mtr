package org.mtr.mod.render;

import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.OptimizedModel;
import org.mtr.mod.render.engine.batch.MaterialProperties;
import org.mtr.mod.resource.RenderStage;

import java.util.Objects;

public final class ObjBatchKey {

	public final ResourceLocation texture;
	public final RenderStage renderStage;
	public final OptimizedModel.ShaderType shaderType;
	public final boolean translucent;
	public final boolean disableDistanceFog;
	private final MaterialProperties materialProperties;

	public ObjBatchKey(RenderStage renderStage, MaterialProperties materialProperties) {
		this(renderStage, materialProperties, false);
	}

	public ObjBatchKey(RenderStage renderStage, MaterialProperties materialProperties, boolean disableDistanceFog) {
		this.texture = materialProperties.getTexture();
		this.renderStage = renderStage;
		this.shaderType = materialProperties.shaderType;
		this.translucent = materialProperties.translucent;
		this.disableDistanceFog = disableDistanceFog;
		this.materialProperties = materialProperties;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof ObjBatchKey)) {
			return false;
		}
		final ObjBatchKey that = (ObjBatchKey) object;
		return renderStage == that.renderStage && disableDistanceFog == that.disableDistanceFog && Objects.equals(materialProperties, that.materialProperties);
	}

	@Override
	public int hashCode() {
		return Objects.hash(renderStage, materialProperties, disableDistanceFog);
	}
}
