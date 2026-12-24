/*
 * Parts of this file are based on the QR Code generator library,
 * Copyright (c) Project Nayuki (MIT License). See res/raw/third_party_licenses.txt.
 */

package io.github.domanell.arcvolume;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * QR code generator (ISO/IEC 18004) for one use: a short text followed by decimal digits, with
 * error correction level M. The digits go to a numeric segment, which stores 3 digits in 10 bits.
 *
 * <p>Versions above {@link #MAX_VERSION} are not used: their modules are too small to be read
 * from a photo of the TV that a messenger has scaled down.
 */
final class QrCode {
    static final int MAX_VERSION = 25;

    /* Level M, by version: error correction codewords per block, and number of blocks. */
    private static final int[] ECC_PER_BLOCK = {0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22,
        22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28};
    private static final int[] BLOCKS = {0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8,
        9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21};

    private static final int MODE_NUMERIC = 1;
    private static final int MODE_BYTE = 4;
    /** The format information bits of level M. */
    private static final int LEVEL_M = 0;

    final int size;
    private final int version;
    private final boolean[][] dark;
    /** Modules of the fixed patterns, which hold no data and are not masked. */
    private final boolean[][] fixed;

    private QrCode(int version, byte[] codewords) {
        this.version = version;
        size = 17 + 4 * version;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
        drawPatterns();
        drawCodewords(codewords);
        int best = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormat(mask);
            int penalty = penalty();
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                best = mask;
            }
            applyMask(mask);
        }
        applyMask(best);
        drawFormat(best);
    }

    boolean dark(int x, int y) {
        return dark[y][x];
    }

    /** The code of the smallest version that holds {@code text} and {@code digits}. */
    static QrCode encode(String text, String digits) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        for (int version = 1; version <= MAX_VERSION; version++) {
            if (bitLength(version, bytes.length, digits.length()) <= dataCodewords(version) * 8) {
                return new QrCode(version, addErrorCorrection(version,
                        data(version, bytes, digits)));
            }
        }
        throw new IllegalArgumentException("Too much data for a QR code: " + digits.length());
    }

    /** How many digits fit after a text of {@code textBytes} bytes. */
    static int maxDigits(int textBytes) {
        int digits = 0;
        while (bitLength(MAX_VERSION, textBytes, digits + 1) <= dataCodewords(MAX_VERSION) * 8) {
            digits++;
        }
        return digits;
    }

    private static int bitLength(int version, int bytes, int digits) {
        return 4 + byteCountBits(version) + 8 * bytes
                + 4 + digitCountBits(version) + (10 * digits + 2) / 3;
    }

    private static int byteCountBits(int version) {
        return version < 10 ? 8 : 16;
    }

    private static int digitCountBits(int version) {
        return version < 10 ? 10 : 12;
    }

    /** All codewords that fit the version, data and error correction together. */
    private static int totalCodewords(int version) {
        int modules = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int alignment = version / 7 + 2;
            modules -= (25 * alignment - 10) * alignment - 55;
            if (version >= 7) {
                modules -= 36;
            }
        }
        return modules / 8;
    }

    private static int dataCodewords(int version) {
        return totalCodewords(version) - ECC_PER_BLOCK[version] * BLOCKS[version];
    }

    private static final class BitWriter {
        final byte[] bytes;
        int length;

        BitWriter(int capacity) {
            bytes = new byte[capacity];
        }

        void write(int value, int bits) {
            for (int i = bits - 1; i >= 0; i--, length++) {
                bytes[length >> 3] |= (byte) ((value >> i & 1) << (7 - (length & 7)));
            }
        }
    }

    private static byte[] data(int version, byte[] text, String digits) {
        BitWriter out = new BitWriter(dataCodewords(version));
        out.write(MODE_BYTE, 4);
        out.write(text.length, byteCountBits(version));
        for (byte b : text) {
            out.write(b & 0xFF, 8);
        }
        out.write(MODE_NUMERIC, 4);
        out.write(digits.length(), digitCountBits(version));
        for (int i = 0; i < digits.length(); i += 3) {
            int end = Math.min(i + 3, digits.length());
            out.write(Integer.parseInt(digits.substring(i, end)), 3 * (end - i) + 1);
        }
        // The rest is zero bits, which end the data, and then the standard filler bytes.
        int used = (Math.min(out.length + 4, out.bytes.length * 8) + 7) / 8;
        for (int i = used; i < out.bytes.length; i++) {
            out.bytes[i] = (byte) ((i - used) % 2 == 0 ? 0xEC : 0x11);
        }
        return out.bytes;
    }

    /** Splits the data into blocks, adds the error correction and interleaves the blocks. */
    private static byte[] addErrorCorrection(int version, byte[] data) {
        int blocks = BLOCKS[version];
        int ecc = ECC_PER_BLOCK[version];
        int total = totalCodewords(version);
        int shortBlocks = blocks - total % blocks;
        int shortData = total / blocks - ecc;
        byte[] divisor = divisor(ecc);
        byte[] out = new byte[total];
        int from = 0;
        for (int block = 0; block < blocks; block++) {
            int length = shortData + (block < shortBlocks ? 0 : 1);
            byte[] part = Arrays.copyOfRange(data, from, from + length);
            from += length;
            for (int i = 0; i < length; i++) {
                // Only the long blocks have the last data codeword.
                out[i < shortData ? i * blocks + block
                        : shortData * blocks + block - shortBlocks] = part[i];
            }
            byte[] remainder = remainder(part, divisor);
            for (int i = 0; i < ecc; i++) {
                out[data.length + i * blocks + block] = remainder[i];
            }
        }
        return out;
    }

    /** The Reed-Solomon generator polynomial without its leading coefficient. */
    private static byte[] divisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                result[j] = (byte) multiply(result[j] & 0xFF, root);
                if (j + 1 < degree) {
                    result[j] ^= result[j + 1];
                }
            }
            root = multiply(root, 2);
        }
        return result;
    }

    private static byte[] remainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) {
                result[i] ^= (byte) multiply(divisor[i] & 0xFF, factor);
            }
        }
        return result;
    }

    /** Multiplication in GF(256) modulo 0x11D. */
    private static int multiply(int a, int b) {
        int result = 0;
        for (int i = 7; i >= 0; i--) {
            result = result << 1 ^ (result >>> 7) * 0x11D;
            result ^= (b >>> i & 1) * a;
        }
        return result;
    }

    private void setFixed(int x, int y, boolean on) {
        dark[y][x] = on;
        fixed[y][x] = true;
    }

    private void drawPatterns() {
        for (int i = 0; i < size; i++) {
            setFixed(6, i, i % 2 == 0);
            setFixed(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int[] centers = alignmentCenters();
        int last = centers.length - 1;
        for (int i = 0; i <= last; i++) {
            for (int j = 0; j <= last; j++) {
                boolean onFinder = i == 0 && j == 0 || i == 0 && j == last || i == last && j == 0;
                if (!onFinder) {
                    drawAlignment(centers[i], centers[j]);
                }
            }
        }
        drawFormat(0);
        drawVersion();
    }

    /** A finder pattern with its light border, cut at the edges of the code. */
    private void drawFinder(int centerX, int centerY) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = centerX + dx;
                int y = centerY + dy;
                if (x >= 0 && x < size && y >= 0 && y < size) {
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    setFixed(x, y, ring != 2 && ring != 4);
                }
            }
        }
    }

    private void drawAlignment(int centerX, int centerY) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFixed(centerX + dx, centerY + dy,
                        Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    /** Alignment pattern positions; this step formula holds for every version but 32. */
    private int[] alignmentCenters() {
        if (version == 1) {
            return new int[0];
        }
        int count = version / 7 + 2;
        int step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] centers = new int[count];
        centers[0] = 6;
        for (int i = count - 1, at = size - 7; i > 0; i--, at -= step) {
            centers[i] = at;
        }
        return centers;
    }

    private void drawFormat(int mask) {
        int data = LEVEL_M << 3 | mask;
        int check = data;
        for (int i = 0; i < 10; i++) {
            check = check << 1 ^ (check >>> 9) * 0x537;
        }
        int bits = (data << 10 | check) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean on = (bits >>> i & 1) != 0;
            // One copy around the top left finder, skipping the timing patterns.
            if (i < 8) {
                setFixed(8, i < 6 ? i : i + 1, on);
            } else {
                setFixed(i == 8 ? 7 : 14 - i, 8, on);
            }
            // The other copy is split between the two other finders.
            if (i < 8) {
                setFixed(size - 1 - i, 8, on);
            } else {
                setFixed(8, size - 15 + i, on);
            }
        }
        setFixed(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7) {
            return;
        }
        int check = version;
        for (int i = 0; i < 12; i++) {
            check = check << 1 ^ (check >>> 11) * 0x1F25;
        }
        int bits = version << 12 | check;
        for (int i = 0; i < 18; i++) {
            boolean on = (bits >>> i & 1) != 0;
            int along = i / 3;
            int across = size - 11 + i % 3;
            setFixed(across, along, on);
            setFixed(along, across, on);
        }
    }

    /** Fills the free modules in two-column strips from the right, going up and down in turn. */
    private void drawCodewords(byte[] codewords) {
        int bit = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            boolean up = (right + 1 & 2) == 0;
            for (int i = 0; i < size; i++) {
                int y = up ? size - 1 - i : i;
                for (int x = right; x > right - 2; x--) {
                    if (!fixed[y][x] && bit < codewords.length * 8) {
                        dark[y][x] = (codewords[bit >> 3] >> (7 - (bit & 7)) & 1) != 0;
                        bit++;
                    }
                }
            }
        }
    }

    /** Inverts the data modules of a mask pattern; a second call undoes it. */
    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                dark[y][x] ^= !fixed[y][x] && masked(mask, x, y);
            }
        }
    }

    private static boolean masked(int mask, int x, int y) {
        switch (mask) {
            case 0: return (x + y) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (x + y) % 3 == 0;
            case 4: return (x / 3 + y / 2) % 2 == 0;
            case 5: return x * y % 2 + x * y % 3 == 0;
            case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
            default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }

    /** How hard the code is to read, by the four rules of the standard. */
    private int penalty() {
        int result = 0;
        int darkCount = 0;
        for (int i = 0; i < size; i++) {
            result += linePenalty(i, false) + linePenalty(i, true);
            for (int j = 0; j < size; j++) {
                darkCount += dark[i][j] ? 1 : 0;
                if (i > 0 && j > 0 && dark[i][j] == dark[i - 1][j]
                        && dark[i][j] == dark[i][j - 1] && dark[i][j] == dark[i - 1][j - 1]) {
                    result += 3;
                }
            }
        }
        int percentOff = Math.abs(darkCount * 100 / (size * size) - 50);
        return result + percentOff / 5 * 10;
    }

    /** Long runs of one color, and patterns that look like a finder, in one row or column. */
    private int linePenalty(int line, boolean column) {
        int result = 0;
        int run = 0;
        int history = 0;
        boolean previous = false;
        for (int i = 0; i < size; i++) {
            boolean on = column ? dark[i][line] : dark[line][i];
            run = i > 0 && on == previous ? run + 1 : 1;
            previous = on;
            if (run == 5) {
                result += 3;
            } else if (run > 5) {
                result++;
            }
            history = (history << 1 | (on ? 1 : 0)) & 0x7FF;
            if (i >= 10 && (history == 0x5D0 || history == 0x05D)) {
                result += 40;
            }
        }
        return result;
    }
}
