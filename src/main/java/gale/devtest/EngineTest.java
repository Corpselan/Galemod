package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.engine.EngineSetup;
import gale.engine.Engine;
import gale.engine.hook.EngineHooks;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import gale.event.impl.TickEvent;
import gale.module.Module;
import gale.module.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/**
 * Gale's engine (gale.engine, from Augustus b4.23.3; GALE_ENGINETEST=1 gradlew runClient -Pdevtest): its modules under
 * Gale names, the mixins applied, KillAura hitting a mob with a silent rotation (the camera stays) and giving the
 * rotation back, display-only modules leaving the controls alone, gale.rotation.GaleRotation turning silently,
 * SmartBlock blocking a player's swing (with the BlockDebug counter), the account manager and ban detection. It also
 * writes every setting name to run/gale-setting-names.txt (for the translation table).
 */
final class EngineTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final List<String> PORTS = Arrays.asList("KillAura", "SmartBlock", "RotationHandler", "Fixes", "TargetHud",
        "FlagDetector", "Scaffold", "Clutch", "AutoTool", "Velocity", "AirStuck", "AutoGapple", "BowAimbot", "AutoRodNew",
        "SprintReset", "WTap");
    private static final List<String> NEW_PORTS = Arrays.asList("AirStuck", "AutoGapple", "BowAimbot", "AutoRodNew", "SprintReset", "WTap");
    private static final int DUMMY_ID = -4343;

    private static final AtomicInteger attacks = new AtomicInteger(), blockStarts = new AtomicInteger(), blockStops = new AtomicInteger();
    private static volatile int golemId = Integer.MIN_VALUE;
    private static volatile float lastSentYaw = Float.NaN;
    private static volatile boolean recording;
    private static BlockPos spawn;
    private static float cameraYaw, healthBefore;
    private static int usingTicks, usingBeforeSwing, usingAfterSwings, swingTick;
    private static float maxCameraDrift;
    private static EntityOtherPlayerMP dummy;
    private static final Object ROTATION_OWNER = new Object();
    private static float rotationTarget, rotationSentOff = 999f, rotationCameraDrift;
    private static boolean rotationActive, hurtWhileBlocking;
    private static int blockedBefore;
    private static final int[][] RATES = new int[3][2];
    private static boolean sprintBefore, sprintWith;
    private static final double[] KNOCKBACK = new double[2];

    private EngineTest() { }

    private static void check(String name, boolean ok, Object detail) { DevTest.check(name, ok, String.valueOf(detail)); }

    private static void phase(String name, int ticks, Runnable enter, IntConsumer tick, Runnable exit) {
        DevTest.PHASES.add(new DevTest.Phase("Engine " + name, ticks, enter, tick, exit));
    }

    private static Module module(String name) { return Gale.modules().get(name); }

    /** Where the player looks: Augustus's camera while its hooks run, the player's own yaw otherwise. */
    private static float cameraYaw() { return EngineSetup.isActive() ? Engine.getInstance().getYawPitchHelper().realYaw : mc.thePlayer.rotationYaw; }

    static void phases() {
        if (Boolean.getBoolean("gale.blockDebugAccuracyTest")) { BlockDebugAccuracyGameTest.phases(); return; }
        if (Boolean.getBoolean("gale.blockIntegrationTest")) { BlockingIntegrationGameTest.phases(); return; }
        if (Boolean.getBoolean("gale.slinkyAutoBlockTest")) { SlinkyAutoBlockGameTest.phases(); return; }
        if (Boolean.getBoolean("gale.smartBlockLatencyTest")) { SmartBlockLatencyGameTest.phases(); return; }
        if (Boolean.getBoolean("gale.killauraFilterTest")) { KillAuraFilterTest.phases(); return; }
        Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, e -> {
            if (e.isCancelled() || !recording) return;
            C02PacketUseEntity c02 = e.as(C02PacketUseEntity.class);
            if (c02 != null && c02.getAction() == C02PacketUseEntity.Action.ATTACK && mc.theWorld != null) {
                Entity hit = c02.getEntityFromWorld(mc.theWorld);
                if (hit != null && hit.getEntityId() == golemId) attacks.incrementAndGet();
            }
            C03PacketPlayer c03 = e.as(C03PacketPlayer.class);
            if (c03 != null && c03.getRotating()) lastSentYaw = c03.getYaw();
            C08PacketPlayerBlockPlacement c08 = e.as(C08PacketPlayerBlockPlacement.class);
            if (c08 != null && c08.getPlacedBlockDirection() == 255) blockStarts.incrementAndGet();
            C07PacketPlayerDigging c07 = e.as(C07PacketPlayerDigging.class);
            if (c07 != null && c07.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) blockStops.incrementAndGet();
        }, "engine-test");
        Gale.BUS.listen(TickEvent.Post.class, Priority.MONITOR, e -> {
            if (!recording || mc.thePlayer == null) return;
            maxCameraDrift = Math.max(maxCameraDrift, Math.abs(MathHelper.wrapAngleTo180_float(cameraYaw() - cameraYaw)));
            if (mc.thePlayer.isUsingItem()) usingTicks++;
        }, "engine-test");

        phase("modules and mixins", 5, () -> {
            for (Module m : Gale.modules().all()) {
                if (!m.isAlwaysOn() && m != module("HUD") && m != module("Fixes")) m.setEnabled(false);
            }
            spawn = new BlockPos(mc.thePlayer);
            for (String n : Arrays.asList("KillAura", "SmartBlock")) {
                if (module(n) != null) for (Setting<?> s : module(n).getSettings()) s.reset();
            }
        }, t -> { }, () -> {
            StringBuilder missing = new StringBuilder();
            for (String n : PORTS) if (module(n) == null) missing.append(n).append(' ');
            check("the ported modules are registered", missing.length() == 0, missing.length() == 0 ? PORTS : "missing " + missing);
            check("the engine installed its hooks", EngineHooks.isInstalled(), "");
            check("the mixins are applied (an entity carries Augustus's data)", mc.thePlayer instanceof gale.engine.vanilla.IEngineEntity,
                mc.thePlayer.getClass().getName());
            check("Fixes alone keeps Gale on vanilla's logic", module("Fixes").isEnabled() && !EngineSetup.isActive(),
                "fixes " + module("Fixes").isEnabled() + ", active " + EngineSetup.isActive());
            StringBuilder aug = new StringBuilder();
            for (Module m : Gale.modules().all()) if (m.getName().startsWith("Aug")) aug.append(m.getName()).append(' ');
            check("no module keeps an Aug name", aug.length() == 0, aug.length() == 0 ? "" : aug.toString());
            check("Gale's KillAura is the engine's (B4's is not registered)", module("KillAura") instanceof gale.engine.EngineGaleModule,
                module("KillAura") == null ? "none" : module("KillAura").getClass().getName());
            check("Scaffold is the engine's (Augustus's Scaffold); Rise's Telly is not registered", module("Scaffold") instanceof gale.engine.EngineGaleModule
                && module("Telly") == null, module("Scaffold") == null ? "none" : module("Scaffold").getClass().getName());
            dumpSettingNames();
            long welcomeMs = gale.engine.utils.audio.WelcomeSound.decodedMillis();
            check("the welcome sound decodes and played on the first main menu", welcomeMs > 300 && gale.engine.utils.audio.WelcomeSound.hasPlayed(),
                welcomeMs + " ms, played " + gale.engine.utils.audio.WelcomeSound.hasPlayed());
        });

        phase("settings screen in Chinese, without descriptions", 18, () -> {
            gale.ui.ClickGui gui = new gale.ui.ClickGui();
            gui.select(gale.module.Category.COMBAT);
            gale.ui.ClickGui.setExpanded(module("KillAura"), true);
            gale.ui.ClickGui.setExpanded(module("SmartBlock"), true);
            mc.displayGuiScreen(gui);
        }, t -> { if (t == 15) DevTest.shot = "engine-gui-zh"; }, () -> {
            check("setting names have Chinese names", "提前出刀".equals(gale.ui.Lang.t("PreHit"))
                && "▸ 主要".equals(gale.ui.Lang.t("▸ Main")), gale.ui.Lang.t("PreHit") + " / " + gale.ui.Lang.t("▸ Main"));
            check("the settings screen is open", mc.currentScreen instanceof gale.ui.ClickGui, String.valueOf(mc.currentScreen));
            gale.ui.ClickGui.setExpanded(module("KillAura"), false);
            gale.ui.ClickGui.setExpanded(module("SmartBlock"), false);
            mc.displayGuiScreen(null);
        });

        phase("display-only modules leave the controls alone", 6, () -> {
            module("TargetHud").setEnabled(true);
            module("FlagDetector").setEnabled(true);
        }, t -> { }, () -> {
            check("TargetHud and FlagDetector: events on, controls not taken over", EngineSetup.isListening() && !EngineSetup.isActive(),
                "listening " + EngineSetup.isListening() + ", active " + EngineSetup.isActive());
            module("TargetHud").setEnabled(false);
            module("FlagDetector").setEnabled(false);
        });

        phase("KillAura hits a mob", 100, () -> {
            toGround(0f);
            give(0, new ItemStack(Items.diamond_sword));
            mc.thePlayer.inventory.currentItem = 0;
            attacks.set(0);
            lastSentYaw = Float.NaN;
        }, t -> {
            mc.inGameHasFocus = true;
            if (t == 4) spawnGolem(2.4, 50f);
            if (t == 10) {
                healthBefore = golemHealth();
                cameraYaw = cameraYaw();
                maxCameraDrift = 0;
                recording = true;
                module("KillAura").setEnabled(true);
            }
        }, () -> {
            Entity g = golem();
            gale.engine.modules.combat.KillAura aura = Engine.getInstance().getModuleManager().killAura;
            check("KillAura switches the engine's hooks on", EngineSetup.isActive(), "");
            check("KillAura targets the golem", g != null && aura.target == g, String.valueOf(aura.target));
            check("KillAura attacks it (C02 attack packets)", attacks.get() >= 3, attacks.get() + " attacks");
            check("the golem took damage", golemHealth() < healthBefore, healthBefore + " -> " + golemHealth());
            float off = g == null || Float.isNaN(lastSentYaw) ? 999 : Math.abs(MathHelper.wrapAngleTo180_float(yawTo(g) - lastSentYaw));
            check("the rotation sent to the server faces the golem", off < 30, String.format("%.1f degrees off (it was 50)", off));
            check("the camera stays where it was (silent rotation)", maxCameraDrift < 1f, String.format("%.2f degrees", maxCameraDrift));
            module("KillAura").setEnabled(false);
            attacks.set(0);
        });

        phase("KillAura off gives the rotation back", 30, () -> { }, t -> { }, () -> {
            recording = false;
            float back = Float.isNaN(lastSentYaw) ? 999 : Math.abs(MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw - lastSentYaw));
            check("hooks off again once AugKillAura is off", !EngineSetup.isActive(), "");
            check("no attacks once it is off", attacks.get() == 0, attacks.get() + " attacks");
            check("the server rotation returns to the camera", back < 2, String.format("%.2f degrees apart", back));
            check("the player's yaw is the camera's again (as before KillAura)", Math.abs(MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw - cameraYaw)) < 1f,
                mc.thePlayer.rotationYaw + " / " + cameraYaw);
            killGolem();
        });

        phase("Gale's rotation API turns silently", 50, () -> {
            toGround(0f);
            rotationSentOff = 999f;
            rotationCameraDrift = 0f;
            recording = true;
        }, t -> {
            if (t == 2) {
                cameraYaw = cameraYaw();
                rotationTarget = MathHelper.wrapAngleTo180_float(cameraYaw + 90f);
            }
            if (t >= 2 && t <= 24) gale.rotation.GaleRotation.request(ROTATION_OWNER, rotationTarget, 10f, 50);
            if (t == 12) rotationActive = EngineSetup.isActive();
            if (t > 4 && t <= 24) rotationCameraDrift = Math.max(rotationCameraDrift, Math.abs(MathHelper.wrapAngleTo180_float(cameraYaw() - cameraYaw)));
            if (t == 24) {
                rotationSentOff = Float.isNaN(lastSentYaw) ? 999f : Math.abs(MathHelper.wrapAngleTo180_float(lastSentYaw - rotationTarget));
                gale.rotation.GaleRotation.release(ROTATION_OWNER);
            }
        }, () -> {
            recording = false;
            float back = Float.isNaN(lastSentYaw) ? 999f : Math.abs(MathHelper.wrapAngleTo180_float(lastSentYaw - cameraYaw()));
            check("GaleRotation.request switches the engine's pipeline on", rotationActive, "");
            check("the server gets the requested rotation", rotationSentOff < 3f, String.format("%.2f degrees off", rotationSentOff));
            check("the camera stays (silent)", rotationCameraDrift < 1f, String.format("%.2f degrees", rotationCameraDrift));
            check("released: the rotation eases back to the camera, pipeline off", back < 3f && !EngineSetup.isActive(),
                String.format("%.2f degrees apart, active %s", back, EngineSetup.isActive()));
        });

        phase("SmartBlock blocks a swing", 80, () -> {
            toGround(0f);
            give(0, new ItemStack(Items.diamond_sword));
            mc.thePlayer.inventory.currentItem = 0;
            blockStarts.set(0);
            blockStops.set(0);
            usingTicks = 0;
            hurtWhileBlocking = false;
            blockedBefore = gale.engine.utils.combat.BlockHitCounter.getBlocked();
            // this phase is about the swing reaction: Reactive mode (Hold blocks as soon as anyone is near)
            ((gale.module.setting.ModeSetting) module("SmartBlock").getSetting("Mode")).set("Reactive");
            spawnDummy(2.5);
            module("SmartBlock").setEnabled(true);
            recording = true;
        }, t -> {
            mc.inGameHasFocus = true;
            if (t == 14) usingBeforeSwing = usingTicks;
            // three swings 4 ticks apart (5 CPS), as a player hitting at us
            if (t == 15 || t == 19 || t == 23) swing();
            // the dummy's hit lands while we block: the debug counter takes it as blocked
            if (t >= 15 && !hurtWhileBlocking && mc.thePlayer.isBlocking()) {
                hurtWhileBlocking = true;
                mc.thePlayer.handleStatusUpdate((byte) 2);
            }
            if (t == 24) swingTick = usingTicks;
            if (t == 60) usingAfterSwings = usingTicks;
        }, () -> {
            check("no block before the player swings", usingBeforeSwing == 0, usingBeforeSwing + " ticks using");
            check("SmartBlock blocks with the sword when the player swings (C08 use)", blockStarts.get() >= 1 && swingTick > 0,
                blockStarts.get() + " blocks, " + swingTick + " ticks using by the last swing; " + smartBlockState());
            check("and lets go (C07 release)", blockStops.get() >= 1 && !mc.thePlayer.isUsingItem(), blockStops.get() + " releases");
            check("no blocking once the swings stop", usingTicks == usingAfterSwings, (usingTicks - usingAfterSwings) + " ticks after");
            recording = false;
            module("SmartBlock").setEnabled(false);
            removeDummy();
            check("a local hurt animation is not fabricated as a confirmed blocked hit (BlockDebug)", hurtWhileBlocking
                && gale.engine.utils.combat.BlockHitCounter.getBlocked() == blockedBefore, gale.engine.utils.combat.BlockHitCounter.getBlocked() + " blocked");
            check("everything off: Gale back on vanilla's logic", !EngineSetup.isActive(), "");
        });

        blockRatePhase(0, "Reactive", false);
        blockRatePhase(1, "Hold", false);
        blockRatePhase(2, "Hold", true);
        phase("block rate: Hold blocks more than Reactive", 2, () -> { }, t -> { }, () -> {
            DevTest.server(p -> BlockRateBench.get().stop());
            check("Hold blocks more hits than Reactive", RATES[1][0] * RATES[0][1] > RATES[0][0] * RATES[1][1],
                "Reactive " + BlockRateBench.rate(RATES[0][0], RATES[0][1]) + ", Hold " + BlockRateBench.rate(RATES[1][0], RATES[1][1]));
        });

        knockbackPhase(0, false);
        knockbackPhase(1, true);
        phase("Velocity cancels knockback", 2, () -> { }, t -> { }, () -> {
            DevTest.server(p -> BlockRateBench.get().stop());
            check("Velocity (Basic, 0%) takes the knockback away", KNOCKBACK[0] > 0.05 && KNOCKBACK[1] < KNOCKBACK[0] * 0.3,
                String.format("%.3f -> %.3f blocks/tick", KNOCKBACK[0], KNOCKBACK[1]));
        });

        phase("Sprint sprints by itself", 60, () -> {
            toGround(0f);
            sprintBefore = false;
            sprintWith = false;
        }, t -> {
            mc.inGameHasFocus = true;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), t >= 2 && t < 18 || t >= 32 && t < 56);
            if (t == 16) sprintBefore = mc.thePlayer.isSprinting();
            if (t == 20) toGround(0f);
            if (t == 30) module("Sprint").setEnabled(true);
            if (t == 54) sprintWith = mc.thePlayer.isSprinting();
        }, () -> {
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
            check("walking forward without Sprint does not sprint", !sprintBefore, "");
            check("Sprint makes you sprint when walking forward", sprintWith, "");
            module("Sprint").setEnabled(false);
        });

        phase("Sprint and KeepSprint are OpenB4's", 2, () -> { }, t -> { }, () -> {
            check("Sprint and KeepSprint are OpenB4's (the engine's are gone)", module("Sprint") instanceof gale.b4port.module.movement.SprintModule
                && module("KeepSprint") instanceof gale.b4port.module.movement.KeepSprintModule, String.valueOf(module("Sprint")));
            Module keep = module("KeepSprint");
            keep.setEnabled(true);
            gale.event.impl.AttackEvent a = gale.Gale.BUS.post(new gale.event.impl.AttackEvent(mc.thePlayer));
            boolean defaults = a.slowdown == 1.0 && !a.keepSprint;
            keep.getSetting("Disable sprinting").parse("false");
            keep.getSetting("Slow").parse("20");
            gale.event.impl.AttackEvent b = gale.Gale.BUS.post(new gale.event.impl.AttackEvent(mc.thePlayer));
            keep.getSetting("Disable sprinting").parse("true");
            keep.getSetting("Slow").parse("0");
            keep.setEnabled(false);
            check("KeepSprint: no slowdown and sprint stops (B4's defaults); Slow 20% keeps 0.8 and the sprint", defaults
                && Math.abs(b.slowdown - 0.8) < 1e-9 && b.keepSprint, a.slowdown + "/" + a.keepSprint + " " + b.slowdown + "/" + b.keepSprint);
        });

        final int[] sprintTicks = new int[3];
        phase("Scaffold: Preset Custom / Telly / Sprint, Sprint runs OpenB4's Scaffold", 40, () -> {
            Module sc = module("Scaffold");
            gale.module.setting.ModeSetting preset = (gale.module.setting.ModeSetting) sc.getSetting("Preset");
            check("Preset offers Custom, Telly and Sprint (no GodBridge, no Legit)", preset.getModes().equals(Arrays.asList("Custom", "Telly", "Sprint")), preset.getModes());
            check("OpenB4's Scaffold and Rise's Telly are not modules of their own", module("Telly") == null && !(sc instanceof gale.b4port.module.Module)
                && gale.engine.ScaffoldSprint.sprintModule() instanceof gale.b4port.module.player.ScaffoldModule, "");
            check("your Sprint defaults (Keep-Y A on RMB, Very high, Auto swap, Silent swing, Tower)",
                "Keep-Y A".equals(sc.getSetting("Fast scaffold RMB").getDefault()) && "Very high".equals(sc.getSetting("Precision").getDefault())
                && Boolean.TRUE.equals(sc.getSetting("Auto swap").getDefault()) && Boolean.TRUE.equals(sc.getSetting("Silent swing").getDefault())
                && Boolean.TRUE.equals(sc.getSetting("Tower").getDefault()), "");
            check("Custom: B4's settings hidden, Augustus's SafeWalk is SafeWalk 2", !sc.getSetting("Fast scaffold RMB").isVisible()
                && sc.getSetting("SafeWalk 2") != null && preset.isVisible(), "");
            preset.parse("Sprint");
            check("Sprint: B4's settings and AutoSwap's shown, Augustus's hidden", sc.getSetting("Fast scaffold RMB").isVisible()
                && sc.getSetting("Switch at") != null && sc.getSetting("Switch at").isVisible() && !sc.getSetting("SafeWalk 2").isVisible() && preset.isVisible(), "");
            give(0, new ItemStack(net.minecraft.init.Blocks.wool, 64));
            mc.thePlayer.inventory.currentItem = 0;
            sc.setEnabled(true);
            sprintTicks[0] = sprintTicks[1] = sprintTicks[2] = 0;
        }, t -> {
            gale.b4port.module.Module b4 = gale.b4port.module.ModuleManager.get("Scaffold");
            gale.engine.modules.Module engineScaffold = gale.engine.Engine.getInstance().getModuleManager().scaffold;
            if (t == 20) {
                sprintTicks[0] = b4.isRunning() && !engineScaffold.isToggled() ? 1 : 0;
                sprintTicks[1] = gale.engine.utils.world.BlockUtil.isScaffoldActiveAndValid() ? 1 : 0;
                module("Scaffold").setEnabled(false);
            }
            // B4 lets the rotation go at once: the next tick has no silent rotation left
            if (t == 22) sprintTicks[2] = gale.core.RotationManager.isActive() ? 1 : 0;
        }, () -> {
            check("Sprint: OpenB4's Scaffold runs, Augustus's does not", sprintTicks[0] == 1, "");
            check("Sprint with blocks: Augustus's KillAura gives way (as B4's does)", sprintTicks[1] == 1, "");
            check("Sprint off: the silent rotation is let go at once (as B4)", sprintTicks[2] == 0, "");
            Module sc = module("Scaffold");
            sc.getSetting("Preset").parse("Custom");
            sc.setEnabled(true);
            gale.engine.EngineSetup.tickHead();
            gale.engine.modules.Module engineScaffold = gale.engine.Engine.getInstance().getModuleManager().scaffold;
            check("Custom: Augustus's Scaffold runs, B4's does not", engineScaffold.isToggled() && !gale.b4port.module.ModuleManager.get("Scaffold").isEnabled(), "");
            sc.setEnabled(false);
        });

        phase("Telly, Clutch, AutoTool and Velocity switch on without errors", 30, () -> {
            toGround(0f);
            for (String n : Arrays.asList("Scaffold", "Clutch", "AutoTool", "Velocity")) module(n).setEnabled(true);
        }, t -> { }, () -> {
            check("they run", EngineSetup.isActive() && module("Scaffold").isEnabled() && module("Velocity").isEnabled(), "");
            for (String n : Arrays.asList("Scaffold", "Clutch", "AutoTool", "Velocity")) module(n).setEnabled(false);
        });

        phase("AirStuck, AutoGapple, BowAimbot, AutoRodNew, SprintReset and WTap switch on without errors", 30, () -> {
            toGround(0f);
            for (String n : NEW_PORTS) module(n).setEnabled(true);
        }, t -> { }, () -> {
            boolean all = EngineSetup.isActive();
            for (String n : NEW_PORTS) all &= module(n).isEnabled();
            check("they run", all, "");
            for (String n : NEW_PORTS) module(n).setEnabled(false);
        });

        final double[] ljSpeed = new double[1];
        final boolean[] ljWasOn = new boolean[1];
        phase("OpenB4 Long Jump (Vanilla) boosts and switches itself off", 30, () -> {
            toGround(0f);
            ljSpeed[0] = 0;
            ljWasOn[0] = false;
            Module lj = module("Long Jump");
            check("Long Jump is registered", lj != null, "");
            if (lj == null) return;
            lj.getSetting("Mode").parse("Vanilla");
            lj.getSetting("Horizontal boost").parse("1");
            lj.getSetting("Motion ticks").parse("5");
            lj.setEnabled(true);
        }, t -> {
            Module lj = module("Long Jump");
            if (lj != null && lj.isEnabled()) ljWasOn[0] = true;
            if (mc.thePlayer != null) ljSpeed[0] = Math.max(ljSpeed[0], Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ));
        }, () -> {
            Module lj = module("Long Jump");
            if (lj == null) return;
            check("Long Jump boosts the horizontal speed", ljWasOn[0] && ljSpeed[0] > 0.6, String.format("max %.2f blocks/tick", ljSpeed[0]));
            check("and switches off after Motion ticks", !lj.isEnabled(), "");
            lj.setEnabled(false);
            lj.getSetting("Horizontal boost").parse("0");
            lj.getSetting("Motion ticks").parse("1");
        });

        final int[] pillar = new int[3];
        final double[] lowest = new double[1];
        phase("OpenB4 SafeWalk (Edge) keeps you on a pillar", 90, () -> {
            net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
            pillar[0] = (int) Math.floor(p.posX) + 6;
            pillar[1] = (int) Math.floor(p.posZ);
            int ground = (int) Math.floor(p.posY);
            pillar[2] = ground + 6;
            DevTest.server(sp -> {
                net.minecraft.world.WorldServer w = (net.minecraft.world.WorldServer) sp.worldObj;
                for (int y = ground; y <= pillar[2] - 1; y++) w.setBlockState(new net.minecraft.util.BlockPos(pillar[0], y, pillar[1]), net.minecraft.init.Blocks.stone.getDefaultState());
            });
            Module sw = module("SafeWalk");
            check("OpenB4 SafeWalk is registered", sw != null, "");
            if (sw == null) return;
            sw.getSetting("Mode").parse("Edge");
            sw.getSetting("Blocks only").parse("false");
            sw.getSetting("Minimum pitch").parse("19");
            sw.setEnabled(true);
            lowest[0] = 1000;
        }, t -> {
            if (t == 10) DevTest.server(sp -> sp.setPositionAndUpdate(pillar[0] + 0.5, pillar[2], pillar[1] + 0.5));
            if (t == 35) {
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), true);
            }
            if (t > 35) lowest[0] = Math.min(lowest[0], mc.thePlayer.posY);
        }, () -> {
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
            check("standing on the pillar before walking", pillar[2] > 0 && Math.abs(lowest[0] - pillar[2]) < 1.5, String.format("lowest %.2f, top %d", lowest[0], pillar[2]));
            check("SafeWalk stops you at the edge", lowest[0] >= pillar[2] - 0.001, String.format("lowest %.3f, top %d", lowest[0], pillar[2]));
        });
        phase("without OpenB4 SafeWalk you walk off the pillar", 40, () -> {
            Module sw = module("SafeWalk");
            if (sw != null) sw.setEnabled(false);
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), true);
        }, t -> { }, () -> {
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
            check("fell off the pillar", mc.thePlayer.posY < pillar[2] - 2, String.format("y %.2f, top %d", mc.thePlayer.posY, pillar[2]));
            Module sw = module("SafeWalk");
            if (sw != null) {
                sw.getSetting("Blocks only").parse("true");
                sw.getSetting("Minimum pitch").parse("65");
            }
        });

        EasyApiGameTest.phases();
        ScriptPowerGameTest.phases();
        ScriptClassesGameTest.phases();

        if (Boolean.getBoolean("gale.combatclutchtest")) {
            SmartBlockCombatGameTest.phases();
            CombatClutchGameTest.phases();
        }

        phase("account manager and ban detection", 40, () -> { }, t -> {
            if (t == 1) mc.displayGuiScreen(new gale.engine.ui.account.AccountManagerScreen());
            if (t == 6) {
                check("the account manager opens", mc.currentScreen instanceof gale.engine.ui.account.AccountManagerScreen,
                    mc.currentScreen == null ? "no screen" : mc.currentScreen.getClass().getName());
                mc.displayGuiScreen(null);
            }
        }, () -> {
            net.minecraft.util.Session before = mc.getSession();
            net.minecraft.client.multiplayer.ServerData serverBefore = mc.getCurrentServerData();
            gale.engine.ui.account.AccountEntry account = new gale.engine.ui.account.AccountEntry();
            try {
                gale.engine.vanilla.Sessions.setSession(mc, gale.engine.vanilla.Sessions.create("GaleTester", UUID.randomUUID().toString().replace("-", ""),
                    "0", "legacy", account));
                mc.setServerData(new net.minecraft.client.multiplayer.ServerData("test", "ban.test.invalid", false));
                new net.minecraft.client.gui.GuiDisconnected(null, "disconnect.lost",
                    new net.minecraft.util.ChatComponentText("You are permanently banned from this server! Reason: Cheating"));
                check("a ban kick marks the server banned for the account", account.isBannedOnServer("ban.test.invalid"), "");
            } finally {
                mc.setServerData(serverBefore);
                gale.engine.vanilla.Sessions.setSession(mc, before);
            }
        });
    }

    // ------------------------------------------------------------------ helpers

    private static final java.util.Map<String, String> VELOCITY_MODES = new java.util.LinkedHashMap<>();

    /** The zombie hits you for 100 ticks: the fastest you are pushed sideways right after a hit, Velocity off or on. */
    private static void knockbackPhase(int slot, boolean velocity) {
        phase("knockback with Velocity " + (velocity ? "on" : "off"), 110, () -> {
            toGround(0f);
            give(0, new ItemStack(Items.diamond_sword));
            mc.thePlayer.inventory.currentItem = 0;
            if (velocity) {
                // the test is for Basic: only it on (whatever the saved config has), put back afterwards
                VELOCITY_MODES.clear();
                for (gale.module.setting.Setting<?> st : module("Velocity").getSettings()) {
                    if (!st.getName().startsWith("Mode: ")) continue;
                    VELOCITY_MODES.put(st.getName(), String.valueOf(st.getValue()));
                    st.parse(String.valueOf(st.getName().equals("Mode: Basic")));
                }
                module("Velocity").setEnabled(true);
            }
            final float yaw = cameraYaw();
            DevTest.server(p -> BlockRateBench.get().start(p, yaw));
            KNOCKBACK[slot] = 0;
        }, t -> {
            if (t > 10 && mc.thePlayer.hurtTime >= 8)
                KNOCKBACK[slot] = Math.max(KNOCKBACK[slot], Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ));
        }, () -> {
            DevTest.line(String.format("  knockback with Velocity %s: %.3f", velocity ? "on" : "off", KNOCKBACK[slot]));
            if (velocity) {
                module("Velocity").setEnabled(false);
                for (java.util.Map.Entry<String, String> e : VELOCITY_MODES.entrySet()) module("Velocity").getSetting(e.getKey()).parse(e.getValue());
            }
            DevTest.server(p -> BlockRateBench.get().pause(true));
        });
    }

    /** 300 ticks of a sword zombie hitting you (BlockRateBench), with SmartBlock in a mode, KillAura hitting back or not. */
    private static void blockRatePhase(int slot, String smartBlockMode, boolean killAura) {
        String name = "block rate: " + smartBlockMode + (killAura ? " + KillAura hitting back" : "");
        phase(name, 320, () -> {
            toGround(0f);
            give(0, new ItemStack(Items.diamond_sword));
            mc.thePlayer.inventory.currentItem = 0;
            ((gale.module.setting.ModeSetting) module("SmartBlock").getSetting("Mode")).set(smartBlockMode);
            module("SmartBlock").setEnabled(true);
            final float yaw = cameraYaw();
            DevTest.server(p -> BlockRateBench.get().start(p, yaw));
            attacks.set(0);
            recording = true;
        }, t -> {
            mc.inGameHasFocus = true;
            if (t == 20) {
                golemId = BlockRateBench.get().zombieId();
                if (killAura) module("KillAura").setEnabled(true);
                BlockRateBench.get().resetCounts();
            }
        }, () -> {
            recording = false;
            RATES[slot][0] = BlockRateBench.get().blocked();
            RATES[slot][1] = BlockRateBench.get().hits();
            DevTest.line("  " + name + ": " + BlockRateBench.rate(RATES[slot][0], RATES[slot][1]));
            if (killAura) {
                check("Hold keeps blocking while KillAura hits back (>= 85%)", RATES[slot][1] >= 10 && RATES[slot][0] >= RATES[slot][1] * 0.85,
                    BlockRateBench.rate(RATES[slot][0], RATES[slot][1]));
                check("and KillAura's hits go through (C02, re-blocked after each)", attacks.get() >= 5
                    && Engine.getInstance().getModuleManager().smartBlock.getReblocks() > 0,
                    attacks.get() + " attacks, " + Engine.getInstance().getModuleManager().smartBlock.getReblocks() + " re-blocks");
                module("KillAura").setEnabled(false);
            } else if (smartBlockMode.equals("Hold")) {
                check("Hold blocks nearly every hit (>= 90%)", RATES[slot][1] >= 10 && RATES[slot][0] >= RATES[slot][1] * 0.9,
                    BlockRateBench.rate(RATES[slot][0], RATES[slot][1]));
            }
            module("SmartBlock").setEnabled(false);
            DevTest.server(p -> BlockRateBench.get().pause(true));
            golemId = Integer.MIN_VALUE;
        });
    }

    /** Every setting name, option and B4 section title in the settings screens (for the translation table). */
    private static void dumpSettingNames() {
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (Module m : Gale.modules().all()) {
            for (Setting<?> s : m.getSettings()) {
                names.add("S\t" + s.getName());
                if (s instanceof gale.module.setting.ModeSetting) for (String o : ((gale.module.setting.ModeSetting) s).getModes()) names.add("O\t" + o);
            }
            if (m instanceof gale.b4port.module.Module) {
                for (gale.b4port.module.setting.Setting s : ((gale.b4port.module.Module) m).settings) {
                    if (s instanceof gale.b4port.module.setting.DescriptionSetting) names.add("T\t" + ((gale.b4port.module.setting.DescriptionSetting) s).desc);
                }
            }
        }
        try {
            java.nio.file.Files.write(new java.io.File(mc.mcDataDir, "gale-setting-names.txt").toPath(), names, java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            Gale.LOG.error("[devtest] could not write the setting names", e);
        }
    }

    private static void heal() {
        DevTest.server(p -> {
            p.setHealth(p.getMaxHealth());
            p.getFoodStats().addStats(20, 1f);
            p.fallDistance = 0;
        });
    }

    private static void toGround(float yaw) {
        heal();
        DevTest.server(p -> p.playerNetServerHandler.setPlayerLocation(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, yaw, 0f));
    }

    private static void give(int slot, ItemStack stack) {
        mc.thePlayer.inventory.setInventorySlotContents(slot, stack == null ? null : stack.copy());
        DevTest.server(p -> p.inventory.setInventorySlotContents(slot, stack == null ? null : stack.copy()));
    }

    private static Entity golem() {
        return mc.theWorld == null || golemId == Integer.MIN_VALUE ? null : mc.theWorld.getEntityByID(golemId);
    }

    private static float golemHealth() {
        Entity g = golem();
        return g instanceof EntityLiving ? ((EntityLiving) g).getHealth() : -1f;
    }

    /** A golem without AI, distance blocks away and degrees off to the side of where the player looks. */
    private static void spawnGolem(double distance, float degrees) {
        golemId = Integer.MIN_VALUE;
        double yaw = Math.toRadians(cameraYaw() + degrees);
        double x = mc.thePlayer.posX - Math.sin(yaw) * distance, z = mc.thePlayer.posZ + Math.cos(yaw) * distance, y = mc.thePlayer.posY;
        DevTest.server(p -> {
            EntityIronGolem g = new EntityIronGolem(p.worldObj);
            g.setPosition(x, y, z);
            NBTTagCompound tag = new NBTTagCompound();
            g.writeEntityToNBT(tag);
            tag.setBoolean("NoAI", true);
            g.readEntityFromNBT(tag);
            p.worldObj.spawnEntityInWorld(g);
            golemId = g.getEntityId();
        });
    }

    private static void killGolem() {
        int id = golemId;
        DevTest.server(p -> {
            Entity g = p.worldObj.getEntityByID(id);
            if (g != null) g.setDead();
        });
        golemId = Integer.MIN_VALUE;
    }

    private static float yawTo(Entity e) {
        return (float) (Math.toDegrees(Math.atan2(e.posZ - mc.thePlayer.posZ, e.posX - mc.thePlayer.posX)) - 90.0);
    }

    /** A player (client side only) in front of us, looking at us. */
    private static void spawnDummy(double distance) {
        double yaw = Math.toRadians(cameraYaw());
        double x = mc.thePlayer.posX - Math.sin(yaw) * distance, z = mc.thePlayer.posZ + Math.cos(yaw) * distance;
        dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "AugDummy"));
        float face = (float) (Math.toDegrees(Math.atan2(mc.thePlayer.posZ - z, mc.thePlayer.posX - x)) - 90.0);
        dummy.setPositionAndRotation(x, mc.thePlayer.posY, z, face, 0f);
        dummy.rotationYawHead = dummy.prevRotationYawHead = face;
        dummy.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
        mc.theWorld.addEntityToWorld(DUMMY_ID, dummy);
        // in the tab list, as a real player is (Gale's AntiBot, which the port uses, skips players who are not)
        tabList().put(dummy.getUniqueID(), new net.minecraft.client.network.NetworkPlayerInfo(dummy.getGameProfile()));
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<UUID, net.minecraft.client.network.NetworkPlayerInfo> tabList() {
        try {
            java.lang.reflect.Field f = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap");
            f.setAccessible(true);
            return (java.util.Map<UUID, net.minecraft.client.network.NetworkPlayerInfo>) f.get(mc.getNetHandler());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void removeDummy() {
        if (dummy != null && mc.getNetHandler() != null) tabList().remove(dummy.getUniqueID());
        if (mc.theWorld != null) mc.theWorld.removeEntityFromWorld(DUMMY_ID);
        dummy = null;
    }

    /** SmartBlock's own status, its swing tracks and whether its filter takes the dummy (for a failing run). */
    private static String smartBlockState() {
        gale.engine.modules.combat.SmartBlock sb = Engine.getInstance().getModuleManager().smartBlock;
        StringBuilder s = new StringBuilder(sb.getDebugStatus());
        try {
            java.lang.reflect.Field f = sb.getClass().getDeclaredField("swings");
            f.setAccessible(true);
            s.append(" | swings ").append(((java.util.Map<?, ?>) f.get(sb)).keySet());
            java.lang.reflect.Field ts = sb.getClass().getDeclaredField("targetSelection");
            ts.setAccessible(true);
            Object sel = ts.get(sb);
            Object filter = sel.getClass().getMethod("getTargetFilter").invoke(sel);
            for (java.lang.reflect.Method m : filter.getClass().getMethods()) {
                if (m.getName().equals("matches") && m.getParameterTypes().length == 1) s.append(" | filter ").append(m.invoke(filter, dummy));
            }
        } catch (Throwable e) {
            s.append(" | ").append(e);
        }
        s.append(" | toggled ").append(sb.isToggled()).append(" active ").append(EngineSetup.isActive())
            .append(" using ").append(mc.thePlayer.isUsingItem()).append(" dummy ").append(dummy == null ? null : mc.theWorld.getEntityByID(DUMMY_ID) != null);
        return s.toString();
    }

    /** The server's swing packet for the dummy, handled as the game handles one from the network. */
    private static void swing() {
        if (dummy != null && mc.getNetHandler() != null) new S0BPacketAnimation(dummy, 0).processPacket(mc.getNetHandler());
    }
}
