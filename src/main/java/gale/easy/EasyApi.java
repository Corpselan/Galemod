package gale.easy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gale.Gale;
import gale.b4script.ScriptDefaults;
import gale.module.Module;
import gale.module.setting.Setting;
import gale.script.B4Link;
import gale.script.Functions;

import java.lang.reflect.*;
import java.util.*;

/**
 * Everything the client lets scripts call, as blocks: Gale's script functions ({@link Functions}), the whole Raven B4
 * script API ({@link ScriptDefaults}: client, render, world, keybinds, modules, inventory, util, gl, config, bridge...,
 * the methods and fields of its objects and its constructors), and a few helpers (items of lists, module settings).
 *
 * <p>Keys: {@code gale:name}, {@code b4:client.getPlayer()}, {@code b4m:Entity.getHealth()} (first value is the
 * object), {@code b4new:Vec3(double,double,double)}, {@code b4f:Vec3.x}, {@code util:item}. Values are what the blocks
 * hold (numbers as double, text, true/false) or objects other API blocks returned.</p>
 */
public final class EasyApi {
    private static final String ROOT = ScriptDefaults.class.getName() + "$";
    private static final Map<String, Member> MEMBERS = new HashMap<>();
    private static final Set<String> HIDDEN = new HashSet<>(Arrays.asList("equals", "hashCode", "getClass", "wait", "notify", "notifyAll"));
    private static final String[][] UTIL = {
        {"item", "取第几项", "值 列表/数组", "第几项（从 1 开始）", "B4 API 返回的列表或数组里的第几项"},
        {"size", "项数", "值 列表/数组/文字", "", "列表、数组或文字的长度"},
        {"isNull", "是空的", "值", "", "API 没有返回东西（空）时为真"},
        {"moduleOn", "模块开着", "模块名", "", "Gale 里这个模块是否开着"},
        {"getSetting", "模块参数值", "模块名", "参数名", "读取 Gale 任意模块的参数"},
        {"setSetting", "设置模块参数", "模块名", "参数名 | 值", "修改 Gale 任意模块的参数"},
        {"typeOf", "类型名", "值", "", "这个值是什么（Entity、Vec3、数字…）"},
        {"call", "调用方法", "对象 | 方法名", "参数1 | 参数2 | 参数3", "调用对象的方法：文字、列表、表、数字，或 B4 的对象（Entity、Vec3、数据包…）。参数个数按填了的算"},
        {"getField", "对象字段", "对象 | 字段名", "", "读 B4 对象的字段（如 Vec3 的 x、PlayerState 的 yaw）"},
        {"setField", "设置对象字段", "对象 | 字段名", "值", "改 B4 对象的字段"},
        {"newList", "新列表", "第1项 | 第2项 | 第3项 | 第4项 | 第5项 | 第6项", "第7项 | 第8项 | 第9项 | 第10项 | 第11项 | 第12项", "新建一个列表（Java 的 ArrayList），后面空着的项不放进去"},
        {"newArray", "新数组", "长度", "每项的初始值", "新建一个长度固定的列表，每项都是同一个初始值（代替 Java 数组）"},
        {"newMap", "新表", "", "", "新建一个空的键值表（Java 的 HashMap）"},
        {"instanceOf", "是这种类型", "值 | 类型名", "", "值是不是这种类型（如 C02、Entity、String）"},
        {"time", "当前毫秒", "", "", "System.currentTimeMillis()"},
        {"nanoTime", "当前纳秒", "", "", "System.nanoTime()"},
    };
    /** Hooks, Java access, packet management, sub-modules / commands / timers / sharing: {key, label, params, kind, group, doc}. */
    private static final String[][] MORE = {
        {"script:listen", "监听事件", "事件名", "a", "hooks", "让脚本再监听一个事件（放了事件帽子的会自动监听；这个给手写脚本或按条件监听用）"},
        {"script:hook", "钩住游戏方法", "类名 | 方法名 | head 或 return | 方法描述符（可空）", "ra", "hooks", "像 mixin 一样钩住游戏里任意一个方法（在“当脚本加载”里用）：head = 方法开始时，可以改参数（事件字段 arg0、arg1…）或取消（cancelled 设为真，returnValue 是要返回的值）；return = 每次返回前，可以改返回值 returnValue。self 是方法所在的对象。第一次钩一个方法要重启游戏才生效（游戏启动时装进去）。触发“当钩住的方法被调用”，事件字段 hook 是钩子名"},
        {"script:hookStatus", "钩子状态", "钩子名", "r", "hooks", "applied = 已装上；waiting = 那个类还没加载；restart = 要重启游戏；too late = 类在启动时已经加载了，装不上"},
        {"script:hooks", "所有钩子", "", "r", "hooks", "这次启动装的所有钩子名（列表）"},
        {"script:eventObject", "当前事件对象", "", "r", "hooks", "当前事件本身（Gale 事件或 Aug 引擎事件），可以交给 Java 积木读写任意字段、调用方法"},
        {"script:eventType", "当前事件类型", "", "r", "hooks", "当前事件的类名，如 EventClick、PacketEvent$Send"},
        {"script:eventFields", "当前事件的字段", "", "r", "hooks", "当前事件所有字段的名字（列表），用“事件字段”积木读，“修改当前事件”积木改"},
        {"java:mc", "Minecraft", "", "r", "java", "Minecraft.getMinecraft()"},
        {"java:player", "玩家对象", "", "r", "java", "mc.thePlayer（EntityPlayerSP）"},
        {"java:world", "世界对象", "", "r", "java", "mc.theWorld（WorldClient）"},
        {"java:get", "读字段 / 属性", "对象 | 名字", "r", "java", "对象的字段（也读私有的）或 getX()/isX()；名字用开发环境的可读名（posX、getHealth），发布版自动对应混淆名"},
        {"java:set", "改字段 / 属性", "对象 | 名字 | 值", "a", "java", "改对象的字段（也改私有的），或调用 setX(值)"},
        {"java:call", "调用方法", "对象 | 方法名 | 参数1 | 参数2 | 参数3 | 参数4 | 参数5 | 参数6", "ra", "java", "调用任意对象的任意方法（包括私有的），按参数个数和类型挑重载；空着的参数不算"},
        {"java:class", "类", "类名", "r", "java", "按名字找类：全名（net.minecraft.util.Vec3）或短名（Vec3、C03PacketPlayer.C06PacketPlayerPosLook）"},
        {"java:getStatic", "静态字段", "类名 | 名字", "r", "java", "类的静态字段或静态 getter，如 Blocks 的 stone"},
        {"java:setStatic", "改静态字段", "类名 | 名字 | 值", "a", "java", "改类的静态字段（静态常量不能改）"},
        {"java:callStatic", "调用静态方法", "类名 | 方法名 | 参数1 | 参数2 | 参数3 | 参数4 | 参数5 | 参数6", "ra", "java", "调用类的静态方法，如 Minecraft 的 getDebugFPS"},
        {"java:new", "新建对象", "类名 | 参数1 | 参数2 | 参数3 | 参数4 | 参数5 | 参数6", "r", "java", "new 类名(参数…)，如 new BlockPos(x, y, z)"},
        {"java:fields", "字段列表", "对象", "r", "java", "对象（或类）所有字段的可读名，查东西用"},
        {"java:methods", "方法列表", "对象", "r", "java", "对象（或类）所有方法：名字(参数类型)"},
        {"java:isInstance", "是这个类", "对象 | 类名", "r", "java", "对象是不是这个类（或子类）"},
        {"java:unwrap", "取出游戏对象", "B4 对象", "r", "java", "B4 积木给的对象（Entity、Vec3、数据包）里面真正的游戏对象"},
        {"java:wrap", "包成 B4 对象", "游戏对象", "r", "java", "游戏对象包成 B4 积木用的对象"},
        {"packet:current", "当前数据包", "", "r", "packets", "数据包事件里的包本身（游戏对象，可以用 Java 积木改字段）；Gale 和 Aug 的数据包事件都行"},
        {"packet:name", "数据包类名", "数据包", "r", "packets", "如 C03PacketPlayer、S12PacketEntityVelocity"},
        {"packet:replace", "换成这个数据包", "新数据包", "a", "packets", "在数据包事件里把这个包换成另一个"},
        {"packet:new", "新建数据包", "类名 | 参数1 | 参数2 | 参数3 | 参数4 | 参数5 | 参数6", "r", "packets", "new 数据包，如 C0APacketAnimation、C06PacketPlayerPosLook(x, y, z, yaw, pitch, onGround)"},
        {"packet:send", "发送数据包", "数据包", "a", "packets", "正常发送（Gale 和其他端的钩子都看得到）"},
        {"packet:sendNoEvent", "发送（不触发事件）", "数据包", "a", "packets", "发送，Gale 的数据包事件不再看到它（自己的脚本不会再收到）"},
        {"packet:sendSilent", "静默发送", "数据包", "ra", "packets", "直接交给编码器，任何钩子都看不到"},
        {"packet:sendLater", "延迟发送", "数据包 | 毫秒", "a", "packets", "过这么多毫秒再发（不触发事件），最多 60000"},
        {"packet:receive", "当作收到", "数据包", "ra", "packets", "当作服务器发来的包交给游戏"},
        {"packet:receiveLater", "延迟当作收到", "数据包 | 毫秒", "a", "packets", "过这么多毫秒再交给游戏"},
        {"packet:hold", "扣住这个包", "", "a", "packets", "在数据包事件里：取消它并按顺序存起来（发出的和收到的分开存），之后用“放出扣住的包”一起放"},
        {"packet:release", "放出扣住的包", "", "a", "packets", "按原来的顺序放出扣住的包（脚本关闭时也会自动放）"},
        {"packet:drop", "丢掉扣住的包", "", "a", "packets", "扣住的包全部丢掉，不发"},
        {"packet:held", "扣住的包数", "", "r", "packets", "现在扣住了几个包"},
        {"script:module", "注册模块", "模块名 | 分类 | 说明", "ra", "system", "在“当脚本加载”里用：脚本注册一个自己的模块，出现在模块列表里，可以开关、绑键、存配置。分类：COMBAT MOVEMENT PLAYER WORLD RENDER MINIGAMES SCRIPTS…。开关时触发“当子模块开启/关闭”，用“模块开着”判断"},
        {"script:moduleBool", "模块加开关参数", "模块名 | 参数名 | 默认", "a", "system", "给脚本注册的模块加一个开关参数；用“模块参数值”读"},
        {"script:moduleNumber", "模块加数字参数", "模块名 | 参数名 | 默认 | 最小 | 最大 | 步长", "a", "system", "给脚本注册的模块加一个数字滑块"},
        {"script:moduleMode", "模块加选项参数", "模块名 | 参数名 | 默认 | 选项（逗号隔开）", "a", "system", "给脚本注册的模块加一个下拉选项"},
        {"script:moduleText", "模块加文字参数", "模块名 | 参数名 | 默认", "a", "system", "给脚本注册的模块加一个文字参数"},
        {"script:command", "注册聊天命令", "命令名 | 说明", "a", "system", "在聊天里打 .命令名 参数… 时触发“当输入脚本命令”（不会发到服务器）；事件字段 command、args、argList。.scmd 列出所有脚本命令"},
        {"script:after", "几刻后运行", "刻数 | 我的积木名 | 参数1 | 参数2 | 参数3", "ra", "system", "过这么多游戏刻后运行一个“我的积木”，给回计时器编号（20 刻 = 1 秒）"},
        {"script:every", "每几刻运行", "刻数 | 我的积木名 | 参数1 | 参数2 | 参数3", "ra", "system", "每隔这么多游戏刻运行一个“我的积木”，直到取消或脚本关闭，给回计时器编号"},
        {"script:cancelTimer", "取消计时器", "编号", "a", "system", "取消一个计时器"},
        {"script:cancelTimers", "取消所有计时器", "", "a", "system", "取消这个脚本的所有计时器"},
        {"script:share", "共享数据", "键 | 值", "a", "system", "存一个所有脚本都能读的值（值为空就删掉）"},
        {"script:shared", "读共享数据", "键", "r", "system", "读别的脚本共享的值"},
        {"script:callScript", "调用别的脚本的积木", "脚本名 | 我的积木名 | 参数1 | 参数2 | 参数3 | 参数4", "ra", "system", "运行另一个已加载脚本的“我的积木”，拿到它的返回值"},
        {"script:scripts", "已加载的脚本", "", "r", "system", "所有已加载的积木脚本名（列表）"},
    };
    private static JsonObject catalog;

    private EasyApi() { }

    /** The blocks the editor offers (built once). */
    public static synchronized JsonObject catalog() {
        if (catalog != null) return catalog;
        JsonObject out = new JsonObject();
        JsonArray gale = new JsonArray();
        for (Functions.Entry e : Functions.all()) {
            JsonObject o = new JsonObject();
            o.addProperty("key", "gale:" + e.name);
            o.addProperty("name", e.name);
            o.addProperty("area", e.area);
            o.addProperty("usage", e.usage);
            o.addProperty("doc", e.doc);
            gale.add(o);
        }
        out.add("gale", gale);
        JsonArray b4 = new JsonArray();
        for (Class<?> c : namespaces()) describe(c, b4);
        out.add("b4", b4);
        // B4 classes with their parents (a converted script's C02 finds CPacket's methods)
        JsonArray classes = new JsonArray();
        for (Class<?> c : namespaces()) {
            JsonObject o = new JsonObject();
            o.addProperty("cls", shortName(c));
            Class<?> parent = c.getSuperclass();
            if (parent != null && parent.getName().startsWith(ROOT)) o.addProperty("parent", shortName(parent));
            classes.add(o);
        }
        out.add("classes", classes);
        JsonArray util = new JsonArray();
        for (String[] u : UTIL) {
            JsonObject o = new JsonObject();
            o.addProperty("key", "util:" + u[0]);
            o.addProperty("label", u[1]);
            JsonArray params = new JsonArray();
            for (int i = 2; i < 4; i++) {
                if (u[i].isEmpty()) continue;
                for (String p : u[i].split(" \\| ")) params.add(new com.google.gson.JsonPrimitive(p));
            }
            o.add("params", params);
            o.addProperty("doc", u[4]);
            util.add(o);
        }
        out.add("util", util);
        JsonArray more = new JsonArray();
        for (String[] u : MORE) {
            JsonObject o = new JsonObject();
            o.addProperty("key", u[0]);
            o.addProperty("label", u[1]);
            JsonArray params = new JsonArray();
            if (!u[2].isEmpty()) for (String p : u[2].split(" \\| ")) params.add(new com.google.gson.JsonPrimitive(p));
            o.add("params", params);
            o.addProperty("reporter", u[3].contains("r"));
            o.addProperty("action", u[3].contains("a"));
            o.addProperty("group", u[4]);
            o.addProperty("doc", u[5]);
            more.add(o);
        }
        out.add("more", more);
        // every event a script can hook, with its label (the editor's event hats)
        JsonObject events = new JsonObject();
        for (java.util.Map.Entry<String, String> e : EngineTap.labels().entrySet()) events.addProperty(e.getKey(), e.getValue());
        out.add("engineEvents", events);
        return catalog = out;
    }

    public static boolean has(String key) {
        for (String[] u : MORE) if (u[0].equals(key)) return true;
        if (key.startsWith("gale:")) return Functions.has(key.substring(5));
        if (key.startsWith("util:")) {
            for (String[] u : UTIL) if (key.equals("util:" + u[0])) return true;
            return false;
        }
        catalog();
        return MEMBERS.containsKey(key);
    }

    private static List<Class<?>> namespaces() {
        List<Class<?>> out = new ArrayList<>();
        Deque<Class<?>> q = new ArrayDeque<>(Arrays.asList(ScriptDefaults.class.getDeclaredClasses()));
        while (!q.isEmpty()) {
            Class<?> c = q.poll();
            if (!Modifier.isPublic(c.getModifiers())) continue;
            out.add(c);
            q.addAll(Arrays.asList(c.getDeclaredClasses()));
        }
        out.sort(Comparator.comparing(EasyApi::shortName));
        return out;
    }

    /** "client", "render.blur", "Entity". */
    static String shortName(Class<?> c) { return c.getName().startsWith(ROOT) ? c.getName().substring(ROOT.length()).replace('$', '.') : c.getSimpleName(); }

    private static boolean usable(Class<?> t) {
        return t.isPrimitive() || t == String.class || t == Object.class || Number.class.isAssignableFrom(t) || t == Boolean.class
            || t.getName().startsWith(ROOT) || List.class.isAssignableFrom(t) || Map.class.isAssignableFrom(t) || t.isArray() && t.getComponentType().isPrimitive();
    }

    private static String types(Class<?>[] ps) {
        StringJoiner j = new StringJoiner(",", "(", ")");
        for (Class<?> p : ps) j.add(typeName(p));
        return j.toString();
    }

    static String typeName(Class<?> t) { return t.isArray() ? typeName(t.getComponentType()) + "[]" : t.getName().startsWith(ROOT) ? shortName(t) : t.getSimpleName(); }

    private static void describe(Class<?> c, JsonArray out) {
        String cls = shortName(c);
        Method[] methods = c.getDeclaredMethods();
        Arrays.sort(methods, Comparator.comparing(Method::getName).thenComparingInt(Method::getParameterCount));
        for (Method m : methods) {
            if (!Modifier.isPublic(m.getModifiers()) || m.isSynthetic() || m.isBridge() || HIDDEN.contains(m.getName()) || m.getName().contains("$")) continue;
            if (!Arrays.stream(m.getParameterTypes()).allMatch(EasyApi::usable)) continue;
            boolean st = Modifier.isStatic(m.getModifiers());
            String key = (st ? "b4:" : "b4m:") + cls + "." + m.getName() + types(m.getParameterTypes());
            MEMBERS.put(key, m);
            out.add(entry(key, st ? "static" : "method", cls, m.getName(), st ? null : cls, m.getParameterTypes(), m.getReturnType()));
        }
        if (!Modifier.isAbstract(c.getModifiers())) {
            for (Constructor<?> k : c.getConstructors()) {
                if (k.isSynthetic() || !Arrays.stream(k.getParameterTypes()).allMatch(EasyApi::usable)) continue;
                String key = "b4new:" + cls + types(k.getParameterTypes());
                MEMBERS.put(key, k);
                out.add(entry(key, "new", cls, "new " + cls, null, k.getParameterTypes(), c));
            }
        }
        for (Field f : c.getFields()) {
            if (f.getDeclaringClass() != c || f.isSynthetic()) continue;
            boolean st = Modifier.isStatic(f.getModifiers());
            String key = "b4f:" + cls + "." + f.getName();
            MEMBERS.put(key, f);
            out.add(entry(key, "field", cls, f.getName(), st ? null : cls, new Class<?>[0], f.getType()));
        }
    }

    private static JsonObject entry(String key, String kind, String cls, String name, String target, Class<?>[] params, Class<?> ret) {
        JsonObject o = new JsonObject();
        o.addProperty("key", key);
        o.addProperty("kind", kind);
        o.addProperty("cls", cls);
        o.addProperty("name", name);
        JsonArray ps = new JsonArray();
        if (target != null) ps.add(new com.google.gson.JsonPrimitive(target));
        for (Class<?> p : params) ps.add(new com.google.gson.JsonPrimitive(typeName(p)));
        o.add("params", ps);
        o.addProperty("target", target != null);
        o.addProperty("returns", typeName(ret));
        return o;
    }

    // ===================================================================== calls

    /** Runs one API block. Returns "" for nothing; errors are thrown with a message for the script's error list. */
    public static Object invoke(String key, Object[] args) {
        if (key.startsWith("gale:")) {
            Object[] a = new Object[args.length];
            for (int i = 0; i < a.length; i++) a[i] = galeArg(args[i]);
            return out(Functions.invoke(key.substring(5), a));
        }
        if (key.startsWith("util:")) return out(util(key.substring(5), args));
        if (key.startsWith("java:")) return JavaAccess.out(java(key.substring(5), args));
        if (key.startsWith("script:") || key.startsWith("packet:")) throw new IllegalStateException(key + " 只能在 Gale 脚本里用");
        catalog();
        Member m = MEMBERS.get(key);
        if (m == null) throw new IllegalArgumentException("没有这个 API: " + key);
        try {
            if (m instanceof Field) {
                Field f = (Field) m;
                Object target = Modifier.isStatic(f.getModifiers()) ? null : target(f.getDeclaringClass(), args, key);
                return out(f.get(target));
            }
            if (m instanceof Constructor) {
                Constructor<?> k = (Constructor<?>) m;
                return out(k.newInstance(convert(k.getParameterTypes(), args, 0, key)));
            }
            Method method = (Method) m;
            if (Modifier.isStatic(method.getModifiers())) return out(method.invoke(null, convert(method.getParameterTypes(), args, 0, key)));
            Object target = target(method.getDeclaringClass(), args, key);
            return out(method.invoke(target, convert(method.getParameterTypes(), args, 1, key)));
        } catch (InvocationTargetException e) {
            Throwable c = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(key + " 出错: " + c, c);
        } catch (IllegalAccessException | InstantiationException e) {
            throw new IllegalStateException(key + " 不能调用: " + e, e);
        }
    }

    private static Object target(Class<?> type, Object[] args, String key) {
        Object t = args.length > 0 ? fromBlock(args[0], type) : null;
        if (!type.isInstance(t)) throw new IllegalArgumentException(key + " 的对象要 " + shortName(type) + "，收到的是 " + describeValue(args.length > 0 ? args[0] : null));
        return t;
    }

    private static Object[] convert(Class<?>[] types, Object[] args, int from, String key) {
        Object[] out = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            Object v = from + i < args.length ? args[from + i] : null;
            Object c = coerce(v, types[i]);
            if (c == null && types[i].isPrimitive()) throw new IllegalArgumentException(key + " 的第 " + (i + 1) + " 个参数要 " + typeName(types[i]));
            if (c != null && !types[i].isPrimitive() && !box(types[i]).isInstance(c))
                throw new IllegalArgumentException(key + " 的第 " + (i + 1) + " 个参数要 " + typeName(types[i]) + "，收到的是 " + describeValue(v));
            out[i] = c;
        }
        return out;
    }

    private static Class<?> box(Class<?> t) {
        if (!t.isPrimitive()) return t;
        if (t == int.class) return Integer.class;
        if (t == long.class) return Long.class;
        if (t == double.class) return Double.class;
        if (t == float.class) return Float.class;
        if (t == boolean.class) return Boolean.class;
        if (t == short.class) return Short.class;
        if (t == byte.class) return Byte.class;
        return Character.class;
    }

    static Object coerce(Object v, Class<?> t) {
        Class<?> b = box(t);
        if (b == String.class) return v == null ? "" : GaleScript.text(v);
        if (b == Boolean.class) return GaleScript.truth(v);
        if (Number.class.isAssignableFrom(b)) {
            double d = GaleScript.number(v);
            if (b == Integer.class) return (int) Math.round(d);
            if (b == Long.class) return Math.round(d);
            if (b == Float.class) return (float) d;
            if (b == Short.class) return (short) Math.round(d);
            if (b == Byte.class) return (byte) Math.round(d);
            return d;
        }
        if (b == Character.class) { String s = GaleScript.text(v); return s.isEmpty() ? '\0' : s.charAt(0); }
        if (v == null || v instanceof String && ((String) v).isEmpty()) return null;
        if (t == Object.class) return v;
        return fromBlock(v, t);
    }

    /** A value for a B4 parameter of type t: as it is, or a game object (Entity...) wrapped the way B4 has it. */
    private static Object fromBlock(Object v, Class<?> t) {
        if (v == null || t.isInstance(v)) return v;
        Object w = B4Link.wrap(B4Link.unwrap(v));
        if (t.isInstance(w)) return w;
        if (t.isArray() && v instanceof List) {
            List<?> l = (List<?>) v;
            Object arr = Array.newInstance(t.getComponentType(), l.size());
            for (int i = 0; i < l.size(); i++) Array.set(arr, i, coerce(l.get(i), t.getComponentType()));
            return arr;
        }
        return v;
    }

    /** Gale's functions read numbers from text too; whole numbers go as whole numbers (ids, slots, ticks). */
    private static Object galeArg(Object v) {
        if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return (long) d;
        }
        return v;
    }

    /** What a block gets back: nothing becomes "", arrays become lists. */
    private static Object out(Object v) {
        if (v == null) return "";
        if (v.getClass().isArray()) {
            List<Object> l = new ArrayList<>();
            for (int i = 0, n = Array.getLength(v); i < n; i++) l.add(out(Array.get(v, i)));
            return l;
        }
        if (v instanceof Character) return String.valueOf(v);
        return v;
    }

    private static String describeValue(Object v) {
        if (v == null || "".equals(v)) return "空";
        return v.getClass().getName().startsWith(ROOT) ? shortName(v.getClass()) : v.getClass().getSimpleName() + " " + GaleScript.text(v);
    }

    private static Object util(String name, Object[] a) {
        Object first = a.length > 0 ? a[0] : null;
        switch (name) {
            case "item": {
                int i = (int) GaleScript.number(a.length > 1 ? a[1] : 1) - 1;
                if (first instanceof List) { List<?> l = (List<?>) first; return i >= 0 && i < l.size() ? l.get(i) : null; }
                if (first instanceof Map) return ((Map<?, ?>) first).get(a.length > 1 ? a[1] : null);
                if (first != null && first.getClass().isArray()) return i >= 0 && i < Array.getLength(first) ? Array.get(first, i) : null;
                return null;
            }
            case "size":
                if (first instanceof Collection) return (double) ((Collection<?>) first).size();
                if (first instanceof Map) return (double) ((Map<?, ?>) first).size();
                if (first != null && first.getClass().isArray()) return (double) Array.getLength(first);
                return (double) GaleScript.text(first).length();
            case "isNull": return first == null || "".equals(first);
            case "typeOf": return first == null || "".equals(first) ? "空" : first.getClass().getName().startsWith(ROOT) ? shortName(first.getClass()) : first.getClass().getSimpleName();
            case "moduleOn": { Module m = module(first); return m.isEnabled(); }
            case "getSetting": {
                Setting<?> s = setting(module(first), a.length > 1 ? a[1] : null);
                Object v = s.getValue();
                return v instanceof Number || v instanceof Boolean || v instanceof String ? v : String.valueOf(v);
            }
            case "setSetting": {
                Setting<?> s = setting(module(first), a.length > 1 ? a[1] : null);
                if (!s.parse(GaleScript.text(a.length > 2 ? a[2] : ""))) throw new IllegalArgumentException("参数值无效: " + s.getName());
                return null;
            }
            case "call": {
                if (a.length < 2) throw new IllegalArgumentException("调用方法要给对象和方法名");
                return callMethod(first, GaleScript.text(a[1]), Arrays.copyOfRange(a, 2, a.length));
            }
            case "getField": return field(first, GaleScript.text(a.length > 1 ? a[1] : ""), false, null);
            case "setField": field(first, GaleScript.text(a.length > 1 ? a[1] : ""), true, a.length > 2 ? a[2] : null); return null;
            case "newList": {
                int n = a.length;
                while (n > 0 && (a[n - 1] == null || "".equals(a[n - 1]))) n--;
                return new ArrayList<>(Arrays.asList(Arrays.copyOf(a, n)));
            }
            case "newArray": {
                int n = (int) Math.max(0, Math.min(65536, GaleScript.number(first)));
                Object init = a.length > 1 && !"".equals(a[1]) ? a[1] : 0d;
                return new ArrayList<>(Collections.nCopies(n, init));
            }
            case "newMap": return new HashMap<Object, Object>();
            case "instanceOf": {
                if (first == null || "".equals(first)) return false;
                String t = GaleScript.text(a.length > 1 ? a[1] : "");
                for (Class<?> c = first.getClass(); c != null; c = c.getSuperclass()) if (c.getSimpleName().equals(t) || shortName(c).equals(t)) return true;
                for (Class<?> i : first.getClass().getInterfaces()) if (i.getSimpleName().equals(t)) return true;
                return false;
            }
            case "time": return (double) System.currentTimeMillis();
            case "nanoTime": return (double) System.nanoTime();
            default: throw new IllegalArgumentException("没有这个工具积木: " + name);
        }
    }

    private static Object java(String fn, Object[] a) {
        Object first = a.length > 0 ? a[0] : null;
        String second = GaleScript.text(a.length > 1 ? a[1] : "");
        Object[] rest = a.length > 2 ? Arrays.copyOfRange(a, 2, a.length) : new Object[0];
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        switch (fn) {
            case "mc": return mc;
            case "player": return mc.thePlayer;
            case "world": return mc.theWorld;
            case "get": return JavaAccess.get(first, second);
            case "set": JavaAccess.set(first, second, a.length > 2 ? a[2] : null); return null;
            case "call": return JavaAccess.call(first, second, rest);
            case "class": return JavaAccess.type(first);
            case "getStatic": return JavaAccess.get(JavaAccess.type(first), second);
            case "setStatic": JavaAccess.set(JavaAccess.type(first), second, a.length > 2 ? a[2] : null); return null;
            case "callStatic": return JavaAccess.call(JavaAccess.type(first), second, rest);
            case "new": return JavaAccess.construct(first, a.length > 1 ? Arrays.copyOfRange(a, 1, a.length) : new Object[0]);
            case "fields": return JavaAccess.fields(first);
            case "methods": return JavaAccess.methodList(first);
            case "isInstance": return JavaAccess.isInstance(first, a.length > 1 ? a[1] : "");
            case "unwrap": return JavaAccess.unwrap(first);
            case "wrap": return B4Link.wrap(JavaAccess.unwrap(first));
            default: throw new IllegalArgumentException("没有这个 Java 积木: " + fn);
        }
    }

    /** Objects whose methods and fields scripts may use: text, numbers, collections and Raven B4's API objects. */
    private static boolean callable(Object o) {
        return o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Character
            || o instanceof Collection || o instanceof Map || o instanceof Iterator || o.getClass().getName().startsWith(ROOT);
    }

    private static Object callMethod(Object target, String method, Object[] args) {
        if (target == null) throw new IllegalArgumentException("调用 " + method + " 的对象是空的");
        if (!callable(target) || HIDDEN.contains(method)) throw new IllegalArgumentException("不能调用 " + target.getClass().getSimpleName() + "." + method);
        // the arguments as given, then without empty trailing ones (blank fields of the block)
        for (int n = args.length; n >= 0; n--) {
            if (n < args.length && !(args[n] == null || "".equals(args[n]))) break;
            Object[] use = Arrays.copyOf(args, n);
            for (Method m : publicMethods(target.getClass())) {
                if (!m.getName().equals(method) || m.getParameterCount() != n || Modifier.isStatic(m.getModifiers())) continue;
                Object[] converted;
                try { converted = convert(m.getParameterTypes(), use, 0, method); } catch (IllegalArgumentException e) { continue; }
                try { return out(m.invoke(target, converted)); }
                catch (InvocationTargetException e) { Throwable c = e.getCause() == null ? e : e.getCause(); throw new IllegalStateException(method + " 出错: " + c, c); }
                catch (IllegalAccessException e) { continue; }
            }
        }
        throw new IllegalArgumentException(describeValue(target) + " 没有方法 " + method + "（" + args.length + " 个参数）");
    }

    /** Public methods callable through a public type (the class itself, or a public interface / superclass for JDK collections). */
    private static List<Method> publicMethods(Class<?> c) {
        List<Method> out = new ArrayList<>();
        Deque<Class<?>> q = new ArrayDeque<>();
        q.add(c);
        Set<Class<?>> seen = new HashSet<>();
        while (!q.isEmpty()) {
            Class<?> k = q.poll();
            if (k == null || !seen.add(k)) continue;
            if (Modifier.isPublic(k.getModifiers())) for (Method m : k.getMethods()) if (m.getDeclaringClass() != Object.class || m.getName().equals("toString")) out.add(m);
            q.add(k.getSuperclass());
            q.addAll(Arrays.asList(k.getInterfaces()));
        }
        return out;
    }

    private static Object field(Object target, String name, boolean set, Object value) {
        if (target == null || !target.getClass().getName().startsWith(ROOT)) throw new IllegalArgumentException("只能读写 B4 对象的字段（" + name + "）");
        try {
            Field f = target.getClass().getField(name);
            if (Modifier.isStatic(f.getModifiers())) throw new IllegalArgumentException("静态字段不能这样用: " + name);
            if (!set) return out(f.get(target));
            if (Modifier.isFinal(f.getModifiers())) throw new IllegalArgumentException("字段只读: " + name);
            f.set(target, coerce(value, f.getType()));
            return null;
        } catch (NoSuchFieldException e) {
            throw new IllegalArgumentException(shortName(target.getClass()) + " 没有字段 " + name);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(name + " 不能访问", e);
        }
    }

    private static Module module(Object name) {
        Module m = Gale.modules().get(GaleScript.text(name));
        if (m == null) throw new IllegalArgumentException("没有这个模块: " + GaleScript.text(name));
        return m;
    }

    private static Setting<?> setting(Module m, Object name) {
        Setting<?> s = m.getSetting(GaleScript.text(name));
        if (s == null) throw new IllegalArgumentException(m.getName() + " 没有参数: " + GaleScript.text(name));
        return s;
    }
}
