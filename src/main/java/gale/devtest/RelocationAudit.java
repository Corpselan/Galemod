package gale.devtest;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Offline check of the release jar: shadow relocates libraries (org.apache.commons, com.google.gson...) in Gale's own
 * classes too, so a Gale class that overrides or calls a Minecraft / Forge method whose signature has such a type
 * no longer matches the game in the released mod (AbstractMethodError / NoSuchMethodError). Lists every such place.
 * {@code java RelocationAudit <mod jar> <game jars, path-separated>}: the shadow jar against the compile class path
 * (readable names), or the release jar against an SRG game jar. Fails (exit 1) when it finds a problem.
 */
public final class RelocationAudit {
    private static final String RELOCATED = "gale/lib/";

    private RelocationAudit() { }

    public static void main(String[] args) throws Exception {
        Map<String, ClassNode> mod = read(args[0], true, false), game = new HashMap<>();
        for (String jar : args[1].split(java.io.File.pathSeparator)) {
            if (jar.endsWith(".jar") && new java.io.File(jar).isFile()) game.putAll(read(jar, false, true));
        }
        List<String> problems = new ArrayList<>();
        // the game's own classes never belong in the mod jar (a packed .jar resource gets unpacked by shadow)
        int bundled = 0;
        for (String n : mod.keySet()) if (isGame(n)) bundled++;
        if (bundled > 0) problems.add("bundle " + bundled + " Minecraft / Forge classes are inside the mod jar");
        for (ClassNode c : mod.values()) {
            if (!c.name.startsWith("gale/") || c.name.startsWith(RELOCATED)) continue;
            // calls into the game with a relocated type in the signature
            for (MethodNode m : c.methods) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    String owner = null, desc = null, name = null;
                    if (i instanceof MethodInsnNode) { owner = ((MethodInsnNode) i).owner; desc = ((MethodInsnNode) i).desc; name = ((MethodInsnNode) i).name; }
                    else if (i instanceof FieldInsnNode) { owner = ((FieldInsnNode) i).owner; desc = ((FieldInsnNode) i).desc; name = ((FieldInsnNode) i).name; }
                    if (owner != null && isGame(owner) && desc.contains(RELOCATED))
                        problems.add("call   " + c.name + "." + m.name + " -> " + owner + "." + name + desc);
                }
                // overrides of game methods whose signature got relocated
                if (m.desc.contains(RELOCATED) && !m.name.startsWith("<")) {
                    String original = m.desc.replace("gale/lib/browser/commons/", "org/apache/commons/").replace("gale/lib/browser/gson/", "com/google/gson/");
                    String where = overrides(c, m.name, original, mod, game);
                    if (where != null) problems.add("override " + c.name + "." + m.name + m.desc + "  (should match " + where + ")");
                }
            }
        }
        for (String p : problems) System.out.println(p);
        System.out.println("relocation problems: " + problems.size() + " (" + game.size() + " game classes checked against)");
        if (!problems.isEmpty()) System.exit(1);
    }

    private static boolean isGame(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("net/minecraftforge/");
    }

    /** The game type (up the hierarchy) declaring this method with the library's own types, or null. */
    private static String overrides(ClassNode c, String name, String desc, Map<String, ClassNode> mod, Map<String, ClassNode> game) {
        Deque<String> q = new ArrayDeque<>();
        if (c.superName != null) q.add(c.superName);
        q.addAll(c.interfaces);
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String n = q.poll();
            if (n == null || !seen.add(n)) continue;
            ClassNode s = game.containsKey(n) ? game.get(n) : mod.get(n);
            if (s == null) continue;
            if (game.containsKey(n)) for (MethodNode m : s.methods) if (m.name.equals(name) && m.desc.equals(desc)) return n;
            if (s.superName != null) q.add(s.superName);
            q.addAll(s.interfaces);
        }
        return null;
    }

    private static Map<String, ClassNode> read(String path, boolean code, boolean gameOnly) throws Exception {
        Map<String, ClassNode> out = new HashMap<>();
        try (ZipFile z = new ZipFile(path)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry en = e.nextElement();
                if (!en.getName().endsWith(".class") || en.getName().contains("META-INF")) continue;
                if (gameOnly && !isGame(en.getName())) continue;
                ClassNode n = new ClassNode();
                new ClassReader(McApiStubs.read(z.getInputStream(en))).accept(n, code ? ClassReader.SKIP_FRAMES : ClassReader.SKIP_CODE);
                out.put(n.name, n);
            }
        }
        return out;
    }
}
