package org.mtr.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;
import org.mtr.mapping.holder.Vector3d;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * DH disables its generic object renderer on macOS. Draw the boxes into the
 * native DH color and depth textures before DH applies its fog.
 */
final class DistantHorizonsGlRenderer {

	private static final int INSTANCE_BYTES = 10 * Float.BYTES + 4 + 6 * Integer.BYTES;
	private static final String VERTEX_SHADER = """
			#version 330 core
			layout(location = 0) in vec3 BoxCenter;
			layout(location = 1) in vec3 BoxSize;
			layout(location = 2) in vec4 BoxColor;
			layout(location = 3) in vec4 Rotation;
			layout(location = 4) in uvec3 FaceColorsA;
			layout(location = 5) in uvec3 FaceColorsB;
			uniform mat4 ViewProjection;
			uniform sampler2D LightMap;
			out vec3 Color;
			const vec2 Corners[6] = vec2[6](vec2(0, 0), vec2(1, 0), vec2(1, 1),
			                              vec2(0, 0), vec2(1, 1), vec2(0, 1));
			const float Shade[6] = float[6](0.6, 0.6, 0.5, 1.0, 0.8, 0.8);
			void main() {
				int face = gl_VertexID / 6;
				float side = float(face % 2);
				vec2 corner = Corners[gl_VertexID % 6];
				vec3 position = face < 2 ? vec3(side, corner) :
				               face < 4 ? vec3(corner.x, side, corner.y) : vec3(corner, side);
				position = (position - 0.5) * BoxSize;
				position.yz = vec2(Rotation.x * position.y + Rotation.y * position.z,
				                   Rotation.x * position.z - Rotation.y * position.y);
				position.xz = vec2(Rotation.z * position.x + Rotation.w * position.z,
				                   Rotation.z * position.z - Rotation.w * position.x);
				gl_Position = ViewProjection * vec4(BoxCenter + position, 1.0);
				int packedLight = int(round(BoxColor.a * 255.0));
				vec3 lightColor = texelFetch(LightMap, ivec2(packedLight & 15, packedLight >> 4), 0).rgb;
				uint rgb = face < 3 ? FaceColorsA[face] : FaceColorsB[face - 3];
				vec3 faceColor = vec3(float((rgb >> 16u) & 255u), float((rgb >> 8u) & 255u), float(rgb & 255u)) / 255.0;
				Color = faceColor * Shade[face] * lightColor;
			}
			""";
	private static final String FRAGMENT_SHADER = """
			#version 330 core
			in vec3 Color;
			out vec4 FragColor;
			void main() {
				FragColor = vec4(Color, 1.0);
			}
			""";

	private final DistantHorizonsMeshRenderer meshRenderer = new DistantHorizonsMeshRenderer();
	private int program;
	private int viewProjection;
	private int lightMap;
	private int vao;
	private int instances;
	private int framebuffer;

	void clear() {
		meshRenderer.clear();
		if (program != 0) {
			GL33.glDeleteBuffers(instances);
			GL33.glDeleteVertexArrays(vao);
			GL33.glDeleteFramebuffers(framebuffer);
			GL33.glDeleteProgram(program);
			instances = 0;
			vao = 0;
			framebuffer = 0;
			program = 0;
		}
	}

	long meshMemoryBytes() { return meshRenderer.estimatedBytes(); }

	boolean render(DhApiRenderParam params, Vector3d camera, List<IDhApiRenderableBoxGroup> groups, List<DistantHorizonsMeshRenderer.Instance> meshInstances, List<IDhApiRenderableBoxGroup> meshFallbackGroups) {
		if (groups.isEmpty() && meshInstances.isEmpty()) {
			return true;
		}

		final var proxy = DhApi.Delayed.renderProxy;
		final var color = proxy.getDhColorTextureGlId();
		final var depth = proxy.getDhDepthTextureGlId();
		if (!color.success || !depth.success || color.payload <= 0 || depth.payload <= 0) {
			return false;
		}

		final int drawFramebuffer = GL33.glGetInteger(GL33.GL_DRAW_FRAMEBUFFER_BINDING);
		final int previousProgram = GL33.glGetInteger(GL33.GL_CURRENT_PROGRAM);
		final int previousVao = GL33.glGetInteger(GL33.GL_VERTEX_ARRAY_BINDING);
		final int previousBuffer = GL33.glGetInteger(GL33.GL_ARRAY_BUFFER_BINDING);
		final int previousActiveTexture = GL33.glGetInteger(GL33.GL_ACTIVE_TEXTURE);
		final int previousShaderTexture = RenderSystem.getShaderTexture(2);
		final int depthFunction = GL33.glGetInteger(GL33.GL_DEPTH_FUNC);
		final boolean depthMask = GL33.glGetBoolean(GL33.GL_DEPTH_WRITEMASK);
		final boolean depthTest = GL33.glIsEnabled(GL33.GL_DEPTH_TEST);
		final boolean blend = GL33.glIsEnabled(GL33.GL_BLEND);
		final boolean cull = GL33.glIsEnabled(GL33.GL_CULL_FACE);
		final int maxCount = groups.stream().mapToInt(List::size).sum() + meshFallbackGroups.stream().mapToInt(List::size).sum();
		final ByteBuffer buffer = MemoryUtil.memAlloc(Math.multiplyExact(maxCount, INSTANCE_BYTES));
		RenderSystem.activeTexture(GL33.GL_TEXTURE2);
		final int previousLightTexture = GL33.glGetInteger(GL33.GL_TEXTURE_BINDING_2D);

		try {
			if (program == 0) {
				initialize();
			}
			GL33.glBindFramebuffer(GL33.GL_DRAW_FRAMEBUFFER, framebuffer);
			GL33.glFramebufferTexture2D(GL33.GL_DRAW_FRAMEBUFFER, GL33.GL_COLOR_ATTACHMENT0, GL33.GL_TEXTURE_2D, color.payload, 0);
			GL33.glFramebufferTexture2D(GL33.GL_DRAW_FRAMEBUFFER, GL33.GL_DEPTH_ATTACHMENT, GL33.GL_TEXTURE_2D, depth.payload, 0);
			if (GL33.glCheckFramebufferStatus(GL33.GL_DRAW_FRAMEBUFFER) != GL33.GL_FRAMEBUFFER_COMPLETE) {
				throw new IllegalStateException("DH color and depth textures could not be attached");
			}

			GL33.glEnable(GL33.GL_DEPTH_TEST);
			GL33.glDepthMask(true);
			GL33.glDepthFunc(proxy.getDepthDirection() == EDhApiDepthDirection.REVERSE_Z ? GL33.GL_GEQUAL : GL33.GL_LEQUAL);
			GL33.glDisable(GL33.GL_BLEND);
			GL33.glDisable(GL33.GL_CULL_FACE);
			Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
			final var matrix = params.dhProjectionMatrix.copy();
			matrix.multiply(params.dhModelViewMatrix);
			final boolean textured = meshRenderer.render(matrix.getValuesAsArray(), camera, meshInstances);
			if (!textured) groups.addAll(meshFallbackGroups);
			final int count = groups.stream().mapToInt(List::size).sum();

			for (final IDhApiRenderableBoxGroup group : groups) {
				final DhApiVec3d origin = group.getOriginBlockPos();
				final double x = origin.x - camera.getXMapped();
				final double y = origin.y - camera.getYMapped();
				final double z = origin.z - camera.getZMapped();
				final int light = (group.getSkyLight() & 15) << 4 | (group.getBlockLight() & 15);

				for (final DhApiRenderableBox box : group) {
					buffer.putFloat((float) (x + (box.minPos.x + box.maxPos.x) / 2))
							.putFloat((float) (y + (box.minPos.y + box.maxPos.y) / 2))
							.putFloat((float) (z + (box.minPos.z + box.maxPos.z) / 2));
					buffer.putFloat((float) (box.maxPos.x - box.minPos.x)).putFloat((float) (box.maxPos.y - box.minPos.y)).putFloat((float) (box.maxPos.z - box.minPos.z));
					buffer.put((byte) box.color.getRed()).put((byte) box.color.getGreen()).put((byte) box.color.getBlue()).put((byte) light);
					final DistantHorizonsLodBox rotatedBox = (DistantHorizonsLodBox) box;
					buffer.putFloat((float) Math.cos(rotatedBox.pitch)).putFloat((float) Math.sin(rotatedBox.pitch))
							.putFloat((float) Math.cos(rotatedBox.yaw)).putFloat((float) Math.sin(rotatedBox.yaw));
					for (final int faceColor : rotatedBox.faceColors) buffer.putInt(faceColor);
				}
			}
			buffer.flip();

			GL33.glEnable(GL33.GL_DEPTH_TEST);
			GL33.glDepthMask(true);
			GL33.glDepthFunc(proxy.getDepthDirection() == EDhApiDepthDirection.REVERSE_Z ? GL33.GL_GEQUAL : GL33.GL_LEQUAL);
			GL33.glDisable(GL33.GL_BLEND);
			GL33.glDisable(GL33.GL_CULL_FACE);
			GL33.glUseProgram(program);
			GL33.glUniform1i(lightMap, 2);
			GL33.glUniformMatrix4fv(viewProjection, true, matrix.getValuesAsArray());
			GL33.glBindVertexArray(vao);
			GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, instances);
			GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STREAM_DRAW);
			GL33.glDrawArraysInstanced(GL33.GL_TRIANGLES, 0, 36, count);
			return true;
		} finally {
			MemoryUtil.memFree(buffer);
			if (framebuffer != 0) {
				// DH can recreate its textures on resize. Keep no references to them between frames.
				GL33.glBindFramebuffer(GL33.GL_DRAW_FRAMEBUFFER, framebuffer);
				GL33.glFramebufferTexture2D(GL33.GL_DRAW_FRAMEBUFFER, GL33.GL_COLOR_ATTACHMENT0, GL33.GL_TEXTURE_2D, 0, 0);
				GL33.glFramebufferTexture2D(GL33.GL_DRAW_FRAMEBUFFER, GL33.GL_DEPTH_ATTACHMENT, GL33.GL_TEXTURE_2D, 0, 0);
			}
			GL33.glBindFramebuffer(GL33.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
			GL33.glUseProgram(previousProgram);
			GL33.glBindVertexArray(previousVao);
			GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, previousBuffer);
			RenderSystem.setShaderTexture(2, previousShaderTexture);
			RenderSystem.bindTexture(previousLightTexture);
			RenderSystem.activeTexture(previousActiveTexture);
			GL33.glDepthFunc(depthFunction);
			GL33.glDepthMask(depthMask);
			if (!depthTest) {
				GL33.glDisable(GL33.GL_DEPTH_TEST);
			}
			if (blend) {
				GL33.glEnable(GL33.GL_BLEND);
			}
			if (cull) {
				GL33.glEnable(GL33.GL_CULL_FACE);
			}
		}
	}

	private void initialize() {
		final int vertex = compileShader(GL33.GL_VERTEX_SHADER, VERTEX_SHADER);
		try {
			final int fragment = compileShader(GL33.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
			try {
				program = GL33.glCreateProgram();
				GL33.glAttachShader(program, vertex);
				GL33.glAttachShader(program, fragment);
				GL33.glLinkProgram(program);
				if (GL33.glGetProgrami(program, GL33.GL_LINK_STATUS) == GL33.GL_FALSE) {
					final String error = GL33.glGetProgramInfoLog(program);
					GL33.glDeleteProgram(program);
					program = 0;
					throw new IllegalStateException(error);
				}
			} finally {
				GL33.glDeleteShader(fragment);
			}
		} finally {
			GL33.glDeleteShader(vertex);
		}

		viewProjection = GL33.glGetUniformLocation(program, "ViewProjection");
		lightMap = GL33.glGetUniformLocation(program, "LightMap");
		framebuffer = GL33.glGenFramebuffers();
		vao = GL33.glGenVertexArrays();
		instances = GL33.glGenBuffers();
		GL33.glBindVertexArray(vao);
		GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, instances);
		GL33.glVertexAttribPointer(0, 3, GL33.GL_FLOAT, false, INSTANCE_BYTES, 0);
		GL33.glVertexAttribPointer(1, 3, GL33.GL_FLOAT, false, INSTANCE_BYTES, 3L * Float.BYTES);
		GL33.glVertexAttribPointer(2, 4, GL33.GL_UNSIGNED_BYTE, true, INSTANCE_BYTES, 6L * Float.BYTES);
		GL33.glVertexAttribPointer(3, 4, GL33.GL_FLOAT, false, INSTANCE_BYTES, 6L * Float.BYTES + 4);
		GL33.glVertexAttribIPointer(4, 3, GL33.GL_UNSIGNED_INT, INSTANCE_BYTES, 10L * Float.BYTES + 4);
		GL33.glVertexAttribIPointer(5, 3, GL33.GL_UNSIGNED_INT, INSTANCE_BYTES, 10L * Float.BYTES + 4 + 3L * Integer.BYTES);
		for (int attribute = 0; attribute < 6; attribute++) {
			GL33.glEnableVertexAttribArray(attribute);
			GL33.glVertexAttribDivisor(attribute, 1);
		}
	}

	static int compileShader(int type, String source) {
		final int shader = GL33.glCreateShader(type);
		GL33.glShaderSource(shader, source);
		GL33.glCompileShader(shader);
		if (GL33.glGetShaderi(shader, GL33.GL_COMPILE_STATUS) == GL33.GL_FALSE) {
			final String error = GL33.glGetShaderInfoLog(shader);
			GL33.glDeleteShader(shader);
			throw new IllegalStateException(error);
		}
		return shader;
	}
}
