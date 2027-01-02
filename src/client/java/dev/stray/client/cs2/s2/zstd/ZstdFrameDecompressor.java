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

import static dev.stray.client.cs2.s2.zstd.Constants.COMPRESSED_BLOCK;
import static dev.stray.client.cs2.s2.zstd.Constants.DEFAULT_MAX_OFFSET_CODE_SYMBOL;
import static dev.stray.client.cs2.s2.zstd.Constants.LITERALS_LENGTH_BITS;
import static dev.stray.client.cs2.s2.zstd.Constants.LITERAL_LENGTH_TABLE_LOG;
import static dev.stray.client.cs2.s2.zstd.Constants.LONG_NUMBER_OF_SEQUENCES;
import static dev.stray.client.cs2.s2.zstd.Constants.MAGIC_NUMBER;
import static dev.stray.client.cs2.s2.zstd.Constants.MATCH_LENGTH_BITS;
import static dev.stray.client.cs2.s2.zstd.Constants.MATCH_LENGTH_TABLE_LOG;
import static dev.stray.client.cs2.s2.zstd.Constants.MAX_BLOCK_SIZE;
import static dev.stray.client.cs2.s2.zstd.Constants.MAX_LITERALS_LENGTH_SYMBOL;
import static dev.stray.client.cs2.s2.zstd.Constants.MAX_MATCH_LENGTH_SYMBOL;
import static dev.stray.client.cs2.s2.zstd.Constants.MIN_BLOCK_SIZE;
import static dev.stray.client.cs2.s2.zstd.Constants.MIN_WINDOW_LOG;
import static dev.stray.client.cs2.s2.zstd.Constants.OFFSET_TABLE_LOG;
import static dev.stray.client.cs2.s2.zstd.Constants.RAW_BLOCK;
import static dev.stray.client.cs2.s2.zstd.Constants.RAW_LITERALS_BLOCK;
import static dev.stray.client.cs2.s2.zstd.Constants.RLE_BLOCK;
import static dev.stray.client.cs2.s2.zstd.Constants.RLE_LITERALS_BLOCK;
import static dev.stray.client.cs2.s2.zstd.Constants.SEQUENCE_ENCODING_BASIC;
import static dev.stray.client.cs2.s2.zstd.Constants.SEQUENCE_ENCODING_COMPRESSED;
import static dev.stray.client.cs2.s2.zstd.Constants.SEQUENCE_ENCODING_REPEAT;
import static dev.stray.client.cs2.s2.zstd.Constants.SEQUENCE_ENCODING_RLE;
import static dev.stray.client.cs2.s2.zstd.Constants.SIZE_OF_BLOCK_HEADER;
import static dev.stray.client.cs2.s2.zstd.Constants.SIZE_OF_INT;
import static dev.stray.client.cs2.s2.zstd.Constants.SIZE_OF_LONG;
import static dev.stray.client.cs2.s2.zstd.Constants.SIZE_OF_SHORT;
import static dev.stray.client.cs2.s2.zstd.Constants.TREELESS_LITERALS_BLOCK;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.copyInt;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.copyLong;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getInt;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getLong;
import static dev.stray.client.cs2.s2.zstd.UnsafeUtil.getShort;
import static dev.stray.client.cs2.s2.zstd.Util.get24BitLittleEndian;
import static dev.stray.client.cs2.s2.zstd.Util.mask;
import static dev.stray.client.cs2.s2.zstd.Util.verify;
import static java.lang.String.format;

public class ZstdFrameDecompressor
{
    private static final int[] DEC_32_TABLE = {4, 1, 2, 1, 4, 4, 4, 4};
    private static final int[] DEC_64_TABLE = {0, 0, 0, -1, 0, 1, 2, 3};

    private static final int V07_MAGIC_NUMBER = 0xFD2FB527;

    static final int MAX_WINDOW_SIZE = 1 << 23;

    private static final int[] LITERALS_LENGTH_BASE = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
            16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 0x80, 0x100, 0x200, 0x400, 0x800, 0x1000,
            0x2000, 0x4000, 0x8000, 0x10000};

    private static final int[] MATCH_LENGTH_BASE = {
            3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18,
            19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34,
            35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 0x83, 0x103, 0x203, 0x403, 0x803,
            0x1003, 0x2003, 0x4003, 0x8003, 0x10003};

    private static final int[] OFFSET_CODES_BASE = {
            0, 1, 1, 5, 0xD, 0x1D, 0x3D, 0x7D,
            0xFD, 0x1FD, 0x3FD, 0x7FD, 0xFFD, 0x1FFD, 0x3FFD, 0x7FFD,
            0xFFFD, 0x1FFFD, 0x3FFFD, 0x7FFFD, 0xFFFFD, 0x1FFFFD, 0x3FFFFD, 0x7FFFFD,
            0xFFFFFD, 0x1FFFFFD, 0x3FFFFFD, 0x7FFFFFD, 0xFFFFFFD};

    private static final FiniteStateEntropy.Table DEFAULT_LITERALS_LENGTH_TABLE = new FiniteStateEntropy.Table(
            6,
            new int[] {
                    0, 16, 32, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 32, 0, 0, 0, 0, 32, 0, 0, 32, 0, 32, 0, 32, 0, 0, 32, 0, 32, 0, 32, 0, 0, 16, 32, 0, 0, 48, 16, 32, 32, 32,
                    32, 32, 32, 32, 32, 0, 32, 32, 32, 32, 32, 32, 0, 0, 0, 0},
            new byte[] {
                    0, 0, 1, 3, 4, 6, 7, 9, 10, 12, 14, 16, 18, 19, 21, 22, 24, 25, 26, 27, 29, 31, 0, 1, 2, 4, 5, 7, 8, 10, 11, 13, 16, 17, 19, 20, 22, 23, 25, 25, 26, 28, 30, 0,
                    1, 2, 3, 5, 6, 8, 9, 11, 12, 15, 17, 18, 20, 21, 23, 24, 35, 34, 33, 32},
            new byte[] {
                    4, 4, 5, 5, 5, 5, 5, 5, 5, 5, 6, 5, 5, 5, 5, 5, 5, 5, 5, 6, 6, 6, 4, 4, 5, 5, 5, 5, 5, 5, 5, 6, 5, 5, 5, 5, 5, 5, 4, 4, 5, 6, 6, 4, 4, 5, 5, 5, 5, 5, 5, 5, 5,
                    6, 5, 5, 5, 5, 5, 5, 6, 6, 6, 6});

    private static final FiniteStateEntropy.Table DEFAULT_OFFSET_CODES_TABLE = new FiniteStateEntropy.Table(
            5,
            new int[] {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 16, 0, 0, 0, 0, 16, 0, 0, 0, 16, 0, 0, 0, 0, 0, 0, 0},
            new byte[] {0, 6, 9, 15, 21, 3, 7, 12, 18, 23, 5, 8, 14, 20, 2, 7, 11, 17, 22, 4, 8, 13, 19, 1, 6, 10, 16, 28, 27, 26, 25, 24},
            new byte[] {5, 4, 5, 5, 5, 5, 4, 5, 5, 5, 5, 4, 5, 5, 5, 4, 5, 5, 5, 5, 4, 5, 5, 5, 4, 5, 5, 5, 5, 5, 5, 5});

    private static final FiniteStateEntropy.Table DEFAULT_MATCH_LENGTH_TABLE = new FiniteStateEntropy.Table(
            6,
            new int[] {
                    0, 0, 32, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 16, 0, 32, 0, 32, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 32, 48, 16, 32, 32, 32, 32,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
            new byte[] {
                    0, 1, 2, 3, 5, 6, 8, 10, 13, 16, 19, 22, 25, 28, 31, 33, 35, 37, 39, 41, 43, 45, 1, 2, 3, 4, 6, 7, 9, 12, 15, 18, 21, 24, 27, 30, 32, 34, 36, 38, 40, 42, 44, 1,
                    1, 2, 4, 5, 7, 8, 11, 14, 17, 20, 23, 26, 29, 52, 51, 50, 49, 48, 47, 46},
            new byte[] {
                    6, 4, 5, 5, 5, 5, 5, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 4, 5, 5, 5, 5, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 4, 4, 5, 5, 5, 5, 6, 6, 6,
                    6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6});

    private final byte[] literals = new byte[MAX_BLOCK_SIZE + SIZE_OF_LONG]; // extra space to allow for long-at-a-time copy

    // current buffer containing literals
    private byte[] literalsBase;
    private int literalsAddress;
    private int literalsLimit;

    private final int[] previousOffsets = new int[3];

    private final CodeTable literalsLengthTable = new CodeTable(DEFAULT_LITERALS_LENGTH_TABLE, MAX_LITERALS_LENGTH_SYMBOL, LITERAL_LENGTH_TABLE_LOG);
    private final CodeTable offsetCodesTable = new CodeTable(DEFAULT_OFFSET_CODES_TABLE, DEFAULT_MAX_OFFSET_CODE_SYMBOL, OFFSET_TABLE_LOG);
    private final CodeTable matchLengthTable = new CodeTable(DEFAULT_MATCH_LENGTH_TABLE, MAX_MATCH_LENGTH_SYMBOL, MATCH_LENGTH_TABLE_LOG);

    private final Huffman huffman = new Huffman();
    private final FseTableReader fse = new FseTableReader();

    /**
     * Decompresses the frames in [input, inputLimit) of data to the start of output.
     *
     * @return the decompressed size
     */
    public int decompress(byte[] data, int input, int inputLimit, byte[] output)
    {
        int position = 0;
        if (output.length == 0) {
            return 0;
        }

        while (input < inputLimit) {
            reset();
            int frameStart = position;
            verifyMagic(data, input, inputLimit);
            input += SIZE_OF_INT;

            FrameHeader frameHeader = readFrameHeader(data, input, inputLimit);
            input += frameHeader.headerSize();

            boolean lastBlock;
            do {
                verify(input + SIZE_OF_BLOCK_HEADER <= inputLimit, input, "Not enough input bytes");

                // read block header
                int header = get24BitLittleEndian(data, input);
                input += SIZE_OF_BLOCK_HEADER;

                lastBlock = (header & 1) != 0;
                int blockType = (header >>> 1) & 0b11;
                int blockSize = (header >>> 3) & 0x1F_FFFF; // 21 bits
                int storedSize = blockType == RLE_BLOCK ? 1 : blockSize;

                verify(blockType <= COMPRESSED_BLOCK, input, "Invalid block type");
                verify(input + storedSize <= inputLimit, input, "Not enough input bytes");
                if (blockType == COMPRESSED_BLOCK) {
                    position = decodeCompressedBlock(data, input, blockSize, output, position, frameHeader.windowSize());
                }
                else {
                    verify(position + blockSize <= output.length, input, "Output buffer too small");
                    if (blockType == RAW_BLOCK) {
                        System.arraycopy(data, input, output, position, blockSize);
                    }
                    else {
                        Arrays.fill(output, position, position + blockSize, data[input]);
                    }
                    position += blockSize;
                }
                input += storedSize;
            }
            while (!lastBlock);

            if (frameHeader.hasChecksum()) {
                int hash = (int) XxHash64.hash(output, frameStart, position - frameStart);

                verify(input + SIZE_OF_INT <= inputLimit, input, "Not enough input bytes");
                int checksum = getInt(data, input);
                if (checksum != hash) {
                    throw new MalformedInputException(input, format("Bad checksum. Expected: %s, actual: %s", Integer.toHexString(checksum), Integer.toHexString(hash)));
                }

                input += SIZE_OF_INT;
            }
        }

        return position;
    }

    private void reset()
    {
        previousOffsets[0] = 1;
        previousOffsets[1] = 4;
        previousOffsets[2] = 8;

        literalsLengthTable.current = null;
        offsetCodesTable.current = null;
        matchLengthTable.current = null;
    }

    /**
     * @return the output position after the block
     */
    private int decodeCompressedBlock(byte[] data, int input, int blockSize, byte[] output, int position, int windowSize)
    {
        int inputLimit = input + blockSize;

        verify(blockSize <= MAX_BLOCK_SIZE, input, "Expected match length table to be present");
        verify(blockSize >= MIN_BLOCK_SIZE, input, "Compressed block size too small");

        // decode literals
        int literalsBlockType = data[input] & 0b11;
        if (literalsBlockType == RAW_LITERALS_BLOCK) {
            input = decodeRawLiterals(data, input, inputLimit);
        }
        else if (literalsBlockType == RLE_LITERALS_BLOCK) {
            input = decodeRleLiterals(data, input, blockSize);
        }
        else {
            boolean treeless = literalsBlockType == TREELESS_LITERALS_BLOCK;
            verify(!treeless || huffman.isLoaded(), input, "Dictionary is corrupted");
            input = decodeCompressedLiterals(data, input, blockSize, treeless);
        }

        verify(windowSize <= MAX_WINDOW_SIZE, input, "Window size too large (not yet supported)");

        return decompressSequences(data, input, inputLimit, output, position);
    }

    private int decompressSequences(byte[] data, int input, int inputLimit, byte[] output, int position)
    {
        final int fastOutputLimit = output.length - SIZE_OF_LONG;

        final byte[] literalsBase = this.literalsBase;
        final int literalsLimit = this.literalsLimit;
        int literalsInput = literalsAddress;

        verify(input < inputLimit, input, "Not enough input bytes");

        // decode header
        int sequenceCount = data[input++] & 0xFF;
        if (sequenceCount != 0) {
            if (sequenceCount == 255) {
                verify(input + SIZE_OF_SHORT <= inputLimit, input, "Not enough input bytes");
                sequenceCount = (getShort(data, input) & 0xFFFF) + LONG_NUMBER_OF_SEQUENCES;
                input += SIZE_OF_SHORT;
            }
            else if (sequenceCount > 127) {
                verify(input < inputLimit, input, "Not enough input bytes");
                sequenceCount = ((sequenceCount - 128) << 8) + (data[input++] & 0xFF);
            }

            verify(input + SIZE_OF_INT <= inputLimit, input, "Not enough input bytes");

            byte type = data[input++];

            input = literalsLengthTable.read((type >>> 6) & 0b11, data, input, inputLimit);
            input = offsetCodesTable.read((type >>> 4) & 0b11, data, input, inputLimit);
            input = matchLengthTable.read((type >>> 2) & 0b11, data, input, inputLimit);

            // decompress sequences
            BitInputStream bits = new BitInputStream(data, input, inputLimit);

            FiniteStateEntropy.Table literalsLengths = literalsLengthTable.current;
            FiniteStateEntropy.Table offsetCodes = offsetCodesTable.current;
            FiniteStateEntropy.Table matchLengths = matchLengthTable.current;

            int literalsLengthState = bits.read(literalsLengths.log2Size);
            int offsetCodesState = bits.read(offsetCodes.log2Size);
            int matchLengthState = bits.read(matchLengths.log2Size);

            while (sequenceCount > 0) {
                sequenceCount--;

                bits.load();
                if (bits.isOverflow()) {
                    verify(sequenceCount == 0, input, "Not all sequences were consumed");
                    break;
                }

                // decode sequence
                int literalsLengthCode = literalsLengths.symbol[literalsLengthState];
                int matchLengthCode = matchLengths.symbol[matchLengthState];
                int offsetCode = offsetCodes.symbol[offsetCodesState];

                int literalsLengthBits = LITERALS_LENGTH_BITS[literalsLengthCode];
                int matchLengthBits = MATCH_LENGTH_BITS[matchLengthCode];

                int offset = OFFSET_CODES_BASE[offsetCode] + bits.read(offsetCode);
                offset = offsetCode > 1 ? pushOffset(offset, 2) : repeatedOffset(literalsLengthCode == 0 ? offset + 1 : offset);

                int matchLength = MATCH_LENGTH_BASE[matchLengthCode] + bits.read(matchLengthBits);
                int literalsLength = LITERALS_LENGTH_BASE[literalsLengthCode] + bits.read(literalsLengthBits);

                int totalBits = literalsLengthBits + matchLengthBits + offsetCode;
                if (totalBits > 64 - 7 - (LITERAL_LENGTH_TABLE_LOG + MATCH_LENGTH_TABLE_LOG + OFFSET_TABLE_LOG)) {
                    bits.load();
                }

                literalsLengthState = literalsLengths.next(literalsLengthState, bits); // <= 9 bits
                matchLengthState = matchLengths.next(matchLengthState, bits); // <= 9 bits
                offsetCodesState = offsetCodes.next(offsetCodesState, bits); // <= 8 bits

                final int literalOutputLimit = position + literalsLength;
                final int matchOutputLimit = literalOutputLimit + matchLength;

                verify(matchOutputLimit <= output.length, input, "Output buffer too small");
                int literalEnd = literalsInput + literalsLength;
                verify(literalEnd <= literalsLimit, input, "Input is corrupted");

                int matchAddress = literalOutputLimit - offset;
                verify(matchAddress >= 0, input, "Input is corrupted");

                if (literalOutputLimit > fastOutputLimit) {
                    executeLastSequence(output, position, literalOutputLimit, matchOutputLimit, fastOutputLimit, literalsInput, matchAddress);
                }
                else {
                    // copy literals. literalOutputLimit <= fastOutputLimit, so we can copy
                    // long at a time with over-copy
                    do {
                        copyLong(literalsBase, literalsInput, output, position);
                        position += SIZE_OF_LONG;
                        literalsInput += SIZE_OF_LONG;
                    }
                    while (position < literalOutputLimit);
                    copyMatch(output, literalOutputLimit, matchOutputLimit, fastOutputLimit, offset);
                }
                position = matchOutputLimit;
                literalsInput = literalEnd;
            }
        }

        // last literal segment
        int lastLiteralsSize = literalsLimit - literalsInput;
        verify(position + lastLiteralsSize <= output.length, input, "Output buffer too small");
        System.arraycopy(literalsBase, literalsInput, output, position, lastLiteralsSize);
        return position + lastLiteralsSize;
    }

    /** Puts an offset first in the previous ones, dropping the one at {@code last}. */
    private int pushOffset(int offset, int last)
    {
        if (last == 2) {
            previousOffsets[2] = previousOffsets[1];
        }
        previousOffsets[1] = previousOffsets[0];
        previousOffsets[0] = offset;
        return offset;
    }

    /** The previous offset with this index (3 is one less than the last one), which becomes the last one. */
    private int repeatedOffset(int index)
    {
        if (index == 0) {
            return previousOffsets[0];
        }
        int offset = index == 3 ? previousOffsets[0] - 1 : previousOffsets[index];
        return pushOffset(offset == 0 ? 1 : offset, index == 1 ? 1 : 2);
    }

    private static void copyMatch(byte[] output, int position, int matchOutputLimit, int fastOutputLimit, int offset)
    {
        // the first 8 bytes
        int match = position - offset;
        if (offset < 8) {
            // 8 bytes apart so that we can copy long-at-a-time below
            for (int i = 0; i < 4; i++) {
                output[position + i] = output[match + i];
            }
            match += DEC_32_TABLE[offset];
            copyInt(output, match, output, position + 4);
            match -= DEC_64_TABLE[offset];
        }
        else {
            copyLong(output, match, output, position);
            match += SIZE_OF_LONG;
        }
        position += SIZE_OF_LONG;

        // If matchOutputLimit is < fastOutputLimit - SIZE_OF_LONG, we know that even after the head (8 bytes) has been copied, the
        // position will be within fastOutputLimit, so it's safe to copy blindly before checking the limit condition
        if (matchOutputLimit < fastOutputLimit - SIZE_OF_LONG) {
            do {
                copyLong(output, match, output, position);
                position += SIZE_OF_LONG;
                match += SIZE_OF_LONG;
            }
            while (position < matchOutputLimit);
        }
        else {
            while (position < fastOutputLimit) {
                copyLong(output, match, output, position);
                position += SIZE_OF_LONG;
                match += SIZE_OF_LONG;
            }

            while (position < matchOutputLimit) {
                output[position++] = output[match++];
            }
        }
    }

    /** The table for one kind of sequence code: a default one, or one read from the block. */
    private final class CodeTable
    {
        private final FiniteStateEntropy.Table basic;
        private final FiniteStateEntropy.Table own;
        private final int maxSymbol;
        private final int maxTableLog;
        private FiniteStateEntropy.Table current;

        CodeTable(FiniteStateEntropy.Table basic, int maxSymbol, int maxTableLog)
        {
            this.basic = basic;
            this.maxSymbol = maxSymbol;
            this.maxTableLog = maxTableLog;
            own = new FiniteStateEntropy.Table(maxTableLog);
        }

        /**
         * Sets the current table.
         *
         * @return the input position after it
         */
        int read(int encoding, byte[] data, int input, int inputLimit)
        {
            switch (encoding) {
                case SEQUENCE_ENCODING_BASIC -> current = basic;
                case SEQUENCE_ENCODING_RLE -> {
                    verify(input < inputLimit, input, "Not enough input bytes");

                    byte value = data[input++];
                    verify(value <= maxSymbol, input, "Value exceeds expected maximum value");

                    own.setRle(value);
                    current = own;
                }
                case SEQUENCE_ENCODING_COMPRESSED -> {
                    input += fse.readFseTable(own, data, input, inputLimit, maxSymbol, maxTableLog);
                    current = own;
                }
                case SEQUENCE_ENCODING_REPEAT -> verify(current != null, input, "Expected match length table to be present");
            }
            return input;
        }
    }

    private void executeLastSequence(byte[] output, int position, int literalOutputLimit, int matchOutputLimit, int fastOutputLimit, int literalInput, int match)
    {
        // copy literals
        if (position < fastOutputLimit) {
            // wild copy
            do {
                copyLong(literalsBase, literalInput, output, position);
                position += SIZE_OF_LONG;
                literalInput += SIZE_OF_LONG;
            }
            while (position < fastOutputLimit);

            literalInput -= position - fastOutputLimit;
            position = fastOutputLimit;
        }

        while (position < literalOutputLimit) {
            output[position++] = literalsBase[literalInput++];
        }

        // copy match
        while (position < matchOutputLimit) {
            output[position++] = output[match++];
        }
    }

    private void setLiterals(byte[] base, int address, int size)
    {
        literalsBase = base;
        literalsAddress = address;
        literalsLimit = address + size;
    }

    /**
     * @return the input position after the literals, like the two methods below
     */
    private int decodeCompressedLiterals(byte[] data, int input, int blockSize, boolean treeless)
    {
        verify(blockSize >= 5, input, "Not enough input bytes");

        // compressed
        int type = (data[input] >> 2) & 0b11;
        int headerSize = type < 2 ? 3 : type + 2;
        int sizeBits = type < 2 ? 10 : 4 * type + 6;

        // read 5 little-endian bytes
        long header = data[input] & 0xFF | (getInt(data, input + 1) & 0xFFFF_FFFFL) << 8;
        int uncompressedSize = (int) (header >>> 4) & mask(sizeBits);
        int compressedSize = (int) (header >>> (4 + sizeBits)) & mask(sizeBits);

        verify(uncompressedSize <= MAX_BLOCK_SIZE, input, "Block exceeds maximum size");
        verify(headerSize + compressedSize <= blockSize, input, "Input is corrupted");

        input += headerSize;

        int inputLimit = input + compressedSize;
        if (!treeless) {
            input += huffman.readTable(data, input, compressedSize);
        }

        setLiterals(literals, 0, uncompressedSize);

        if (type == 0) {
            huffman.decodeSingleStream(data, input, inputLimit, literals, uncompressedSize);
        }
        else {
            huffman.decode4Streams(data, input, inputLimit, literals, uncompressedSize);
        }

        return inputLimit;
    }

    private int decodeRleLiterals(byte[] data, int input, int blockSize)
    {
        int headerSize = literalsHeaderSize(data, input);
        // we need at least 4 bytes (3 for the header, 1 for the payload)
        verify(headerSize < 3 || blockSize >= SIZE_OF_INT, input, "Not enough input bytes");
        int size = literalsSize(data, input);
        input += headerSize;

        verify(size <= MAX_BLOCK_SIZE, input, "Output exceeds maximum block size");

        Arrays.fill(literals, 0, size + SIZE_OF_LONG, data[input++]);
        setLiterals(literals, 0, size);

        return input;
    }

    private int decodeRawLiterals(byte[] data, int input, int inputLimit)
    {
        int size = literalsSize(data, input);
        input += literalsHeaderSize(data, input);

        verify(input + size <= inputLimit, input, "Not enough input bytes");

        // Set literals pointer to [input, size], but only if we can copy 8 bytes at a time during sequence decoding
        // Otherwise, copy literals into buffer that's big enough to guarantee that
        if (size > (inputLimit - input) - SIZE_OF_LONG) {
            System.arraycopy(data, input, literals, 0, size);
            Arrays.fill(literals, size, size + SIZE_OF_LONG, (byte) 0);
            setLiterals(literals, 0, size);
        }
        else {
            setLiterals(data, input, size);
        }

        return input + size;
    }

    /** The length of the header of raw or RLE literals. */
    private static int literalsHeaderSize(byte[] data, int input)
    {
        return switch ((data[input] >> 2) & 0b11) {
            case 1 -> 2;
            case 3 -> 3;
            default -> 1;
        };
    }

    /** The number of raw or RLE literals, from their header. */
    private static int literalsSize(byte[] data, int input)
    {
        return switch (literalsHeaderSize(data, input)) {
            case 1 -> (data[input] & 0xFF) >>> 3;
            case 2 -> (getShort(data, input) & 0xFFFF) >>> 4;
            default -> get24BitLittleEndian(data, input) >>> 4;
        };
    }

    private static FrameHeader readFrameHeader(byte[] data, int input, int inputLimit)
    {
        verify(input < inputLimit, input, "Not enough input bytes");

        int available = inputLimit - input;
        int frameHeaderDescriptor = data[input++] & 0xFF;
        boolean singleSegment = (frameHeaderDescriptor & 0b100000) != 0;
        int dictionaryDescriptor = frameHeaderDescriptor & 0b11;
        int contentSizeDescriptor = frameHeaderDescriptor >>> 6;
        int dictionaryIdSize = dictionaryDescriptor == 0 ? 0 : (1 << (dictionaryDescriptor - 1));

        int headerSize = 1 +
                (singleSegment ? 0 : 1) +
                dictionaryIdSize +
                (contentSizeDescriptor == 0 ? (singleSegment ? 1 : 0) : (1 << contentSizeDescriptor));

        verify(headerSize <= available, input, "Not enough input bytes");

        // decode window size
        int windowSize = -1;
        if (!singleSegment) {
            int windowDescriptor = data[input++] & 0xFF;
            int exponent = windowDescriptor >>> 3;
            int mantissa = windowDescriptor & 0b111;

            int base = 1 << (MIN_WINDOW_LOG + exponent);
            windowSize = base + (base / 8) * mantissa;
        }

        verify(dictionaryIdSize == 0, input + dictionaryIdSize, "Custom dictionaries not supported");

        // decode content size
        long contentSize = switch (contentSizeDescriptor) {
            case 0 -> singleSegment ? data[input] & 0xFF : -1;
            case 1 -> (getShort(data, input) & 0xFFFF) + 256;
            case 2 -> getInt(data, input) & 0xFFFF_FFFFL;
            default -> getLong(data, input);
        };

        return new FrameHeader(headerSize, windowSize, contentSize, (frameHeaderDescriptor & 0b100) != 0);
    }

    private static void verifyMagic(byte[] data, int input, int inputLimit)
    {
        verify(inputLimit - input >= 4, input, "Not enough input bytes");

        int magic = getInt(data, input);
        verify(magic != V07_MAGIC_NUMBER, input, "Data encoded in unsupported ZSTD v0.7 format");
        if (magic != MAGIC_NUMBER) {
            throw new MalformedInputException(input, "Invalid magic prefix: " + Integer.toHexString(magic));
        }
    }
}
