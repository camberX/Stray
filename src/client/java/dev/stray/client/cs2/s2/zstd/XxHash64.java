/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.stray.client.cs2.s2.zstd;

import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getInt;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getLong;
import static java.lang.Long.rotateLeft;

// Forked from https://github.com/airlift/slice
// This Unsafe-based implementation exists only to serve the Zstd Java implementation,
// which also uses Unsafe throughout. For public use, see io.airlift.compress.v3.xxhash.XxHash64Hasher
final class XxHash64
{
    private static final long PRIME64_1 = 0x9E3779B185EBCA87L;
    private static final long PRIME64_2 = 0xC2B2AE3D27D4EB4FL;
    private static final long PRIME64_3 = 0x165667B19E3779F9L;
    private static final long PRIME64_4 = 0x85EBCA77C2b2AE63L;
    private static final long PRIME64_5 = 0x27D4EB2F165667C5L;

    /** The hash with seed 0. */
    public static long hash(byte[] data, int address, int length)
    {
        int end = address + length;
        // updateBody() processes up to the closest 32 byte boundary
        long hash = length >= 32 ? updateBody(data, address, length) : PRIME64_5;
        address += length & 0xFFFFFFE0;

        hash += length;

        while (address <= end - 8) {
            hash = updateTail(hash, getLong(data, address));
            address += 8;
        }

        if (address <= end - 4) {
            hash = updateTail(hash, getInt(data, address));
            address += 4;
        }

        while (address < end) {
            hash = updateTail(hash, data[address++]);
        }

        return finalShuffle(hash);
    }

    private static long updateBody(byte[] data, int address, int length)
    {
        long v1 = PRIME64_1 + PRIME64_2;
        long v2 = PRIME64_2;
        long v3 = 0;
        long v4 = -PRIME64_1;

        for (int remaining = length; remaining >= 32; remaining -= 32) {
            v1 = mix(v1, getLong(data, address));
            v2 = mix(v2, getLong(data, address + 8));
            v3 = mix(v3, getLong(data, address + 16));
            v4 = mix(v4, getLong(data, address + 24));
            address += 32;
        }

        long hash = rotateLeft(v1, 1) + rotateLeft(v2, 7) + rotateLeft(v3, 12) + rotateLeft(v4, 18);

        hash = update(hash, v1);
        hash = update(hash, v2);
        hash = update(hash, v3);
        hash = update(hash, v4);

        return hash;
    }

    private static long mix(long current, long value)
    {
        return rotateLeft(current + value * PRIME64_2, 31) * PRIME64_1;
    }

    private static long update(long hash, long value)
    {
        long temp = hash ^ mix(0, value);
        return temp * PRIME64_1 + PRIME64_4;
    }

    private static long updateTail(long hash, long value)
    {
        long temp = hash ^ mix(0, value);
        return rotateLeft(temp, 27) * PRIME64_1 + PRIME64_4;
    }

    private static long updateTail(long hash, int value)
    {
        long unsigned = value & 0xFFFF_FFFFL;
        long temp = hash ^ (unsigned * PRIME64_1);
        return rotateLeft(temp, 23) * PRIME64_2 + PRIME64_3;
    }

    private static long updateTail(long hash, byte value)
    {
        int unsigned = value & 0xFF;
        long temp = hash ^ (unsigned * PRIME64_5);
        return rotateLeft(temp, 11) * PRIME64_1;
    }

    private static long finalShuffle(long hash)
    {
        hash ^= hash >>> 33;
        hash *= PRIME64_2;
        hash ^= hash >>> 29;
        hash *= PRIME64_3;
        hash ^= hash >>> 32;
        return hash;
    }
}
