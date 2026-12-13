package gale.easy;

import gale.engine.EngineSetup;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Scripts on Augustus's engine events (its click, movement input, motion, packet... pipeline). The engine bus hands
 * each event here after its own modules ({@code DietrichEvents2.post}), so a script has the last word on it; only ids
 * a script subscribed to are passed on. While scripts listen, the engine keeps its events (and, for the control ones,
 * its pipeline) running as it does for its own modules.
 */
public final class EngineTap {
    public static final int SIZE = 64;
    /** Read on every engine post: whether any script listens to this id. */
    public static final boolean[] WANTED = new boolean[SIZE];
    private static final String[] NAMES = new String[SIZE];
    private static final Map<String, Integer> IDS = new LinkedHashMap<>();
    private static final Map<String, String> LABELS = new LinkedHashMap<>();
    /** Ids that only need the engine to listen; the others need its control pipeline (clicks, input, movement). */
    private static final Set<Integer> PASSIVE = new HashSet<>();
    @SuppressWarnings("unchecked")
    private static final List<Consumer<Object>>[] SUBS = new List[SIZE];
    private static boolean holdingListen, holdingAct;

    static {
        add(7, "augClick", "Aug 点击（左右键、连点）", false);
        add(53, "augLeftClick", "Aug 左键点击", false);
        add(21, "augMoveInput", "Aug 移动输入", false);
        add(18, "augMotion", "Aug 发送移动包前", false);
        add(28, "augMove", "Aug 移动 / 跳跃", false);
        add(20, "augMoveEntity", "Aug 实体位移", false);
        add(43, "augUpdate", "Aug 玩家更新", false);
        add(34, "augSilentSlot", "Aug 静默切换物品栏", false);
        add(19, "augMouseMove", "Aug 鼠标移动", false);
        add(29, "augRayCast", "Aug 准星射线", false);
        add(24, "augOrientCamera", "Aug 摄像机朝向", false);
        add(36, "augSprint", "Aug 疾跑", false);
        add(23, "augSlowDown", "Aug 减速（用物品）", false);
        add(33, "augSafeWalk", "Aug 边缘防掉", false);
        add(37, "augStep", "Aug 上台阶", false);
        add(39, "augSwing", "Aug 挥手", false);
        add(1, "augAttackEntity", "Aug 攻击实体", false);
        add(2, "augAttackSlowdown", "Aug 攻击减速", false);
        add(0, "augAIMoveSpeed", "Aug 移动速度", false);
        add(3, "augBlockBoundingBox", "Aug 方块碰撞箱", false);
        add(40, "augTick", "Aug 游戏刻（各阶段）", true);
        add(32, "augRender", "Aug 绘制（各阶段）", true);
        add(26, "augPacket", "Aug 数据包（收发）", true);
        add(25, "augPacketDelay", "Aug 数据包延迟", true);
        add(17, "augLoadWorld", "Aug 加载世界", true);
        add(6, "augClickGui", "Aug 打开点击界面", true);
        add(8, "augDownloadTerrain", "Aug 下载地形", true);
        add(11, "augGuiScale", "Aug 界面缩放", true);
        add(47, "augWindowResize", "Aug 窗口大小", true);
    }

    private EngineTap() { }

    private static void add(int id, String name, String label, boolean passive) {
        NAMES[id] = name;
        IDS.put(name, id);
        LABELS.put(name, label);
        if (passive) PASSIVE.add(id);
        SUBS[id] = new CopyOnWriteArrayList<>();
    }

    public static Integer id(String name) { return IDS.get(name); }

    public static String name(int id) { return id >= 0 && id < SIZE ? NAMES[id] : null; }

    public static Map<String, String> labels() { return Collections.unmodifiableMap(LABELS); }

    /** From the engine bus, after its listeners. */
    public static void post(int id, Object event) {
        List<Consumer<Object>> l = SUBS[id];
        if (l == null) return;
        for (Consumer<Object> c : l) {
            try {
                c.accept(event);
            } catch (Throwable t) {
                gale.Gale.LOG.warn("Script engine hook failed on " + NAMES[id], t);
            }
        }
    }

    public static synchronized void subscribe(int id, Consumer<Object> c) {
        if (SUBS[id] == null || SUBS[id].contains(c)) return;
        SUBS[id].add(c);
        refresh();
    }

    public static synchronized void unsubscribe(int id, Consumer<Object> c) {
        if (SUBS[id] == null) return;
        SUBS[id].remove(c);
        refresh();
    }

    private static void refresh() {
        boolean listen = false, act = false;
        for (int i = 0; i < SIZE; i++) {
            boolean w = SUBS[i] != null && !SUBS[i].isEmpty();
            WANTED[i] = w;
            if (w) {
                listen = true;
                if (!PASSIVE.contains(i)) act = true;
            }
        }
        if (listen != holdingListen || act != holdingAct) {
            holdingListen = listen;
            holdingAct = act;
            EngineSetup.holdForScripts(listen, act);
        }
    }
}
