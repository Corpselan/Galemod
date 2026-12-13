package gale.devtest;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Offline tool: Minecraft and Forge's API with readable (MCP) names, method bodies left out, for compiling scripts
 * in the released game (which runs with SRG names). {@code java McApiStubs <mcp-named jar> <out.jar>}
 */
public final class McApiStubs implements Opcodes {
    private McApiStubs() { }

    public static void main(String[] args) throws Exception {
        int classes = 0;
        try (ZipFile in = new ZipFile(args[0]); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            out.setLevel(9);
            for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || !(name.startsWith("net/minecraft/") || name.startsWith("net/minecraftforge/"))) continue;
                byte[] bytes = read(in.getInputStream(entry));
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if ((node.access & ACC_SYNTHETIC) != 0 && node.name.contains("$")) continue; // switch maps
                for (Iterator<FieldNode> it = node.fields.iterator(); it.hasNext(); ) {
                    FieldNode f = it.next();
                    if ((f.access & (ACC_PRIVATE | ACC_SYNTHETIC)) != 0) it.remove();
                }
                for (Iterator<MethodNode> it = node.methods.iterator(); it.hasNext(); ) {
                    MethodNode m = it.next();
                    if ((m.access & ACC_PRIVATE) != 0 && !m.name.equals("<init>") || (m.access & ACC_SYNTHETIC) != 0 && (m.access & ACC_BRIDGE) == 0 || m.name.equals("<clinit>")) {
                        it.remove();
                        continue;
                    }
                    if ((m.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) continue;
                    m.instructions = new InsnList();
                    m.instructions.add(new InsnNode(ACONST_NULL));
                    m.instructions.add(new InsnNode(ATHROW));
                    m.tryCatchBlocks.clear();
                    m.localVariables = null;
                    m.maxStack = 1;
                    m.maxLocals = 32;
                }
                ClassWriter w = new ClassWriter(0);
                node.accept(w);
                out.putNextEntry(new ZipEntry(name));
                out.write(w.toByteArray());
                out.closeEntry();
                classes++;
            }
        }
        System.out.println("stub classes: " + classes);
    }

    static byte[] read(InputStream in) throws java.io.IOException {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = s.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
