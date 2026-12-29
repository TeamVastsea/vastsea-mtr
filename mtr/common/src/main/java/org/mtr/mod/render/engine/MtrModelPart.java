package org.mtr.mod.render.engine;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class MtrModelPart {

	ModelPart modelPart;
	private float tempPivotX, tempPivotY, tempPivotZ;
	private float tempRotationX, tempRotationY, tempRotationZ;
	private int tempU, tempV;
	private PartDefinition modelPartData;
	private boolean childAdded = false;

	private final List<String> nameTree = new ArrayList<>();

	MtrModelPart(PartDefinition modelPartData) {
		nameTree.add(getRandomPartName());
		this.modelPartData = modelPartData;
	}

	private MtrModelPart(String name, PartDefinition modelPartData) {
		nameTree.add(name);
		this.modelPartData = modelPartData;
	}

	public void setPivot(float x, float y, float z) {
		tempPivotX = x;
		tempPivotY = y;
		tempPivotZ = z;
	}

	public MtrModelPart setTextureUVOffset(int textureOffsetU, int textureOffsetV) {
		tempU = textureOffsetU;
		tempV = textureOffsetV;
		return this;
	}

	public void setRotation(float rotationX, float rotationY, float rotationZ) {
		tempRotationX = rotationX;
		tempRotationY = rotationY;
		tempRotationZ = rotationZ;
	}

	public MtrModelPart addChild() {
		setChild();
		final String name = getRandomPartName();
		final MtrModelPart modelPartExtension = new MtrModelPart(name, modelPartData.addOrReplaceChild(name, CubeListBuilder.create(), getModelTransform()));
		modelPartExtension.nameTree.addAll(0, nameTree);
		return modelPartExtension;
	}

	public void addCuboid(float x, float y, float z, int sizeX, int sizeY, int sizeZ, float inflation, boolean mirrored) {
		setChild();
		final String name = getRandomPartName();
		final CubeListBuilder modelPartBuilder = CubeListBuilder.create().mirror(mirrored).addBox(name, x, y, z, sizeX, sizeY, sizeZ, new CubeDeformation(inflation), tempU, tempV);
		modelPartData.addOrReplaceChild(name, modelPartBuilder, getModelTransform());
	}

	public void setOffset(float x, int y, float z) {
		if (modelPart != null) {
			modelPart.setPos(x, y, z);
		}
	}

	public void render(GraphicsContext graphicsHolder, float x, float z, float rotateY, int light, int overlay) {
		render(graphicsHolder, x, 0, z, rotateY, light, overlay);
	}

	public void render(GraphicsContext graphicsHolder, float x, float y, float z, float rotateY, int light, int overlay) {
		if (modelPart != null) {
			modelPart.setPos(x, y, z);
			modelPart.yRot = rotateY;
			if (graphicsHolder.matrixStack != null && graphicsHolder.vertexConsumer != null) {
				modelPart.render(graphicsHolder.matrixStack, graphicsHolder.vertexConsumer, light, overlay);
			}
		}
	}

	@Deprecated
	void setModelPart(ModelPart mainModelPart) {
		modelPart = mainModelPart;
		nameTree.forEach(name -> modelPart = modelPart.getChild(name));
	}

	private void setChild() {
		if (!childAdded) {
			modelPartData = modelPartData.addOrReplaceChild(getLastName(), CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 0, 0, 0, 0));
			childAdded = true;
		}
	}

	private String getLastName() {
		return nameTree.isEmpty() ? "" : nameTree.get(nameTree.size() - 1);
	}

	private PartPose getModelTransform() {
		return PartPose.offsetAndRotation(tempPivotX, tempPivotY, tempPivotZ, tempRotationX, tempRotationY, tempRotationZ);
	}

	private static String getRandomPartName() {
		return "part" + Math.abs(new Random().nextLong());
	}
}
