package dev.stray.client.cs2.s2;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Source 2 compiled resource (_c files): a header and a list of typed blocks. */
public final class Resource {
	public record Block(String type, int offset, int size) {
	}

	public final byte[] data;
	public final List<Block> list = new ArrayList<>();

	public Resource(byte[] data) {
		this.data = data;
		ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
		b.getInt(); // file size
		int headerVersion = b.getShort() & 0xFFFF;
		if (headerVersion != 12) {
			throw new IllegalStateException("not a resource (header " + headerVersion + ")");
		}
		b.getShort(); // version
		int blockOffset = b.getInt();
		int count = b.getInt();
		b.position(b.position() + blockOffset - 8);
		for (int i = 0; i < count; i++) {
			byte[] t = new byte[4];
			b.get(t);
			int pos = b.position();
			int offset = pos + b.getInt();
			int size = b.getInt();
			list.add(new Block(new String(t, StandardCharsets.US_ASCII), offset, size));
			b.position(pos + 8);
		}
	}

	/** The first block of a type, or null. */
	public Block block(String type) {
		for (Block block : list) {
			if (block.type.equals(type)) {
				return block;
			}
		}
		return null;
	}

	/** KV3 content of a block, or null when the block is missing or not KV3. */
	public Map<String, Object> kv3(String type) {
		return kv3(block(type));
	}

	@SuppressWarnings("unchecked")
	public Map<String, Object> kv3(Block block) {
		if (block == null || block.size < 4) {
			return null;
		}
		int magic = ByteBuffer.wrap(data, block.offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
		return Kv3.isKv3(magic) ? (Map<String, Object>) Kv3.read(data, block.offset, block.size) : null;
	}

	/** External references (RERL): resource ids to names. */
	public Map<Long, String> externalRefs() {
		Map<Long, String> out = new LinkedHashMap<>();
		Block block = block("RERL");
		if (block == null) {
			return out;
		}
		ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
		b.position(block.offset);
		int off = b.getInt();
		int count = b.getInt();
		b.position(block.offset + off);
		for (int i = 0; i < count; i++) {
			long id = b.getLong();
			int namePos = b.position();
			b.position(namePos + b.getInt());
			out.put(id, Kv3.cstr(b));
			b.position(namePos + 8);
		}
		return out;
	}
}
