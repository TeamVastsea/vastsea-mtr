package org.mtr.mod.render;

import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.OptimizedModel;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mod.resource.RenderStage;

import java.util.Objects;

public final class ObjBatchKey {

	public final Identifier texture;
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
