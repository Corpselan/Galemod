package gale.easy;

import java.util.*;

/** Public Java 8 API for Gale's own scripts. No Minecraft classes in script source. */
public abstract class GaleScript {
    public interface Host {
        Object sense(String name);
        void print(String text);
        void hud(String text, int x, int y, int color);
        void sprint(boolean enabled);
        default Object setting(String name){return 0d;}
        default Object event(String name){return "";}
        default void editEvent(String name,Object value){throw new IllegalStateException("当前事件不支持修改");}
        default void draw(String shape,Object[] values){}
        default void module(String name,boolean enabled){}
        default Object api(String key,Object[] values){throw new IllegalStateException("API 不可用");}
    }
    private Host host;
    private int budget;
    private final Deque<Map<String,Object>> arguments=new ArrayDeque<>();
    private final Map<String,Object> variables = new HashMap<>();
    private final Map<String,List<Object>> lists = new HashMap<>();
    public final void attach(Host host) { this.host = Objects.requireNonNull(host); }
    public final void beginEvent() { budget = 200000; arguments.clear(); }
    public String category(){return "SCRIPTS";}
    public String description(){return "Gale 自定义脚本";}
    public List<ScriptSetting> settings(){return Collections.emptyList();}
    protected final Object setting(String name){return host.setting(name);}
    protected final Object event(String name){return host.event(name);}
    protected final void editEvent(String name,Object value){host.editEvent(name,value);}
    protected final void draw(String shape,Object... values){host.draw(shape,values);}
    protected final void module(String name,boolean enabled){host.module(name,enabled);}
    /** Any API of the client: Gale's functions ("gale:name"), Raven B4's script API ("b4:client.getPlayer()", "b4m:Entity.getHealth()"...). */
    protected final Object api(String key,Object... values){step();return host.api(key,values);}
    protected final Object argument(String name){return arguments.isEmpty()?"":arguments.peek().getOrDefault(name,"");}
    protected final Object callBlock(String name,Object... values){
        step();if(arguments.size()>=64)throw new IllegalStateException("自定义积木调用超过 64 层");
        arguments.push(new HashMap<>());
        try{return customBlock(name,values);}finally{arguments.pop();}
    }
    protected Object customBlock(String name,Object[] values){throw new IllegalArgumentException("未知自定义积木: "+name);}
    protected final void bindArguments(String[] names,String[] types,Object[] values){
        if(values.length>names.length)throw new IllegalArgumentException("自定义积木参数数量不匹配");
        // fewer values (a timer, another script): the rest are empty
        for(int i=0;i<names.length;i++)arguments.peek().put(names[i],coerce(types[i],i<values.length?values[i]:""));
    }
    protected static Object coerce(String type,Object value){switch(type){case "number":return number(value);case "boolean":return truth(value);case "text":return text(value);default:return value;}}
    public static int colorValue(Object value){String s=text(value).replace("#","");if(!s.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}"))throw new IllegalArgumentException("颜色须为 #RRGGBB 或 #AARRGGBB");return (int)Long.parseLong(s,16)|(s.length()==6?0xff000000:0);}
    protected final void step() { if (--budget < 0) throw new IllegalStateException("单次事件积木执行超过 200000 步"); }
    protected final void print(Object value) { host.print(text(value)); }
    protected final void hud(Object value, double x, double y, String color) {
        int rgb;try{rgb=colorValue(color);}catch(RuntimeException e){rgb=0xffffffff;}
        host.hud(text(value),(int)x,(int)y,rgb);
    }
    protected final void sprint(boolean enabled) { host.sprint(enabled); }
    protected final Object sense(String name) { return host.sense(name); }
    protected final Object get(String name) { return variables.containsKey(name) ? variables.get(name) : 0d; }
    protected final void set(String name, Object value) {
        if (!variables.containsKey(name) && variables.size() >= 4096) throw new IllegalStateException("变量数量超过 4096");
        variables.put(name,value);
    }
    protected final void change(String name, double amount) { set(name,number(get(name))+amount); }
    private List<Object> list(String name) {
        if (!lists.containsKey(name)) {
            if (lists.size() >= 1024) throw new IllegalStateException("列表数量超过 1024");
            lists.put(name,new ArrayList<>());
        }
        return lists.get(name);
    }
    protected final void listAdd(String name, Object value) {
        List<Object> l = list(name);
        if (l.size() >= 4096) throw new IllegalStateException("列表长度超过 4096");
        l.add(value);
    }
    protected final void listClear(String name) { list(name).clear(); }
    protected final Object listItem(String name, double index) {
        List<Object> l = list(name);
        return index >= 1 && index <= l.size() ? l.get((int)index-1) : "";
    }
    protected final int listSize(String name) { return list(name).size(); }
    protected static int limit(Object n) { return (int)Math.max(0,Math.min(1000,number(n))); }
    protected static String text(Object o) {
        if (o == null) return "";
        if (o instanceof Number) {
            double d = ((Number)o).doubleValue();
            return Double.isFinite(d) && d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.toString((long)d) : Double.toString(d);
        }
        return String.valueOf(o);
    }
    protected static double number(Object o) {
        if (o instanceof Boolean) return (Boolean)o ? 1 : 0;
        try { double d = Double.parseDouble(text(o)); return Double.isFinite(d) ? d : 0; } catch (RuntimeException e) { return 0; }
    }
    protected static boolean truth(Object o) {
        if (o instanceof Boolean) return (Boolean)o;
        if (o instanceof Number) return number(o) != 0;
        return o != null && !text(o).isEmpty() && !text(o).equalsIgnoreCase("false") && !text(o).equals("0");
    }
    protected static Object op(String op, Object a, Object b) {
        double x=number(a), y=number(b);
        switch (op) {
            case "add": return x+y; case "sub": return x-y; case "mul": return x*y;
            case "div": return y==0 ? 0d : x/y; case "mod": return y==0 ? 0d : x%y;
            case "lt": return x<y; case "gt": return x>y;
            case "eq": return a instanceof Number && b instanceof Number ? x==y : text(a).equals(text(b));
            case "join": return text(a)+text(b); case "contains": return text(a).contains(text(b));
            // Java's +: numbers add, anything with text joins
            case "plus": return (a instanceof Number||a instanceof Boolean)&&(b instanceof Number||b instanceof Boolean) ? (Object)(x+y) : (Object)(text(a)+text(b));
            default: throw new IllegalArgumentException(op);
        }
    }
    /** Math and Java's int operations (int ones wrap at 32 bits as in Java). */
    protected static Object math(String fn, Object a, Object b) {
        double x=number(a), y=number(b);
        switch (fn) {
            case "abs": return Math.abs(x); case "floor": return Math.floor(x); case "ceil": return Math.ceil(x);
            case "round": return (double)Math.round(x); case "sqrt": return Math.sqrt(x); case "pow": return Math.pow(x,y);
            case "min": return Math.min(x,y); case "max": return Math.max(x,y); case "sin": return Math.sin(x); case "cos": return Math.cos(x);
            case "tan": return Math.tan(x); case "asin": return Math.asin(x); case "acos": return Math.acos(x); case "atan": return Math.atan(x);
            case "atan2": return Math.atan2(x,y); case "toRadians": return Math.toRadians(x); case "toDegrees": return Math.toDegrees(x);
            case "hypot": return Math.hypot(x,y); case "signum": return Math.signum(x); case "log": return Math.log(x); case "exp": return Math.exp(x);
            case "random": return Math.random(); case "neg": return -x;
            case "int": return (double)wrap(x); case "long": return (double)(long)x;
            case "idiv": return y==0 ? 0d : (double)(wrap(x)/wrap(y)); case "imod": return y==0 ? 0d : (double)(wrap(x)%wrap(y));
            case "iadd": return (double)(wrap(x)+wrap(y)); case "isub": return (double)(wrap(x)-wrap(y)); case "imul": return (double)(wrap(x)*wrap(y));
            case "and": return (double)(wrap(x)&wrap(y)); case "or": return (double)(wrap(x)|wrap(y)); case "xor": return (double)(wrap(x)^wrap(y));
            case "not": return (double)(~wrap(x)); case "shl": return (double)(wrap(x)<<wrap(y)); case "shr": return (double)(wrap(x)>>wrap(y));
            case "ushr": return (double)(wrap(x)>>>wrap(y)); case "rotl": return (double)Integer.rotateLeft(wrap(x),wrap(y)); case "rotr": return (double)Integer.rotateRight(wrap(x),wrap(y));
            default: throw new IllegalArgumentException("未知数学运算: "+fn);
        }
    }
    /** A double as Java's int: whole part, wrapping around at 32 bits the way int arithmetic does. */
    private static int wrap(double d) { return Double.isFinite(d) ? (int)(long)d : 0; }
    /** A setting the way Raven B4's modules.getButton / getSlider give it: options as their index. */
    protected final Object b4setting(Object name) {
        String n=text(name);Object v=setting(n);
        for(ScriptSetting d:settings())if(d.name.equals(n)&&d.type.equals("choice")){int i=Arrays.asList(d.options).indexOf(text(v));return (double)Math.max(0,i);}
        return v;
    }
    /**
     * The events this script handles ("tick", "packetSend", "augClick"...): only those are hooked, so unused hooks cost
     * nothing. null (the default, for hand-written scripts) hooks Gale's usual events; add others with listen().
     */
    public Set<String> events() { return null; }
    /** Hooks one more event at run time (hand-written scripts: in onLoad or onEnable). */
    protected final void listen(String... names) { for (String n : names) api("script:listen", n); }
    /** A custom block by name, for timers and other scripts (budget as an event of its own). */
    public final Object runBlock(String name, Object[] values) { return callBlock(name, values); }
    /** Once, as the script loads (also while it is off): register sub-modules and commands here. */
    public void onLoad() { }
    public void onEnable() { }
    public void onDisable() { }
    public void onTick() { }
    public void onRender() { }
    public void onKey() { }
    public void onChat() { }
    public void onJoin() { }
    public void onEvent(String event) { }
}
