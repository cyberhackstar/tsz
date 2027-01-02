package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Uploads are decoded and drawn again, so metadata such as camera location never reaches the database. */
final class Images {
    private Images() {}

    static BufferedImage read(byte[] data, String format, int maxSide) {
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw bad("Choose a " + format.toUpperCase() + " image");
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase(format)) throw bad("Choose a " + format.toUpperCase() + " image");
                reader.setInput(in);
                // Check the header before decoding to refuse decompression bombs.
                if (reader.getWidth(0) > maxSide || reader.getHeight(0) > maxSide) throw bad("The image is too large");
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException unreadable) {
            throw bad("That image could not be read");
        }
    }

    static byte[] write(BufferedImage source, String format, int width, int height) {
        var type = "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        var copy = new BufferedImage(width, height, type);
        Graphics2D g = copy.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        try {
            var out = new ByteArrayOutputStream();
            ImageIO.write(copy, format, out);
            return out.toByteArray();
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
    }
}
