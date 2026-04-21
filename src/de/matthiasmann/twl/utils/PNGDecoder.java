package de.matthiasmann.twl.utils;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

import javax.imageio.ImageIO;

/**
 * Small compatibility replacement for the old TWL PNG decoder API used by the
 * game. It keeps the original call site intact while relying on ImageIO under
 * the hood.
 */
public final class PNGDecoder {

    public enum Format {
        RGBA
    }

    private final BufferedImage image;

    public PNGDecoder(InputStream inputStream) throws IOException {
        image = ImageIO.read(inputStream);
        if (image == null) {
            throw new IOException("Unable to decode PNG image");
        }
    }

    public int getWidth() {
        return image.getWidth();
    }

    public int getHeight() {
        return image.getHeight();
    }

    public void decode(ByteBuffer buffer, int stride, Format format) throws IOException {
        if (format != Format.RGBA) {
            throw new IOException("Only RGBA decoding is supported");
        }
        if (stride < image.getWidth() * 4) {
            throw new IOException("Stride is smaller than one image row");
        }

        for (int y = 0; y < image.getHeight(); y++) {
            int bytesWritten = 0;

            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                buffer.put((byte) ((argb >> 16) & 0xFF));
                buffer.put((byte) ((argb >> 8) & 0xFF));
                buffer.put((byte) (argb & 0xFF));
                buffer.put((byte) ((argb >> 24) & 0xFF));
                bytesWritten += 4;
            }

            while (bytesWritten < stride) {
                buffer.put((byte) 0);
                bytesWritten++;
            }
        }
    }
}

