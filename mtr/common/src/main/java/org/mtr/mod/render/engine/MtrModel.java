package org.mtr.mod.render.engine;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import java.util.ArrayList;
import java.util.List;

/** Builds the model parts used by the custom vehicle and station renderer. */
public abstract class MtrModel {
	private final int textureWidth;
	private final int textureHeight;
	private final MeshDefinition mesh = new MeshDefinition();
	private final List<MtrModelPart> parts = new ArrayList<>();

	protected MtrModel(int textureWidth, int textureHeight) {
		this.textureWidth = textureWidth;
		this.textureHeight = textureHeight;
	}

	public final MtrModelPart createModelPart() {
		final MtrModelPart part = new MtrModelPart(mesh.getRoot());
		parts.add(part);
		return part;
	}

	public final void buildModel() {
		final ModelPart root = LayerDefinition.create(mesh, textureWidth, textureHeight).bakeRoot();
		parts.forEach(part -> part.setModelPart(root));
	}

	public abstract void render(GraphicsContext graphics, int light, int overlay, float red, float green, float blue, float alpha);
}
