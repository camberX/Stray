package dev.stray.client.visual;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static java.lang.System.arraycopy;

/*
 * Copyright 2014 Dhyan Blum
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/**
 * <p>
 * A decoder capable of processing a GIF data stream to render the graphics
 * contained in it. This implementation follows the official
 * <A HREF="http://www.w3.org/Graphics/GIF/spec-gif89a.txt">GIF
 * specification</A>.
 * </p>
 *
 * @author Dhyan Blum
 * @version 1.09 November 2017
 * Modified version by @Noamm9 & @ImJoyler
 * Modified for Stray: frames are drawn on request and not kept, and images over a pixel limit are refused.
 */
public final class GifDecoder {
    private static final int MAX_FRAMES = 4096;

    /**
     * @param in Raw image data as a byte[] array
     * @param maxPixels Most pixels the canvas or a single frame may have
     * @return A GifImage object exposing the properties of the GIF image.
     * @throws IOException If the image violates the GIF specification or is truncated.
     */
    public static GifImage read(final byte[] in, final int maxPixels) throws IOException {
        final GifImage img = new GifImage();
        GifFrame frame = null; // Currently open frame
        int pos = readHeader(in); // Read header, get next byte position
        pos = readLogicalScreenDescriptor(img, in, pos);
        checkSize(img.w, img.h, maxPixels);
        if (img.globalColTbl != null) {
            pos = readColTbl(in, img.globalColTbl, pos);
        }
        while (pos < in.length) {
            final int block = in[pos] & 0xFF;
            switch (block) {
                case 0x21: // Extension introducer
                    if (pos + 1 >= in.length) {
                        throw new IOException("Unexpected end of file.");
                    }
                    pos = switch (in[pos + 1] & 0xFF) {
                        case 0xFE -> // Comment extension
                            readTextExtension(in, pos);
                        case 0xFF -> // Application extension
                            readAppExt(img, in, pos);
                        case 0x01 -> {
                            frame = null; // End of current frame
                            yield readTextExtension(in, pos);
                        }
                        case 0xF9 -> {
                            frame = open(frame, img);
                            yield readGraphicControlExt(frame, in, pos);
                        }
                        default -> throw new IOException("Unknown extension at " + pos);
                    };
                    break;
                case 0x2C: // Image descriptor
                    frame = open(frame, img);
                    pos = readImgDescr(frame, in, pos);
                    checkSize(frame.w, frame.h, maxPixels);
                    if (img.frames.size() > MAX_FRAMES) {
                        throw new IOException("Too many frames.");
                    }
                    if (frame.localColTbl != null) {
                        pos = readColTbl(in, frame.localColTbl, pos);
                    }
                    pos = readImgData(frame, in, pos);
                    frame = null; // End of current frame
                    break;
                case 0x3B: // GIF Trailer
                    return img; // Found trailer, finished reading.
                default:
                    // Unknown block. The image is corrupted. Strategies: a) Skip
                    // and wait for a valid block. Experience: It'll get worse. b)
                    // Throw exception. c) Return gracefully if we are almost done
                    // processing. The frames we have so far should be error-free.
                    final double progress = 1.0 * pos / in.length;
                    if (progress < 0.9) {
                        throw new IOException("Unknown block at: " + pos);
                    }
                    pos = in.length; // Exit loop
            }
        }
        return img;
    }

    /** The frame that's already open, or a new one. */
    private static GifFrame open(final GifFrame frame, final GifImage img) {
        if (frame != null) {
            return frame;
        }
        img.frames.add(new GifFrame());
        return img.frames.getLast();
    }

    private static void checkSize(final int w, final int h, final int maxPixels) throws IOException {
        if (w < 1 || h < 1 || (long) w * h > maxPixels) {
            throw new IOException("Bad size: " + w + "x" + h);
        }
    }

    /** 16 bit, least significant byte first. */
    private static int readShort(final byte[] in, final int i) {
        return in[i] & 0xFF | (in[i + 1] & 0xFF) << 8;
    }

    /**
     * @param img GIF image
     * @param in  Raw data
     * @param i   Index of the first byte of the application extension
     * @return Index of the first byte after this extension
     */
    static int readAppExt(final GifImage img, final byte[] in, int i) {
        i += 14; // Go to sub-block size, it's value should be 3
        // The only app extension widely used is NETSCAPE, it's got 3 data bytes
        if (in[i] == 3) {
            // in[i+1] should have value 01, in[i+5] should be block terminator
            img.repetitions = in[i + 2] & 0xFF | in[i + 3] & 0xFF << 8; // Short
            return i + 5;
        } // Skip unknown application extensions
        while (in[i] != 0) { // While sub-block size != 0
            i += (in[i] & 0xFF) + 1; // Skip to next sub-block
        }
        return i + 1;
    }

    /**
     * @param in     Raw data
     * @param colors Pre-initialized target array to store ARGB colors
     * @param i      Index of the color table's first byte
     * @return Index of the first byte after the color table
     */
    static int readColTbl(final byte[] in, final int[] colors, int i) {
        for (int c = 0; c < colors.length; c++, i += 3) { // Opaque, a byte each for red, green and blue
            colors[c] = 0xFF000000 | (in[i] & 0xFF) << 16 | (in[i + 1] & 0xFF) << 8 | in[i + 2] & 0xFF;
        }
        return i;
    }

    /**
     * @param fr GIF frame
     * @param in Raw data
     * @param i  Index of the extension introducer
     * @return Index of the first byte after this block
     */
    static int readGraphicControlExt(final GifFrame fr, final byte[] in, final int i) {
        fr.disposalMethod = (in[i + 3] & 0b00011100) >>> 2; // Bits 4-2
        fr.transpColFlag = (in[i + 3] & 1) == 1; // Bit 0
        fr.delay = readShort(in, i + 4);
        fr.transpColIndex = in[i + 6] & 0xFF; // Byte 6
        return i + 8; // Skipped byte 7 (blockTerminator), as it's always 0x00
    }

    /**
     * @param in  Raw data
     * @return Index of the first byte after this block
     * @throws IOException If the GIF header/trailer is missing, incomplete or unknown
     */
    static int readHeader(final byte[] in) throws IOException {
        if (in.length < 6) { // Check first 6 bytes
            throw new IOException("Image is truncated.");
        }
        final String header = new String(in, 0, 6);
        if (! header.equals("GIF87a") && ! header.equals("GIF89a")) {
            throw new IOException("Invalid GIF header.");
        }
        return 6;
    }

    /**
     * @param fr The GIF frame to whom this image descriptor belongs
     * @param in Raw data
     * @param i  Index of the first byte of this block, i.e. the minCodeSize
     * @return Byte index
     */
    static int readImgData(final GifFrame fr, final byte[] in, int i) {
        final int minCodeSize = in[i++] & 0xFF; // Read code size, go to block
        fr.firstCodeSize = minCodeSize + 1; // Add 1 bit for CLEAR and EOI
        fr.clearCode = 1 << minCodeSize; // CLEAR = 2^minCodeSize
        fr.endOfInfoCode = fr.clearCode + 1;
        final ByteArrayOutputStream imgData = new ByteArrayOutputStream();
        int subBlockSize = in[i] & 0xFF;
        while (subBlockSize > 0) { // While block has data
            final int nextSubBlockSizePos = i + subBlockSize + 1;
            if (nextSubBlockSizePos >= in.length) {
                // Sub-block exceeds file end, only use remaining bytes
                imgData.write(in, i + 1, in.length - i - 1);
                i = in.length;
                break;
            }
            imgData.write(in, i + 1, subBlockSize);
            i = nextSubBlockSizePos; // Move to next sub-block size
            subBlockSize = in[i] & 0xFF;
        }
        imgData.write(0); // BitReader needs 2 more 0-bytes
        imgData.write(0);
        fr.data = imgData.toByteArray(); // Holds LZW encoded data
        return i + 1; // Skip last sub-block size, should be 0
    }

    /**
     * @param fr The GIF frame to whom this image descriptor belongs
     * @param in Raw data
     * @param i  Index of the image separator, i.e. the first block byte
     * @return Index of the first byte after this block
     */
    static int readImgDescr(final GifFrame fr, final byte[] in, final int i) {
        fr.x = readShort(in, i + 1); // Byte 1-2: left
        fr.y = readShort(in, i + 3); // Byte 3-4: top
        fr.w = readShort(in, i + 5); // Byte 5-6: width
        fr.h = readShort(in, i + 7); // Byte 7-8: height
        final byte b = in[i + 9]; // Byte 9 is a packed byte
        fr.localColTbl = colTbl(b);
        fr.interlaceFlag = (b & 0b01000000) != 0; // Bit 6
        return i + 10;
    }

    /** An empty color table if the packed byte says there is one (bit 7), else null. */
    private static int[] colTbl(final byte packed) {
        return packed < 0 ? new int[2 << (packed & 7)] : null; // Bits 2-0: 2^(N+1), as per the spec
    }

    /**
     * @param img GIF image
     * @param i   Start index of this block.
     * @return Index of the first byte after this block.
     */
    static int readLogicalScreenDescriptor(final GifImage img, final byte[] in, final int i) {
        img.w = readShort(in, i);
        img.h = readShort(in, i + 2);
        img.globalColTbl = colTbl(in[i + 4]); // Byte 4 is a packed byte
        return i + 7; // Skipped the background color and the pixel aspect ratio
    }

    /**
     * @param in  Raw data
     * @param pos Index of the extension introducer
     * @return Index of the first byte after this block
     */
    static int readTextExtension(final byte[] in, final int pos) {
        int i = pos + 2; // Skip extension introducer and label
        int subBlockSize = in[i++] & 0xFF;
        while (subBlockSize != 0 && i < in.length) {
            i += subBlockSize;
            subBlockSize = in[i++] & 0xFF;
        }
        return i;
    }

    static final class BitReader {
        private int nextBitToRead;
        private int numberOfBitsToRead;
        private int bitMask; // Used to kill unwanted higher bits
        private byte[] bytes; // Data array

        // To avoid costly bounds checks, 'in' needs 2 more 0-bytes at the end
        private void init(final byte[] bytes) {
            this.bytes = bytes;
            nextBitToRead = 0;
        }

        private int read() {
            final int i = nextBitToRead >>> 3; // Byte = bit / 8
            // Glue three bytes together, then drop the bits that were already read
            final int buffer = (bytes[i] & 0xFF | (bytes[i + 1] & 0xFF) << 8 | (bytes[i + 2] & 0xFF) << 16) >>> (nextBitToRead & 7);
            nextBitToRead += numberOfBitsToRead;
            return buffer & bitMask; // Kill the unwanted higher bits
        }

        private void setNumberOfBitsToRead(final int numberOfBitsToRead) {
            this.numberOfBitsToRead = numberOfBitsToRead;
            bitMask = (1 << numberOfBitsToRead) - 1;
        }
    }

    static final class CodeTable {
        private final int[][] table = new int[4096][1]; // Maps codes to lists of colors
        private int initTableSize; // Number of colors +2 for CLEAR + EOI
        private int initCodeSize; // Initial code size
        private int codeSize; // Current code size, maximum is 12 bits
        private int nextCode; // Next available code for a new entry
        private int nextCodeLimit; // Increase codeSize when nextCode == limit
        private BitReader bitReader; // Notify when code sizes increases

        private void add(final int[] indices) {
            if (nextCode < 4096) {
                if (nextCode == nextCodeLimit && codeSize < 12) {
                    setCodeSize(codeSize + 1); // Max code size is 12
                }
                table[nextCode++] = indices;
            }
        }

        private void clear() {
            setCodeSize(initCodeSize);
            nextCode = initTableSize; // Don't recreate table, reset pointer
        }

        private void setCodeSize(final int size) {
            codeSize = size;
            bitReader.setNumberOfBitsToRead(size);
            nextCodeLimit = (1 << size) - 1; // 2^codeSize - 1
        }

        private void init(final GifFrame fr, final int[] activeColTbl, final BitReader br) {
            this.bitReader = br;
            final int numColors = activeColTbl.length;
            initCodeSize = fr.firstCodeSize;
            initTableSize = fr.endOfInfoCode + 1;
            // Fresh arrays: a previous frame with a smaller code size may have stored multi-pixel
            // entries at these indices, writing [0] in place would leave them several pixels long
            for (int c = fr.clearCode - 1; c >= 0; c--) {
                table[c] = new int[] { c < numColors ? activeColTbl[c] : 0 }; // Translated color
            }
            table[fr.clearCode] = new int[] { fr.clearCode }; // CLEAR
            table[fr.endOfInfoCode] = new int[] { fr.endOfInfoCode }; // EOI
            // Locate transparent color in code table and set to 0
            if (fr.transpColFlag && fr.transpColIndex < fr.clearCode) {
                table[fr.transpColIndex][0] = 0;
            }
        }
    }

    static final class GifFrame {
        // Graphic control extension (optional)
        // Disposal: 0=NO_ACTION, 1=NO_DISPOSAL, 2=RESTORE_BG, 3=RESTORE_PREV
        private int disposalMethod; // 0-3 as above, 4-7 undefined
        private boolean transpColFlag; // 1 Bit
        private int delay; // Unsigned, LSByte first, n * 1/100 * s
        private int transpColIndex; // 1 Byte
        // Image descriptor
        private int x; // Position on the canvas from the left
        private int y; // Position on the canvas from the top
        private int w; // May be smaller than the base image
        private int h; // May be smaller than the base image
        private boolean interlaceFlag; // Is an interlace image? 1 Bit
        private int[] localColTbl; // Local color table (optional)
        // Image data
        private int firstCodeSize; // LZW minimum code size + 1 for CLEAR & EOI
        private int clearCode;
        private int endOfInfoCode;
        private byte[] data; // Holds LZW encoded data
    }

    public static final class GifImage {
        private final List<GifFrame> frames = new ArrayList<GifFrame>(64);
        private final BitReader bits = new BitReader();
        private final CodeTable codes = new CodeTable();
        public int[] globalColTbl; // Global color table (optional)
        public int repetitions = 0; // 0: infinite loop, N: number of loops
        private int w; // Unsigned 16 Bit, the least significant byte first
        private int h; // Unsigned 16 Bit, the least significant byte first
        private BufferedImage img = null; // Currently, drawn frame
        private Graphics2D g;
        private int drawn = -1; // Last frame drawn on the canvas
        private int[] shown; // The canvas with that frame, before its disposal

        private int[] decode(final GifFrame fr, final int[] activeColTbl) {
            codes.init(fr, activeColTbl, bits);
            bits.init(fr.data); // Incoming codes
            final int[] out = new int[fr.w * fr.h]; // Target image pixel array
            final int[][] tbl = codes.table; // Code table
            codes.clear(); // Init code table
            bits.read(); // Skip leading clear code
            int code = bits.read(); // Read first code
            int outPos = write(tbl[code], out, 0); // Next pixel position in the output image array
            try {
                while (true) {
                    final int[] prevVals = tbl[code];
                    code = bits.read(); // Get next code in stream
                    if (code == fr.clearCode) { // After a CLEAR table, there is
                        codes.clear(); // no previous code, we need to read
                        code = bits.read(); // a new one
                        outPos = write(tbl[code], out, outPos);
                        continue; // Back to the loop with a valid previous code
                    }
                    else if (code == fr.endOfInfoCode) {
                        break;
                    }
                    final int[] prevValsAndK = Arrays.copyOf(prevVals, prevVals.length + 1);
                    // A code that isn't in the table yet is the previous one and its own first pixel
                    final int[] pixels = code < codes.nextCode ? tbl[code] : prevValsAndK;
                    prevValsAndK[prevVals.length] = pixels[0]; // K
                    outPos = write(pixels, out, outPos);
                    codes.add(prevValsAndK); // Previous indices + K
                }
            } catch (final ArrayIndexOutOfBoundsException ignored) {
            }
            return out;
        }

        /** Copies the pixels to the output and returns where the next ones go. */
        private static int write(final int[] pixels, final int[] out, final int outPos) {
            arraycopy(pixels, 0, out, outPos, pixels.length);
            return outPos + pixels.length;
        }

        private int[] deinterlace(final int[] src, final GifFrame fr) {
            final int w = fr.w;
            final int[] dest = new int[src.length];
            // Interlaced images are organized in 4 sets of pixel lines: every 8th line starting
            // from 0, every 8th from 4, every 4th from 2 and every 2nd from 1 (biggest group)
            final int[][] sets = { { 0, 8 }, { 4, 8 }, { 2, 4 }, { 1, 2 } };
            int from = 0;
            for (final int[] set : sets) {
                for (int y = set[0]; y < fr.h; y += set[1], from += w) {
                    arraycopy(src, from, dest, y * w, w);
                }
            }
            return dest; // All pixel lines have now been rearranged
        }

        private void drawFrame(final GifFrame fr) {
            // Get pixels from data stream, in the color table that is active for this frame
            int[] pixels = decode(fr, fr.localColTbl != null ? fr.localColTbl : globalColTbl);
            if (fr.interlaceFlag) {
                pixels = deinterlace(pixels, fr); // Rearrange pixel lines
            }
            final int[] canvas = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
            // Restore previous means the canvas as it was before this frame was drawn
            final int[] prevPx = fr.disposalMethod == 3 ? canvas.clone() : null;

            // Create image of type 2=ARGB for frame area
            final BufferedImage frame = new BufferedImage(fr.w, fr.h, 2);
            arraycopy(pixels, 0, ((DataBufferInt) frame.getRaster().getDataBuffer()).getData(), 0, pixels.length);
            // Draw frame area on top of working image
            g.drawImage(frame, fr.x, fr.y, null);

            // Keep what this frame looks like: its disposal changes the canvas
            arraycopy(canvas, 0, shown, 0, shown.length);

            // Handle disposal of current frame
            if (fr.disposalMethod == 2) {
                // Restore to background color (clear frame area only)
                g.clearRect(fr.x, fr.y, fr.w, fr.h);
            }
            else if (fr.disposalMethod == 3) {
                // Restore previous frame
                arraycopy(prevPx, 0, canvas, 0, canvas.length);
            }
        }

        /**
         * If not 0, the delay specifies how many hundredths (1/100) of a second
         * to wait before displaying the frame <i>after</i> the current frame.
         *
         * @param index Index of the current frame, 0 to N-1
         * @return Delay as number of hundredths (1/100) of a second
         */
        public int getDelay(final int index) {
            return frames.get(index).delay;
        }

        /**
         * @param index Index of the frame to return, starting from 0. Going forward one at a time
         *              draws one frame per call; going back starts over from the first frame.
         * @return The whole canvas as ARGB pixels. Only valid until the next call.
         */
        public int[] getFrame(final int index) {
            if (img == null) { // Init
                img = new BufferedImage(w, h, 2); // 2 = ARGB
                g = img.createGraphics();
                g.setBackground(new Color(0, true)); // Transparent color
                shown = new int[w * h];
            }
            if (index < drawn) {
                g.clearRect(0, 0, w, h);
                drawn = -1;
            }
            while (drawn < index) {
                drawFrame(frames.get(++drawn));
            }
            return shown;
        }

        /**
         * @return The number of frames contained in this GIF image
         */
        public int getFrameCount() {
            return frames.size();
        }

        /**
         * @return The height of the GIF image
         */
        public int getHeight() {
            return h;
        }

        /**
         * @return The width of the GIF image
         */
        public int getWidth() {
            return w;
        }
    }
}