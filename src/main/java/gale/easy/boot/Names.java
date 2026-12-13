package gale.easy.boot;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Minecraft's member names: the released game runs with SRG names (field_70165_t, func_71410_x), the development
 * environment and scripts use the readable MCP ones (posX, getMinecraft). The bundled table maps SRG to MCP. Plain Java
 * only: this is used while the game boots, before Minecraft's classes are loaded.
 */
public final class Names {
    private static volatile Map<String, String> table;

    private Names() { }

    /** The readable name of a runtime member name ("field_70165_t" → "posX"); other names as they are. */
    public static String mcp(String runtime) {
        if (runtime == null || !runtime.startsWith("field_") && !runtime.startsWith("func_")) return runtime;
        String n = table().get(runtime);
        return n == null ? runtime : n;
    }

    public static Map<String, String> table() {
        Map<String, String> m = table;
        if (m != null) return m;
        synchronized (Names.class) {
            if (table != null) return table;
            Map<String, String> out = new HashMap<>(20000);
            try (InputStream in = Names.class.getResourceAsStream("/assets/galemod/script/srg_names.txt.gz")) {
                if (in != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8));
                    for (String line; (line = r.readLine()) != null; ) {
                        int tab = line.indexOf('\t');
                        if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1));
                    }
                }
            } catch (Exception e) {
                System.err.println("[Gale] script name table could not be read: " + e);
            }
            return table = out;
        }
    }

    /** Whether the game runs with SRG names (the released jar) rather than the development environment's MCP names. */
    public static boolean obfuscated() {
        try {
            Object deobf = net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment");
            return deobf instanceof Boolean && !(Boolean) deobf;
        } catch (Throwable t) {
            return false;
        }
    }
}
