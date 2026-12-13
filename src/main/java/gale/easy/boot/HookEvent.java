package gale.easy.boot;

import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;

/**
 * One call of a hooked method, as a script sees it: the object it runs on, its arguments (changeable at "head"), and
 * at "head" cancelling it with a value to return, at "return" the value it returns (changeable).
 */
public final class HookEvent {
    /** Turns a script value into a parameter's type (set by the script system: numbers, text, B4 objects...). */
    public static volatile BiFunction<Object, Class<?>, Object> coerce = (v, t) -> v;

    public final int id;
    /** "class#method@at". */
    public final String hook;
    public final String at, className, method, desc;
    public final Object self;
    final Object[] args;
    public boolean cancelled;
    public Object returnValue;

    HookEvent(int id, String desc, String at, Object self, Object[] args, Object value) {
        this.desc = desc;
        ScriptHooks.Spec s = ScriptHooks.spec(id);
        this.id = id;
        this.hook = s.key();
        this.at = at;
        this.className = s.cls;
        this.method = s.method;
        this.self = self;
        this.args = args;
        this.returnValue = value;
    }

    public int getArgCount() { return args.length; }

    public List<Object> getArgs() { return new ArrayList<>(Arrays.asList(args)); }

    public Object getArg(int i) { return i >= 0 && i < args.length ? args[i] : null; }

    /** At "head": the method runs with this argument instead (as its parameter's type). */
    public void setArg(int i, Object value) {
        if (i < 0 || i >= args.length) throw new IllegalArgumentException("没有第 " + i + " 个参数（共 " + args.length + " 个）");
        args[i] = coerce.apply(value, type(Type.getArgumentTypes(descriptor())[i]));
    }

    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    public boolean isCancelled() { return cancelled; }

    /** The value the method returns (at "head" with cancelled, or at "return"), as its return type. */
    public void setReturnValue(Object value) {
        Type t = Type.getReturnType(descriptor());
        this.returnValue = t.getSort() == Type.VOID ? null : coerce.apply(value, type(t));
    }

    public Object getReturnValue() { return returnValue; }

    private String descriptor() { return desc; }

    private static Class<?> type(Type t) {
        switch (t.getSort()) {
            case Type.BOOLEAN: return boolean.class;
            case Type.BYTE: return byte.class;
            case Type.CHAR: return char.class;
            case Type.SHORT: return short.class;
            case Type.INT: return int.class;
            case Type.LONG: return long.class;
            case Type.FLOAT: return float.class;
            case Type.DOUBLE: return double.class;
            default:
                try {
                    return Class.forName(t.getSort() == Type.ARRAY ? t.getDescriptor().replace('/', '.') : t.getClassName(), false, HookEvent.class.getClassLoader());
                } catch (ClassNotFoundException e) {
                    return Object.class;
                }
        }
    }
}
