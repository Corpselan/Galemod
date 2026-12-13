package gale.easy.boot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Script hooks into any method of the game ("mixins" for scripts). Scripts list the methods they want; the list is
 * kept in {@code galemod/easy-scripts/.boot-hooks.json} and read as the game boots, before Minecraft's classes load,
 * so {@link HookTransformer} can put a call to {@link #enter} (method start) or {@link #exit} (every return) into each
 * one. A hook added while the game runs is written to the list and works from the next start.
 *
 * <p>The injected code first reads {@link #ACTIVE}: while no script listens to a hook it costs one array read.</p>
 */
public final class ScriptHooks {
    public static final int MAX = 512;
    /** Read by the injected code: whether any script listens to this hook. */
    public static final boolean[] ACTIVE = new boolean[MAX];
    private static final List<Spec> SPECS = new ArrayList<>();
    private static final boolean[] APPLIED = new boolean[MAX];
    @SuppressWarnings("unchecked")
    private static final List<Handler>[] HANDLERS = new List[MAX];
    private static final ThreadLocal<Object> RESULT = new ThreadLocal<>();
    private static volatile boolean booted;
    /** Classes already loaded when the hooks were installed (their hooks cannot apply until the next start). */
    static final Set<String> TOO_LATE = Collections.synchronizedSet(new HashSet<>());

    /** One hooked method. at: "head" (before it runs: can cancel, change arguments) or "return" (can change the result). */
    public static final class Spec {
        public String cls, method, desc = "", at = "head";

        public Spec() { }

        public Spec(String cls, String method, String desc, String at) {
            this.cls = cls;
            this.method = method;
            this.desc = desc == null ? "" : desc;
            this.at = at;
        }

        public String key() { return cls + "#" + method + (desc == null || desc.isEmpty() ? "" : desc) + "@" + at; }
    }

    public interface Handler {
        void handle(HookEvent event);
    }

    private ScriptHooks() { }

    public static File file() {
        File home;
        try {
            home = net.minecraft.launchwrapper.Launch.minecraftHome;
        } catch (Throwable t) {
            home = null;
        }
        if (home == null) home = new File(".");
        return new File(new File(new File(home, "galemod"), "easy-scripts"), ".boot-hooks.json");
    }

    /** As the game boots: the hooks to put into the game's classes. */
    static synchronized void boot() {
        if (booted) return;
        booted = true;
        File f = file();
        if (!f.isFile()) return;
        try (Reader r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
            List<Spec> list = new Gson().fromJson(r, new TypeToken<List<Spec>>() { }.getType());
            if (list == null) return;
            for (Spec s : list) {
                if (s == null || s.cls == null || s.method == null || SPECS.size() >= MAX) continue;
                if (s.desc == null) s.desc = "";
                if (!"return".equals(s.at)) s.at = "head";
                add(s);
            }
        } catch (Exception e) {
            System.err.println("[Gale] script hooks could not be read: " + e);
        }
    }

    private static int add(Spec s) {
        SPECS.add(s);
        int id = SPECS.size() - 1;
        HANDLERS[id] = new CopyOnWriteArrayList<>();
        return id;
    }

    /** The boot list's hooks into one class (by its runtime name). */
    static synchronized List<Integer> forClass(String className) {
        List<Integer> out = null;
        for (int i = 0; i < SPECS.size(); i++) {
            if (SPECS.get(i).cls.equals(className)) {
                if (out == null) out = new ArrayList<>();
                out.add(i);
            }
        }
        return out == null ? Collections.emptyList() : out;
    }

    static synchronized Spec spec(int id) { return SPECS.get(id); }

    static void applied(int id) { APPLIED[id] = true; }

    // ------------------------------------------------------------------ scripts

    /** The id of a hook in this start's list, or -1 (then it is written to the list for the next start). */
    public static synchronized int request(Spec s) {
        String key = s.key();
        for (int i = 0; i < SPECS.size(); i++) if (SPECS.get(i).key().equals(key)) return i;
        List<Spec> saved = new ArrayList<>();
        File f = file();
        try {
            if (f.isFile()) {
                try (Reader r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
                    List<Spec> list = new Gson().fromJson(r, new TypeToken<List<Spec>>() { }.getType());
                    if (list != null) saved.addAll(list);
                }
            }
            for (Spec old : saved) if (old != null && old.key().equals(key)) return -1;
            if (saved.size() >= MAX) throw new IllegalStateException("钩子数量超过 " + MAX);
            saved.add(s);
            Files.createDirectories(f.getParentFile().toPath());
            try (Writer w = Files.newBufferedWriter(f.toPath(), StandardCharsets.UTF_8)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(saved, w);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("钩子列表写不进去: " + e, e);
        }
        return -1;
    }

    /** "applied", "waiting" (its class has not loaded yet), "restart" (not in this start's list) or "too late". */
    public static synchronized String status(String key) {
        for (int i = 0; i < SPECS.size(); i++) {
            Spec s = SPECS.get(i);
            if (!s.key().equals(key)) continue;
            if (APPLIED[i]) return "applied";
            return TOO_LATE.contains(s.cls) ? "too late" : "waiting";
        }
        return "restart";
    }

    public static synchronized List<String> keys() {
        List<String> out = new ArrayList<>();
        for (Spec s : SPECS) out.add(s.key());
        return out;
    }

    public static synchronized void subscribe(int id, Handler h) {
        if (id < 0 || id >= SPECS.size() || HANDLERS[id].contains(h)) return;
        HANDLERS[id].add(h);
        ACTIVE[id] = true;
    }

    public static synchronized void unsubscribe(int id, Handler h) {
        if (id < 0 || id >= SPECS.size()) return;
        HANDLERS[id].remove(h);
        ACTIVE[id] = !HANDLERS[id].isEmpty();
    }

    // ------------------------------------------------------------------ called by the injected code

    /** Method start: true cancels the method (it returns {@link #result()}). The arguments array is read back. */
    public static boolean enter(int id, String desc, Object self, Object[] args) {
        HookEvent e = new HookEvent(id, desc, "head", self, args, null);
        dispatch(id, e);
        if (!e.cancelled) return false;
        RESULT.set(e.returnValue);
        return true;
    }

    public static Object result() {
        Object v = RESULT.get();
        RESULT.remove();
        return v;
    }

    /** Before each return: the value it returns (boxed; null for void), the one to return instead. */
    public static Object exit(int id, String desc, Object self, Object[] args, Object value) {
        HookEvent e = new HookEvent(id, desc, "return", self, args, value);
        dispatch(id, e);
        return e.returnValue;
    }

    private static void dispatch(int id, HookEvent e) {
        for (Handler h : HANDLERS[id]) {
            try {
                h.handle(e);
            } catch (Throwable t) {
                System.err.println("[Gale] script hook " + e.hook + " failed: " + t);
            }
        }
    }

    // unboxing for the injected code: whatever a script gave (numbers as Double, text...) as the method's type
    public static int toInt(Object o) { return o instanceof Number ? ((Number) o).intValue() : o instanceof Boolean ? ((Boolean) o ? 1 : 0) : o instanceof Character ? (Character) o : 0; }
    public static long toLong(Object o) { return o instanceof Number ? ((Number) o).longValue() : toInt(o); }
    public static float toFloat(Object o) { return o instanceof Number ? ((Number) o).floatValue() : toInt(o); }
    public static double toDouble(Object o) { return o instanceof Number ? ((Number) o).doubleValue() : toInt(o); }
    public static short toShort(Object o) { return (short) toInt(o); }
    public static byte toByte(Object o) { return (byte) toInt(o); }
    public static char toChar(Object o) { return o instanceof Character ? (Character) o : o instanceof String && !((String) o).isEmpty() ? ((String) o).charAt(0) : (char) toInt(o); }
    public static boolean toBoolean(Object o) { return o instanceof Boolean ? (Boolean) o : o instanceof Number ? ((Number) o).doubleValue() != 0 : o != null && !"".equals(o) && !"false".equals(o); }
}
