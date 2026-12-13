package gale.script.api;

import gale.engine.ClientManagers;
import gale.engine.EngineSetup;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.RangeSetting;
import gale.engine.settings.Setting;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.StringValue;
import gale.engine.utils.MoveUtil;
import gale.engine.utils.combat.BlockHitCounter;
import gale.engine.utils.combat.EntityTargetSelector;
import gale.engine.utils.combat.TargetFilterPresets;
import gale.engine.utils.pathfinding.PathBlockPos;
import gale.engine.utils.pathfinding.PathNode;
import gale.engine.utils.pathfinding.TimedAStarPathFinder;
import gale.engine.utils.player.SilentSlotManager;
import gale.engine.utils.simulation.TrajectoryPredictionUtil;
import gale.rotation.*;
import gale.script.Args;
import gale.script.Functions;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Augustus's rotation system and engine (gale.engine / gale.rotation) for scripts: silent rotations, Augustus's
 * rotation engine and aim algorithms (Bezier "Noise2", Turbo, Dynamic, Noise, noisy box, Catmull-Rom), the state of
 * KillAura / SmartBlock and the other engine modules, target selection, prediction, movement, silent slot switching
 * and A* pathfinding.
 */
final class EngineApi {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private EngineApi() { }

    /** A module that is never shown: it owns the scripts' rotation engine (its settings) and aim algorithms. */
    static final class ScriptAim extends Module {
        final SettingGroup group;
        final RotationEngine engine;
        BezierRotationEngine bezier = new BezierRotationEngine();
        PredictiveAimSolver turbo = new PredictiveAimSolver();
        DynamicAimController dynamic = new DynamicAimController();
        RotationUtil noise = new RotationUtil();
        final CatmullRomRotationSmoother catmull = new CatmullRomRotationSmoother();
        final List<Rotation> catmullOut = new ArrayList<>(), catmullIn = new ArrayList<>();

        ScriptAim() {
            super("ScriptAim");
            this.group = new SettingGroup(this, "Rotations", true);
            this.engine = new RotationEngine(this, this.group);
        }

        @Override public void onEnable() { }
        @Override public void onDisable() { }
        @Override public void updateEventSubscriptions() { }
    }

    private static ScriptAim aim;

    private static synchronized ScriptAim aim() {
        if (aim == null) aim = new ScriptAim();
        return aim;
    }

    private static double[] rot(Rotation r) { return r == null ? null : new double[]{ r.yaw, r.pitch }; }

    private static void gameThread(String what) {
        if (!mc.isCallingFromMinecraftThread()) throw new IllegalStateException(what + " 只能在游戏线程用（不要在发包 / 收包事件里调）");
    }

    private static EntityLivingBase living(Args a, int i) {
        Entity e = a.entity(i);
        if (!(e instanceof EntityLivingBase)) throw new IllegalArgumentException("第 " + (i + 1) + " 个参数要生物（玩家、怪物……）");
        return (EntityLivingBase) e;
    }

    private static Vec3 eyes() { return mc.thePlayer.getPositionEyes(1.0F); }

    /** Where to aim on an entity: eyes, center, nearest (closest point of its box to your eyes). */
    private static Vec3 point(Entity e, String how) {
        AxisAlignedBB b = e.getEntityBoundingBox();
        switch (how) {
            case "eyes": return new Vec3(e.posX, e.posY + e.getEyeHeight(), e.posZ);
            case "center": return new Vec3((b.minX + b.maxX) / 2, (b.minY + b.maxY) / 2, (b.minZ + b.maxZ) / 2);
            case "nearest": {
                Vec3 eye = eyes();
                return new Vec3(MathHelper.clamp_double(eye.xCoord, b.minX, b.maxX), MathHelper.clamp_double(eye.yCoord, b.minY, b.maxY), MathHelper.clamp_double(eye.zCoord, b.minZ, b.maxZ));
            }
            default: throw new IllegalArgumentException("瞄准点要 eyes / center / nearest，收到的是 " + how);
        }
    }

    private static double[] anglesTo(Vec3 p) {
        Vec3 eye = eyes();
        double dx = p.xCoord - eye.xCoord, dy = p.yCoord - eye.yCoord, dz = p.zCoord - eye.zCoord;
        return new double[]{ Math.toDegrees(Math.atan2(dz, dx)) - 90.0, -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))) };
    }

    /** The rotation to start from: given (yaw pitch at index i, i+1) or the last one sent to the server. */
    private static Rotation from(Args a, int i) {
        if (a.has(i) && a.has(i + 1)) return new Rotation((float) a.num(i), (float) a.num(i + 1));
        return ClientManagers.rotationController.getPreviousRotation();
    }

    private static String owner(Args a, int i) { return "script:" + a.str(i, "script"); }

    private static final Map<String, String> OWNERS = new HashMap<>();

    private static synchronized Object ownerKey(String name) {
        // the same object each time: GaleRotation keys requests by owner identity
        return OWNERS.computeIfAbsent(name, n -> n);
    }

    // ---- an aim algorithm: from the current rotation towards a point on the entity
    private interface Aim { Rotation compute(EntityLivingBase e, float yaw, float pitch, double ty, double tp, Vec3 delta, Vec3 point); }

    private static Object aimWith(Args a, Aim aim) {
        gameThread(a.toString());
        EntityLivingBase e = living(a, 0);
        Vec3 p = point(e, a.str(1, "nearest"));
        Rotation f = from(a, 2);
        double[] t = anglesTo(p);
        Vec3 eye = eyes();
        Rotation r = aim.compute(e, f.yaw, f.pitch, t[0], t[1], new Vec3(p.xCoord - eye.xCoord, p.yCoord - eye.yCoord, p.zCoord - eye.zCoord), p);
        return rot(r);
    }

    private static Object engineObject(String name) {
        ScriptAim s = aim();
        switch (name) {
            case "bezier": return s.bezier;
            case "turbo": return s.turbo;
            case "dynamic": return s.dynamic;
            case "noise": return s.noise;
            default: throw new IllegalArgumentException("瞄准算法要 bezier / turbo / dynamic / noise，收到的是 " + name);
        }
    }

    private static List<String> publicFields(Object o) {
        List<String> out = new ArrayList<>();
        for (Field f : o.getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            Class<?> t = f.getType();
            if (!(t.isPrimitive() || t == String.class)) continue;
            try { out.add(f.getName() + "=" + f.get(o)); } catch (IllegalAccessException ignored) { }
        }
        Collections.sort(out);
        return out;
    }

    // ---- the script rotation engine's settings by name (groups hold their settings)
    private static List<Setting> leaves() {
        List<Setting> out = new ArrayList<>();
        Deque<Object> q = new ArrayDeque<>(aim().getSettings());
        while (!q.isEmpty()) {
            Object o = q.poll();
            if (o instanceof SettingGroup) { q.addAll(((SettingGroup) o).getChildren()); continue; }
            if (o instanceof Setting) out.add((Setting) o);
        }
        return out;
    }

    private static List<String> engineSettings() {
        List<String> out = new ArrayList<>();
        for (Object o : leaves()) {
            Setting s = (Setting) o;
            if (s instanceof StringValue) out.add(s.getName() + "=" + ((StringValue) s).getSelectedValue() + " " + Arrays.toString(((StringValue) s).getOptions()));
            else if (s instanceof BooleanValue) out.add(s.getName() + "=" + ((BooleanValue) s).getValue());
            else if (s instanceof DoubleValue) out.add(s.getName() + "=" + ((DoubleValue) s).getValue());
            else if (s instanceof RangeSetting) out.add(s.getName() + "=" + ((RangeSetting) s).getMinValue() + ".." + ((RangeSetting) s).getMaxValue());
        }
        return out;
    }

    private static boolean setEngineSetting(String name, Args a) {
        for (Object o : leaves()) {
            Setting s = (Setting) o;
            if (!s.getName().equalsIgnoreCase(name)) continue;
            if (s instanceof StringValue) { ((StringValue) s).setSelectedValue(a.str(1)); return true; }
            if (s instanceof BooleanValue) { ((BooleanValue) s).setValue(a.bool(1)); return true; }
            if (s instanceof DoubleValue) { ((DoubleValue) s).setValue(a.num(1)); return true; }
            if (s instanceof RangeSetting) { RangeSetting r = (RangeSetting) s; r.setMinValue(a.num(1)); r.setMaxValue(a.num(2, a.num(1))); return true; }
        }
        throw new IllegalArgumentException("转头引擎没有这个设置: " + name + "（rotation.engine.settings 看全部）");
    }

    private static Module engineModule(String name) {
        for (Module m : ClientManagers.moduleManager.getPortedModules()) {
            if (m.getGaleModule() != null && m.getGaleModule().getName().equalsIgnoreCase(name)) return m;
            if (m.getName2().equalsIgnoreCase(name)) return m;
        }
        throw new IllegalArgumentException("引擎里没有这个模块: " + name + "（engine.modules 看全部）");
    }

    static void install() {
        String R = "engine.rotation", A = "engine.aim", S = "engine.state", T = "engine.target", M = "engine.move", SL = "engine.slot", P = "engine.path";

        // ---------------------------------------------------------------- silent rotation (GaleRotation)
        Functions.add(R, "rotation.request", "<yaw> <pitch> [优先级=50] [占用名=script]",
            "静默转头：只改发给服务器的视角，镜头不动，带 GCD 修正。每 tick 都要调才会一直保持；数字越小越优先（KillAura 用 2）。"
                + "不同的占用名是不同的请求。", a -> {
                GaleRotation.request(ownerKey(owner(a, 3)), (float) a.num(0), (float) a.num(1), a.integer(2, 50));
                return null;
            });
        Functions.add(R, "rotation.release", "[占用名=script]", "不要这个静默转头了：按 RotationHandler 的 SmoothBackRotate 平滑转回镜头。", a -> {
            GaleRotation.release(ownerKey(owner(a, 0)));
            return null;
        });
        Functions.add(R, "rotation.winning", "[占用名=script]", "这个请求现在有没有生效（没有被更优先的模块盖过）。", a -> GaleRotation.isWinning(ownerKey(owner(a, 0))));
        Functions.add(R, "rotation.camera", "", "镜头（你自己看的）角度 double[]{yaw, pitch}。", a -> rot(GaleRotation.camera()));
        Functions.add(R, "rotation.server", "", "现在发给服务器的角度 double[]{yaw, pitch}。", a -> rot(GaleRotation.server()));
        Functions.add(R, "rotation.previous", "", "引擎上一次用的角度（转头引擎和瞄准算法默认从这里开始转）。", a -> rot(ClientManagers.rotationController.getPreviousRotation()));
        Functions.add(R, "rotation.lastTick", "", "上一个 tick 发给服务器的角度。", a -> rot(ClientManagers.rotationController.getLastTickRotation()));
        Functions.add(R, "rotation.owner", "", "现在是谁在控制静默转头（模块类名），没有是 null。", a -> {
            Class<?> c = ClientManagers.rotationController.getRotationOwnerClass();
            return c == null ? null : c.getSimpleName();
        });
        Functions.add(R, "rotation.returning", "", "是不是正在平滑转回镜头。", a -> ClientManagers.rotationController.isSmoothlyReturning());
        Functions.add(R, "rotation.toEntity", "<实体> [瞄准点=eyes|center|nearest]", "从你的眼睛看向实体那个点的角度 double[]{yaw, pitch}。", a -> {
            gameThread("rotation.toEntity");
            return anglesTo(point(a.entity(0), a.str(1, "eyes")));
        });
        Functions.add(R, "rotation.toPosition", "<x> <y> <z>", "从你的眼睛看向这个坐标的角度。", a -> rot(GaleRotation.toPosition(a.num(0), a.num(1), a.num(2))));
        Functions.add(R, "rotation.step", "<fromYaw> <fromPitch> <toYaw> <toPitch> <每 tick 最多转 yaw> <每 tick 最多转 pitch>",
            "像鼠标一样从一个角度转向另一个，限制每 tick 转多少，带 GCD 修正。", a -> rot(GaleRotation.step(
                new Rotation((float) a.num(0), (float) a.num(1)), new Rotation((float) a.num(2), (float) a.num(3)), (float) a.num(4), (float) a.num(5))));
        Functions.add(R, "rotation.gcd", "<yaw> <pitch> [参考yaw] [参考pitch]", "按你的鼠标灵敏度修正角度（GCD），参考角度默认是上一次的。", a -> {
            Rotation ref = from(a, 2);
            return rot(RotationUtil.applyGcdFix(new Rotation((float) a.num(0), (float) a.num(1)), ref));
        });
        Functions.add(R, "rotation.mouseDelta", "<fromYaw> <fromPitch> <toYaw> <toPitch>", "从一个角度转到另一个，鼠标要移动多少像素 int[]{dx, dy}。",
            a -> RotationUtil.computeMouseDeltas(new Rotation((float) a.num(0), (float) a.num(1)), new Rotation((float) a.num(2), (float) a.num(3))));
        Functions.add(R, "rotation.wrap", "<角度>", "角度换到 -180..180。", a -> (double) MathHelper.wrapAngleTo180_double(a.num(0)));
        Functions.add(R, "rotation.yawRange", "<实体>", "从你的眼睛看，实体碰撞箱占的 yaw 范围 double[]{最小, 最大}。", a -> {
            gameThread("rotation.yawRange");
            return BoxAngleBoundsUtil.getSortedYawRange(eyes(), a.entity(0).getEntityBoundingBox());
        });
        Functions.add(R, "rotation.pitchRange", "<实体>", "实体碰撞箱占的 pitch 范围 double[]{最小, 最大}。", a -> {
            gameThread("rotation.pitchRange");
            return BoxAngleBoundsUtil.getPitchRange(eyes(), a.entity(0).getEntityBoundingBox());
        });
        Functions.add(R, "rotation.unwrap", "<角度列表>", "把一串角度展开成连续的（去掉 180 / -180 的跳变）。", a -> {
            Object o = a.get(0);
            if (!(o instanceof Collection)) throw new IllegalArgumentException("要一个角度列表");
            ArrayList<Object> in = new ArrayList<>();
            for (Object x : (Collection<?>) o) in.add(x instanceof Number ? ((Number) x).doubleValue() : Double.parseDouble(String.valueOf(x)));
            return AngleUnwrapper.unwrapAngles(in, 0L);
        });

        // ---------------------------------------------------------------- Augustus's rotation engine and aim algorithms
        Functions.add(A, "rotation.engine", "<toYaw> <toPitch> [fromYaw] [fromPitch]",
            "Augustus 的转头引擎（KillAura、BowAimbot 用的）转一步，返回这一 tick 的角度。模式 Independent / Linear / Curve / Advanced、"
                + "速度、加速度、随机用 rotation.engine.set 设置。from 默认是上一次的角度。", a -> {
                Rotation f = from(a, 2);
                return rot(aim().engine.rotateTowards((float) a.num(0), (float) a.num(1), f.yaw, f.pitch));
            });
        Functions.add(A, "rotation.engine.set", "<设置名> <值> [最大值]",
            "改转头引擎的设置，例如 RotationEngineMode Linear、RotationEngineYawSpeed 15 25（范围给两个数）。", a -> setEngineSetting(a.str(0), a));
        Functions.add(A, "rotation.engine.settings", "", "转头引擎的全部设置和现在的值（List<String>）。", a -> engineSettings());
        Functions.add(A, "aim.bezier", "<实体> [瞄准点=nearest] [fromYaw] [fromPitch]",
            "KillAura 的 Noise2 瞄准（贝塞尔曲线，带反应时间、过冲、预测），转一步。参数用 aim.set bezier 调。", a -> aimWith(a,
                (e, y, p, ty, tp, d, pt) -> aim().bezier.computeRotation(e, mc.thePlayer, y, p, ty, tp, d, pt)));
        Functions.add(A, "aim.turbo", "<实体> [瞄准点=nearest] [fromYaw] [fromPitch]",
            "KillAura 的 Turbo 瞄准（预测目标和自己的移动），转一步。参数用 aim.set turbo 调。", a -> aimWith(a,
                (e, y, p, ty, tp, d, pt) -> aim().turbo.computeRotation(e, mc.thePlayer, y, p, ty, tp, d, pt)));
        Functions.add(A, "aim.dynamic", "<实体> [瞄准点=nearest] [fromYaw] [fromPitch]",
            "动态瞄准（Noise3 用的，带反应时间和超级修正），转一步。参数用 aim.set dynamic 调。", a -> aimWith(a,
                (e, y, p, ty, tp, d, pt) -> aim().dynamic.computeRotation(e, mc.thePlayer, y, p, ty, tp, d, pt)));
        Functions.add(A, "aim.noise", "<实体> [瞄准点=nearest] [fromYaw] [fromPitch]", "KillAura 的 Noise 瞄准（带噪声的平滑转头），转一步。", a -> aimWith(a,
            (e, y, p, ty, tp, d, pt) -> aim().noise.computeNoise1Rotation(e, mc.thePlayer, y, p, ty, tp, d)));
        Functions.add(A, "aim.noisyBox", "<实体> [fromYaw] [fromPitch]", "在碰撞箱里慢慢飘的瞄准点，转一步（每 tick 最多 60°）。", a -> {
            gameThread("aim.noisyBox");
            Entity e = a.entity(0);
            Rotation f = from(a, 1);
            Vec3 eye = eyes();
            double[] d = NoisyBoxAimTracker.computeRotationDelta(eye.xCoord, eye.yCoord, eye.zCoord, f.yaw, f.pitch, e.getEntityBoundingBox());
            return new double[]{ f.yaw + d[0], MathHelper.clamp_double(f.pitch + d[1], -90, 90) };
        });
        Functions.add(A, "aim.catmull", "<toYaw> <toPitch>", "Catmull-Rom 平滑：按最近几次的转头把这次的目标角度变得平滑（每 tick 调一次）。", a -> {
            ScriptAim s = aim();
            synchronized (s) {
                Rotation target = new Rotation((float) a.num(0), (float) a.num(1));
                s.catmullIn.add(target);
                Rotation r = s.catmull.smoothRotation(s.catmullOut.isEmpty() ? s.catmullIn : s.catmullOut, s.catmullIn, target);
                s.catmullOut.add(r);
                while (s.catmullIn.size() > 8) s.catmullIn.remove(0);
                while (s.catmullOut.size() > 8) s.catmullOut.remove(0);
                return rot(r);
            }
        });
        Functions.add(A, "aim.set", "<bezier|turbo|dynamic|noise> <参数名> <值>", "调瞄准算法的参数（aim.fields 看有哪些）。", a -> {
            Object o = engineObject(a.str(0));
            try {
                Field f = o.getClass().getField(a.str(1));
                Class<?> t = f.getType();
                if (t == double.class) f.setDouble(o, a.num(2));
                else if (t == float.class) f.setFloat(o, (float) a.num(2));
                else if (t == int.class) f.setInt(o, a.integer(2));
                else if (t == long.class) f.setLong(o, (long) a.num(2));
                else if (t == boolean.class) f.setBoolean(o, a.bool(2));
                else if (t == String.class) f.set(o, a.str(2));
                else throw new IllegalArgumentException("这个参数不能改: " + a.str(1));
                return f.get(o);
            } catch (NoSuchFieldException e) {
                throw new IllegalArgumentException(a.str(0) + " 没有参数 " + a.str(1) + "（aim.fields " + a.str(0) + " 看全部）");
            }
        });
        Functions.add(A, "aim.fields", "<bezier|turbo|dynamic|noise>", "瞄准算法的全部参数和现在的值（List<String>）。", a -> publicFields(engineObject(a.str(0))));
        Functions.add(A, "aim.reset", "<bezier|turbo|dynamic|noise|catmull>", "把瞄准算法恢复成新的（参数和状态都重置）。", a -> {
            ScriptAim s = aim();
            switch (a.str(0)) {
                case "bezier": s.bezier = new BezierRotationEngine(); break;
                case "turbo": s.turbo = new PredictiveAimSolver(); break;
                case "dynamic": s.dynamic = new DynamicAimController(); break;
                case "noise": s.noise = new RotationUtil(); break;
                case "catmull": synchronized (s) { s.catmullIn.clear(); s.catmullOut.clear(); } break;
                default: throw new IllegalArgumentException("要 bezier / turbo / dynamic / noise / catmull");
            }
            return null;
        });

        // ---------------------------------------------------------------- engine modules' state
        Functions.add(S, "aura.target", "", "KillAura 现在的目标（实体），没开或没目标是 null。", a -> ClientManagers.moduleManager.killAura.isToggled() ? ClientManagers.moduleManager.killAura.getTarget() : null);
        Functions.add(S, "aura.targets", "", "KillAura 按它的排序选出的全部目标（List<实体>）。", a -> ClientManagers.moduleManager.killAura.getSortedTargets());
        Functions.add(S, "aura.rotation", "", "KillAura 这一 tick 用的转头角度 double[]{yaw, pitch}（它的 RandomizeMode：Basic、Noise、Noise2、Noise3、Turbo……算出来的）。",
            a -> rot(ClientManagers.moduleManager.killAura.getEffectiveRotation()));
        Functions.add(S, "block.stats", "", "近战线索统计 double[]{本地举剑样本数, 可信近战线索数}，不是服务器减伤确认。", a -> new double[]{ BlockHitCounter.getBlocked(), BlockHitCounter.getTaken() });
        Functions.add(S, "block.estimateStats", "", "格挡推算 double[]{估计格挡, 估计未挡, 时间不明, 来源不明, 排除线索, 待处理}。", a -> new double[]{ BlockHitCounter.getEstimatedBlocked(), BlockHitCounter.getEstimatedTaken() - BlockHitCounter.getEstimatedBlocked(), BlockHitCounter.getUnknown(), BlockHitCounter.getSourceUnknown(), BlockHitCounter.getExcluded(), BlockHitCounter.getPending() });
        Functions.add(S, "block.resetStats", "", "格挡统计清零。", a -> { BlockHitCounter.reset(); return null; });
        Functions.add(S, "block.reblocks", "", "LagBlock 旧 Hold/Reactive 模式出刀后重新格挡了几次；Lag 模式按阶段工作。", a -> ClientManagers.moduleManager.smartBlock.getReblocks());
        Functions.add(S, "engine.status", "<模块名>", "引擎模块现在的状态文字（KillAura、SmartBlock、Telly、AutoBlock…… 的调试信息）。", a -> engineModule(a.str(0)).getDebugStatus());
        Functions.add(S, "engine.modules", "", "引擎里的全部模块（List<String>，名字和开关）。", a -> {
            List<String> out = new ArrayList<>();
            for (Module m : ClientManagers.moduleManager.getPortedModules()) out.add((m.getGaleModule() == null ? m.getName2() : m.getGaleModule().getName()) + "=" + (m.isToggled() ? "on" : "off"));
            return out;
        });
        Functions.add(S, "engine.active", "", "引擎有没有在接管（点击、视角、移动包、移动修正）。", a -> EngineSetup.isActive());

        // ---------------------------------------------------------------- targets and prediction
        Functions.add(T, "target.find", "[范围=6] [视角=360] [穿墙=false] [排序=distance|health|angle|hurttime]",
            "按 Augustus 的战斗目标过滤（队友、假人、好友、无敌的不要）找最好的目标，没有是 null。", a -> {
                gameThread("target.find");
                Optional<?> o = selector(a).findBest();
                return o.isPresent() ? o.get() : null;
            });
        Functions.add(T, "target.list", "[范围=6] [视角=360] [穿墙=false] [排序=distance|health|angle|hurttime]", "同上，全部目标按排序（List<实体>）。", a -> {
            gameThread("target.list");
            return selector(a).toList();
        });
        Functions.add(T, "predict.target", "<实体> <tick 数>", "Augustus 的移动模拟预测实体几 tick 后的位置（Vec3）。", a -> {
            gameThread("predict.target");
            EntityLivingBase e = living(a, 0);
            int n = Math.max(1, Math.min(40, a.integer(1)));
            int now = mc.thePlayer.ticksExisted;
            return TrajectoryPredictionUtil.getClampedPosition(TrajectoryPredictionUtil.predictTargetPositions(mc.thePlayer, e, now, now + n, true), n);
        });

        // ---------------------------------------------------------------- movement (MoveUtil)
        Functions.add(M, "move.speed", "", "现在的水平速度（格/tick）。", a -> Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ));
        Functions.add(M, "move.setSpeed", "<速度>", "按移动按键的方向设置水平速度（格/tick）。", a -> { gameThread("move.setSpeed"); MoveUtil.setSpeed(a.num(0)); return null; });
        Functions.add(M, "move.strafe", "[速度]", "把速度转到按键方向（不给速度就用现在的速度）。", a -> {
            gameThread("move.strafe");
            if (a.has(0)) MoveUtil.strafe((float) a.num(0)); else MoveUtil.strafe();
            return null;
        });
        Functions.add(M, "move.direction", "", "按键方向（弧度）。", a -> MoveUtil.getDirection());
        Functions.add(M, "move.yaw", "", "移动用的 yaw（静默转头时算了移动修正）。", a -> (double) MoveUtil.getMovementYaw());
        Functions.add(M, "move.moving", "", "有没有按移动键。", a -> MoveUtil.isMoving());
        Functions.add(M, "move.baseSpeed", "", "原版走路的基础速度（算上速度药水）。", a -> MoveUtil.getBaseMoveSpeed());
        Functions.add(M, "move.jumpMotion", "", "跳起的初速度（算上跳跃提升）。", a -> MoveUtil.getJumpMotion());

        // ---------------------------------------------------------------- silent slot switching
        Functions.add(SL, "slot.silent", "<槽位0-8> [优先级=3] [静默=true]",
            "切到快捷栏这一格：静默时只告诉服务器，你手上不变。每 tick 都要调；引擎要在运行（开着一个引擎模块，或正在用 rotation.request）。", a -> {
                gameThread("slot.silent");
                int slot = a.integer(0);
                if (slot < 0 || slot > 8) throw new IllegalArgumentException("槽位要 0-8");
                SilentSlotManager.requestSlot(aim(), a.integer(1, 3), slot, a.bool(2, true));
                return null;
            });
        Functions.add(SL, "slot.server", "", "服务器以为你拿的是哪一格（0-8）。", a -> SilentSlotManager.getServerSlot());
        Functions.add(SL, "slot.owner", "", "现在是哪个模块在静默切槽，没有是 null。", a -> {
            Module m = SilentSlotManager.getSlotOwner();
            return m == null ? null : m.getName2();
        });

        // ---------------------------------------------------------------- A* pathfinding
        Functions.add(P, "path.find", "<x> <y> <z> [最多算几毫秒=150] [平滑=true] [水上走=false] [游泳=true] [飞=false]",
            "Augustus 的 A* 寻路，从你脚下到那个方块，返回一路的点（List<Vec3>，从近到远），找不到是空列表。", a -> {
                gameThread("path.find");
                PathBlockPos start = new PathBlockPos(MathHelper.floor_double(mc.thePlayer.posX), MathHelper.floor_double(mc.thePlayer.posY), MathHelper.floor_double(mc.thePlayer.posZ));
                PathBlockPos goal = new PathBlockPos(MathHelper.floor_double(a.num(0)), MathHelper.floor_double(a.num(1)), MathHelper.floor_double(a.num(2)));
                TimedAStarPathFinder finder = new TimedAStarPathFinder(start, goal, a.bool(5, false), a.bool(6, true), a.bool(7, false));
                finder.smoothPath = a.bool(4, true);
                List<?> raw = finder.computePathWithTimeout(Math.max(5L, Math.min(2000L, (long) a.num(3, 150))));
                List<Vec3> out = new ArrayList<>();
                if (raw != null) for (Object o : raw) {
                    if (o instanceof Vec3) out.add((Vec3) o);
                    else if (o instanceof PathNode) { PathBlockPos p = ((PathNode) o).getPos(); out.add(new Vec3(p.x + 0.5, p.y, p.z + 0.5)); }
                    else if (o instanceof PathBlockPos) { PathBlockPos p = (PathBlockPos) o; out.add(new Vec3(p.x + 0.5, p.y, p.z + 0.5)); }
                }
                // nodes come from the goal back to the start
                if (!out.isEmpty() && out.get(0).squareDistanceTo(mc.thePlayer.getPositionVector()) > out.get(out.size() - 1).squareDistanceTo(mc.thePlayer.getPositionVector())) Collections.reverse(out);
                return out;
            });
    }

    private static EntityTargetSelector selector(Args a) {
        double range = a.num(0, 6), fov = a.num(1, 360);
        String sort = a.str(3, "distance");
        EntityTargetSelector s = EntityTargetSelector.of(mc.theWorld.loadedEntityList).withTargetFilter(TargetFilterPresets.createCombatFilter())
            .maxDistance(range).throughWalls(a.bool(2, false));
        if (fov < 360) s = s.withinFov(fov, fov);
        switch (sort) {
            case "distance": return s.sortBy(e -> mc.thePlayer.getDistanceToEntity((Entity) e));
            case "health": return s.sortBy(e -> e instanceof EntityLivingBase ? ((EntityLivingBase) e).getHealth() : 0);
            case "angle": return s.sortBy(e -> Math.abs(MathHelper.wrapAngleTo180_double(anglesTo(point((Entity) e, "eyes"))[0] - mc.thePlayer.rotationYaw)));
            case "hurttime": return s.sortBy(e -> e instanceof EntityLivingBase ? ((EntityLivingBase) e).hurtTime : 0);
            default: throw new IllegalArgumentException("排序要 distance / health / angle / hurttime");
        }
    }
}
