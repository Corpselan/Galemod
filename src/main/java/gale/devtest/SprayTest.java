package gale.devtest;

import gale.Gale;
import gale.core.Scheduler;
import gale.event.Priority;
import gale.event.impl.InputEvent;
import gale.event.impl.Render2DEvent;
import gale.spray.PhotoReader;
import gale.spray.SprayImages;
import gale.spray.SprayModule;
import gale.ui.SprayScreen;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Spray (gradlew -I tools/spray-tests.init.gradle runClient -Pspraytest): importing photos (a sideways phone JPEG, a
 * see-through PNG, a file that is no picture), then spraying a wall, its edge, the floor and slabs, and breaking blocks.
 */
final class SprayTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static boolean still, glClean = true;
    private static volatile boolean picked;
    private static volatile long asked, took;
    private static File elsewhere;
    private static int x, y, z, before, flat;
    private static SprayImages.Result result;

    private SprayTest() { }

    private static SprayModule module() { return Gale.modules().get(SprayModule.class); }

    private static void check(String what, boolean ok, Object detail) { DevTest.check(what, ok, String.valueOf(detail)); }

    static void phases() {
        Gale.BUS.listen(InputEvent.class, Priority.LOWEST, e -> {
            if (!still) return;
            e.stop();
            e.setSneak(false);
            e.jump = false;
        }, "spray-test");
        Gale.BUS.listen(Render2DEvent.class, Priority.MONITOR, e -> {
            int error = GL11.glGetError();
            if (error != 0 && glClean) {
                glClean = false;
                DevTest.line("GL error " + error);
            }
        }, "spray-test");

        phase("import", 100, () -> {
            for (gale.module.Module m : Gale.modules().all()) if (!m.isAlwaysOn()) m.setEnabled(false);
            still = true;
            for (File f : SprayImages.dir().listFiles()) f.delete();
            try {
                File from = new File(mc.mcDataDir, "spray-photos");
                from.mkdirs();
                File phone = new File(from, "phone.jpg"), logo = new File(from, "logo.png"), broken = new File(from, "broken.jpg");
                // taken with the phone on its side: the pixels are turned, EXIF 6 says how to turn them back
                try (FileOutputStream out = new FileOutputStream(phone)) { out.write(sideways(photo(1500, 2000))); }
                ImageIO.write(logo(), "png", logo);
                Files.write(broken.toPath(), "not a picture".getBytes("UTF-8"));
                BufferedImage read = PhotoReader.read(phone);
                check("a big photo is shrunk and upright", read.getWidth() == 384 && read.getHeight() == 512, read.getWidth() + "x" + read.getHeight());
                // the photo's top left is red, its top right green, its bottom left blue
                check("the photo's corners are where they belong", main(read.getRGB(20, 20)) == 'r' && main(read.getRGB(363, 20)) == 'g' && main(read.getRGB(20, 491)) == 'b',
                    Integer.toHexString(read.getRGB(20, 20)) + " " + Integer.toHexString(read.getRGB(363, 20)) + " " + Integer.toHexString(read.getRGB(20, 491)));
                SprayImages.importFiles(Arrays.asList(phone, logo), r -> SprayImages.importFiles(Arrays.asList(broken, phone), r2 -> result = r2));
            } catch (Exception e) {
                check("test photos could be made", false, e);
            }
        }, t -> { if (result != null) DevTest.skipRest(); }, () -> {
            check("photos imported", SprayImages.all().size() == 3 && SprayImages.get("phone.png") != null && SprayImages.get("phone (2).png") != null, SprayImages.all().size());
            check("a file that is no picture is refused with a reason", result != null && !result.ok && result.message.startsWith("broken.jpg"), result == null ? null : result.message);
            module().image.set("phone.png");
        });

        // the user's bug: the process was moved to the photo's folder, and the photos went to, and were looked for, there
        phase("the process in another folder", 200, () -> {
            result = null;
            elsewhere = new File(mc.mcDataDir, "spray-photos").getAbsoluteFile();
            check("moved to another folder", moveTo(elsewhere) && new File("logo.png").isFile(), elsewhere);
            SprayImages.importFiles(Arrays.asList(new File(elsewhere, "logo.png")), r -> result = r);
        }, t -> { if (result != null) DevTest.skipRest(); }, () -> {
            moveTo(new File(System.getProperty("user.dir")));
            SprayImages.Photo p = SprayImages.get("logo (2).png");
            check("a photo is imported and read there too", result != null && result.ok && p != null && p.error == null, result == null ? null : result.message + " " + (p == null ? null : p.error));
            check("into the game's folder", new File(mc.mcDataDir, "galemod/sprays/logo (2).png").isFile() && !new File(elsewhere, "galemod/sprays").exists(), "");
            new File(SprayImages.dir(), "logo (2).png").delete();
        });

        phase("the file window", 400, () -> {
            result = null;
            picked = false;
            asked = System.currentTimeMillis();
            SprayImages.choose(r -> result = r);
        }, t -> {
            if (t % 5 == 0 && !picked) java.awt.EventQueue.invokeLater(SprayTest::pick);
            if (result != null) DevTest.skipRest();
        }, () -> {
            check("a photo picked in the file window is imported", picked && result != null && result.ok && "logo (2).png".equals(result.name), result == null ? null : result.message);
            check("the file window opens at once", took < 3000, took + " ms");
            check("the process stayed in its folder", !new File("logo.png").exists() && new File("galemod/sprays").isDirectory(), "");
            new File(SprayImages.dir(), "logo (2).png").delete();
        });

        phase("build", 40, () -> {
            x = (int) Math.floor(mc.thePlayer.posX);
            y = (int) Math.floor(mc.thePlayer.posY);
            z = (int) Math.floor(mc.thePlayer.posZ);
            // a wall five wide and four high, four blocks to the south, and slabs next to it
            for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy < 4; dy++) set(dx, dy, 4, Blocks.stone.getDefaultState());
            for (int dx = 4; dx <= 6; dx++) for (int dz = 2; dz <= 4; dz++) set(dx, 0, dz, Blocks.stone_slab.getDefaultState());
            look(0, 5);
        }, t -> { }, () -> check("the wall is there", mc.theWorld.getBlockState(new BlockPos(x, y + 1, z + 4)).getBlock() == Blocks.stone, ""));

        phase("wall", 30, () -> {
            for (gale.module.Module m : Gale.modules().all()) if (m != module() && m.getKey() == module().getKey()) check("no other module on the key", false, m.getName());
            module().size.setValue(3.0);
            key();
        }, t -> { if (t == 20) DevTest.shot = "spray-01-wall"; }, () -> {
            check("the key switches the module on and sprays", module().isEnabled() && module().sprays().size() == 1, module().sprays().size());
            check("on the wall's north face", last() == EnumFacing.NORTH, last());
            before = module().sprays().get(0).pieces();
        });

        phase("a block broken", 40, () -> set(0, 1, 4, Blocks.air.getDefaultState()), t -> { if (t == 30) DevTest.shot = "spray-02-hole"; },
            () -> check("the photo is gone from the broken block only", module().sprays().size() == 1 && module().sprays().get(0).pieces() == before - 1,
                before + " -> " + module().sprays().get(0).pieces()));

        phase("over the edge", 40, () -> {
            set(0, 1, 4, Blocks.stone.getDefaultState());
            module().clear();
            module().image.set("logo.png");
            aim(2.8, 2.2, 4);
            key();
        }, t -> { if (t == 10) look(-15, 0); if (t == 25) DevTest.shot = "spray-03-edge"; },
            () -> check("sprayed the wall's edge", module().sprays().size() == 1, module().sprays().size()));

        phase("floor and slabs", 60, () -> {
            module().clear();
            module().image.set("phone.png");
            module().size.setValue(2.0);
            aim(-0.6, 0, 2.2);
            key();
        }, t -> {
            if (t == 10) {
                check("on the floor's top", module().sprays().size() == 1 && last() == EnumFacing.UP, last());
                aim(5, 0.5, 3);
                key();
            }
            if (t == 20) look(-10, 40);
            if (t == 30) DevTest.shot = "spray-04-floor";
            if (t == 35) look(-58, 25);
            if (t == 50) DevTest.shot = "spray-05-slabs";
        }, () -> check("on the slabs' top", module().sprays().size() == 2 && last() == EnumFacing.UP, last()));

        phase("snapped to the blocks", 40, () -> {
            module().clear();
            module().image.set("logo.png");
            module().size.setValue(3.0);
            module().grid.set(true);
            aim(0.3, 1.6, 4);
            key();
        }, t -> { if (t == 10) look(0, 5); if (t == 25) DevTest.shot = "spray-06-grid"; }, () -> {
            check("three by three blocks exactly", module().sprays().size() == 1 && module().sprays().get(0).pieces() == 9, module().sprays().size());
            module().grid.set(false);
        });

        phase("uneven ground", 100, () -> {
            module().clear();
            module().image.set("phone.png");
            module().size.setValue(4.0);
            module().grid.set(true);
            // west of the wall: a block higher, a hole one deep, a slab, and one too deep to reach
            set(5, -1, -3, Blocks.grass.getDefaultState());
            set(5, 0, -3, Blocks.grass.getDefaultState());
            set(4, -1, -4, Blocks.air.getDefaultState());
            set(5, 0, -5, Blocks.stone_slab.getDefaultState());
            for (int d = 1; d <= 3; d++) set(6, -d, -4, Blocks.air.getDefaultState());
            look(0, 5);
        }, t -> {
            if (t == 15) {
                aim(4.5, 0, -2.9);
                key();
            }
            if (t == 25) {
                check("sprayed on the ground", module().sprays().size() == 1 && last() == EnumFacing.UP, last());
                // 3 x 4 blocks of photo, the too deep one left out
                check("lies on the higher and lower blocks too", module().sprays().get(0).pieces() >= 11, module().sprays().get(0).pieces());
                flat = module().sprays().get(0).pieces();
                aim(4.5, 0, -3.5);
            }
            if (t == 35) DevTest.shot = "spray-08-steps";
            if (t == 40) {
                module().clear();
                module().steps.setValue(0.0);
                aim(4.5, 0, -2.9);
                key();
            }
            if (t == 50) {
                check("step height 0: only the same level", module().sprays().get(0).pieces() < flat, flat + " -> " + module().sprays().get(0).pieces());
                module().steps.setValue(2.0);
                module().clear();
                aim(4.5, 0, -2.9);
                key();
            }
            if (t == 60) set(5, 0, -3, Blocks.air.getDefaultState());
            if (t == 85) DevTest.shot = "spray-09-steps-broken";
        }, () -> {
            check("the higher block broken: the photo is on the one below", module().sprays().size() == 1 && module().sprays().get(0).pieces() == flat, module().sprays().get(0).pieces());
            module().clear();
            module().grid.set(false);
            module().size.setValue(3.0);
            module().image.set("logo.png");
        });

        phase("while a module turns the player", 30, () -> {
            module().clear();
            look(0, 5);
            // the engine holds the camera apart from the player, as with KillAura or Clutch; the player looks away
            gale.engine.EngineSetup.holdRotation(1);
        }, t -> {
            if (t >= 5 && t < 15) look(180, 60);
            if (t == 10) key();
        }, () -> {
            check("sprays where the screen looks", module().sprays().size() == 1 && last() == EnumFacing.NORTH, last());
            gale.engine.EngineSetup.holdRotation(-1);
            look(0, 5);
        });

        phase("limits", 80, () -> module().max.setValue(2.0), t -> {
            if (t >= 5 && t < 20) key();
            if (t == 25) {
                check("the oldest go first", module().sprays().size() == 2, module().sprays().size());
                module().clear();
                look(0, -60);
            }
            if (t == 27) key();
            if (t == 35) {
                check("nothing to spray on in the sky", module().sprays().isEmpty(), module().sprays().size());
                look(0, 5);
            }
            if (t == 37) key();
            if (t == 45) {
                check("sprayed again", module().sprays().size() == 1, module().sprays().size());
                for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy < 4; dy++) set(dx, dy, 4, Blocks.air.getDefaultState());
            }
        }, () -> check("no wall, no sprays", module().sprays().isEmpty(), module().sprays().size()));

        phase("screen", 60, () -> {
            module().max.setValue(16.0);
            module().setEnabled(false);
            Scheduler.main(module()::open);
        }, t -> {
            if (!(mc.currentScreen instanceof SprayScreen)) return;
            SprayScreen s = (SprayScreen) mc.currentScreen;
            if (t == 20) {
                check("clicking a photo chooses it", s.click("photo:phone (2).png", 0) && module().image.get().equals("phone (2).png"), module().image.get());
                s.click("Size", 0);
                s.click("Snap to grid", 0);
            }
            if (t == 26) DevTest.shot = "spray-07-screen";
            if (t == 30) {
                s.click("photo:phone (2).png", 1);
                check("one right click deletes nothing", new File(SprayImages.dir(), "phone (2).png").isFile(), "");
            }
            if (t == 33) s.click("photo:phone (2).png", 1);
        }, () -> {
            check("the second right click deletes it", SprayImages.get("phone (2).png") == null && !new File(SprayImages.dir(), "phone (2).png").exists(), SprayImages.all().size());
            check("the size slider and a switch", module().size.get() == 4.5 && module().grid.get(), module().size.get() + " " + module().grid.get());
            mc.displayGuiScreen(null);
        });

        AutoClickerTest.phases();
        LegitTest.phases();
        phase("the end", 5, () -> { }, t -> { }, () -> check("no OpenGL errors", glClean, ""));
    }

    /** Goes to the photo's folder in the open file window, selects the photo and presses the button, as a player would. */
    private static void pick() {
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            javax.swing.JFileChooser c = w.isShowing() && w instanceof javax.swing.JDialog ? chooser(((javax.swing.JDialog) w).getContentPane()) : null;
            if (c == null || picked) continue;
            picked = true;
            took = System.currentTimeMillis() - asked;
            c.setCurrentDirectory(elsewhere);
            c.setSelectedFiles(new File[]{ new File(elsewhere, "logo.png") });
            javax.swing.Timer later = new javax.swing.Timer(1500, e -> {
                BufferedImage img = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
                w.paint(img.getGraphics());
                try {
                    ImageIO.write(img, "png", new File(mc.mcDataDir, "screenshots/spray-00-window.png"));
                } catch (java.io.IOException noPicture) {
                    Gale.LOG.warn("No picture of the file window", noPicture);
                }
                c.approveSelection();
            });
            later.setRepeats(false);
            later.start();
        }
    }

    private static javax.swing.JFileChooser chooser(java.awt.Container in) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JFileChooser) return (javax.swing.JFileChooser) c;
            javax.swing.JFileChooser inside = c instanceof java.awt.Container ? chooser((java.awt.Container) c) : null;
            if (inside != null) return inside;
        }
        return null;
    }

    /** Windows' current folder of this process, as its own file window changes it. */
    private static boolean moveTo(File folder) {
        return com.sun.jna.Function.getFunction("kernel32", "SetCurrentDirectoryW").invokeInt(new Object[]{ new com.sun.jna.WString(folder.getAbsolutePath()) }) != 0;
    }

    private static void key() { Gale.modules().onKey(module().getKey(), true); }

    private static EnumFacing last() {
        return module().sprays().isEmpty() ? null : module().sprays().get(module().sprays().size() - 1).face();
    }

    private static void look(float yaw, float pitch) {
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = yaw;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = pitch;
    }

    /** Looks at a point given from the block the player stands in. */
    private static void aim(double dx, double dy, double dz) {
        double ax = x + dx - mc.thePlayer.posX, ay = y + dy - mc.thePlayer.posY - mc.thePlayer.getEyeHeight(), az = z + dz - mc.thePlayer.posZ;
        look((float) -Math.toDegrees(Math.atan2(ax, az)), (float) -Math.toDegrees(Math.atan2(ay, Math.sqrt(ax * ax + az * az))));
    }

    private static void set(int dx, int dy, int dz, IBlockState state) {
        BlockPos p = new BlockPos(x + dx, y + dy, z + dz);
        DevTest.server(sp -> sp.worldObj.setBlockState(p, state));
    }

    private static void phase(String name, int length, Runnable enter, java.util.function.IntConsumer tick, Runnable exit) {
        DevTest.PHASES.add(new DevTest.Phase("Spray " + name, length, enter, tick, exit));
    }

    // ------------------------------------------------------------------ the photos

    private static char main(int c) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        return r > g && r > b ? 'r' : g > r && g > b ? 'g' : b > r && b > g ? 'b' : '?';
    }

    private static BufferedImage photo(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xF2E8CF));
        g.fillRect(0, 0, w, h);
        int s = w / 4;
        g.setColor(new Color(0xE02020));
        g.fillRect(0, 0, s, s);
        g.setColor(new Color(0x20B040));
        g.fillRect(w - s, 0, s, s);
        g.setColor(new Color(0x2040E0));
        g.fillRect(0, h - s, s, s);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(w / 50f));
        g.drawRect(w / 100, w / 100, w - w / 50, h - w / 50);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, w / 4));
        g.drawString("TOP", w / 4, h / 2);
        g.dispose();
        return img;
    }

    /** The photo as a phone on its side stores it: turned a quarter to the left, with EXIF orientation 6. */
    private static byte[] sideways(BufferedImage up) throws Exception {
        int w = up.getWidth(), h = up.getHeight();
        BufferedImage turned = new BufferedImage(h, w, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) turned.setRGB(py, w - 1 - px, up.getRGB(px, py));
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(turned, "jpg", jpeg);
        byte[] plain = jpeg.toByteArray();
        int[] exif = { 0xFF, 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0 };
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 2);
        for (int b : exif) out.write(b);
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    /** A disc on a see-through ground. */
    private static BufferedImage logo() {
        BufferedImage img = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xFFD23F));
        g.fillOval(5, 5, 590, 590);
        g.setColor(new Color(0x2B2D42));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 200));
        g.drawString("GG", 130, 370);
        g.dispose();
        return img;
    }
}
