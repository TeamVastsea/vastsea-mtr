package org.mtr.mod.render.engine.model;

import org.mtr.mod.render.engine.batch.MaterialProperties;
import org.mtr.mod.render.engine.object.IndexBuffer;
import org.mtr.mod.render.engine.object.VertexBuffer;

import java.io.Closeable;

public final class Mesh implements Closeable {

	public final VertexBuffer vertexBuffer;
	public final IndexBuffer indexBuffer;

	public final MaterialProperties materialProperties;

	public Mesh(VertexBuffer vertexBuffer, IndexBuffer indexBuffer, MaterialProperties materialProperties) {
		this.vertexBuffer = vertexBuffer;
		this.indexBuffer = indexBuffer;
		this.materialProperties = materialProperties;
	}

	@Override
	public void close() {
		vertexBuffer.close();
		indexBuffer.close();
	}
}
