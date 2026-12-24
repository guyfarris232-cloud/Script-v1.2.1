package com.script.bible;

import java.util.BitSet;

/**
 * Which characters a TTF/OTF file really has glyphs for (reads the 'cmap' table).
 * Web-subset fonts often lack quotes, apostrophes and brackets; the reader draws those
 * characters with a system font instead of showing empty boxes. No Android deps.
 */
public final class FontCoverage {
    private final BitSet bmp;

    private FontCoverage(BitSet bmp) {
        this.bmp = bmp;
    }

    /** True if the font has a glyph for this UTF-16 unit. Unknown ranges count as covered. */
    public boolean has(char c) {
        if (c >= 0xD800 && c <= 0xDFFF) return true; // surrogates: do not touch
        return bmp.get(c);
    }

    private static int u16(byte[] d, int p) {
        return ((d[p] & 0xFF) << 8) | (d[p + 1] & 0xFF);
    }

    private static long u32(byte[] d, int p) {
        return ((long) u16(d, p) << 16) | u16(d, p + 2);
    }

    /** Returns null if the data is not a readable single-font file (caller then assumes full coverage). */
    public static FontCoverage parse(byte[] d) {
        try {
            if (d == null || d.length < 12) return null;
            long ver = u32(d, 0);
            if (ver != 0x00010000L && ver != 0x4F54544FL && ver != 0x74727565L) return null; // not ttcf etc.
            int numTables = u16(d, 4);
            int cmap = -1;
            for (int i = 0; i < numTables; i++) {
                int rec = 12 + i * 16;
                if (d[rec] == 'c' && d[rec + 1] == 'm' && d[rec + 2] == 'a' && d[rec + 3] == 'p') {
                    cmap = (int) u32(d, rec + 8);
                    break;
                }
            }
            if (cmap < 0) return null;
            int n = u16(d, cmap + 2);
            BitSet bits = new BitSet(65536);
            boolean any = false;
            for (int i = 0; i < n; i++) {
                int rec = cmap + 4 + i * 8;
                int platform = u16(d, rec);
                int enc = u16(d, rec + 2);
                boolean unicode = platform == 0 || (platform == 3 && (enc == 1 || enc == 10));
                if (!unicode) continue;
                int sub = cmap + (int) u32(d, rec + 4);
                int format = u16(d, sub);
                if (format == 4) {
                    readFormat4(d, sub, bits);
                    any = true;
                } else if (format == 12) {
                    readFormat12(d, sub, bits);
                    any = true;
                }
            }
            return any ? new FontCoverage(bits) : null;
        } catch (RuntimeException e) { // truncated / odd file
            return null;
        }
    }

    private static void readFormat4(byte[] d, int sub, BitSet bits) {
        int segCount = u16(d, sub + 6) / 2;
        int endBase = sub + 14;
        int startBase = endBase + segCount * 2 + 2;
        int deltaBase = startBase + segCount * 2;
        int roBase = deltaBase + segCount * 2;
        for (int i = 0; i < segCount; i++) {
            int end = u16(d, endBase + 2 * i);
            int start = u16(d, startBase + 2 * i);
            int delta = u16(d, deltaBase + 2 * i);
            int ro = u16(d, roBase + 2 * i);
            for (int c = start; c <= end && c < 0xFFFF; c++) {
                int g;
                if (ro == 0) {
                    g = (c + delta) & 0xFFFF;
                } else {
                    int p = roBase + 2 * i + ro + 2 * (c - start);
                    g = p + 2 <= d.length ? u16(d, p) : 0;
                    if (g != 0) g = (g + delta) & 0xFFFF;
                }
                if (g != 0) bits.set(c);
            }
        }
    }

    private static void readFormat12(byte[] d, int sub, BitSet bits) {
        long groups = u32(d, sub + 12);
        for (long i = 0; i < groups; i++) {
            int p = sub + 16 + (int) i * 12;
            long start = u32(d, p);
            long end = u32(d, p + 4);
            for (long c = start; c <= end && c < 0xFFFF; c++) bits.set((int) c);
        }
    }
}
