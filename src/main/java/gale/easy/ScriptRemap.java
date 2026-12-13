package gale.easy;

import gale.easy.boot.Names;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.commons.RemappingClassAdapter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A compiled script's classes, from the readable names it was written with (thePlayer, drawScreen) to the names the
 * released game runs with (field_71439_g, func_73863_a). Members are found the way the JVM resolves them: a field in the
 * first class up the hierarchy that declares it; a method (also a script's override of the game's method) in any
 * supertype that has it with the same descriptor. Class names are the same in both.
 */
public final class ScriptRemap {
    /** What the game's classes have. */
    public interface Lookup {
        /** Superclass then interfaces (internal names), or null if the class is unknown. */
        String[] supers(String cls);
        /** The runtime name of a method declared in cls with this readable name and descriptor, or null. */
        String method(String cls, String name, String desc);
        /** The runtime name of a field declared in cls with this readable name, or null. */
        String field(String cls, String name);
    }

    /** A script class: its supertypes and own fields. */
    static final class Own {
        final String[] supers;
        final Set<String> fields = new HashSet<>();
        Own(String[] supers) { this.supers = supers; }
    }

    private final Map<String, Own> own = new HashMap<>();
    private final Lookup lookup;
    private final Map<String, String> cache = new HashMap<>();

    public ScriptRemap(Map<String, byte[]> classes, Lookup lookup) {
        this.lookup = lookup;
        for (byte[] b : classes.values()) {
            ClassReader r = new ClassReader(b);
            List<String> s = new ArrayList<>();
            if (r.getSuperName() != null) s.add(r.getSuperName());
            s.addAll(Arrays.asList(r.getInterfaces()));
            Own o = new Own(s.toArray(new String[0]));
            r.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM5) {
                @Override
                public org.objectweb.asm.FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    o.fields.add(name);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            own.put(r.getClassName(), o);
        }
    }

    public byte[] remap(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new RemappingClassAdapter(writer, new Remapper() {
            @Override
            public String mapMethodName(String owner, String name, String desc) {
                return name.startsWith("<") ? name : method(owner, name, desc);
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                return field(owner, name);
            }
        }), ClassReader.EXPAND_FRAMES); // Forge's ASM 5.0.3 remaps methods only with expanded frames
        return writer.toByteArray();
    }

    private String[] supers(String cls) {
        Own o = own.get(cls);
        return o != null ? o.supers : lookup.supers(cls);
    }

    String method(String owner, String name, String desc) {
        String key = "m " + owner + " " + name + desc;
        String hit = cache.get(key);
        if (hit != null) return hit;
        String found = name;
        Deque<String> q = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        q.add(owner);
        while (!q.isEmpty()) {
            String c = q.poll();
            if (c == null || !seen.add(c)) continue;
            if (!own.containsKey(c)) {
                String m = lookup.method(c, name, desc);
                if (m != null) { found = m; break; }
            }
            String[] s = supers(c);
            if (s != null) for (String x : s) if (x != null) q.add(x);
        }
        cache.put(key, found);
        return found;
    }

    String field(String owner, String name) {
        String key = "f " + owner + " " + name;
        String hit = cache.get(key);
        if (hit != null) return hit;
        String found = fieldIn(owner, name, new HashSet<>());
        if (found == null) found = name;
        cache.put(key, found);
        return found;
    }

    private String fieldIn(String c, String name, Set<String> seen) {
        if (c == null || !seen.add(c)) return null;
        Own o = own.get(c);
        if (o != null) {
            if (o.fields.contains(name)) return name;
        } else {
            String f = lookup.field(c, name);
            if (f != null) return f;
        }
        String[] s = supers(c);
        if (s == null) return null;
        for (String sup : s) {
            String f = fieldIn(sup, name, seen);
            if (f != null) return f;
        }
        return null;
    }

    /** The running game's classes, by reflection (names as the game has them). */
    public static final class Runtime implements Lookup {
        private final ClassLoader loader;
        private final Map<String, Optional<Class<?>>> classes = new ConcurrentHashMap<>();

        public Runtime(ClassLoader loader) { this.loader = loader; }

        private Class<?> type(String cls) {
            return classes.computeIfAbsent(cls, k -> {
                try {
                    return Optional.of(Class.forName(k.replace('/', '.'), false, loader));
                } catch (ClassNotFoundException | LinkageError e) {
                    return Optional.empty();
                }
            }).orElse(null);
        }

        @Override
        public String[] supers(String cls) {
            Class<?> c = type(cls);
            if (c == null) return null;
            List<String> out = new ArrayList<>();
            if (c.getSuperclass() != null) out.add(Type.getInternalName(c.getSuperclass()));
            for (Class<?> i : c.getInterfaces()) out.add(Type.getInternalName(i));
            return out.toArray(new String[0]);
        }

        @Override
        public String method(String cls, String name, String desc) {
            Class<?> c = type(cls);
            if (c == null) return null;
            for (Method m : c.getDeclaredMethods())
                if ((m.getName().equals(name) || Names.mcp(m.getName()).equals(name)) && Type.getMethodDescriptor(m).equals(desc)) return m.getName();
            return null;
        }

        @Override
        public String field(String cls, String name) {
            Class<?> c = type(cls);
            if (c == null) return null;
            for (Field f : c.getDeclaredFields()) if (f.getName().equals(name) || Names.mcp(f.getName()).equals(name)) return f.getName();
            return null;
        }
    }
}
