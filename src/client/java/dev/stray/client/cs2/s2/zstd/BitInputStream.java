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

import static dev.stray.client.cs2.s2.zstd.Constants.SIZE_OF_LONG;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getLong;
import static dev.stray.client.cs2.s2.zstd.Util.highestBit;
import static dev.stray.client.cs2.s2.zstd.Util.verify;

/**
 * Bit streams are encoded as a byte-aligned little-endian stream. Thus, bits are laid out
 * in the following manner, and the stream is read from right to left.
 * <p>
 * <p>
 * ... [16 17 18 19 20 21 22 23] [8 9 10 11 12 13 14 15] [0 1 2 3 4 5 6 7]
 */
final class BitInputStream
{
    private final byte[] input;
    private final int start;
    private int address;
    private long bits;
    private int bitsConsumed;

    BitInputStream(byte[] input, int start, int end)
    {
        this.input = input;
        this.start = start;
        verify(end - start >= 1, start, "Bitstream is empty");

        int lastByte = input[end - 1] & 0xFF;
        verify(lastByte != 0, end, "Bitstream end mark not present");

        bitsConsumed = SIZE_OF_LONG - highestBit(lastByte);

        int size = end - start;
        if (size >= SIZE_OF_LONG) {  /* normal case */
            address = end - SIZE_OF_LONG;
            bits = getLong(input, address);
        }
        else {
            address = start;
            for (int i = 0; i < size; i++) {
                bits |= (input[start + i] & 0xFFL) << (8 * i);
            }
            bitsConsumed += (SIZE_OF_LONG - size) * 8;
        }
    }

    /**
     * @return numberOfBits in the low-order bits, without consuming them
     */
    int peek(int numberOfBits)
    {
        return (int) (((bits << bitsConsumed) >>> 1) >>> (63 - numberOfBits));
    }

    void skip(int numberOfBits)
    {
        bitsConsumed += numberOfBits;
    }

    int read(int numberOfBits)
    {
        int value = peek(numberOfBits);
        bitsConsumed += numberOfBits;
        return value;
    }

    /**
     * Refills the bits.
     *
     * @return whether the start of the stream has been reached
     */
    boolean load()
    {
        if (isOverflow() || address == start) {
            return true;
        }

        int consumedBytes = bitsConsumed >>> 3; // divide by 8
        int bytes = Math.min(consumedBytes, address - start);
        address -= bytes;
        bitsConsumed -= bytes * 8;
        bits = getLong(input, address);
        return bytes < consumedBytes;
    }

    /**
     * Whether more bits than the stream had were used, as of the last {@link #load()}.
     */
    boolean isOverflow()
    {
        return bitsConsumed > Long.SIZE;
    }

    boolean isEndOfStream()
    {
        return address == start && bitsConsumed == Long.SIZE;
    }
}
