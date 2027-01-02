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

import java.util.Arrays;

import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getShort;
import static dev.stray.client.cs2.s2.zstd.Util.highestBit;
import static dev.stray.client.cs2.s2.zstd.Util.verify;

class Huffman
{
    public static final int MAX_SYMBOL = 255;

    public static final int MAX_TABLE_LOG = 12;
    public static final int MAX_FSE_TABLE_LOG = 6;

    // stats
    private final byte[] weights = new byte[MAX_SYMBOL + 1];
    private final int[] ranks = new int[MAX_TABLE_LOG + 1];

    // table
    private int tableLog = -1;
    private final byte[] symbols = new byte[1 << MAX_TABLE_LOG];
    private final byte[] numbersOfBits = new byte[1 << MAX_TABLE_LOG];

    private final FseTableReader reader = new FseTableReader();
    private final FiniteStateEntropy.Table fseTable = new FiniteStateEntropy.Table(MAX_FSE_TABLE_LOG);

    public boolean isLoaded()
    {
        return tableLog != -1;
    }

    public int readTable(byte[] data, int input, int size)
    {
        Arrays.fill(ranks, 0);

        // read table header
        verify(size > 0, input, "Not enough input bytes");
        int inputSize = data[input++] & 0xFF;

        int outputSize;
        if (inputSize >= 128) {
            outputSize = inputSize - 127;
            inputSize = ((outputSize + 1) / 2);

            verify(inputSize + 1 <= size, input, "Not enough input bytes");

            for (int i = 0; i < outputSize; i += 2) {
                int value = data[input + i / 2] & 0xFF;
                weights[i] = (byte) (value >>> 4);
                weights[i + 1] = (byte) (value & 0b1111);
            }
        }
        else {
            verify(inputSize + 1 <= size, input, "Not enough input bytes");

            int inputLimit = input + inputSize;
            input += reader.readFseTable(fseTable, data, input, inputLimit, FiniteStateEntropy.MAX_SYMBOL, MAX_FSE_TABLE_LOG);
            outputSize = FiniteStateEntropy.decompress(fseTable, data, input, inputLimit, weights);
        }

        int totalWeight = 0;
        for (int i = 0; i < outputSize; i++) {
            ranks[weights[i]]++;
            totalWeight += (1 << weights[i]) >> 1;   // TODO same as 1 << (weights[n] - 1)?
        }
        verify(totalWeight != 0, input, "Input is corrupted");

        tableLog = highestBit(totalWeight) + 1;
        verify(tableLog <= MAX_TABLE_LOG, input, "Input is corrupted");

        int rest = (1 << tableLog) - totalWeight;
        verify((rest & (rest - 1)) == 0, input, "Input is corrupted"); // a power of 2

        int lastWeight = highestBit(rest) + 1;

        weights[outputSize] = (byte) lastWeight;
        ranks[lastWeight]++;

        // populate table
        int nextRankStart = 0;
        for (int i = 1; i < tableLog + 1; ++i) {
            int current = nextRankStart;
            nextRankStart += ranks[i] << (i - 1);
            ranks[i] = current;
        }

        for (int n = 0; n < outputSize + 1; n++) {
            int weight = weights[n];
            int end = ranks[weight] + ((1 << weight) >> 1);  // TODO: 1 << (weight - 1) ??

            Arrays.fill(symbols, ranks[weight], end, (byte) n);
            Arrays.fill(numbersOfBits, ranks[weight], end, (byte) (tableLog + 1 - weight));
            ranks[weight] = end;
        }

        verify(ranks[1] >= 2 && (ranks[1] & 1) == 0, input, "Input is corrupted");

        return inputSize + 1;
    }

    public void decodeSingleStream(byte[] input, int start, int end, byte[] output, int outputLimit)
    {
        BitInputStream stream = new BitInputStream(input, start, end);

        // 4 symbols at a time
        int position = 0;
        while (position < outputLimit - 4 && !stream.load()) {
            for (int i = 0; i < 4; i++) {
                decodeSymbol(stream, output, position++);
            }
        }

        decodeTail(stream, start, output, position, outputLimit);
    }

    public void decode4Streams(byte[] input, int start, int end, byte[] output, int outputLimit)
    {
        verify(end - start >= 10, start, "Input is corrupted"); // jump table + 1 byte per stream

        int start1 = start + 6; // for the shorts we read below
        int start2 = start1 + (getShort(input, start) & 0xFFFF);
        int start3 = start2 + (getShort(input, start + 2) & 0xFFFF);
        int start4 = start3 + (getShort(input, start + 4) & 0xFFFF);

        verify(start2 < start3 && start3 < start4 && start4 < end, start, "Input is corrupted");

        BitInputStream stream1 = new BitInputStream(input, start1, start2);
        BitInputStream stream2 = new BitInputStream(input, start2, start3);
        BitInputStream stream3 = new BitInputStream(input, start3, start4);
        BitInputStream stream4 = new BitInputStream(input, start4, end);

        int segment = (outputLimit + 3) / 4;
        int position = 0; // in every segment
        while (3 * segment + position < outputLimit - 7) {
            for (int i = 0; i < 4; i++) {
                decodeSymbol(stream1, output, position);
                decodeSymbol(stream2, output, segment + position);
                decodeSymbol(stream3, output, 2 * segment + position);
                decodeSymbol(stream4, output, 3 * segment + position);
                position++;
            }
            if (stream1.load() || stream2.load() || stream3.load() || stream4.load()) {
                break;
            }
        }

        verify(position <= segment, start, "Input is corrupted");

        /// finish streams one by one
        decodeTail(stream1, start1, output, position, segment);
        decodeTail(stream2, start2, output, segment + position, 2 * segment);
        decodeTail(stream3, start3, output, 2 * segment + position, 3 * segment);
        decodeTail(stream4, start4, output, 3 * segment + position, outputLimit);
    }

    private void decodeTail(BitInputStream stream, int start, byte[] output, int position, int limit)
    {
        // closer to the end
        while (position < limit && !stream.load()) {
            decodeSymbol(stream, output, position++);
        }

        // not more data in bit stream, so no need to reload
        while (position < limit) {
            decodeSymbol(stream, output, position++);
        }

        verify(stream.isEndOfStream(), start, "Bit stream is not fully consumed");
    }

    private void decodeSymbol(BitInputStream stream, byte[] output, int position)
    {
        int value = stream.peek(tableLog);
        output[position] = symbols[value];
        stream.skip(numbersOfBits[value]);
    }
}
