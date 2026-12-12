package com.recapplease.share;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Decides whether bytes are a whole PNG, whatever the file name or declared type says. It walks the chunks
 * without decoding the pixels, so a small file that unpacks to a huge image costs nothing.
 */
final class PngCheck {

    /** The limit from the API contract. */
    static final int MAX_BYTES = 3 * 1024 * 1024;
    /** Twice the 1080×1920 poster: larger images only slow down whoever opens the link. */
    static final int MAX_SIDE = 3840;

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int IHDR = 0x49484452;
    private static final int IDAT = 0x49444154;
    private static final int IEND = 0x49454E44;
    private static final int IHDR_LENGTH = 13;
    /** Length, type and checksum around the data of every chunk. */
    private static final int CHUNK_OVERHEAD = 12;

    private PngCheck() {
    }

    static void requirePng(byte[] file) {
        if (file.length > MAX_BYTES) {
            throw new InvalidImageException("The image is larger than 3 MB");
        }
        if (!isWholePng(file)) {
            throw new InvalidImageException("The file is not a valid PNG image");
        }
    }

    private static boolean isWholePng(byte[] file) {
        if (file.length < SIGNATURE.length
                || !Arrays.equals(file, 0, SIGNATURE.length, SIGNATURE, 0, SIGNATURE.length)) {
            return false;
        }
        ByteBuffer chunks = ByteBuffer.wrap(file).position(SIGNATURE.length);
        boolean first = true;
        boolean hasPixels = false;
        while (chunks.remaining() >= CHUNK_OVERHEAD) {
            int length = chunks.getInt();
            int typeAt = chunks.position();
            int type = chunks.getInt();
            if (length < 0 || length > chunks.remaining() - Integer.BYTES) {
                return false;
            }
            int dataAt = chunks.position();
            CRC32 crc = new CRC32();
            crc.update(file, typeAt, Integer.BYTES + length);
            if (chunks.position(dataAt + length).getInt() != (int) crc.getValue()
                    || first != (type == IHDR)
                    || first && !hasValidSize(chunks, dataAt, length)) {
                return false;
            }
            first = false;
            hasPixels |= type == IDAT && length > 0;
            if (type == IEND) {
                // Nothing may be hidden after the image
                return hasPixels && length == 0 && !chunks.hasRemaining();
            }
        }
        return false;
    }

    private static boolean hasValidSize(ByteBuffer chunks, int dataAt, int length) {
        return length == IHDR_LENGTH && isValidSide(chunks.getInt(dataAt))
                && isValidSide(chunks.getInt(dataAt + Integer.BYTES));
    }

    private static boolean isValidSide(int pixels) {
        return pixels >= 1 && pixels <= MAX_SIDE;
    }
}
