package gale.spray;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Iterator;

/**
 * Reads a photo into a picture small enough for a texture: big ones are read with fewer pixels (a phone photo would take
 * 200 MB otherwise), turned the way the phone held it (EXIF), and shrunk smoothly. No game code here.
 */
public final class PhotoReader {
    /** the longest side of a spray's texture */
    public static final int MAX_SIDE = 512;
    private static final long MAX_BYTES = 64L << 20;

    private PhotoReader() { }

    /** Why a file could not be used, said to the player. */
    public static final class BadPhoto extends IOException {
        BadPhoto(String message) { super(message); }
    }

    public static BufferedImage read(File f) throws IOException {
        if (!f.isFile()) throw new BadPhoto("找不到文件");
        if (f.length() > MAX_BYTES) throw new BadPhoto("文件太大（超过 64 MB）");
        byte[] data;
        try {
            data = Files.readAllBytes(f.toPath());
        } catch (IOException e) {
            // these say only the path
            BadPhoto bad = new BadPhoto("打不开这个文件（被别的程序占用，或没有权限）");
            bad.initCause(e);
            throw bad;
        }
        return read(data);
    }

    public static BufferedImage read(byte[] data) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new BadPhoto("不支持这种格式，用 PNG、JPG、GIF 或 BMP");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, false, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                // every n-th pixel, still at least twice the size needed, so the smooth shrinking has something to work with
                int step = Math.max(1, Math.max(w, h) / (MAX_SIDE * 2));
                ImageReadParam p = reader.getDefaultReadParam();
                p.setSourceSubsampling(step, step, 0, 0);
                return turn(shrink(reader.read(0, p)), orientation(data));
            } catch (IOException | RuntimeException e) {
                throw new BadPhoto("这张图读不了（可能坏了，或是 CMYK 的 JPG），另存为 PNG 再试");
            } finally {
                reader.dispose();
            }
        }
    }

    /** As ARGB, at most MAX_SIDE on the longest side; halved step by step, which keeps it smooth. */
    static BufferedImage shrink(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        double k = Math.min(1.0, MAX_SIDE / (double) Math.max(w, h));
        int tw = Math.max(1, (int) Math.round(w * k)), th = Math.max(1, (int) Math.round(h * k));
        BufferedImage now = img;
        do {
            w = Math.max(tw, (w + 1) / 2);
            h = Math.max(th, (h + 1) / 2);
            BufferedImage next = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(now, 0, 0, w, h, null);
            g.dispose();
            now = next;
        } while (w != tw || h != th);
        return now;
    }

    /** The picture turned or mirrored as EXIF's orientation (1 to 8) says. */
    static BufferedImage turn(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) return src;
        int w = src.getWidth(), h = src.getHeight();
        boolean swap = orientation >= 5;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int sx, sy;
                switch (orientation) {
                    case 2: sx = w - 1 - x; sy = y; break;
                    case 3: sx = w - 1 - x; sy = h - 1 - y; break;
                    case 4: sx = x; sy = h - 1 - y; break;
                    case 5: sx = y; sy = x; break;
                    case 6: sx = y; sy = h - 1 - x; break;
                    case 7: sx = w - 1 - y; sy = h - 1 - x; break;
                    default: sx = w - 1 - y; sy = x; break;
                }
                out.setRGB(x, y, src.getRGB(sx, sy));
            }
        }
        return out;
    }

    /** The orientation in a JPEG's EXIF block; 1 (upright) when there is none. */
    static int orientation(byte[] d) {
        try {
            if (d.length < 4 || (d[0] & 0xFF) != 0xFF || (d[1] & 0xFF) != 0xD8) return 1;
            int i = 2;
            while (i + 4 <= d.length && (d[i] & 0xFF) == 0xFF) {
                int marker = d[i + 1] & 0xFF;
                if (marker == 0xDA || marker == 0xD9) return 1;
                int length = u16(d, i + 2, false);
                if (marker == 0xE1 && d[i + 4] == 'E' && d[i + 5] == 'x' && d[i + 6] == 'i' && d[i + 7] == 'f') {
                    int tiff = i + 10;
                    boolean little = d[tiff] == 'I';
                    int ifd = tiff + u16(d, tiff + (little ? 4 : 6), little);
                    int count = u16(d, ifd, little);
                    for (int k = 0; k < count; k++) {
                        int entry = ifd + 2 + 12 * k;
                        if (u16(d, entry, little) == 0x0112) return u16(d, entry + 8, little);
                    }
                    return 1;
                }
                i += 2 + length;
            }
        } catch (ArrayIndexOutOfBoundsException cutOff) {
            // a broken EXIF block: the picture is still fine
        }
        return 1;
    }

    private static int u16(byte[] d, int at, boolean little) {
        int a = d[at] & 0xFF, b = d[at + 1] & 0xFF;
        return little ? b << 8 | a : a << 8 | b;
    }

    /**
     * Gives see-through pixels the colour of their neighbours. They are usually stored black or white, and smooth
     * scaling would mix that into the edge as a dark or light line.
     */
    static void bleed(int[] px, int w, int h) {
        boolean[] known = new boolean[w * h];
        boolean all = true;
        for (int i = 0; i < known.length; i++) {
            known[i] = px[i] >>> 24 != 0;
            all &= known[i];
        }
        if (all) return;
        for (int pass = 0; pass < 8; pass++) {
            boolean[] next = known.clone();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    if (known[i]) continue;
                    int r = 0, g = 0, b = 0, n = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int nx = x + dx, ny = y + dy;
                            if (nx < 0 || ny < 0 || nx >= w || ny >= h || !known[ny * w + nx]) continue;
                            int c = px[ny * w + nx];
                            r += c >> 16 & 0xFF;
                            g += c >> 8 & 0xFF;
                            b += c & 0xFF;
                            n++;
                        }
                    }
                    if (n == 0) continue;
                    px[i] = r / n << 16 | g / n << 8 | b / n;
                    next[i] = true;
                }
            }
            known = next;
        }
    }
}
