package com.recapplease.raffle;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A checked prize picture: PNG or JPEG by its bytes, never by what the browser says. */
record PrizeImage(byte[] bytes, String contentType) {

    static final int MAX_BYTES = 2 * 1024 * 1024;
    /** A card on a phone needs far less; more would only choke the phone that opens it. */
    static final int MAX_SIDE = 4000;

    static PrizeImage of(byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            throw bad("The image is over 2 MB");
        }
        // Only the header is read, so a small file that unpacks to a huge picture costs nothing
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw bad("Use a PNG or JPEG image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw bad("Use a PNG or JPEG image");
                }
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                    throw bad("The image is bigger than " + MAX_SIDE + " px on one side");
                }
                return new PrizeImage(bytes, "image/" + format);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw bad("This image can't be read: export it again as PNG or JPEG");
        }
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
