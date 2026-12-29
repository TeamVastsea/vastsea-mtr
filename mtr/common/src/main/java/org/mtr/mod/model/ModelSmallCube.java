package org.mtr.mod.model;

import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.MtrModel;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.MtrModelPart;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.render.QueuedRenderLayer;
import org.mtr.mod.render.StoredMatrixTransformations;

public class ModelSmallCube extends MtrModel {

	private final ResourceLocation texture;
	private final MtrModelPart part;

	public ModelSmallCube(ResourceLocation texture) {
		super(16, 16);
		this.texture = texture;

		part = createModelPart();
		part.setPivot(0, 0, 0);
		part.setTextureUVOffset(0, 0).addCuboid(4, 4, 4, 8, 8, 8, 0, false);

		buildModel();
	}

	public void render(StoredMatrixTransformations storedMatrixTransformations, int light) {
		MainRenderer.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (graphicsHolder, offset) -> {
			storedMatrixTransformations.transform(graphicsHolder, offset);
			ModelTrainBase.renderOnce(part, graphicsHolder, light, 0);
			graphicsHolder.pop();
		});
	}

	@Override
	public final void render(GraphicsContext graphicsHolder, int light, int overlay, float red, float green, float blue, float alpha) {
	}
}
