package gale.spray;

import gale.Gale;
import gale.core.Scheduler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import javax.imageio.ImageIO;
import java.awt.Desktop;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The photos to spray: the files in .minecraft/galemod/sprays. Reading, importing and the file window run on their own
 * threads; the list and the textures belong to the game thread.
 */
public final class SprayImages {
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** the most photos shown (each one is a texture of up to about 1.4 MB) */
    public static final int MAX_PHOTOS = 100;
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Gale sprays");
        t.setDaemon(true);
        return t;
    });

    private static List<Photo> photos = Collections.emptyList();
    private static boolean scanning, choosing, loaded;
    private static int counter;

    private SprayImages() { }

    /** One photo. error is null when it can be sprayed. */
    public static final class Photo {
        public final String name, error;
        public final int width, height;
        final File file;
        final long modified, length;
        private BufferedImage pixels;
        private ResourceLocation texture;

        Photo(File file, BufferedImage pixels, String error) {
            this.file = file;
            this.name = file.getName();
            this.modified = file.lastModified();
            this.length = file.length();
            this.pixels = pixels;
            this.error = error;
            this.width = pixels == null ? 1 : pixels.getWidth();
            this.height = pixels == null ? 1 : pixels.getHeight();
        }

        public float aspect() { return width / (float) height; }

        /** Binds the photo's texture, making it the first time; false when there is none. Game thread. */
        public boolean bind() {
            if (texture != null) {
                mc.getTextureManager().bindTexture(texture);
                return true;
            }
            if (pixels == null) return false;
            DynamicTexture t = new DynamicTexture(pixels);
            PhotoReader.bleed(t.getTextureData(), width, height);
            t.updateDynamicTexture();
            texture = new ResourceLocation("galespray", "photo/" + counter++);
            mc.getTextureManager().loadTexture(texture, t);
            pixels = null;
            mc.getTextureManager().bindTexture(texture);
            boolean mipmaps = GLContext.getCapabilities().OpenGL30;
            if (mipmaps) {
                // smaller copies for far away, or the photo would flicker there
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 31 - Integer.numberOfLeadingZeros(Math.max(width, height)));
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            }
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mipmaps ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            return true;
        }

        private void free() {
            if (texture != null) mc.getTextureManager().deleteTexture(texture);
            texture = null;
            pixels = null;
        }

        /** Whether its file was deleted or changed (the texture is gone then). */
        boolean gone() { return texture == null && pixels == null; }
    }

    /** Absolute: the game's folder may be just ".\\", and what that is can change (see {@link PhotoPicker}). */
    public static File dir() {
        File d = new File(Gale.config().dir(), "sprays").getAbsoluteFile();
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    public static List<Photo> all() { return photos; }

    /** Whether the folder was read at least once. */
    public static boolean loaded() { return loaded; }

    public static Photo get(String name) {
        for (Photo p : photos) if (p.name.equalsIgnoreCase(name)) return p;
        return null;
    }

    // ------------------------------------------------------------------ the folder

    /** Reads the folder again in the background; only new and changed files are read. done may be null. Game thread. */
    public static void refresh(Runnable done) {
        if (scanning && done == null) return;
        scanning = true;
        WORK.execute(() -> {
            // the newest list, after every scan queued before this one (a list is never changed, only replaced)
            CompletableFuture<List<Photo>> current = new CompletableFuture<>();
            Scheduler.main(() -> current.complete(photos));
            List<Photo> before = current.join(), now = new ArrayList<>();
            try {
                File[] files = dir().listFiles(f -> f.isFile() && isPicture(f.getName()));
                if (files == null) files = new File[0];
                Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File f : files) {
                    if (now.size() >= MAX_PHOTOS) break;
                    Photo same = null;
                    for (Photo p : before) if (p.file.equals(f) && p.modified == f.lastModified() && p.length == f.length()) same = p;
                    now.add(same != null ? same : load(f));
                }
            } catch (Throwable t) {
                Gale.LOG.error("The sprays folder could not be read", t);
            }
            Scheduler.main(() -> {
                for (Photo p : photos) if (!now.contains(p)) p.free();
                photos = now;
                scanning = false;
                loaded = true;
                if (done != null) done.run();
            });
        });
    }

    private static Photo load(File f) {
        try {
            return new Photo(f, PhotoReader.read(f), null);
        } catch (IOException e) {
            Gale.LOG.warn("The photo {} could not be read", f, e);
            return new Photo(f, null, e.getMessage());
        }
    }

    private static boolean isPicture(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".bmp");
    }

    /** Deletes the photo's file in the sprays folder (the one it was imported from stays). */
    public static void delete(Photo p) {
        if (!p.file.delete()) Gale.LOG.warn("Could not delete {}", p.name);
        refresh(() -> { });
    }

    public static void openFolder() {
        File d = dir();
        WORK.execute(() -> {
            try {
                Desktop.getDesktop().open(d);
            } catch (Exception e) {
                Gale.LOG.warn("Could not open the sprays folder", e);
            }
        });
    }

    // ------------------------------------------------------------------ getting photos in

    /** What came of an import: the last photo added (null: none) and what to tell the player. */
    public static final class Result {
        public final String name, message;
        public final boolean ok;

        Result(String name, String message, boolean ok) {
            this.name = name;
            this.message = message;
            this.ok = ok;
        }
    }

    /** Opens a file window; the photos picked are copied into the sprays folder. Game thread. */
    public static void choose(Consumer<Result> done) {
        if (choosing) return;
        choosing = true;
        // the window would open behind a full screen game
        boolean full = mc.isFullScreen();
        if (full) mc.toggleFullscreen();
        Thread t = new Thread(() -> {
            File[] picked = new File[0];
            String error = null;
            try {
                picked = PhotoPicker.pick();
            } catch (Throwable e) {
                Gale.LOG.warn("The file window could not open", e);
                error = "打不开选择窗口：点「打开文件夹」，把照片放进去";
            }
            File[] files = picked;
            String why = error;
            Scheduler.main(() -> {
                choosing = false;
                if (full && !mc.isFullScreen()) mc.toggleFullscreen();
                if (why != null) done.accept(new Result(null, why, false));
                else if (files.length > 0) importFiles(Arrays.asList(files), done);
            });
        }, "Gale spray file window");
        t.setDaemon(true);
        t.start();
    }

    /** Copies these photos into the sprays folder (shrunk, upright, as PNG). */
    public static void importFiles(List<File> files, Consumer<Result> done) {
        WORK.execute(() -> {
            String last = null, error = null;
            int added = 0;
            for (File f : files) {
                try {
                    last = save(PhotoReader.read(f), f.getName());
                    added++;
                } catch (IOException e) {
                    error = f.getName() + "：" + e.getMessage();
                }
            }
            finish(last, added, error, done);
        });
    }

    /** Takes a copied picture, or copied picture files, from the clipboard. */
    public static void paste(Consumer<Result> done) {
        WORK.execute(() -> {
            try {
                Transferable t = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
                if (t != null && t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    List<File> files = new ArrayList<>();
                    for (Object o : (List<?>) t.getTransferData(DataFlavor.javaFileListFlavor)) if (o instanceof File) files.add((File) o);
                    importFiles(files, done);
                } else if (t != null && t.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                    Image img = (Image) t.getTransferData(DataFlavor.imageFlavor);
                    BufferedImage b = new BufferedImage(Math.max(1, img.getWidth(null)), Math.max(1, img.getHeight(null)), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = b.createGraphics();
                    g.drawImage(img, 0, 0, null);
                    g.dispose();
                    finish(save(PhotoReader.shrink(b), "粘贴的图片"), 1, null, done);
                } else {
                    finish(null, 0, "剪贴板里没有图片，先复制一张", done);
                }
            } catch (Throwable e) {
                Gale.LOG.warn("The clipboard could not be read", e);
                finish(null, 0, "剪贴板读不了，再试一次", done);
            }
        });
    }

    private static void finish(String last, int added, String error, Consumer<Result> done) {
        String message = error != null ? error : added == 1 ? "加好了：" + last : "加好了 " + added + " 张";
        Scheduler.main(() -> refresh(() -> done.accept(new Result(last, message, error == null))));
    }

    /** Writes the picture under a free name in the sprays folder; returns the name. */
    private static String save(BufferedImage img, String original) throws IOException {
        int dot = original.lastIndexOf('.');
        String base = dot > 0 ? original.substring(0, dot) : original;
        if (base.length() > 60) base = base.substring(0, 60);
        base = base.trim();
        File f = new File(dir(), base + ".png");
        for (int i = 2; f.exists(); i++) f = new File(dir(), base + " (" + i + ").png");
        if (!ImageIO.write(img, "png", f)) throw new IOException("存不了图片");
        return f.getName();
    }
}
