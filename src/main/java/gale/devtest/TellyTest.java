package gale.devtest;

import gale.Gale;
import gale.core.RotationManager;
import gale.devtest.recorder.PacketRecorder;
import gale.event.Priority;
import gale.event.impl.InputEvent;
import gale.event.impl.PacketEvent;
import gale.event.impl.TickEvent;
import gale.module.impl.player.Telly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.BlockPos;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/**
 * Telly (GALE_TELLYTEST=1 gradlew runClient -Pdevtest): on a platform in the air, with stone in the hotbar and a sword in hand,
 * sprint forward with Telly on and check that it jump-bridges: blocks in a line at the platform's height, the player
 * never below it, jumps, and the silent rotation and slot in use.
 */
final class TellyTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final AtomicInteger placements = new AtomicInteger();
    private static boolean drive;
    private static int top, px, pz, rotatedTicks, ticks;
    private static double minY, maxY;

    private TellyTest() { }

    private static void phase(String name, int length, Runnable enter, IntConsumer tick, Runnable exit) {
        DevTest.PHASES.add(new DevTest.Phase("Telly " + name, length, enter, tick, exit));
    }

    static void phases() {
        if (Gale.modules().get(Telly.class) == null) Gale.modules().register(new Telly());
        // the recording server's recorder also records this singleplayer world: the test reads the file back
        PacketRecorder.recordLocal = true;
        Gale.BUS.listen(InputEvent.class, Priority.HIGHEST, e -> {
            if (!drive) return;
            e.forward = e.sneak ? 0.3f : 1f;
            e.strafe = 0;
            e.sprint = sprint;
        }, "tellytest");
        // a player keeps the line with the mouse: the movement fix rounds the keys to 8 directions under the silent
        // rotation (as Rise's does), so walking blind drifts sideways
        Gale.BUS.listen(TickEvent.Pre.class, Priority.NORMAL, e -> {
            EntityPlayerSP p = mc.thePlayer;
            if (!drive || !steer || p == null) return;
            p.rotationYaw = (float) Math.max(-25, Math.min(25, (p.posX - (px + 0.5)) * 40));
        }, "tellytest");
        Gale.BUS.listen(TickEvent.Post.class, Priority.MONITOR, e -> {
            EntityPlayerSP p = mc.thePlayer;
            if (!drive || sprint || p == null || p.isSprinting() || Math.abs(p.moveForward) < 0.8f) return;
            float fov = p.getFovModifier();
            fovMin = Math.min(fovMin, fov);
            fovMax = Math.max(fovMax, fov);
            fovSamples++;
        }, "tellytest");
        Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, e -> {
            if (drive && !e.isCancelled() && e.is(C08PacketPlayerBlockPlacement.class)
                && e.as(C08PacketPlayerBlockPlacement.class).getPlacedBlockDirection() != 255) placements.incrementAndGet();
        }, "tellytest");
        Gale.BUS.listen(TickEvent.Post.class, Priority.MONITOR, e -> {
            if (!drive || mc.thePlayer == null) return;
            ticks++;
            minY = Math.min(minY, mc.thePlayer.posY);
            maxY = Math.max(maxY, mc.thePlayer.posY);
            if (RotationManager.owner() instanceof Telly) rotatedTicks++;
        }, "tellytest");

        phase("platform in the air", 40, () -> {
            EntityPlayerSP p = mc.thePlayer;
            px = (int) Math.floor(p.posX);
            pz = (int) Math.floor(p.posZ) + 4;
            top = (int) Math.floor(p.posY) + 10;
            DevTest.server(sp -> {
                WorldServer w = (WorldServer) sp.worldObj;
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) w.setBlockState(new BlockPos(px + x, top - 1, pz + z), Blocks.stone.getDefaultState());
                sp.inventory.setInventorySlotContents(0, new ItemStack(Items.diamond_sword));
                sp.inventory.setInventorySlotContents(2, new ItemStack(Blocks.stone, 64));
                sp.inventory.currentItem = 0;
            });
        }, t -> {
            if (t == 10) DevTest.server(sp -> sp.setPositionAndUpdate(px + 0.5, top, pz + 0.5));
            if (t == 30) {
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 20;
                mc.thePlayer.inventory.currentItem = 0;
            }
        }, () -> {
            EntityPlayerSP p = mc.thePlayer;
            check("standing on the platform", Math.abs(p.posY - top) < 0.01 && p.onGround, String.format("y %.2f, top %d", p.posY, top));
            check("stone in slot 3, sword in hand", p.inventory.getStackInSlot(2) != null && p.inventory.currentItem == 0, "");
        });
        phase("bridges forward", 140, () -> {
            // the defaults are the target config; a saved config from an earlier run must not change the test
            Telly telly = Gale.modules().get(Telly.class);
            for (String name : new String[]{ "Ray Cast", "Tower", "Same Y", "Downwards (Press Sneak)", "Rotation Speed", "Place Delay",
                "Movement Correction", "Block Diagonal Ascend", "Extend Block Reach on Watchdog Telly", "Watchdog Telly Jump Delay",
                "Disable On Flag", "Watchdog Telly Rotation Speed", "Rotation Block Boost", "Rotation Block Rotation Speed",
                "Boost Only While Holding Jump" }) {
                telly.getSetting(name).reset();
            }
            DevTest.line("config: Ray Cast " + telly.getSetting("Ray Cast").getValue() + ", Tower " + telly.getSetting("Tower").getValue()
                + ", Watchdog Telly Rotation Speed " + java.util.Arrays.toString((double[]) telly.getSetting("Watchdog Telly Rotation Speed").getValue()));
            telly.setEnabled(true);
            steer = true;
            placements.set(0);
            minY = 1000;
            maxY = -1000;
            rotatedTicks = 0;
            ticks = 0;
            drive = true;
        }, t -> { }, () -> {
            drive = false;
            steer = false;
            Gale.modules().get(Telly.class).setEnabled(false);
            EntityPlayerSP p = mc.thePlayer;
            // the bridge may wander between neighbouring columns: a step forward counts if any of the three has a block
            int bridged = 0;
            for (int z = pz + 2; z <= pz + 80; z++) {
                boolean any = false;
                for (int x = px - 1; x <= px + 1; x++) any |= mc.theWorld.getBlockState(new BlockPos(x, top - 1, z)).getBlock() == Blocks.stone;
                if (!any) break;
                bridged++;
            }
            check("placed a line of blocks at the platform's height", bridged >= 10, bridged + " steps forward, " + placements.get() + " placements");
            check("never below the platform", minY >= top - 0.01, String.format("lowest %.3f, top %d", minY, top));
            check("jumped while bridging", maxY > top + 1.0, String.format("highest %.2f", maxY));
            check("went forward", p.posZ > pz + 8, String.format("z %.2f from %d", p.posZ, pz));
            // the movement fix rounds the keys to 8 directions under the silent rotation (as Rise's does): some sideways drift
            check("kept heading forward", Math.abs(p.posX - (px + 0.5)) < 2.0, String.format("x %.2f, started %.1f", p.posX, px + 0.5));
            check("used its silent rotation", rotatedTicks > ticks / 2, rotatedTicks + " of " + ticks + " ticks");
            check("own slot shown again", p.inventory.currentItem == 0, "slot " + p.inventory.currentItem);
            DevTest.line(String.format("stone left %d", p.inventory.getStackInSlot(2) == null ? 0 : p.inventory.getStackInSlot(2).stackSize));
        });
        phase("keeps the sprint FOV while walking", 30, () -> {
            DevTest.server(sp -> sp.inventory.setInventorySlotContents(2, new ItemStack(Blocks.stone, 64)));
            Gale.modules().get(Telly.class).setEnabled(true);
            sprint = Boolean.FALSE;
            fovMin = 99;
            fovMax = 0;
            fovSamples = 0;
            drive = true;
        }, t -> { }, () -> {
            drive = false;
            check("FOV held at the sprint FOV without sprinting", fovSamples > 5 && fovMin > 1.14f,
                String.format("%d samples, %.3f..%.3f", fovSamples, fovMin, fovMax));
        });
        phase("normal FOV without it", 12, () -> {
            Gale.modules().get(Telly.class).setEnabled(false);
            fovMin = 99;
            fovMax = 0;
            fovSamples = 0;
            drive = true;
        }, t -> { }, () -> {
            drive = false;
            sprint = Boolean.TRUE;
            check("FOV back to walking without Telly", fovSamples > 3 && fovMax < 1.05f,
                String.format("%d samples, %.3f..%.3f", fovSamples, fovMin, fovMax));
        });
        phase("recording", 5, () -> PacketRecorder.closeAll(), t -> { }, () -> {
            File f = PacketRecorder.lastFile();
            int c03 = 0, c08 = 0, placed = 0, start = 0;
            try {
                for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    if (l.contains("\"p\":\"C03\"")) c03++;
                    if (l.contains("\"p\":\"C08\"")) c08++;
                    if (l.contains("\"p\":\"placed\"")) placed++;
                    if (l.contains("\"p\":\"start\"")) start++;
                }
            } catch (Exception ex) {
                check("recording readable", false, String.valueOf(ex));
                return;
            }
            check("recorded the session", start == 1 && c03 > 100 && c08 > 10 && placed > 10,
                String.format("%s: %d C03, %d C08, %d placed", f.getName(), c03, c08, placed));
            DevTest.line("recording " + f.getAbsolutePath());
        });
    }

    private static Boolean sprint = Boolean.TRUE;
    private static boolean steer;
    private static float fovMin, fovMax;
    private static int fovSamples;

    private static void check(String name, boolean ok, String detail) { DevTest.check("Telly " + name, ok, detail); }
}
