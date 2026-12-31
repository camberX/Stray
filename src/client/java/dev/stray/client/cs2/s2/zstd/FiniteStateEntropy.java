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

import static dev.stray.client.cs2.s2.zstd.Util.verify;

final class FiniteStateEntropy
{
    public static final int MAX_SYMBOL = 255;
    public static final int MIN_TABLE_LOG = 5;

    private FiniteStateEntropy()
    {
    }

    public static int decompress(Table table, byte[] input, int start, int end, byte[] output)
    {
        int position = 0;

        // initialize the bit stream and the two FSE streams
        BitInputStream bits = new BitInputStream(input, start, end);
        int state1 = bits.read(table.log2Size);
        bits.load();
        int state2 = bits.read(table.log2Size);
        bits.load();

        byte[] symbols = table.symbol;

        // decode 4 symbols per loop
        while (position <= output.length - 4) {
            for (int i = 0; i < 2; i++) {
                output[position++] = symbols[state1];
                state1 = table.next(state1, bits);
                output[position++] = symbols[state2];
                state2 = table.next(state2, bits);
            }
            if (bits.load()) {
                break;
            }
        }

        while (true) {
            verify(position <= output.length - 2, start, "Output buffer is too small");
            output[position++] = symbols[state1];
            state1 = table.next(state1, bits);
            bits.load();
            if (bits.isOverflow()) {
                output[position++] = symbols[state2];
                break;
            }

            verify(position <= output.length - 2, start, "Output buffer is too small");
            output[position++] = symbols[state2];
            state2 = table.next(state2, bits);
            bits.load();
            if (bits.isOverflow()) {
                output[position++] = symbols[state1];
                break;
            }
        }

        return position;
    }

    public static final class Table
    {
        int log2Size;
        final int[] newState;
        final byte[] symbol;
        final byte[] numberOfBits;

        public Table(int log2Capacity)
        {
            this(log2Capacity, new int[1 << log2Capacity], new byte[1 << log2Capacity], new byte[1 << log2Capacity]);
        }

        public Table(int log2Size, int[] newState, byte[] symbol, byte[] numberOfBits)
        {
            this.log2Size = log2Size;
            this.newState = newState;
            this.symbol = symbol;
            this.numberOfBits = numberOfBits;
        }

        /** The state after this one, taking its bits from the stream. */
        int next(int state, BitInputStream bits)
        {
            return newState[state] + bits.read(numberOfBits[state]);
        }

        void setRle(byte value)
        {
            log2Size = 0;
            symbol[0] = value;
            newState[0] = 0;
            numberOfBits[0] = 0;
        }
    }
}
