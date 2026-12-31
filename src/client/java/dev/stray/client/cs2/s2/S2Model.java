package dev.stray.client.cs2.s2;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Embedded meshes of a .vmdl_c: geometry per draw call plus the model skeleton. */
public final class S2Model {
	public static final class Part {
		public String material;
		public float[] pos;
		public float[] uv;
		public float[] normal;
		public int[] bones; // 4 per vertex (mesh-local indices remapped to model bones)
		public int[] indices;
		public int vertexCount;
	}

	public static final class Bone {
		public String name;
		public int parent;
		public float[] pos = new float[3];
		public float[] quat = {0, 0, 0, 1};
	}

	public final List<Part> parts = new ArrayList<>();
	public final List<Bone> bones = new ArrayList<>();

	@SuppressWarnings("unchecked")
	public S2Model(Resource res) {
		Map<String, Object> data = res.kv3("DATA");
		readSkeleton((Map<String, Object>) data.get("m_modelSkeleton"));
		Map<String, Object> ctrl = res.kv3("CTRL");
		if (ctrl == null) {
			return;
		}
		int[] remap = Kv3.ints(data.get("m_remappingTable"));
		int[] remapStarts = Kv3.ints(data.get("m_remappingTableStarts"));
		for (Map<String, Object> em : Kv3.maps(ctrl, "embedded_meshes")) {
			int meshIndex = num(em.getOrDefault("m_nMeshIndex", em.get("mesh_index")));
			int dataBlock = num(em.getOrDefault("m_nDataBlock", em.get("data_block")));
			Map<String, Object> mdat = res.kv3(res.list.get(dataBlock));
			List<Map<String, Object>> vbs = (List<Map<String, Object>>) em.get("m_vertexBuffers");
			List<Map<String, Object>> ibs = (List<Map<String, Object>>) em.get("m_indexBuffers");
			if (vbs == null || ibs == null) {
				continue;
			}
			byte[][] vData = new byte[vbs.size()][];
			for (int i = 0; i < vData.length; i++) {
				byte[] raw = buffer(res, vbs.get(i));
				vData[i] = compressed(vbs.get(i)) ? Meshopt.decodeVertices(count(vbs.get(i)), stride(vbs.get(i)), raw) : raw;
			}
			int[][] iData = new int[ibs.size()][];
			for (int i = 0; i < iData.length; i++) {
				byte[] raw = buffer(res, ibs.get(i));
				iData[i] = compressed(ibs.get(i)) ? Meshopt.decodeIndices(count(ibs.get(i)), raw) : indices(raw, ibs.get(i));
			}
			int remapStart = remapStarts != null && meshIndex < remapStarts.length ? remapStarts[meshIndex] : -1;
			for (Map<String, Object> so : (List<Map<String, Object>>) mdat.get("m_sceneObjects")) {
				for (Map<String, Object> dc : (List<Map<String, Object>>) so.get("m_drawCalls")) {
					Part part = new Part();
					part.material = (String) dc.get("m_material");
					int start = num(dc.get("m_nStartIndex"));
					int vbIndex = num(((List<Map<String, Object>>) dc.get("m_vertexBuffers")).get(0).get("m_hBuffer"));
					int ibIndex = num(((Map<String, Object>) dc.get("m_indexBuffer")).get("m_hBuffer"));
					part.vertexCount = num(dc.get("m_nVertexCount"));
					readVertices(part, vData[vbIndex], vbs.get(vbIndex), num(dc.get("m_nBaseVertex")), remap, remapStart);
					part.indices = new int[num(dc.get("m_nIndexCount"))];
					System.arraycopy(iData[ibIndex], start, part.indices, 0, part.indices.length);
					parts.add(part);
				}
			}
		}
	}

	private static int[] indices(byte[] raw, Map<String, Object> buf) {
		int[] out = new int[count(buf)];
		ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < out.length; i++) {
			out[i] = stride(buf) == 2 ? b.getShort() & 0xFFFF : b.getInt();
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private void readSkeleton(Map<String, Object> skel) {
		if (skel == null || skel.get("m_boneName") == null) {
			return;
		}
		List<String> names = (List<String>) skel.get("m_boneName");
		int[] parents = Kv3.ints(skel.get("m_nParent"));
		for (int i = 0; i < names.size(); i++) {
			Bone bone = new Bone();
			bone.name = names.get(i);
			bone.parent = parents == null ? -1 : parents[i];
			bone.pos = vec(skel.get("m_bonePosParent"), i, bone.pos);
			bone.quat = vec(skel.get("m_boneRotParent"), i, bone.quat);
			bones.add(bone);
		}
	}

	private static float[] vec(Object list, int i, float[] missing) {
		float[] v = list instanceof List<?> l && i < l.size() ? Kv3.floats(l.get(i)) : null;
		return v == null ? missing : v;
	}

	private static int num(Object o) {
		return o == null ? 0 : ((Number) o).intValue();
	}

	private static boolean flag(Object o) {
		return Boolean.TRUE.equals(o) || Long.valueOf(1).equals(o);
	}

	private static int count(Map<String, Object> buf) {
		return num(buf.get("m_nElementCount"));
	}

	private static int stride(Map<String, Object> buf) {
		return num(buf.get("m_nElementSizeInBytes"));
	}

	/** Whether what {@link #buffer} gives still has to go through {@link Meshopt}. */
	private static boolean compressed(Map<String, Object> buf) {
		return buf.get("m_pData") instanceof byte[] b ? b.length != count(buf) * stride(buf) : flag(buf.get("m_bMeshoptCompressed"));
	}

	private static byte[] buffer(Resource res, Map<String, Object> buf) {
		if (buf.get("m_pData") instanceof byte[] b) {
			return b;
		}
		Resource.Block block = res.list.get(num(buf.get("m_nBlockIndex")));
		if (flag(buf.get("m_bCompressedZSTD"))) {
			return Zstd.decompressUnknown(res.data, block.offset(), block.size(), count(buf) * stride(buf) + 4096);
		}
		byte[] out = new byte[block.size()];
		System.arraycopy(res.data, block.offset(), out, 0, out.length);
		return out;
	}

	@SuppressWarnings("unchecked")
	private static void readVertices(Part part, byte[] vdata, Map<String, Object> vb, int base, int[] remap, int remapStart) {
		int stride = stride(vb);
		int count = part.vertexCount;
		ByteBuffer b = ByteBuffer.wrap(vdata).order(ByteOrder.LITTLE_ENDIAN);
		for (Map<String, Object> f : (List<Map<String, Object>>) vb.get("m_inputLayoutFields")) {
			Object sn = f.get("m_pSemanticName");
			String sem = sn instanceof byte[] bytes ? new String(bytes).trim().replace("\0", "") : String.valueOf(sn);
			int fmt = num(f.get("m_Format"));
			int off = num(f.get("m_nOffset"));
			switch (sem.toUpperCase()) {
				case "POSITION" -> {
					part.pos = new float[count * 3];
					for (int i = 0; i < count; i++) {
						int p = (base + i) * stride + off;
						for (int k = 0; k < 3; k++) {
							part.pos[i * 3 + k] = b.getFloat(p + k * 4);
						}
					}
				}
				case "TEXCOORD" -> {
					if (num(f.get("m_nSemanticIndex")) != 0 || part.uv != null) {
						break;
					}
					part.uv = new float[count * 2];
					for (int i = 0; i < count; i++) {
						int p = (base + i) * stride + off;
						for (int k = 0; k < 2; k++) {
							part.uv[i * 2 + k] = switch (fmt) {
								case 16 -> b.getFloat(p + k * 4);
								case 34 -> Float.float16ToFloat(b.getShort(p + k * 2));
								case 35 -> (b.getShort(p + k * 2) & 0xFFFF) / 65535f;
								case 37 -> b.getShort(p + k * 2) / 32767f;
								default -> 0f;
							};
						}
					}
				}
				case "NORMAL" -> {
					part.normal = new float[count * 3];
					for (int i = 0; i < count; i++) {
						int p = (base + i) * stride + off;
						if (fmt == 6) {
							for (int k = 0; k < 3; k++) {
								part.normal[i * 3 + k] = b.getFloat(p + k * 4);
							}
						} else if (fmt == 42) {
							decodeFrame2(b.getInt(p), part.normal, i * 3);
						} else if (fmt == 28) {
							decodeFrame1(b.get(p) & 0xFF, b.get(p + 1) & 0xFF, part.normal, i * 3);
						}
					}
				}
				case "BLENDINDICES" -> {
					part.bones = new int[count * 4];
					for (int i = 0; i < count; i++) {
						int p = (base + i) * stride + off;
						for (int k = 0; k < 4; k++) {
							int v = switch (fmt) {
								case 30 -> b.get(p + k) & 0xFF;
								case 14 -> b.getShort(p + k * 2) & 0xFFFF;
								case 38 -> b.getShort(p + Math.min(k, 1) * 2) & 0xFFFF;
								default -> 0;
							};
							if (remap != null && remapStart >= 0 && remapStart + v < remap.length) {
								v = remap[remapStart + v];
							}
							part.bones[i * 4 + k] = v;
						}
					}
				}
				default -> {
				}
			}
		}
	}

	/** CS2 compressed tangent frame: octahedral normal in 20 bits. */
	private static void decodeFrame2(int packed, float[] out, int o) {
		float x = ((packed >>> 12) & 0x3FF) / 1023f * 2f - 1f;
		float y = ((packed >>> 22) & 0x3FF) / 1023f * 2f - 1f;
		float z = 1f - Math.abs(x) - Math.abs(y);
		float neg = Math.max(0f, Math.min(1f, -z));
		x += x >= 0 ? -neg : neg;
		y += y >= 0 ? -neg : neg;
		unit(x, y, z, out, o);
	}

	private static void decodeFrame1(int bx, int by, float[] out, int o) {
		float x = bx - 128f;
		float y = by - 128f;
		float zSign = x < 0 ? -1 : 1;
		x = (Math.abs(x) - 64f) / 64f;
		y = (Math.abs(y) - 64f) / 64f;
		unit(x, y, (1f - Math.abs(x) - Math.abs(y)) * zSign, out, o);
	}

	private static void unit(float x, float y, float z, float[] out, int o) {
		float l = (float) Math.sqrt(x * x + y * y + z * z);
		out[o] = x / l;
		out[o + 1] = y / l;
		out[o + 2] = z / l;
	}
}
