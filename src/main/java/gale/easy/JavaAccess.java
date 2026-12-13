package gale.easy;

import gale.script.B4Link;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/**
 * Scripts reaching any game or Java object: fields, getters/setters, methods, constructors and static members, by the
 * readable (MCP) names of the dev environment. In the released jar Minecraft's fields and methods carry SRG names
 * (field_70165_t, func_71410_x); the bundled table maps them back, so "posX" or "getHealth" work in both.
 */
public final class JavaAccess {
    private static volatile Map<String, String> names;
    private static final Map<Class<?>, Map<String, Field>> FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, List<Method>>> METHODS = new ConcurrentHashMap<>();
    private static final Map<String, Class<?>> CLASSES = new ConcurrentHashMap<>();
    private static final String[] PACKAGES = {
        "net.minecraft.client.", "net.minecraft.client.entity.", "net.minecraft.client.multiplayer.", "net.minecraft.client.gui.",
        "net.minecraft.client.gui.inventory.", "net.minecraft.client.renderer.", "net.minecraft.client.renderer.entity.", "net.minecraft.client.settings.",
        "net.minecraft.client.network.", "net.minecraft.entity.", "net.minecraft.entity.player.", "net.minecraft.entity.item.",
        "net.minecraft.entity.projectile.", "net.minecraft.entity.monster.", "net.minecraft.entity.passive.", "net.minecraft.entity.boss.",
        "net.minecraft.item.", "net.minecraft.util.", "net.minecraft.world.", "net.minecraft.block.", "net.minecraft.block.state.",
        "net.minecraft.init.", "net.minecraft.network.", "net.minecraft.network.play.client.", "net.minecraft.network.play.server.",
        "net.minecraft.inventory.", "net.minecraft.potion.", "net.minecraft.enchantment.", "net.minecraft.nbt.", "net.minecraft.scoreboard.",
        "net.minecraft.tileentity.", "net.minecraft.world.chunk.", "java.lang.", "java.util.", "org.lwjgl.input.", "org.lwjgl.opengl.",
    };

    private JavaAccess() { }

    /** The readable name of a runtime member name ("field_70165_t" → "posX"); other names as they are. */
    public static String mcp(String runtime) {
        if (!runtime.startsWith("field_") && !runtime.startsWith("func_")) return runtime;
        String n = table().get(runtime);
        return n == null ? runtime : n;
    }

    private static Map<String, String> table() {
        Map<String, String> m = names;
        if (m != null) return m;
        synchronized (JavaAccess.class) {
            if (names != null) return names;
            Map<String, String> out = new HashMap<>(20000);
            try (InputStream in = JavaAccess.class.getResourceAsStream("/assets/galemod/script/srg_names.txt.gz")) {
                if (in != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8));
                    for (String line; (line = r.readLine()) != null; ) {
                        int tab = line.indexOf('\t');
                        if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1));
                    }
                }
            } catch (Exception e) {
                gale.Gale.LOG.warn("Script name table could not be read", e);
            }
            return names = out;
        }
    }

    // ------------------------------------------------------------------ classes

    /** A class by full name ("net.minecraft.client.Minecraft"), short name ("Minecraft", "C03PacketPlayer.C06PacketPlayerPosLook") or a Class. */
    public static Class<?> type(Object name) {
        Object u = unwrap(name);
        if (u instanceof Class) return (Class<?>) u;
        String n = GaleScript.text(u).trim();
        if (n.isEmpty()) throw new IllegalArgumentException("类名是空的");
        Class<?> c = CLASSES.get(n);
        if (c != null) return c;
        c = find(n);
        if (c == null && n.indexOf('.') > 0 && Character.isUpperCase(n.charAt(0))) c = find(n.replace('.', '$'));
        if (c == null) c = packet(n);
        if (c == null) throw new IllegalArgumentException("找不到类: " + n);
        CLASSES.put(n, c);
        return c;
    }

    private static Class<?> find(String n) {
        if (n.indexOf('.') > 0 && !Character.isUpperCase(n.charAt(0))) return load(n);
        for (String p : PACKAGES) {
            Class<?> c = load(p + n);
            if (c != null) return c;
        }
        return null;
    }

    /** Packets nested in another (C03PacketPlayer's C04..C06, S14PacketEntity's S15..S17) by their own short name. */
    private static Class<?> packet(String n) {
        String[][] outer = {{"net.minecraft.network.play.client.", "C03PacketPlayer"}, {"net.minecraft.network.play.server.", "S14PacketEntity"}};
        for (String[] o : outer) {
            Class<?> c = load(o[0] + o[1] + "$" + n);
            if (c != null) return c;
        }
        return null;
    }

    private static Class<?> load(String n) {
        try {
            return Class.forName(n, false, JavaAccess.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ members

    private static Field field(Class<?> c, String name) {
        return FIELDS.computeIfAbsent(c, k -> {
            Map<String, Field> m = new HashMap<>();
            for (Class<?> k2 = k; k2 != null; k2 = k2.getSuperclass()) {
                for (Field f : k2.getDeclaredFields()) {
                    if (f.isSynthetic()) continue;
                    try { f.setAccessible(true); } catch (RuntimeException e) { continue; }
                    m.putIfAbsent(mcp(f.getName()), f);
                    m.putIfAbsent(f.getName(), f);
                }
            }
            return m;
        }).get(name);
    }

    private static List<Method> methods(Class<?> c, String name) {
        List<Method> l = METHODS.computeIfAbsent(c, k -> {
            Map<String, List<Method>> m = new HashMap<>();
            Set<String> seen = new HashSet<>();
            Deque<Class<?>> q = new ArrayDeque<>();
            q.add(k);
            Set<Class<?>> visited = new HashSet<>();
            while (!q.isEmpty()) {
                Class<?> k2 = q.poll();
                if (k2 == null || !visited.add(k2)) continue;
                for (Method method : k2.getDeclaredMethods()) {
                    if (method.isSynthetic() || method.isBridge()) continue;
                    String sig = mcp(method.getName()) + Arrays.toString(method.getParameterTypes());
                    if (!seen.add(sig)) continue; // an override seen in the subclass first
                    try { method.setAccessible(true); } catch (RuntimeException e) { continue; }
                    m.computeIfAbsent(mcp(method.getName()), x -> new ArrayList<>()).add(method);
                    if (!method.getName().equals(mcp(method.getName()))) m.computeIfAbsent(method.getName(), x -> new ArrayList<>()).add(method);
                }
                if (k2.getSuperclass() != null) q.add(k2.getSuperclass());
                q.addAll(Arrays.asList(k2.getInterfaces()));
            }
            return m;
        }).get(name);
        return l == null ? Collections.emptyList() : l;
    }

    // ------------------------------------------------------------------ script operations

    /** A field or property: obj.name, obj.getName(), obj.isName(), obj.name(); a Class (or class name with static) for static ones. */
    public static Object get(Object target, String name) {
        Object t = unwrap(target);
        if (t == null || "".equals(t)) throw new IllegalArgumentException("读 " + name + " 的对象是空的");
        boolean statics = t instanceof Class;
        Class<?> c = statics ? (Class<?>) t : t.getClass();
        if (t.getClass().isArray() && name.equals("length")) return (double) Array.getLength(t);
        try {
            Field f = field(c, name);
            if (f != null && (!statics || Modifier.isStatic(f.getModifiers()))) return out(f.get(Modifier.isStatic(f.getModifiers()) ? null : t));
            String cap = name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
            for (String g : new String[]{"get" + cap, "is" + cap, name}) {
                for (Method m : methods(c, g)) {
                    if (m.getParameterCount() != 0 || statics && !Modifier.isStatic(m.getModifiers())) continue;
                    return out(m.invoke(Modifier.isStatic(m.getModifiers()) ? null : t));
                }
            }
            if (statics && f == null) {
                // a field of the Class object itself is not what a script means; nested class by name
                for (Class<?> inner : c.getDeclaredClasses()) if (inner.getSimpleName().equals(name)) return inner;
            }
        } catch (InvocationTargetException e) {
            throw rethrow(name, e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(name + " 不能访问", e);
        }
        throw new IllegalArgumentException(c.getSimpleName() + " 没有字段或属性 " + name);
    }

    /** Sets a field (also private or final instance fields), or calls setName(value). */
    public static void set(Object target, String name, Object value) {
        Object t = unwrap(target);
        if (t == null || "".equals(t)) throw new IllegalArgumentException("改 " + name + " 的对象是空的");
        boolean statics = t instanceof Class;
        Class<?> c = statics ? (Class<?>) t : t.getClass();
        try {
            Field f = field(c, name);
            if (f != null && (!statics || Modifier.isStatic(f.getModifiers()))) {
                if (Modifier.isStatic(f.getModifiers()) && Modifier.isFinal(f.getModifiers())) throw new IllegalArgumentException("静态常量不能改: " + name);
                f.set(Modifier.isStatic(f.getModifiers()) ? null : t, arg(value, f.getType()));
                return;
            }
            String cap = name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
            Object[] one = {value};
            for (Method m : methods(c, "set" + cap)) {
                if (m.getParameterCount() != 1 || statics && !Modifier.isStatic(m.getModifiers())) continue;
                Object[] a = convert(m.getParameterTypes(), one);
                if (a == null) continue;
                m.invoke(Modifier.isStatic(m.getModifiers()) ? null : t, a);
                return;
            }
        } catch (InvocationTargetException e) {
            throw rethrow(name, e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(name + " 不能修改", e);
        }
        throw new IllegalArgumentException(c.getSimpleName() + " 没有可改的字段 " + name);
    }

    /** Calls a method by name; overloads are picked by the number of arguments and which ones they fit best. */
    public static Object call(Object target, String name, Object[] args) {
        Object t = unwrap(target);
        if (t == null || "".equals(t)) throw new IllegalArgumentException("调用 " + name + " 的对象是空的");
        boolean statics = t instanceof Class;
        Class<?> c = statics ? (Class<?>) t : t.getClass();
        List<Method> candidates = methods(c, name);
        if (statics && candidates.isEmpty()) candidates = methods(Class.class, name); // someClass.getName()
        for (Object[] use : trimmed(args)) {
            Method best = null;
            Object[] bestArgs = null;
            int bestScore = -1;
            for (Method m : candidates) {
                if (m.getParameterCount() != use.length) continue;
                boolean st = Modifier.isStatic(m.getModifiers());
                if (statics && !st && m.getDeclaringClass() != Class.class) continue;
                Object[] a = convert(m.getParameterTypes(), use);
                if (a == null) continue;
                int score = score(m.getParameterTypes(), use);
                if (score > bestScore) { best = m; bestArgs = a; bestScore = score; }
            }
            if (best != null) {
                try {
                    return out(best.invoke(Modifier.isStatic(best.getModifiers()) ? null : t, bestArgs));
                } catch (InvocationTargetException e) {
                    throw rethrow(name, e);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(name + " 不能调用", e);
                }
            }
        }
        throw new IllegalArgumentException(c.getSimpleName() + " 没有方法 " + name + "（" + args.length + " 个参数）");
    }

    /** new Type(args...). */
    public static Object construct(Object type, Object[] args) {
        Class<?> c = type(type);
        for (Object[] use : trimmed(args)) {
            Constructor<?> best = null;
            Object[] bestArgs = null;
            int bestScore = -1;
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                if (k.getParameterCount() != use.length) continue;
                Object[] a = convert(k.getParameterTypes(), use);
                if (a == null) continue;
                int score = score(k.getParameterTypes(), use);
                if (score > bestScore) { best = k; bestArgs = a; bestScore = score; }
            }
            if (best != null) {
                try {
                    best.setAccessible(true);
                    return best.newInstance(bestArgs);
                } catch (InvocationTargetException e) {
                    throw rethrow("new " + c.getSimpleName(), e);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new IllegalStateException("不能新建 " + c.getSimpleName() + ": " + e, e);
                }
            }
        }
        throw new IllegalArgumentException(c.getSimpleName() + " 没有 " + args.length + " 个参数的构造方法");
    }

    /** The readable names of an object's fields (or a class's static ones). */
    public static List<Object> fields(Object target) {
        Object t = unwrap(target);
        if (t == null || "".equals(t)) return new ArrayList<>();
        boolean statics = t instanceof Class;
        Class<?> c = statics ? (Class<?>) t : t.getClass();
        Set<Object> out = new TreeSet<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
            for (Field f : k.getDeclaredFields()) if (!f.isSynthetic() && (!statics || Modifier.isStatic(f.getModifiers()))) out.add(mcp(f.getName()));
        return new ArrayList<>(out);
    }

    /** "name(type, type)" for each method of an object (or class). */
    public static List<Object> methodList(Object target) {
        Object t = unwrap(target);
        if (t == null || "".equals(t)) return new ArrayList<>();
        Class<?> c = t instanceof Class ? (Class<?>) t : t.getClass();
        Set<Object> out = new TreeSet<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
            for (Method m : k.getDeclaredMethods()) {
                if (m.isSynthetic()) continue;
                StringBuilder b = new StringBuilder(mcp(m.getName())).append('(');
                Class<?>[] ps = m.getParameterTypes();
                for (int i = 0; i < ps.length; i++) b.append(i == 0 ? "" : ", ").append(ps[i].getSimpleName());
                out.add(b.append(')').toString());
            }
        return new ArrayList<>(out);
    }

    public static boolean isInstance(Object value, Object type) {
        Object v = unwrap(value);
        return v != null && !"".equals(v) && type(type).isInstance(v);
    }

    // ------------------------------------------------------------------ values

    /** B4's wrapped objects (Entity, Vec3, packets…) as the game objects inside them. */
    public static Object unwrap(Object v) {
        if (v == null) return null;
        try {
            Object u = B4Link.unwrap(v);
            return u == null ? v : u;
        } catch (RuntimeException e) {
            return v;
        }
    }

    /** A value for a parameter of type t, or a failure marker. */
    private static final Object NO = new Object();

    static Object arg(Object v, Class<?> t) {
        Object c = tryArg(v, t);
        if (c == NO) throw new IllegalArgumentException("要 " + t.getSimpleName() + "，收到的是 " + (v == null ? "空" : v.getClass().getSimpleName()));
        return c;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object tryArg(Object v, Class<?> t) {
        if (t == Object.class) return v;
        if (v != null && !t.isPrimitive() && t.isInstance(v)) return v;
        Object u = unwrap(v);
        if (u != null && !t.isPrimitive() && t.isInstance(u)) return u;
        if (t.isEnum()) {
            String s = GaleScript.text(u);
            for (Object e : t.getEnumConstants()) if (((Enum) e).name().equalsIgnoreCase(s)) return e;
            return NO;
        }
        if (t.isPrimitive() || Number.class.isAssignableFrom(t) || t == Boolean.class || t == String.class || t == Character.class) {
            if (t != String.class && !(t == boolean.class || t == Boolean.class) && !(u instanceof Number || u instanceof Boolean || u instanceof String || u instanceof Character)) return NO;
            Object c = EasyApi.coerce(u, t);
            return c == null && t.isPrimitive() ? NO : c;
        }
        if (u == null || "".equals(u)) return null;
        if (t.isArray() && u instanceof List) {
            List<?> l = (List<?>) u;
            Object arr = Array.newInstance(t.getComponentType(), l.size());
            for (int i = 0; i < l.size(); i++) {
                Object e = tryArg(l.get(i), t.getComponentType());
                if (e == NO) return NO;
                Array.set(arr, i, e);
            }
            return arr;
        }
        if (Collection.class.isAssignableFrom(t) && u instanceof Collection) return u;
        return NO;
    }

    private static Object[] convert(Class<?>[] types, Object[] args) {
        Object[] out = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            Object c = tryArg(args[i], types[i]);
            if (c == NO) return null;
            out[i] = c;
        }
        return out;
    }

    /** How well arguments fit: exact object types first, then matching kinds of number / text. */
    private static int score(Class<?>[] types, Object[] args) {
        int s = 0;
        for (int i = 0; i < types.length; i++) {
            Object u = unwrap(args[i]);
            Class<?> t = types[i];
            if (u == null) continue;
            if (!t.isPrimitive() && t != Object.class && t.isInstance(u)) s += 4;
            else if ((t == double.class || t == Double.class) && u instanceof Double) s += 3;
            else if ((t == String.class) && u instanceof String) s += 3;
            else if ((t == boolean.class || t == Boolean.class) && u instanceof Boolean) s += 3;
            else if (t.isPrimitive() && u instanceof Number) s += 2;
            else if (t == Object.class) s += 1;
        }
        return s;
    }

    /** The arguments as given, then without empty trailing ones (blank fields of the block). */
    private static List<Object[]> trimmed(Object[] args) {
        List<Object[]> out = new ArrayList<>();
        out.add(args);
        int n = args.length;
        while (n > 0 && (args[n - 1] == null || "".equals(args[n - 1]))) {
            n--;
            out.add(Arrays.copyOf(args, n));
        }
        return out;
    }

    /** What a script gets back: nothing as "", chars as text; numbers, objects and arrays as they are. */
    static Object out(Object v) {
        if (v == null) return "";
        if (v instanceof Character) return String.valueOf(v);
        return v;
    }

    private static RuntimeException rethrow(String name, InvocationTargetException e) {
        Throwable c = e.getCause() == null ? e : e.getCause();
        return new IllegalStateException(name + " 出错: " + c, c);
    }
}
