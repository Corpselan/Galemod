package gale.devtest;

import gale.easy.ScriptRemap;
import gale.easy.boot.Names;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import javax.tools.*;
import java.io.File;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Offline check of scripts with their own classes in the released game: a script that defines a GuiScreen subclass
 * (overriding drawScreen / initGui, using inherited fields) and a helper class touching the player is compiled against
 * the bundled readable API (mc-api.jar) only, then remapped against the game as it runs released (the SRG-named jar).
 * Every Minecraft member it uses must exist under that name, and its overrides must carry the game's SRG names.
 * {@code java ScriptRemapTest <mc-api.jar> <srg jar> <gale classes dir>}
 */
public final class ScriptRemapTest implements Opcodes {
    private static int passed, failed;

    private ScriptRemapTest() { }

    static final String SOURCE = String.join("\n",
        "import gale.easy.GaleScript;",
        "import net.minecraft.client.Minecraft;",
        "import net.minecraft.client.gui.GuiScreen;",
        "import net.minecraft.client.gui.GuiButton;",
        "import net.minecraft.entity.player.EntityPlayer;",
        "import java.util.*;",
        "public final class RemapProbe extends GaleScript {",
        "    static final class Screen extends GuiScreen {",
        "        int drawn;",
        "        @Override public void initGui() { buttonList.clear(); buttonList.add(new GuiButton(0, width / 2 - 50, height / 2, 100, 20, \"ok\")); }",
        "        @Override public void drawScreen(int x, int y, float pt) { drawn++; drawDefaultBackground(); fontRendererObj.drawString(\"hi\", width / 2, height / 2, -1); super.drawScreen(x, y, pt); }",
        "        @Override protected void actionPerformed(GuiButton b) { mc.displayGuiScreen(null); }",
        "        @Override public boolean doesGuiPauseGame() { return false; }",
        "    }",
        "    final class Helper implements Runnable {",
        "        public void run() {",
        "            Minecraft mc = Minecraft.getMinecraft();",
        "            EntityPlayer p = mc.thePlayer;",
        "            if (p != null) { p.setSprinting(true); double h = p.getHealth() + p.posX; p.motionY += 0.0; }",
        "            Runnable r = () -> mc.displayGuiScreen(new Screen());",
        "        }",
        "    }",
        "    @Override public void onTick() { new Helper().run(); }",
        "}");

    public static void main(String[] args) throws Exception {
        String stubs = args[0], srg = args[1], gale = args[2];
        Path out = Files.createTempDirectory("remap-probe");
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diag = new DiagnosticCollector<>();
        JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///RemapProbe.java"), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignore) { return SOURCE; }
        };
        // only the readable API and Gale: no MCP-named Minecraft on the classpath, as in the released game
        List<String> options = Arrays.asList("-proc:none", "-source", "8", "-target", "8", "-classpath", stubs + File.pathSeparator + gale, "-d", out.toString());
        boolean ok;
        try (StandardJavaFileManager fm = javac.getStandardFileManager(diag, Locale.ROOT, StandardCharsets.UTF_8)) {
            ok = Boolean.TRUE.equals(javac.getTask(null, fm, diag, options, null, Collections.singletonList(file)).call());
        }
        for (Diagnostic<?> d : diag.getDiagnostics()) if (d.getKind() == Diagnostic.Kind.ERROR) System.out.println("  " + d.getMessage(Locale.ROOT));
        check("a script with its own GuiScreen subclass compiles against the bundled readable API", ok);
        if (!ok) { summary(); return; }

        Map<String, byte[]> classes = new HashMap<>();
        for (Path p : (Iterable<Path>) Files.walk(out)::iterator) {
            if (!p.toString().endsWith(".class")) continue;
            String rel = out.relativize(p).toString().replace(File.separatorChar, '/');
            classes.put(rel.substring(0, rel.length() - 6), Files.readAllBytes(p));
        }
        check("it defines its own classes (script, screen, helper, lambda host)", classes.size() >= 3);
        Jar game = new Jar(srg);
        ScriptRemap remap = new ScriptRemap(classes, game);
        Map<String, ClassNode> remapped = new HashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            ClassNode n = new ClassNode();
            new ClassReader(remap.remap(e.getValue())).accept(n, 0);
            remapped.put(e.getKey(), n);
        }
        ClassNode screen = remapped.get("RemapProbe$Screen");
        Set<String> names = new HashSet<>();
        for (MethodNode m : screen.methods) names.add(m.name + m.desc);
        check("the screen's overrides carry the game's names (drawScreen → func_73863_a, initGui → func_73866_w_)",
            names.contains("func_73863_a(IIF)V") && names.contains("func_73866_w_()V") && names.contains("func_73868_f()Z") && names.contains("func_146284_a(Lnet/minecraft/client/gui/GuiButton;)V"));
        int refs = 0, missing = 0;
        List<String> bad = new ArrayList<>();
        for (ClassNode n : remapped.values()) {
            for (MethodNode m : n.methods) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i instanceof FieldInsnNode) {
                        FieldInsnNode f = (FieldInsnNode) i;
                        if (f.owner.startsWith("java/") || f.owner.startsWith("gale/")) continue;
                        refs++;
                        if (!game.hasField(f.owner, f.name, remapped)) { missing++; bad.add(f.owner + "." + f.name); }
                    } else if (i instanceof MethodInsnNode) {
                        MethodInsnNode mi = (MethodInsnNode) i;
                        if (mi.owner.startsWith("java/") || mi.owner.startsWith("gale/")) continue;
                        refs++;
                        if (!game.hasMethod(mi.owner, mi.name, mi.desc, remapped)) { missing++; bad.add(mi.owner + "." + mi.name + mi.desc); }
                    }
                }
            }
        }
        System.out.println("  " + refs + " Minecraft member references" + (bad.isEmpty() ? "" : ", missing: " + bad));
        check("every Minecraft field and method it uses exists in the released game under the remapped name", refs > 10 && missing == 0);
        summary();
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
        if (ok) passed++; else failed++;
    }

    private static void summary() {
        System.out.println("Script remap: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** The released game's classes, read from the SRG-named jar. */
    static final class Jar implements ScriptRemap.Lookup {
        final Map<String, ClassNode> classes = new HashMap<>();

        Jar(String path) throws Exception {
            try (ZipFile z = new ZipFile(path)) {
                for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                    ZipEntry en = e.nextElement();
                    if (!en.getName().endsWith(".class")) continue;
                    ClassNode n = new ClassNode();
                    new ClassReader(McApiStubs.read(z.getInputStream(en))).accept(n, ClassReader.SKIP_CODE);
                    classes.put(n.name, n);
                }
            }
        }

        @Override public String[] supers(String cls) {
            ClassNode n = classes.get(cls);
            if (n == null) return cls.startsWith("java/") ? new String[]{cls.equals("java/lang/Object") ? null : "java/lang/Object"} : null;
            List<String> s = new ArrayList<>();
            if (n.superName != null) s.add(n.superName);
            s.addAll(n.interfaces);
            return s.toArray(new String[0]);
        }

        @Override public String method(String cls, String name, String desc) {
            ClassNode n = classes.get(cls);
            if (n == null) return null;
            for (MethodNode m : n.methods) if ((m.name.equals(name) || Names.mcp(m.name).equals(name)) && m.desc.equals(desc)) return m.name;
            return null;
        }

        @Override public String field(String cls, String name) {
            ClassNode n = classes.get(cls);
            if (n == null) return null;
            for (FieldNode f : n.fields) if (f.name.equals(name) || Names.mcp(f.name).equals(name)) return f.name;
            return null;
        }

        /** The JVM's resolution: the member under exactly this name somewhere up the hierarchy (script classes too). */
        boolean hasMethod(String cls, String name, String desc, Map<String, ClassNode> own) {
            Deque<String> q = new ArrayDeque<>(Collections.singleton(cls));
            Set<String> seen = new HashSet<>();
            while (!q.isEmpty()) {
                String c = q.poll();
                if (c == null || !seen.add(c)) continue;
                ClassNode n = own.containsKey(c) ? own.get(c) : classes.get(c);
                if (n == null) { if (c.startsWith("java/")) return true; continue; }
                for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
                q.add(n.superName);
                q.addAll(n.interfaces);
            }
            return false;
        }

        boolean hasField(String cls, String name, Map<String, ClassNode> own) {
            Deque<String> q = new ArrayDeque<>(Collections.singleton(cls));
            Set<String> seen = new HashSet<>();
            while (!q.isEmpty()) {
                String c = q.poll();
                if (c == null || !seen.add(c)) continue;
                ClassNode n = own.containsKey(c) ? own.get(c) : classes.get(c);
                if (n == null) continue;
                for (FieldNode f : n.fields) if (f.name.equals(name)) return true;
                q.add(n.superName);
                q.addAll(n.interfaces);
            }
            return false;
        }
    }
}
