package gale.module.impl.player;

import gale.Gale;
import gale.core.RotationManager;
import gale.core.SlotManager;
import gale.event.Priority;
import gale.event.impl.AttackEvent;
import gale.event.impl.InputEvent;
import gale.event.impl.MotionEvent;
import gale.event.impl.PacketEvent;
import gale.event.impl.UpdateEvent;
import gale.module.Category;
import gale.module.Module;
import gale.module.setting.BoolSetting;
import gale.module.setting.ModeSetting;
import gale.module.setting.RangeSetting;
import gale.util.ClickUtil;
import gale.util.KeyUtil;
import gale.util.PacketUtil;
import gale.util.PlayerUtil;
import gale.util.RaycastUtil;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockTNT;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Rise 6.9.5's Scaffold in Telly mode with Watchdog Telly on. Settings keep Rise's names; the defaults are the target
 * config (Ray Cast Strict, Tower Disabled, Same Y On, Downwards Watchdog, Movement Correction, Watchdog Telly with Jump
 * Delay 0, Disable On Flag, Rotation Speed 68, Rotation Block Boost 1-180). Sprint Normal, no sneak, no expand, no visual
 * back rotations and raycast not forced are fixed, as in that config.
 * <p>Rise does this work in PreUpdate, before the player's Entity.onUpdate; Gale's UpdateEvent is at the same point.
 * Rise's ground, air and teleport tick counters are kept here the way the game keeps them in Rise, so each part of the
 * tick reads the same values Rise reads. The placement waits for InputEvent of the same tick, where Gale has put the
 * requested slot and rotation on the player; the player has not moved yet and the movement packet has not been sent,
 * as in Rise. What the crosshair would show for the silent rotation is worked out by the game's own getMouseOver, the
 * way Rise's rotation component makes it.
 * <p>After a setback (Disable On Flag) Rise falls back to its Normal mode for the next 10 placements; that mode is here
 * too, for that case only.
 */
public final class Telly extends Module {
    private static final int PRIORITY = 80;
    private static final float[] PITCH_STEPS = { 0f, 1.5f, -1.5f, 3f, -3f, 4.5f, -4.5f };

    private final ModeSetting rayCast = mode("Ray Cast", "Strict", "Off", "Normal", "Strict");
    private final ModeSetting tower = mode("Tower", "Disabled", "Disabled", "Legit");
    private final ModeSetting sameY = mode("Same Y", "On", "Off", "On");
    private final ModeSetting downwards = mode("Downwards (Press Sneak)", "Watchdog", "Off", "Watchdog");
    private final RangeSetting rotationSpeed = range("Rotation Speed", 10, 10, 0, 10, 1);
    private final RangeSetting placeDelay = range("Place Delay", 0, 0, 0, 5, 1);
    private final BoolSetting movementCorrection = bool("Movement Correction", true);
    private final BoolSetting blockDiagonalAscend = bool("Block Diagonal Ascend", false);
    /** Rise's naming: on means the shorter 4.5 reach for the fallback ray, off means 5.5. */
    private final BoolSetting extendBlockReach = bool("Extend Block Reach on Watchdog Telly", false);
    private final RangeSetting jumpDelay = range("Watchdog Telly Jump Delay", 0, 0, 0, 5, 1);
    private final BoolSetting disableOnFlag = bool("Disable On Flag", true);
    private final RangeSetting tellyRotationSpeed = range("Watchdog Telly Rotation Speed", 68, 68, 0, 180, 1);
    private final BoolSetting rotationBlockBoost = bool("Rotation Block Boost", true);
    /** Rise's "180 1" is a random speed between 1 and 180 (its random swaps the two ends). */
    private final RangeSetting boostRotationSpeed = range("Rotation Block Rotation Speed", 1, 180, 0, 180, 1)
        .visibleWhen(() -> rotationBlockBoost.get());
    private final BoolSetting boostOnlyWhileHoldingJump = bool("Boost Only While Holding Jump", false)
        .visibleWhen(() -> rotationBlockBoost.get());

    // Rise keeps these on the entity: ground and air ticks in Entity.onUpdate (right after PreUpdate), ticks since the
    // last setback (S08) in World.updateEntity (right before the entity's update)
    private static EntityPlayerSP countedPlayer;
    private static int onGroundTicks, offGroundTicks, ticksSinceTeleport;
    private static volatile boolean teleported;

    // Rise's BadPacketsComponent: an attack or an inventory click since the last movement packet stops placing
    private boolean attacked;
    private volatile boolean netAttacked, windowClicked;

    // Disable On Flag
    private volatile int flagDisableTicks;
    private int lastFlagTick = -1;

    private EntityPlayerSP startedFor;
    private float targetYaw, targetPitch;
    private int tellyTicks, tellyJumpDelay, ticksOnAir, fullBlockTicks;
    private boolean rotationBoostPending, readyToPlace;
    private double startY;
    private Vec3 targetBlock;
    private Facing facing, lastFacing;
    private BlockPos blockFace;

    // Rise's RotationComponent: whether its rotation is in use, and the speed it last turned at
    private boolean rotating;
    private double lastSpeed;

    // what this tick's UpdateEvent left for the placement in InputEvent
    private boolean placePending, pendingMoving, pendingUsedLastFacing;
    private int pendingOnGroundTicks;

    public Telly() {
        super("Telly", Category.PLAYER, "Rise Scaffold 的 Telly（Watchdog Telly）");
        Gale.BUS.listen(UpdateEvent.class, Priority.HIGHEST, e -> countTeleportTicks(), "Telly teleport ticks");
        Gale.BUS.listen(UpdateEvent.class, Priority.MONITOR, e -> countGroundTicks(), "Telly ground ticks");
        Gale.BUS.listen(PacketEvent.Receive.class, Priority.MONITOR, e -> {
            if (!e.isCancelled() && e.as(S08PacketPlayerPosLook.class) != null) teleported = true;
        }, "Telly teleport ticks");
        on(UpdateEvent.class, e -> update());
        on(InputEvent.class, this::input);
        on(AttackEvent.class, Priority.MONITOR, e -> attacked = true);
        on(MotionEvent.class, Priority.MONITOR, e -> attacked = false);
        onAlways(PacketEvent.Send.class, Priority.MONITOR, this::trackPacket);
        MinecraftForge.EVENT_BUS.register(new FovHook(this));
    }

    @Override
    protected void onEnable() {
        startFor(player());
    }

    /** Rise's onEnable; also run when the module was turned on outside a world, or the player changed. */
    private void startFor(EntityPlayerSP p) {
        startedFor = p;
        tellyTicks = 0;
        ticksOnAir = 0;
        fullBlockTicks = 0;
        targetBlock = null;
        facing = lastFacing = null;
        blockFace = null;
        placePending = false;
        rotating = false;
        attacked = false;
        rotationBoostPending = rotationBlockBoost.get();
        tellyJumpDelay = boundsRandom(jumpDelay);
        if (p != null) {
            targetYaw = p.rotationYaw - 180f;
            targetPitch = 90f;
            startY = Math.floor(p.posY);
        }
    }

    @Override
    protected void onDisable() {
        placePending = false;
        rotating = false;
    }

    /** Rise's getDisplayName: Telly, or Normal for a while after a setback. */
    private String mode() {
        EntityPlayerSP p = player();
        if (p != null && disableOnFlag.get()) {
            if (ticksSinceTeleport == 1 && lastFlagTick != p.ticksExisted) {
                flagDisableTicks = 10;
                lastFlagTick = p.ticksExisted;
            }
        } else {
            flagDisableTicks = 0;
            lastFlagTick = -1;
        }
        return disabledByFlag() ? "Normal" : "Telly";
    }

    private boolean disabledByFlag() {
        return disableOnFlag.get() && flagDisableTicks > 0;
    }

    private boolean strict() {
        return rayCast.is("Strict");
    }

    // ------------------------------------------------------------------ UpdateEvent (Rise's PreUpdate)

    private void update() {
        placePending = false;
        if (!inWorld()) return;
        EntityPlayerSP p = player();
        if (startedFor != p) startFor(p);
        int onTicks = onGroundTicks, offTicks = offGroundTicks;
        float camYaw = p.rotationYaw, camPitch = p.rotationPitch;
        float lastYaw = RotationManager.yaw(), lastPitch = RotationManager.pitch();
        boolean jumpDown = mc.gameSettings.keyBindJump.isKeyDown();
        boolean falling = p.motionY < -0.1 && offTicks > 3;
        boolean moving = !sameY.is("Off") && !jumpDown && isMoving(p);

        int slot = blockSlot(p);
        if (slot >= 0) SlotManager.request(this, slot, PRIORITY);

        boolean air = moving ? replaceable(p.posX, startY - 1.0, p.posZ) : replaceable(p.posX, Math.floor(p.posY) - 1.0, p.posZ);
        ticksOnAir = air ? ticksOnAir + 1 : 0;
        int delay = falling ? 0 : (int) placeDelay.random();
        readyToPlace = !attacked && !netAttacked && !windowClicked && ticksOnAir > delay;

        // Downwards (Press Sneak): Watchdog places one lower while sneak is held on a full block, facing along an axis
        fullBlockTicks++;
        if (p.posY % 1.0 != 0.0) fullBlockTicks = 0;
        boolean watchdogDown = downwards.is("Watchdog");
        if (!watchdogDown && ticksOnAir == 0) KeyUtil.setPressed(mc.gameSettings.keyBindSneak, false);
        float wrappedCam = MathHelper.wrapAngleTo180_float(camYaw);
        boolean camOnAxis = Math.abs(wrappedCam % 90f) <= 10f || Math.abs(wrappedCam % 90f) >= 80f;
        int offsetY = 0;
        if (mc.gameSettings.keyBindSneak.isKeyDown() && fullBlockTicks >= 6 && camOnAxis && watchdogDown
            && (!mc.gameSettings.keyBindSneak.isPressed() || p.ticksExisted % 3 != 1)) {
            offsetY = -1;
        }

        targetBlock = findTarget(p, offsetY, moving ? (Integer) ((int) Math.floor(startY) + offsetY) : null);
        if (targetBlock == null) {
            release(camYaw, camPitch, lastYaw, lastPitch);
            return;
        }

        Facing found = facing(targetBlock, offsetY < 0, lastYaw);
        if (found == null) found = facing(targetBlock, !(offsetY < 0), lastYaw);
        boolean usedLast = false;
        if (found != null) {
            lastFacing = found;
        } else if (lastFacing == null) {
            facing = null;
            release(camYaw, camPitch, lastYaw, lastPitch);
            return;
        } else {
            found = lastFacing;
            usedLast = true;
        }
        facing = found;
        blockFace = new BlockPos(targetBlock.xCoord, targetBlock.yCoord, targetBlock.zCoord).add(facing.dx, facing.dy, facing.dz);

        calculateRotations(p, onTicks, camYaw, camPitch, lastYaw, lastPitch, jumpDown);

        placePending = true;
        pendingMoving = moving;
        pendingUsedLastFacing = usedLast;
        pendingOnGroundTicks = onTicks;
    }

    /** Rise's calculateRotations: Telly with Watchdog Telly, or Normal while disabled by a setback. */
    private void calculateRotations(EntityPlayerSP p, int onTicks, float camYaw, float camPitch, float lastYaw, float lastPitch, boolean jumpDown) {
        double f6 = rotationSpeed.random();
        // Rise turns once a tick, at the speed of the first request of the tick
        double firstSpeed = -1;
        if (mode().equals("Normal")) {
            MovingObjectPosition keepOver = mc.objectMouseOver;
            Entity keepPointed = mc.pointedEntity;
            MovingObjectPosition over = mouseOver(p, lastYaw, lastPitch);
            mc.objectMouseOver = keepOver;
            mc.pointedEntity = keepPointed;
            if (readyToPlace && !mc.gameSettings.keyBindPickBlock.isKeyDown() && over != null
                && (over.sideHit != facing.side || !blockFace.equals(over.getBlockPos()))) {
                aimAtSide(p, camYaw, lastYaw, lastPitch);
            }
        } else {
            tellyTicks++;
            float wrapped = MathHelper.wrapAngleTo180_float(camYaw);
            boolean nearAxis = Math.abs(wrapped % 90f) <= 10f || Math.abs(wrapped % 90f) >= 80f;
            if (p.onGround && onTicks == 1) tellyJumpDelay = boundsRandom(jumpDelay);
            boolean enough = enoughMovementForSprinting(p);

            if (p.onGround && enough && onTicks == tellyJumpDelay && tellyJumpDelay > 0) {
                // the tick it jumps: look where it goes
                targetYaw = (float) Math.toDegrees(direction(p, camYaw));
                targetPitch = (float) (85.0 + Math.random() * 0.5);
                firstSpeed = 180;
                rotationBoostPending = true;
            } else if (p.onGround && enough && !(blockDiagonalAscend.get() && jumpDown && !nearAxis)
                && !(!jumpDown && onTicks > 1 && tellyTicks > 3)) {
                // on the ground: look ahead and down
                targetYaw = wrapped;
                targetPitch = MathHelper.clamp_float((float) (85.0 + Math.random() * 0.1), 0f, 90f) + (float) (Math.random() * 0.5);
                firstSpeed = 10;
                rotationBoostPending = true;
            } else {
                // in the air: turn toward a rotation that hits the block to place against
                boolean offBlock = !hitsBlock(p, lastYaw, lastPitch, blockFace, facing.side, strict());
                boolean groundNoJump = p.onGround && !jumpDown;
                if (offBlock || groundNoJump || tellyTicks <= 5) {
                    float[] want = placementRotation(p, offBlock && strict(), (float) (targetYaw + Math.random() * 0.5),
                        (float) (targetPitch + Math.random() * 0.5), camYaw);
                    boolean boost = rotationBoostPending && rotationBlockBoost.get() && !p.onGround;
                    if (boostOnlyWhileHoldingJump.get()) boost = boost && jumpDown;
                    RangeSetting speed = boost ? boostRotationSpeed : tellyRotationSpeed;
                    if (boost) rotationBoostPending = false;
                    float max = (float) speed.random();
                    targetYaw = stepAngle(targetYaw, want[0], max);
                    targetPitch = stepAngle(targetPitch, want[1], max);
                }
            }
        }

        if (f6 != 0) {
            if (firstSpeed < 0) firstSpeed = f6;
            lastSpeed = f6 * 36.0;
        } else if (firstSpeed < 0) {
            release(camYaw, camPitch, lastYaw, lastPitch);
            return;
        } else {
            lastSpeed = firstSpeed * 36.0;
        }
        float[] r = limit(lastYaw, lastPitch, targetYaw, targetPitch, firstSpeed * 36.0 + Math.random());
        RotationManager.request(this, r[0], r[1], PRIORITY, fix(), 0);
        rotating = true;
    }

    /** No rotation this tick: Rise's RotationComponent turns back to the camera at the speed it last used. */
    private void release(float camYaw, float camPitch, float lastYaw, float lastPitch) {
        if (!rotating) return;
        float[] r = limit(lastYaw, lastPitch, camYaw, camPitch, lastSpeed + Math.random());
        RotationManager.request(this, r[0], r[1], PRIORITY, fix(), 0);
        if (Math.abs((r[0] - camYaw) % 360f) < 1f && Math.abs(r[1] - camPitch) < 1f) rotating = false;
    }

    // ------------------------------------------------------------------ InputEvent (Rise's MoveInput, Strafe and Sprint)

    private void input(InputEvent event) {
        if (!inWorld()) return;
        EntityPlayerSP p = player();
        if (placePending) {
            placePending = false;
            place(p);
        }

        event.setSneak(false);
        boolean telly = mode().equals("Telly");
        if (telly && p.onGround && enoughMovementForSprinting(p) && onGroundTicks >= tellyJumpDelay) event.jump = true;

        boolean jumpDown = mc.gameSettings.keyBindJump.isKeyDown();
        // Tower: Legit jumps whenever the jump key is held on the ground, without the vanilla jump cooldown
        if (tower.is("Legit") && jumpDown && p.onGround) {
            event.jump = true;
            PlayerUtil.setJumpTicks(0);
        }

        float wrapped = MathHelper.wrapAngleTo180_float(RotationManager.cameraYaw());
        boolean nearAxis = Math.abs(wrapped % 90f) <= 10f || Math.abs(wrapped % 90f) >= 80f;
        if (!p.onGround && nearAxis && jumpDown) {
            event.sprint = false;
            p.setSprinting(false);
        }
    }

    /** The end of Rise's PreUpdate: place against the block, then follow the height to bridge at. */
    private void place(EntityPlayerSP p) {
        ItemStack stack = p.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof ItemBlock)) return;
        if (stack.stackSize > 0 && facing != null) {
            MovingObjectPosition keepOver = mc.objectMouseOver;
            Entity keepPointed = mc.pointedEntity;
            MovingObjectPosition over = mouseOver(p, RotationManager.yaw(), RotationManager.pitch());
            try {
                boolean onIt = over != null && over.hitVec != null && blockFace.equals(over.getBlockPos())
                    && (!strict() || over.sideHit == facing.side);
                boolean blocked = !onIt && !rayCast.is("Off") && (!pendingUsedLastFacing || !pendingMoving || !p.onGround);
                if (!blocked && readyToPlace) placeBlock(p, stack, over);
                // Strict also right-clicks the top of the block now and then, as a player would
                if (Math.random() > 0.3 && over != null && over.typeOfHit != null && blockFace.equals(over.getBlockPos())
                    && over.sideHit == EnumFacing.UP && strict() && !(blockAt(p.posX, p.posY - 1.0, p.posZ) instanceof BlockAir)) {
                    rightClick(over);
                }
            } finally {
                mc.objectMouseOver = keepOver;
                mc.pointedEntity = keepPointed;
            }
        }

        boolean jumpDown = mc.gameSettings.keyBindJump.isKeyDown();
        if (jumpDown && p.posY % 1.0 > 0.5) startY = Math.floor(p.posY);
        if ((p.posY < startY || p.onGround) && !isMoving(p)) startY = Math.floor(p.posY);
        if (pendingOnGroundTicks > 2 && Math.floor(p.posY) != startY && !(blockAt(p.posX, p.posY - 1.0, p.posZ) instanceof BlockAir)) {
            startY = Math.floor(p.posY);
        }
    }

    /** Rise's placeBlock: Strict right-clicks like the game does; otherwise it places at a point on the face. */
    private void placeBlock(EntityPlayerSP p, ItemStack stack, MovingObjectPosition over) {
        if (strict()) {
            rightClick(over);
            return;
        }
        Vec3 hit = hitVec(p, RotationManager.yaw(), RotationManager.pitch());
        if (mc.playerController.onPlayerRightClick(p, world(), stack, blockFace, facing.side, hit)) {
            PacketUtil.send(new C0APacketAnimation());
        }
    }

    /** The game's right click (Rise's Minecraft.rightClickMouse) on what the silent rotation looks at. */
    private static void rightClick(MovingObjectPosition over) {
        mc.objectMouseOver = over;
        ClickUtil.rightClick();
    }

    // ------------------------------------------------------------------ rotations

    /** Rise's findPlacementRotation: the 45-degree yaw near the camera whose pitch hits the block, else the face itself. */
    private float[] placementRotation(EntityPlayerSP p, boolean strictRay, float nearYaw, float nearPitch, float camYaw) {
        float moveYaw = (float) Math.toDegrees(direction(p, camYaw));
        float[] candidates = { snapTo45(camYaw + 45f), snapTo45(camYaw + 90f), snapTo45(camYaw), snapTo45(moveYaw + 45f) };
        List<Float> yaws = new ArrayList<Float>();
        for (float c : candidates) {
            boolean seen = false;
            for (float y : yaws) {
                if (Math.abs(MathHelper.wrapAngleTo180_float(c - y)) < 0.1f) { seen = true; break; }
            }
            if (!seen) yaws.add(c);
        }

        float[] best = null;
        float bestScore = Float.MAX_VALUE;
        for (float yaw : yaws) {
            float[] r = pitchFor(p, yaw, strictRay);
            if (r == null) continue;
            float dYaw = Math.abs(MathHelper.wrapAngleTo180_float(r[0] - nearYaw));
            float dPitch = Math.abs(r[1] - nearPitch);
            float offGrid = Math.abs(MathHelper.wrapAngleTo180_float(r[0] - snapTo45(r[0])));
            float offCamera = Math.abs(MathHelper.wrapAngleTo180_float(r[0] - camYaw));
            float score = dYaw * dYaw + dPitch * dPitch + (offGrid * 0.001f + offCamera * 5.0E-4f);
            if (score < bestScore) {
                bestScore = score;
                best = r;
            }
        }
        return best != null ? best : toFace(p, blockFace, facing.side);
    }

    /** Rise's findPitchNear around 82 degrees. */
    private float[] pitchFor(EntityPlayerSP p, float yaw, boolean strictRay) {
        for (float step : PITCH_STEPS) {
            float pitch = MathHelper.clamp_float(82f + step, -89.9f, 89.9f);
            if (hitsBlock(p, yaw, pitch, blockFace, facing.side, strictRay)) return new float[]{ yaw, pitch };
            MovingObjectPosition hit = rayWithEntities(p, yaw, pitch, extendBlockReach.get() ? 4.5 : 5.5);
            if (hit != null && blockFace.equals(hit.getBlockPos()) && hit.sideHit == facing.side) return new float[]{ yaw, pitch };
        }
        return null;
    }

    /**
     * Rise's Normal mode rotation (its method D): from eyes lowered to the target's height, rays straight out every 135
     * degrees around the camera yaw; of the points that show the side to click, the one closest to the server rotation.
     */
    private void aimAtSide(EntityPlayerSP p, float camYaw, float lastYaw, float lastPitch) {
        double lower = p.posY + p.getEyeHeight() - targetBlock.yCoord - 0.5 - (Math.random() - 0.5) * 0.1;
        float wrapped = MathHelper.wrapAngleTo180_float(camYaw);
        boolean onAxis = Math.abs(wrapped % 90f) <= 10f || Math.abs(wrapped % 90f) >= 80f;
        int from = onAxis ? -135 : -180, to = onAxis ? 135 : 180;
        List<float[]> found = new ArrayList<float[]>();
        for (int i = from; i <= to; i += 45) {
            p.setPosition(p.posX, p.posY - lower, p.posZ);
            MovingObjectPosition hit;
            try {
                hit = rayWithEntities(p, camYaw + i * 3, 0f, extendBlockReach.get() ? 4.5 : 5.5);
            } finally {
                p.setPosition(p.posX, p.posY + lower, p.posZ);
            }
            if (hit == null || hit.hitVec == null) continue;
            float[] r = toPoint(p, hit.hitVec);
            if (hitsBlock(p, r[0], r[1], blockFace, facing.side, true)) found.add(r);
        }
        if (!found.isEmpty()) {
            float[] best = found.get(0);
            float bestScore = score(best, lastYaw, lastPitch);
            for (float[] r : found) {
                float s = score(r, lastYaw, lastPitch);
                if (s < bestScore) {
                    bestScore = s;
                    best = r;
                }
            }
            targetYaw = best[0];
            targetPitch = best[1];
        } else if (!hitsBlock(p, targetYaw, targetPitch, blockFace, facing.side, true)) {
            float[] r = toFace(p, blockFace, facing.side);
            targetYaw = r[0];
            targetPitch = r[1];
        }
    }

    private static float score(float[] r, float yaw, float pitch) {
        float dYaw = Math.abs(MathHelper.wrapAngleTo180_float(r[0] - yaw)), dPitch = Math.abs(r[1] - pitch);
        return dYaw * dYaw + dPitch * dPitch;
    }

    private static float[] toFace(EntityPlayerSP p, BlockPos pos, EnumFacing side) {
        double x = pos.getX() + 0.5 + side.getDirectionVec().getX() * 0.5;
        double y = pos.getY() + 0.5 + side.getDirectionVec().getY() * 0.5;
        double z = pos.getZ() + 0.5 + side.getDirectionVec().getZ() * 0.5;
        return toPoint(p, new Vec3(x, y, z));
    }

    /** Rise's RotationUtil: the rotation from the eyes (at the current position) to a point. */
    private static float[] toPoint(EntityPlayerSP p, Vec3 v) {
        double dx = v.xCoord - p.posX, dy = v.yCoord - (p.posY + p.getEyeHeight()), dz = v.zCoord - p.posZ;
        double horizontal = Math.hypot(dx, dz);
        float yaw = (float) (MathHelper.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        float pitch = (float) -(MathHelper.atan2(dy, horizontal) * 180.0 / Math.PI);
        return new float[]{ yaw, pitch };
    }

    /** Rise's RotationUtil.a: limits the turn to speed degrees along the straight line between the rotations. */
    private static float[] limit(float fromYaw, float fromPitch, float toYaw, float toPitch, double speed) {
        double dYaw = MathHelper.wrapAngleTo180_float(toYaw - fromYaw);
        double dPitch = toPitch - fromPitch;
        double length = Math.sqrt(dYaw * dYaw + dPitch * dPitch);
        if (speed == 0 || length < 1.0E-4) return new float[]{ fromYaw, fromPitch };
        double maxYaw = speed * Math.abs(dYaw / length), maxPitch = speed * Math.abs(dPitch / length);
        float yaw = fromYaw + (float) Math.max(Math.min(dYaw, maxYaw), -maxYaw);
        float pitch = fromPitch + (float) Math.max(Math.min(dPitch, maxPitch), -maxPitch);
        return new float[]{ yaw, MathHelper.clamp_float(pitch, -90f, 90f) };
    }

    private static float stepAngle(float from, float to, float max) {
        float d = MathHelper.wrapAngleTo180_float(to - from);
        if (d > max) d = max;
        if (d < -max) d = -max;
        return from + d;
    }

    private static float snapTo45(float yaw) {
        return Math.round(MathHelper.wrapAngleTo180_float(yaw) / 45f) * 45f;
    }

    private RotationManager.MoveFix fix() {
        // Rise without movement correction walks with the camera; EXACT is how Gale keeps that under a silent rotation
        return movementCorrection.get() ? RotationManager.MoveFix.LEGIT : RotationManager.MoveFix.EXACT;
    }

    // ------------------------------------------------------------------ rays

    /** Rise's Entity.rayTraceCustom: blocks only, from the eyes at the current position. */
    private static MovingObjectPosition rayTrace(EntityPlayerSP p, double range, float yaw, float pitch) {
        Vec3 eyes = p.getPositionEyes(1f);
        float cosYaw = MathHelper.cos(-yaw * 0.017453292f - (float) Math.PI);
        float sinYaw = MathHelper.sin(-yaw * 0.017453292f - (float) Math.PI);
        float cosPitch = -MathHelper.cos(-pitch * 0.017453292f);
        float sinPitch = MathHelper.sin(-pitch * 0.017453292f);
        Vec3 look = new Vec3(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
        Vec3 end = eyes.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
        return p.worldObj.rayTraceBlocks(eyes, end, false, false, true);
    }

    /** Rise's RayCastUtil.a: does a 4.5 block ray hit this block (and, strict, this side of it). */
    private static boolean hitsBlock(EntityPlayerSP p, float yaw, float pitch, BlockPos pos, EnumFacing side, boolean strict) {
        MovingObjectPosition hit = rayTrace(p, 4.5, yaw, pitch);
        return hit != null && hit.hitVec != null && pos.equals(hit.getBlockPos()) && (!strict || hit.sideHit == side);
    }

    /** Rise's RayCastUtil.c: the block hit, unless an entity is in front of it. */
    private static MovingObjectPosition rayWithEntities(EntityPlayerSP p, float yaw, float pitch, double range) {
        MovingObjectPosition block = rayTrace(p, range, yaw, pitch);
        double blockDistance = block != null ? block.hitVec.distanceTo(p.getPositionEyes(1f)) : range;
        MovingObjectPosition entity = RaycastUtil.entity(yaw, pitch, range);
        if (entity != null && (block == null || entity.hitVec.distanceTo(p.getPositionEyes(1f)) < blockDistance)) return entity;
        return block;
    }

    /**
     * What the crosshair would show for this rotation, by the game's own getMouseOver (as Rise's rotation component
     * makes it see the silent rotation). Leaves the result in mc.objectMouseOver; callers put the old one back.
     */
    private static MovingObjectPosition mouseOver(EntityPlayerSP p, float yaw, float pitch) {
        // getLook(1.0) takes the head's yaw (Rise's look hook gives it the silent rotation instead)
        float keepYaw = p.rotationYaw, keepHead = p.rotationYawHead, keepPitch = p.rotationPitch;
        p.rotationYaw = yaw;
        p.rotationYawHead = yaw;
        p.rotationPitch = pitch;
        try {
            mc.entityRenderer.getMouseOver(1.0f);
        } finally {
            p.rotationYaw = keepYaw;
            p.rotationYawHead = keepHead;
            p.rotationPitch = keepPitch;
        }
        return mc.objectMouseOver;
    }

    /** Rise's getHitVec: a random point on the face, or where the ray hits it if it does. */
    private Vec3 hitVec(EntityPlayerSP p, float yaw, float pitch) {
        double x = blockFace.getX() + Math.random(), y = blockFace.getY() + Math.random(), z = blockFace.getZ() + Math.random();
        switch (facing.side) {
            case NORTH: z = blockFace.getZ(); break;
            case EAST: x = blockFace.getX() + 1; break;
            case SOUTH: z = blockFace.getZ() + 1; break;
            case WEST: x = blockFace.getX(); break;
            case DOWN: y = blockFace.getY(); break;
            case UP: y = blockFace.getY() + 1; break;
            default: break;
        }
        MovingObjectPosition hit = rayWithEntities(p, yaw, pitch, mc.playerController.getBlockReachDistance());
        if (hit != null && hit.getBlockPos() != null && hit.hitVec != null && hit.getBlockPos().equals(blockFace) && hit.sideHit == facing.side) {
            return hit.hitVec;
        }
        return new Vec3(x, y, z);
    }

    // ------------------------------------------------------------------ finding the block

    /** Rise's PlayerUtil.getPlacePossibility: the nearest free spot next to a solid block, at the bridge height if given. */
    private static Vec3 findTarget(EntityPlayerSP p, int offsetY, Integer bridgeY) {
        List<Vec3> spots = new ArrayList<Vec3>();
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    BlockPos pos = new BlockPos(p.posX + x, p.posY + y, p.posZ + z);
                    Block block = p.worldObj.getBlockState(pos).getBlock();
                    if (isContainerLike(block) || block.isReplaceable(p.worldObj, pos)) continue;
                    for (int d = -1; d <= 1; d += 2) spots.add(new Vec3(p.posX + x + d, p.posY + y, p.posZ + z));
                    for (int d = -1; d <= 1; d += 2) spots.add(new Vec3(p.posX + x, p.posY + y + d, p.posZ + z));
                    for (int d = -1; d <= 1; d += 2) spots.add(new Vec3(p.posX + x, p.posY + y, p.posZ + z + d));
                }
            }
        }
        List<Vec3> free = new ArrayList<Vec3>();
        for (Vec3 v : spots) {
            if (p.getDistance(v.xCoord, v.yCoord, v.zCoord) > 5.0 || !replaceable(v.xCoord, v.yCoord, v.zCoord)) continue;
            if (bridgeY != null && Math.floor(v.yCoord + 1.0) != bridgeY) continue;
            free.add(v);
        }
        if (free.isEmpty()) return null;
        final double fx = p.posX, fy = p.posY - 1.0 + offsetY, fz = p.posZ;
        free.sort(Comparator.comparingDouble((Vec3 v) -> {
            double dx = fx - v.xCoord, dy = fy - v.yCoord, dz = fz - v.zCoord;
            return MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
        }));
        return free.get(0);
    }

    /** Rise's PlayerUtil.getEnumFacing: which neighbour to click, the sides sorted by the last server yaw. */
    private static Facing facing(Vec3 v, boolean allowDown, float serverYaw) {
        List<Facing> sides = new ArrayList<Facing>();
        for (int d = -1; d <= 1; d += 2) {
            if (!replaceable(v.xCoord, v.yCoord, v.zCoord + d)) sides.add(d < 0 ? new Facing(EnumFacing.SOUTH, 0, 0, -1) : new Facing(EnumFacing.NORTH, 0, 0, 1));
        }
        for (int d = -1; d <= 1; d += 2) {
            if (!replaceable(v.xCoord + d, v.yCoord, v.zCoord)) sides.add(d > 0 ? new Facing(EnumFacing.WEST, 1, 0, 0) : new Facing(EnumFacing.EAST, -1, 0, 0));
        }
        final double yawRef = serverYaw % 360.0f + 90.0f;
        sides.sort(Comparator.comparingDouble((Facing f) -> Math.abs(riseAngleDiff(Math.toDegrees(Math.atan2(f.dz, f.dx)) % 360.0, yawRef))));
        if (!sides.isEmpty()) return sides.get(0);
        for (int d = -1; d <= 1; d += 2) {
            if (!replaceable(v.xCoord, v.yCoord + d, v.zCoord)) {
                if (d < 0) return new Facing(EnumFacing.UP, 0, -1, 0);
                if (allowDown) return new Facing(EnumFacing.DOWN, 0, 1, 0);
            }
        }
        return null;
    }

    /** Rise's MathUtil angle distance, kept as is so the sides sort the same way. */
    private static double riseAngleDiff(double a, double b) {
        return Math.min(Math.abs(a - b), Math.min(Math.abs(a - 360.0) - Math.abs(b), Math.abs(b - 360.0) - Math.abs(a)));
    }

    private static boolean isContainerLike(Block b) {
        return b == Blocks.chest || b == Blocks.trapped_chest || b == Blocks.anvil || b == Blocks.crafting_table
            || b == Blocks.furnace || b == Blocks.lit_furnace || b == Blocks.hopper || b == Blocks.dropper
            || b == Blocks.dispenser || b == Blocks.noteblock || b == Blocks.jukebox;
    }

    /** Rise's SlotUtil: the first hotbar stack of more than 5 full blocks (or glass, TNT, end portal frames). */
    private static int blockSlot(EntityPlayerSP p) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.inventory.getStackInSlot(i);
            if (s == null || !(s.getItem() instanceof ItemBlock) || s.stackSize <= 5) continue;
            Block b = ((ItemBlock) s.getItem()).getBlock();
            if (b.isFullBlock() || b instanceof BlockGlass || b instanceof BlockStainedGlass || b instanceof BlockTNT
                || b instanceof BlockEndPortalFrame) return i;
        }
        return -1;
    }

    private static Block blockAt(double x, double y, double z) {
        return mc.theWorld.getBlockState(new BlockPos(x, y, z)).getBlock();
    }

    private static boolean replaceable(double x, double y, double z) {
        BlockPos pos = new BlockPos(x, y, z);
        return mc.theWorld.getBlockState(pos).getBlock().isReplaceable(mc.theWorld, pos);
    }

    // ------------------------------------------------------------------ movement (Rise's MoveUtil)

    private static boolean isMoving(EntityPlayerSP p) {
        return p.moveForward != 0f || p.moveStrafing != 0f;
    }

    private static boolean enoughMovementForSprinting(EntityPlayerSP p) {
        return Math.abs(p.moveForward) >= 0.8f || Math.abs(p.moveStrafing) >= 0.8f;
    }

    /** Rise's MoveUtil.direction: the camera yaw with last tick's movement keys. */
    private static double direction(EntityPlayerSP p, float camYaw) {
        float yaw = camYaw;
        if (p.moveForward < 0f) yaw += 180f;
        float scale = p.moveForward < 0f ? -0.5f : p.moveForward > 0f ? 0.5f : 1f;
        if (p.moveStrafing > 0f) yaw -= 90f * scale;
        if (p.moveStrafing < 0f) yaw += 90f * scale;
        return Math.toRadians(yaw);
    }

    // ------------------------------------------------------------------ FOV (Rise's EntityRenderer hook)

    /** Rise's Scaffold.ki: while Telly bridges with sprint-worthy keys, the FOV stays where sprinting puts it. */
    private boolean keepsSprintFov() {
        EntityPlayerSP p = player();
        return p != null && isEnabled() && "Telly".equals(mode()) && enoughMovementForSprinting(p);
    }

    /** The FOV sprinting would give (without Speed's part), from Rise's updateFovModifierHand. */
    private static float sprintFov(EntityPlayerSP p) {
        IAttributeInstance speed = p.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        double value = speed.getAttributeValue();
        if (!p.isSprinting()) value *= 1.300000011920929;
        if (p.isPotionActive(Potion.moveSpeed)) {
            int level = p.getActivePotionEffect(Potion.moveSpeed).getAmplifier() + 1;
            value /= 1.0 + level * (double) 0.2f;
        }
        float fov = p.capabilities.isFlying ? 1.1f : 1.0f;
        fov = (float) (fov * ((value / p.capabilities.getWalkSpeed() + 1.0) / 2.0));
        if (p.capabilities.getWalkSpeed() == 0f || Float.isNaN(fov) || Float.isInfinite(fov)) fov = 1.0f;
        return fov;
    }

    /** Forge's FOV event is where the game's FOV modifier is decided; Rise takes the larger of the two. */
    public static final class FovHook {
        private final Telly telly;

        FovHook(Telly telly) { this.telly = telly; }

        @SubscribeEvent
        public void onFov(FOVUpdateEvent e) {
            if (e.entity != mc.thePlayer || !telly.keepsSprintFov()) return;
            e.newfov = Math.max(e.newfov, sprintFov(mc.thePlayer));
        }
    }

    // ------------------------------------------------------------------ bookkeeping

    private static void countGroundTicks() {
        EntityPlayerSP p = mc.thePlayer;
        if (p == null) return;
        if (p != countedPlayer) {
            countedPlayer = p;
            onGroundTicks = 0;
            offGroundTicks = 0;
        }
        if (p.onGround) {
            offGroundTicks = 0;
            onGroundTicks++;
        } else {
            onGroundTicks = 0;
            offGroundTicks++;
        }
    }

    private static void countTeleportTicks() {
        if (teleported) {
            teleported = false;
            ticksSinceTeleport = 0;
        }
        ticksSinceTeleport++;
    }

    private void trackPacket(PacketEvent.Send e) {
        if (e.isCancelled()) return;
        Packet<?> packet = e.getPacket();
        if (packet instanceof C02PacketUseEntity) {
            netAttacked = true;
        } else if (packet instanceof C0EPacketClickWindow || packet instanceof C0DPacketCloseWindow
            || packet instanceof C16PacketClientStatus
            && ((C16PacketClientStatus) packet).getStatus() == C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT) {
            windowClicked = true;
        } else if (packet instanceof C03PacketPlayer) {
            netAttacked = false;
            windowClicked = false;
        } else if (packet instanceof C08PacketPlayerBlockPlacement && disabledByFlag()) {
            C08PacketPlayerBlockPlacement c08 = (C08PacketPlayerBlockPlacement) packet;
            BlockPos at = c08.getPosition();
            boolean block = !(at.getX() == -1 && at.getY() == -1 && at.getZ() == -1)
                && c08.getStack() != null && c08.getStack().getItem() instanceof ItemBlock;
            if (block) flagDisableTicks--;
        }
    }

    /** Rise's BoundsNumberValue random: biased low, and a whole number. */
    private static int boundsRandom(RangeSetting r) {
        long lo = (long) r.low(), hi = (long) r.high();
        if (lo == hi) return (int) lo;
        if (lo > hi) { long t = lo; lo = hi; hi = t; }
        return (int) (lo + (hi - lo) * Math.random() * Math.random());
    }

    private boolean inWorld() {
        return player() != null && world() != null;
    }

    /** Rise's EnumFacingOffset: the side of the neighbour to click, and where that neighbour is. */
    private static final class Facing {
        final EnumFacing side;
        final int dx, dy, dz;

        Facing(EnumFacing side, int dx, int dy, int dz) {
            this.side = side;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }
    }
}
