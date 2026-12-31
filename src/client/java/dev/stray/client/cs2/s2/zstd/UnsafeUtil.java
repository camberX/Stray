package dev.stray.client.cs2.s2.zstd;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;

/** Stray: replaces aircompressor's sun.misc.Unsafe access with little-endian reads and writes in plain arrays. */
final class UnsafeUtil {
	private static final VarHandle S = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.LITTLE_ENDIAN);
	private static final VarHandle I = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN);
	private static final VarHandle L = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);

	private UnsafeUtil() {
	}

	static short getShort(byte[] a, int i) {
		return (short) S.get(a, i);
	}

	static int getInt(byte[] a, int i) {
		return (int) I.get(a, i);
	}

	static long getLong(byte[] a, int i) {
		return (long) L.get(a, i);
	}

	static void copyInt(byte[] from, int i, byte[] to, int j) {
		I.set(to, j, (int) I.get(from, i));
	}

	static void copyLong(byte[] from, int i, byte[] to, int j) {
		L.set(to, j, (long) L.get(from, i));
	}
}
