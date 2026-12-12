package com.recapplease.map;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A checked map image: PNG or JPEG, its real size read from the pixels, never from what the browser says. */
record MapImage(byte[] bytes, String contentType, int width, int height) {

    /** A festival map photographed or exported big; larger is a mistake, not a map. */
    static final int MAX_BYTES = 8 * 1024 * 1024;
    static final int MAX_SIDE = 8000;

    static MapImage of(byte[] bytes) {
        if (bytes.length == 0) {
            throw bad("The image is empty");
        }
        if (bytes.length > MAX_BYTES) {
            throw bad("The map image is over 8 MB: export it smaller");
        }
        String type = isPng(bytes) ? "image/png" : isJpeg(bytes) ? "image/jpeg" : null;
        if (type == null) {
            throw bad("Use a PNG or JPEG image");
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            image = null;
        }
        if (image == null) {
            throw bad("This image can't be read: export it again as PNG or JPEG");
        }
        if (image.getWidth() > MAX_SIDE || image.getHeight() > MAX_SIDE) {
            throw bad("The map is bigger than " + MAX_SIDE + " px on one side: export it smaller");
        }
        return new MapImage(bytes, type, image.getWidth(), image.getHeight());
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
