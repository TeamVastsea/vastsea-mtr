package org.mtr.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.Init;
import org.mtr.mod.render.LodMesh;
import org.mtr.mod.render.PositionAndRotation;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Static textured vertex buffers plus batched car poses, drawn into DH's current framebuffer. */
final class DistantHorizonsMeshRenderer {
	private static final int INSTANCE_FLOATS = 9;
	private static final String VERTEX = """
			#version 330 core
			layout(location=0) in vec3 Position;
			layout(location=1) in vec3 Normal;
			layout(location=2) in vec2 UV;
			layout(location=3) in vec3 Offset;
			layout(location=4) in vec4 Rotation;
			layout(location=5) in vec2 Light;
			uniform mat4 ViewProjection;
			uniform sampler2D LightMap;
			uniform bool Emissive;
			uniform bool Interior;
			out vec2 TexCoord;
			out vec3 Lighting;
			vec3 rotatePose(vec3 p) {
				p.yz = vec2(Rotation.x*p.y + Rotation.y*p.z, Rotation.x*p.z - Rotation.y*p.y);
				p.xz = vec2(Rotation.z*p.x + Rotation.w*p.z, Rotation.z*p.z - Rotation.w*p.x);
				return p;
			}
			void main() {
				gl_Position = ViewProjection * vec4(Offset + rotatePose(Position), 1.0);
				TexCoord = UV;
				vec3 n = rotatePose(Normal);
				float shade = 0.6*n.x*n.x + (n.y >= 0.0 ? 1.0 : 0.5)*n.y*n.y + 0.8*n.z*n.z;
				ivec2 light = ivec2(round(Light));
				if (Interior) light.x = max(light.x, 12);
				Lighting = Emissive ? vec3(1.0) : texelFetch(LightMap, light, 0).rgb * shade;
			}
			""";
	private static final String FRAGMENT = """
			#version 330 core
			uniform sampler2D Diffuse;
			uniform vec4 MaterialColor;
			uniform bool Translucent;
			in vec2 TexCoord;
			in vec3 Lighting;
			out vec4 FragColor;
			void main() {
				vec4 color = texture(Diffuse, TexCoord) * MaterialColor;
				if (color.a < (Translucent ? 0.02 : 0.1)) discard;
				FragColor = vec4(color.rgb * Lighting, Translucent ? color.a : 1.0);
			}
			""";

	record Instance(List<LodMesh.Batch> batches, int level, PositionAndRotation pose, int blockLight, int skyLight) { }
	private record Key(LodMesh.Batch batch, int level) { }
	private final Map<LodMesh.Batch, GpuMesh> cache = new IdentityHashMap<>();
	private int program, instanceBuffer, matrixUniform, colorUniform, emissiveUniform, interiorUniform, translucentUniform;
	private boolean failed;

	boolean render(float[] matrix, Vector3d camera, List<Instance> instances) {
		if (instances.isEmpty()) return true;
		if (failed) return false;
		final int previousActiveTexture = GL33.glGetInteger(GL33.GL_ACTIVE_TEXTURE);
		RenderSystem.activeTexture(GL33.GL_TEXTURE0);
		final int previousTexture = GL33.glGetInteger(GL33.GL_TEXTURE_BINDING_2D);
		final int sourceRgb = GL33.glGetInteger(GL33.GL_BLEND_SRC_RGB), destinationRgb = GL33.glGetInteger(GL33.GL_BLEND_DST_RGB);
		final int sourceAlpha = GL33.glGetInteger(GL33.GL_BLEND_SRC_ALPHA), destinationAlpha = GL33.glGetInteger(GL33.GL_BLEND_DST_ALPHA);
		try {
			if (program == 0) initialize();
			final Map<Key, List<Instance>> batches = new HashMap<>();
			for (final Instance instance : instances) {
				for (final LodMesh.Batch batch : instance.batches) {
					final Key key = new Key(batch, instance.level);
					cache.computeIfAbsent(batch, this::upload);
					batches.computeIfAbsent(key, ignored -> new ArrayList<>()).add(instance);
				}
			}
			GL33.glUseProgram(program);
			GL33.glUniformMatrix4fv(matrixUniform, true, matrix);
			for (final boolean translucent : new boolean[]{false, true}) {
				GL33.glUniform1i(translucentUniform, translucent ? 1 : 0);
				if (translucent) {
					GL33.glEnable(GL33.GL_BLEND);
					GL33.glBlendFunc(GL33.GL_SRC_ALPHA, GL33.GL_ONE_MINUS_SRC_ALPHA);
					GL33.glDepthMask(false);
				} else {
					GL33.glDisable(GL33.GL_BLEND);
					GL33.glDepthMask(true);
				}
				for (final Map.Entry<Key, List<Instance>> entry : batches.entrySet()) {
					final Key key = entry.getKey();
					if (key.batch.source().translucent() != translucent) continue;
					if (translucent) entry.getValue().sort((a, b) -> Double.compare(distanceSquared(b, camera), distanceSquared(a, camera)));
					drawBatch(key, entry.getValue(), camera);
				}
			}
			return true;
		} catch (RuntimeException | LinkageError exception) {
			failed = true;
			Init.LOGGER.warn("MTR textured DH LOD rendering failed; using cached color-box models", exception);
			return false;
		} finally {
			GL33.glDepthMask(true);
			GL33.glDisable(GL33.GL_BLEND);
			GL33.glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
			RenderSystem.bindTexture(previousTexture);
			RenderSystem.activeTexture(previousActiveTexture);
		}
	}

	private void drawBatch(Key key, List<Instance> instances, Vector3d camera) {
		final LodMesh.Source source = key.batch.source();
		final int color = source.color();
		RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(source.texture().data).getId());
		GL33.glUniform4f(colorUniform, ((color >> 16) & 255) / 255F, ((color >> 8) & 255) / 255F, (color & 255) / 255F, (color >>> 24) / 255F);
		GL33.glUniform1i(emissiveUniform, source.emissive() ? 1 : 0);
		GL33.glUniform1i(interiorUniform, source.interior() ? 1 : 0);
		final FloatBuffer data = MemoryUtil.memAllocFloat(Math.multiplyExact(instances.size(), INSTANCE_FLOATS));
		try {
			for (final Instance instance : instances) {
				final PositionAndRotation pose = instance.pose;
				data.put((float) (pose.position.x - camera.getXMapped())).put((float) (pose.position.y - camera.getYMapped())).put((float) (pose.position.z - camera.getZMapped()));
				data.put((float) Math.cos(pose.pitch)).put((float) Math.sin(pose.pitch)).put((float) Math.cos(pose.yaw)).put((float) Math.sin(pose.yaw));
				data.put(instance.blockLight).put(instance.skyLight);
			}
			data.flip();
			final GpuMesh gpu = cache.get(key.batch);
			GL33.glBindVertexArray(gpu.vao);
			GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, instanceBuffer);
			GL33.glBufferData(GL33.GL_ARRAY_BUFFER, data, GL33.GL_STREAM_DRAW);
			GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, gpu.indices[key.level]);
			GL33.glDrawElementsInstanced(GL33.GL_TRIANGLES, key.batch.indices(key.level).length, GL33.GL_UNSIGNED_INT, 0, instances.size());
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static double distanceSquared(Instance instance, Vector3d camera) {
		final double x = instance.pose.position.x - camera.getXMapped(), y = instance.pose.position.y - camera.getYMapped(), z = instance.pose.position.z - camera.getZMapped();
		return x*x + y*y + z*z;
	}

	private void initialize() {
		program = GL33.glCreateProgram();
		final int vertex = DistantHorizonsGlRenderer.compileShader(GL33.GL_VERTEX_SHADER, VERTEX);
		final int fragment = DistantHorizonsGlRenderer.compileShader(GL33.GL_FRAGMENT_SHADER, FRAGMENT);
		try {
			GL33.glAttachShader(program, vertex);
			GL33.glAttachShader(program, fragment);
			GL33.glLinkProgram(program);
			if (GL33.glGetProgrami(program, GL33.GL_LINK_STATUS) == GL33.GL_FALSE) throw new IllegalStateException(GL33.glGetProgramInfoLog(program));
		} finally {
			GL33.glDeleteShader(vertex);
			GL33.glDeleteShader(fragment);
		}
		GL33.glUseProgram(program);
		GL33.glUniform1i(GL33.glGetUniformLocation(program, "Diffuse"), 0);
		GL33.glUniform1i(GL33.glGetUniformLocation(program, "LightMap"), 2);
		matrixUniform = GL33.glGetUniformLocation(program, "ViewProjection");
		colorUniform = GL33.glGetUniformLocation(program, "MaterialColor");
		emissiveUniform = GL33.glGetUniformLocation(program, "Emissive");
		interiorUniform = GL33.glGetUniformLocation(program, "Interior");
		translucentUniform = GL33.glGetUniformLocation(program, "Translucent");
		instanceBuffer = GL33.glGenBuffers();
	}

	private GpuMesh upload(LodMesh.Batch batch) {
		final int vao = GL33.glGenVertexArrays();
		final int vertices = GL33.glGenBuffers();
		final int[] indices = new int[3];
		GL33.glBindVertexArray(vao);
		GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vertices);
		final FloatBuffer data = MemoryUtil.memAllocFloat(batch.source().vertices().length);
		try {
			data.put(batch.source().vertices()).flip();
			GL33.glBufferData(GL33.GL_ARRAY_BUFFER, data, GL33.GL_STATIC_DRAW);
		} finally { MemoryUtil.memFree(data); }
		attribute(0, 3, 8, 0, 0);
		attribute(1, 3, 8, 3, 0);
		attribute(2, 2, 8, 6, 0);
		for (int level = 0; level < indices.length; level++) {
			indices[level] = GL33.glGenBuffers();
			GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, indices[level]);
			final IntBuffer elements = MemoryUtil.memAllocInt(batch.indices(level).length);
			try {
				elements.put(batch.indices(level)).flip();
				GL33.glBufferData(GL33.GL_ELEMENT_ARRAY_BUFFER, elements, GL33.GL_STATIC_DRAW);
			} finally { MemoryUtil.memFree(elements); }
		}
		GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, instanceBuffer);
		attribute(3, 3, INSTANCE_FLOATS, 0, 1);
		attribute(4, 4, INSTANCE_FLOATS, 3, 1);
		attribute(5, 2, INSTANCE_FLOATS, 7, 1);
		return new GpuMesh(vao, vertices, indices);
	}

	private static void attribute(int index, int count, int stride, int offset, int divisor) {
		GL33.glVertexAttribPointer(index, count, GL33.GL_FLOAT, false, stride * Float.BYTES, (long) offset * Float.BYTES);
		GL33.glEnableVertexAttribArray(index);
		GL33.glVertexAttribDivisor(index, divisor);
	}

	long estimatedBytes() { return cache.keySet().stream().mapToLong(LodMesh.Batch::bytes).sum(); }

	void clear() {
		for (final GpuMesh mesh : cache.values()) {
			GL33.glDeleteVertexArrays(mesh.vao);
			GL33.glDeleteBuffers(mesh.vertices);
			for (final int index : mesh.indices) GL33.glDeleteBuffers(index);
		}
		cache.clear();
		if (instanceBuffer != 0) GL33.glDeleteBuffers(instanceBuffer);
		if (program != 0) GL33.glDeleteProgram(program);
		instanceBuffer = program = 0;
		failed = false;
	}

	private record GpuMesh(int vao, int vertices, int[] indices) { }
}
