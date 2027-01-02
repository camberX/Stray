package dev.stray.client.visual.motionblur;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.stray.client.mixin.PostPassAccessor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.lwjgl.system.MemoryStack;

import java.util.Map;
import java.util.function.Consumer;

/** Uniform buffers of ours in place of a post pass's own; with more than one, each frame takes the next. */
final class ManagedUniformBuffer {
	private final String name;
	private final int sizeBytes;
	private final GpuBuffer[] buffers;
	private PostChain owner;
	private int index;

	ManagedUniformBuffer(String name, int sizeBytes, int count) {
		this.name = name;
		this.sizeBytes = sizeBytes;
		this.buffers = new GpuBuffer[count];
	}

	/** Puts the next buffer into the pass's uniforms and returns it; null when there is no pass or it has no such uniform. */
	GpuBuffer put(PostChain chain, PostPass pass) {
		Map<String, GpuBuffer> uniforms = pass == null ? Map.of() : ((PostPassAccessor) pass).getCustomUniforms();
		if (!uniforms.containsKey(name)) {
			return null;
		}
		GpuBuffer ubo = next(chain);
		GpuBuffer old = uniforms.put(name, ubo);
		if (!owns(old)) {
			closeQuietly(old);
		}
		return ubo;
	}

	void write(GpuBuffer buffer, Consumer<Std140Builder> writer) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, sizeBytes);
			writer.accept(builder);
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), builder.get());
		}
	}

	void reset() {
		for (int i = 0; i < buffers.length; i++) {
			closeQuietly(buffers[i]);
			buffers[i] = null;
		}
		owner = null;
		index = 0;
	}

	boolean resetIfClosed(RuntimeException e) {
		String message = e.getMessage();
		if (message == null || !message.toLowerCase().contains("closed")) {
			return false;
		}
		reset();
		return true;
	}

	private GpuBuffer next(PostChain chain) {
		if (chain != owner) {
			reset();
			owner = chain;
		}
		if (buffers[index] == null) {
			int usage = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;
			buffers[index] = RenderSystem.getDevice().createBuffer(() -> "stray motionblur:" + name, usage, sizeBytes);
		}
		GpuBuffer ubo = buffers[index];
		index = (index + 1) % buffers.length;
		return ubo;
	}

	private boolean owns(GpuBuffer buffer) {
		for (GpuBuffer owned : buffers) {
			if (owned == buffer) {
				return true;
			}
		}
		return false;
	}

	private static void closeQuietly(GpuBuffer buffer) {
		if (buffer == null) {
			return;
		}
		try {
			buffer.close();
		} catch (RuntimeException ignored) {
		}
	}
}
