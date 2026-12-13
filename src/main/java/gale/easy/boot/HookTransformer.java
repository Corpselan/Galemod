package gale.easy.boot;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Puts the scripts' hooks into the game's classes as they load: at "head" a method first asks the scripts (they may
 * change its arguments or cancel it with a value to return), at "return" every return hands its value to the scripts,
 * which may replace it. Runs after Forge's deobfuscation, so classes have their readable names and methods match by
 * MCP name (dev) or SRG name mapped to MCP (release).
 */
public final class HookTransformer implements IClassTransformer, Opcodes {
    private static final String HOOKS = "gale/easy/boot/ScriptHooks";

    public HookTransformer() {
        ScriptHooks.boot();
    }

    /**
     * Loads everything a transformation uses (names table, ASM, the writer) now, so transforming a game class never has
     * to load one of ours in the middle (Mixin stops processing for re-entrant transformers).
     */
    void warmUp() {
        Names.table();
        ClassNode node = new ClassNode();
        node.visit(V1_6, ACC_PUBLIC, "gale/Warm", null, "java/lang/Object", null);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "w", "(I)I", null, null);
        m.instructions.add(new VarInsnNode(ILOAD, 0));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxLocals = 1;
        m.maxStack = 1;
        node.methods.add(m);
        head(m, 0);
        exit(m, 0);
        SafeWriter w = new SafeWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(w);
        w.toByteArray();
        SafeWriter.superOf("java/lang/String");
        new ClassReader(w.toByteArray());
        ScriptHooks.forClass("");
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null) return null;
        List<Integer> ids = ScriptHooks.forClass(transformedName);
        if (ids.isEmpty()) return bytes;
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
            boolean changed = false;
            for (int id : ids) {
                ScriptHooks.Spec s = ScriptHooks.spec(id);
                for (MethodNode m : node.methods) {
                    if ((m.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0 || m.name.equals("<clinit>")) continue;
                    if (!m.name.equals(s.method) && !Names.mcp(m.name).equals(s.method)) continue;
                    if (!s.desc.isEmpty() && !s.desc.equals(m.desc)) continue;
                    boolean head = "head".equals(s.at);
                    if (head && m.name.equals("<init>")) continue; // before super(): no "this" yet
                    if (head) head(m, id);
                    else exit(m, id);
                    ScriptHooks.applied(id);
                    changed = true;
                }
            }
            if (!changed) return bytes;
            ClassWriter w = new SafeWriter(ClassWriter.COMPUTE_FRAMES);
            node.accept(w);
            System.out.println("[Gale] script hooks put into " + transformedName);
            return w.toByteArray();
        } catch (Throwable t) {
            System.err.println("[Gale] script hooks could not be put into " + transformedName + ": " + t);
            return bytes;
        }
    }

    private static void head(MethodNode m, int id) {
        boolean statics = (m.access & ACC_STATIC) != 0;
        Type[] params = Type.getArgumentTypes(m.desc);
        Type ret = Type.getReturnType(m.desc);
        int arr = m.maxLocals++;
        InsnList l = new InsnList();
        LabelNode skip = new LabelNode(), go = new LabelNode();
        active(l, id, skip);
        args(l, params, statics);
        l.add(new VarInsnNode(ASTORE, arr));
        l.add(push(id));
        l.add(new LdcInsnNode(m.desc));
        l.add(statics ? new InsnNode(ACONST_NULL) : new VarInsnNode(ALOAD, 0));
        l.add(new VarInsnNode(ALOAD, arr));
        l.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "enter", "(ILjava/lang/String;Ljava/lang/Object;[Ljava/lang/Object;)Z", false));
        l.add(new JumpInsnNode(IFEQ, go));
        if (ret.getSort() == Type.VOID) {
            l.add(new InsnNode(RETURN));
        } else {
            l.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "result", "()Ljava/lang/Object;", false));
            unbox(l, ret);
            l.add(new InsnNode(ret.getOpcode(IRETURN)));
        }
        l.add(go);
        // the arguments as the scripts left them
        int index = statics ? 0 : 1;
        for (int i = 0; i < params.length; i++) {
            l.add(new VarInsnNode(ALOAD, arr));
            l.add(push(i));
            l.add(new InsnNode(AALOAD));
            unbox(l, params[i]);
            l.add(new VarInsnNode(params[i].getOpcode(ISTORE), index));
            index += params[i].getSize();
        }
        l.add(skip);
        m.instructions.insert(l);
    }

    private static void exit(MethodNode m, int id) {
        boolean statics = (m.access & ACC_STATIC) != 0;
        Type[] params = Type.getArgumentTypes(m.desc);
        Type ret = Type.getReturnType(m.desc);
        int tmp = m.maxLocals++;
        List<AbstractInsnNode> returns = new ArrayList<>();
        for (AbstractInsnNode n : m.instructions.toArray()) if (n.getOpcode() >= IRETURN && n.getOpcode() <= RETURN) returns.add(n);
        for (AbstractInsnNode n : returns) {
            InsnList l = new InsnList();
            LabelNode skip = new LabelNode();
            active(l, id, skip);
            if (ret.getSort() == Type.VOID) l.add(new InsnNode(ACONST_NULL));
            else box(l, ret);
            l.add(new VarInsnNode(ASTORE, tmp));
            l.add(push(id));
            l.add(new LdcInsnNode(m.desc));
            l.add(statics ? new InsnNode(ACONST_NULL) : new VarInsnNode(ALOAD, 0));
            args(l, params, statics);
            l.add(new VarInsnNode(ALOAD, tmp));
            l.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "exit", "(ILjava/lang/String;Ljava/lang/Object;[Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
            if (ret.getSort() == Type.VOID) l.add(new InsnNode(POP));
            else unbox(l, ret);
            l.add(skip);
            m.instructions.insertBefore(n, l);
        }
    }

    private static void active(InsnList l, int id, LabelNode skip) {
        l.add(new FieldInsnNode(GETSTATIC, HOOKS, "ACTIVE", "[Z"));
        l.add(push(id));
        l.add(new InsnNode(BALOAD));
        l.add(new JumpInsnNode(IFEQ, skip));
    }

    /** new Object[]{arguments...} (boxed) on the stack. */
    private static void args(InsnList l, Type[] params, boolean statics) {
        l.add(push(params.length));
        l.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
        int index = statics ? 0 : 1;
        for (int i = 0; i < params.length; i++) {
            l.add(new InsnNode(DUP));
            l.add(push(i));
            l.add(new VarInsnNode(params[i].getOpcode(ILOAD), index));
            box(l, params[i]);
            l.add(new InsnNode(AASTORE));
            index += params[i].getSize();
        }
    }

    private static void box(InsnList l, Type t) {
        String owner;
        switch (t.getSort()) {
            case Type.BOOLEAN: owner = "java/lang/Boolean"; break;
            case Type.BYTE: owner = "java/lang/Byte"; break;
            case Type.CHAR: owner = "java/lang/Character"; break;
            case Type.SHORT: owner = "java/lang/Short"; break;
            case Type.INT: owner = "java/lang/Integer"; break;
            case Type.LONG: owner = "java/lang/Long"; break;
            case Type.FLOAT: owner = "java/lang/Float"; break;
            case Type.DOUBLE: owner = "java/lang/Double"; break;
            default: return;
        }
        l.add(new MethodInsnNode(INVOKESTATIC, owner, "valueOf", "(" + t.getDescriptor() + ")L" + owner + ";", false));
    }

    private static void unbox(InsnList l, Type t) {
        String fn;
        switch (t.getSort()) {
            case Type.BOOLEAN: fn = "toBoolean"; break;
            case Type.BYTE: fn = "toByte"; break;
            case Type.CHAR: fn = "toChar"; break;
            case Type.SHORT: fn = "toShort"; break;
            case Type.INT: fn = "toInt"; break;
            case Type.LONG: fn = "toLong"; break;
            case Type.FLOAT: fn = "toFloat"; break;
            case Type.DOUBLE: fn = "toDouble"; break;
            default:
                if (!t.getInternalName().equals("java/lang/Object")) l.add(new TypeInsnNode(CHECKCAST, t.getInternalName()));
                return;
        }
        l.add(new MethodInsnNode(INVOKESTATIC, HOOKS, fn, "(Ljava/lang/Object;)" + t.getDescriptor(), false));
    }

    private static AbstractInsnNode push(int v) {
        if (v >= -1 && v <= 5) return new InsnNode(ICONST_0 + v);
        if (v >= Byte.MIN_VALUE && v <= Byte.MAX_VALUE) return new IntInsnNode(BIPUSH, v);
        return new IntInsnNode(SIPUSH, v);
    }

    /** Stack map frames without loading classes: supertypes are read from the class files themselves. */
    private static final class SafeWriter extends ClassWriter {
        SafeWriter(int flags) { super(flags); }

        @Override
        protected String getCommonSuperClass(String a, String b) {
            if (a.equals(b)) return a;
            List<String> chain = new ArrayList<>();
            for (String t = a; t != null; t = superOf(t)) chain.add(t);
            for (String t = b; t != null; t = superOf(t)) if (chain.contains(t)) return t;
            return "java/lang/Object";
        }

        static String superOf(String name) {
            if (name.equals("java/lang/Object")) return null;
            try {
                byte[] bytes = null;
                String raw = unmap(name);
                try {
                    bytes = Launch.classLoader.getClassBytes(raw.replace('/', '.'));
                } catch (Throwable ignored) { }
                if (bytes == null) {
                    try (InputStream in = ClassLoader.getSystemResourceAsStream(name + ".class")) {
                        if (in != null) {
                            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                            byte[] buf = new byte[8192];
                            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                            bytes = out.toByteArray();
                        }
                    }
                }
                if (bytes == null) return "java/lang/Object";
                ClassReader r = new ClassReader(bytes);
                if ((r.getAccess() & ACC_INTERFACE) != 0) return "java/lang/Object";
                String sup = r.getSuperName();
                return sup == null ? null : map(sup);
            } catch (Throwable t) {
                return "java/lang/Object";
            }
        }

        private static String unmap(String name) {
            try {
                return net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper.INSTANCE.unmap(name);
            } catch (Throwable t) {
                return name;
            }
        }

        private static String map(String name) {
            try {
                return net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper.INSTANCE.map(name);
            } catch (Throwable t) {
                return name;
            }
        }
    }
}
