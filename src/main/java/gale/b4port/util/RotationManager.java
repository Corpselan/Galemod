package gale.b4port.util;

import gale.b4port.module.Module;
import gale.b4port.module.ModuleManager;
import gale.b4port.module.SettingsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

/**
 * B4's RotationManager as the ported modules read it. The rotation itself goes through Gale's silent rotation (B4Port
 * asks each module's getRotations and requests it there); this keeps B4's view of it, as OpenB4 keeps it:
 * <ul>
 * <li>rotating / source: a ported module asked for a rotation this tick (which), serverYaw / serverPitch that rotation
 * from the moment it was asked (then what the movement packet really carried)</li>
 * <li>lastYaw / lastPitch / previousPitch / playerYawAtSend: the last movement packet</li>
 * <li>movementYaw: the server rotation while B4's movement fix applies, else the camera</li>
 * <li>headPitch / updateBody: how your own model shows it (Scaffold's fake rotation, Rotate body, Full body)</li>
 * </ul>
 */
public final class RotationManager {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public static volatile Module source;
    public static boolean rotating;
    public static boolean wasRotating;
    public static float serverYaw;
    public static float serverPitch;
    public static float lastYaw;
    public static float lastPitch;
    public static float previousPitch;
    public static float playerYawAtSend;
    public static Float smoothYaw;

    private RotationManager() {
    }

    /** Before the modules' hooks each tick (UpdateEvent): who rotates is asked again. */
    public static void beginTick() {
        wasRotating = rotating;
        rotating = false;
        source = null;
    }

    /** A ported module's rotation for this tick (B4's set): what the modules see from now on. */
    public static void requested(Module module, float yaw, float pitch) {
        source = module;
        rotating = true;
        serverYaw = yaw;
        serverPitch = pitch;
    }

    /** After this tick's movement packet values are final (MotionEvent, last): what went to the server (B4's setLast). */
    public static void sent(float yaw, float pitch) {
        if (rotating) {
            serverYaw = yaw;
            serverPitch = pitch;
        }
        previousPitch = lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        playerYawAtSend = gale.core.RotationManager.cameraYaw();
    }

    private static boolean movementFixSetting() {
        return SettingsModule.movementFix == null || SettingsModule.movementFix.isToggled();
    }

    /** Gale's movement fix for a ported module's rotation: B4's (the best of the eight key directions) when its setting is on. */
    public static gale.core.RotationManager.MoveFix fix() {
        return movementFixSetting() ? gale.core.RotationManager.MoveFix.LEGIT : gale.core.RotationManager.MoveFix.EXACT;
    }

    /** B4: a ported module rotates this tick and B4's Movement fix setting is on. */
    public static boolean movementFix() {
        return rotating && source != null && movementFixSetting();
    }

    /** The yaw you move along (B4): the server rotation while the movement fix applies, else the camera. */
    public static float movementYaw() {
        if (mc.thePlayer == null) return 0f;
        if (movementFix()) return gale.core.RotationManager.isActive() ? gale.core.RotationManager.yaw() : serverYaw;
        return gale.core.RotationManager.cameraYaw();
    }

    private static Module scaffold() {
        Module m = ModuleManager.get("Scaffold");
        return m != null && m.isScaffolding() ? m : null;
    }

    /** B4: the pitch your own head is drawn with (cameraPitch: the one it would have). */
    public static float headPitch(EntityLivingBase entity, float partialTicks, float cameraPitch) {
        if (rotating) {
            Module scaffold = scaffold();
            if (scaffold != null) {
                FakeRotation mode = scaffold.fakeRotation();
                if (mode == FakeRotation.None) {
                    return previousPitch + (serverPitch - previousPitch) * partialTicks;
                }
                if (mode == FakeRotation.Forward) {
                    return cameraPitch;
                }
                long l = System.currentTimeMillis() - scaffold.fakeRotationStart();
                float f2 = Math.min((float) l / 140f, 1.0f);
                return scaffold.fakeRotationStartPitch() + f2 * (84.5f - scaffold.fakeRotationStartPitch());
            }
            return previousPitch + (serverPitch - previousPitch) * partialTicks;
        }
        return cameraPitch;
    }

    /** B4: after the movement packet, your own head and body turn to the sent yaw (or Scaffold's fake rotation). */
    public static void updateBody(float f) {
        Module scaffold = scaffold();
        if (scaffold != null) {
            FakeRotation mode = scaffold.fakeRotation();
            if (mode == FakeRotation.Smooth) {
                if (smoothYaw == null) {
                    smoothYaw = gale.core.RotationManager.cameraYaw();
                }
                float f3 = gale.core.RotationManager.cameraYaw() + (float) RotationUtils.inputAngle() - 0.01f;
                float f4 = f3 - smoothYaw;
                if ((f4 = (f4 + 180.0f) % 360.0f - 180.0f) < -180.0f) {
                    f4 += 360.0f;
                } else if (f4 > 180.0f) {
                    f4 = f4 - 360.0f;
                }
                smoothYaw = smoothYaw + f4 * 0.4f;
                f = smoothYaw;
            } else if (mode == FakeRotation.Forward) {
                // B4: the head the game gave you, which follows your camera (here the player holds the server yaw)
                f = gale.core.RotationManager.cameraYaw();
            } else if (mode == FakeRotation.Spin) {
                long l2 = System.currentTimeMillis() - scaffold.fakeRotationStart();
                f = gale.core.RotationManager.cameraYaw() + (float) (l2 % 750L) / 750f * 360.0f;
            }
        }
        mc.thePlayer.rotationYawHead = f;
        if (SettingsModule.rotateBody != null && SettingsModule.rotateBody.isToggled()) {
            if (SettingsModule.fullBody != null && SettingsModule.fullBody.isToggled()) {
                mc.thePlayer.renderYawOffset = f;
            } else {
                float f3 = MathHelper.wrapAngleTo180_float(f - mc.thePlayer.renderYawOffset);
                mc.thePlayer.renderYawOffset += f3 * 0.3f;
                float f2 = MathHelper.wrapAngleTo180_float(f - mc.thePlayer.renderYawOffset);
                f2 = Math.max(-75.0f, Math.min(75.0f, f2));
                mc.thePlayer.renderYawOffset = f - f2;
                if (f2 * f2 > 2500.0f) {
                    mc.thePlayer.renderYawOffset += f2 * 0.2f;
                }
            }
        }
    }
}
