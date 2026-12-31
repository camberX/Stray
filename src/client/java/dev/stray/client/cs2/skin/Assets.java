package dev.stray.client.cs2.skin;

import dev.stray.client.cs2.s2.Resource;
import dev.stray.client.cs2.s2.Vtex;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads compiled CS2 files by game path ("materials/x.vtex" or with _c) from a VPK or a folder. */
public abstract class Assets {
	private final Map<String, Resource> resources = new ConcurrentHashMap<>();
	private final Map<String, Tex> textures = new ConcurrentHashMap<>();

	/** Raw bytes of a compiled file (path already ends in _c), or null if absent. */
	protected abstract byte[] readRaw(String path) throws IOException;

	public abstract boolean exists(String path);

	public static String compiled(String path) {
		String p = path.replace('\\', '/');
		return p.endsWith("_c") || p.endsWith(".txt") ? p : p + "_c";
	}

	public byte[] read(String path) {
		try {
			return readRaw(compiled(path));
		} catch (IOException e) {
			return null;
		}
	}

	public Resource resource(String path) {
		return resources.computeIfAbsent(compiled(path), key -> {
			byte[] b = read(path);
			return b == null ? null : new Resource(b);
		});
	}

	/** Decoded texture sampler at a mip whose width is at most maxSize. */
	public Tex texture(String path, int maxSize) {
		if (path == null || path.isEmpty()) {
			return null;
		}
		return textures.computeIfAbsent(compiled(path) + ":" + maxSize, key -> {
			Resource r = resource(path);
			if (r == null) {
				return null;
			}
			Vtex v = new Vtex(r);
			int mip = v.mip(maxSize);
			return new Tex(v.mipWidth(mip), v.mipHeight(mip), v.rgbaFloat(mip));
		});
	}
}
