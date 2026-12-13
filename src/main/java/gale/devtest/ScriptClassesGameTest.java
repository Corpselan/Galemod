package gale.devtest;

import gale.Gale;
import gale.easy.EasyScripts;
import gale.module.Module;
import net.minecraft.client.Minecraft;

/**
 * Scripts with their own classes and hooks into the game's methods, in a world: a hand-written Java script defines a
 * GuiScreen of its own and opens it (its overrides run), hooks EntityPlayerSP.sendChatMessage at its start (cancels one
 * message, rewrites another's argument) and Minecraft.getVersion at its return (changes the value). The hooks are in
 * galemod/easy-scripts/.boot-hooks.json before the game starts (a new hook works from the next start).
 */
final class ScriptClassesGameTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    static final String NAME = "ClassProbe";
    static final String CHAT = "net.minecraft.client.entity.EntityPlayerSP#sendChatMessage@head";
    static final String VERSION = "net.minecraft.client.Minecraft#getVersion@return";
    private static boolean saved, enabled;
    private static String error;

    static final String SOURCE = String.join("\n",
        "import gale.easy.GaleScript;",
        "import gale.easy.ScriptSetting;",
        "import net.minecraft.client.Minecraft;",
        "import net.minecraft.client.gui.GuiScreen;",
        "import java.util.*;",
        "",
        "public final class ClassProbe extends GaleScript {",
        "    static int drawn, inits, ticks;",
        "    static String cancelled = \"\", sent = \"\";",
        "    /** A screen of the script's own. */",
        "    public static final class Screen extends GuiScreen {",
        "        @Override public void initGui() { inits++; }",
        "        @Override public void drawScreen(int x, int y, float pt) { drawn++; drawDefaultBackground(); fontRendererObj.drawString(\"ClassProbe\", width / 2 - 25, height / 2, -1); }",
        "        @Override public boolean doesGuiPauseGame() { return false; }",
        "    }",
        "    @Override public List<ScriptSetting> settings() { return Arrays.asList(ScriptSetting.text(\"Out\", \"\")); }",
        "    @Override public Set<String> events() { return new HashSet<>(Arrays.asList(\"hook\", \"tick\", \"packetSend\")); }",
        "    @Override public void onLoad() {",
        "        api(\"script:hook\", \"net.minecraft.client.entity.EntityPlayerSP\", \"sendChatMessage\", \"head\");",
        "        api(\"script:hook\", \"Minecraft\", \"getVersion\", \"return\");",
        "    }",
        "    @Override public void onTick() {",
        "        Minecraft mc = Minecraft.getMinecraft();",
        "        ticks++;",
        "        if (ticks == 10) mc.displayGuiScreen(new Screen());",
        "        if (ticks == 40 && mc.currentScreen instanceof Screen) mc.displayGuiScreen(null);",
        "        api(\"util:setSetting\", \"ClassProbe\", \"Out\", drawn + \"|\" + inits + \"|\" + cancelled + \"|\" + sent + \"|\" + mc.getVersion()",
        "            + \"|\" + text(api(\"script:hookStatus\", \"" + CHAT + "\")) + \"|\" + text(api(\"script:hookStatus\", \"" + VERSION + "\")));",
        "    }",
        "    @Override public void onEvent(String event) {",
        "        if (event.equals(\"packetSend\")) {",
        "            Object p = api(\"packet:current\");",
        "            if (text(api(\"packet:name\", p)).equals(\"C01PacketChatMessage\")) sent = text(api(\"java:get\", p, \"message\"));",
        "            return;",
        "        }",
        "        String hook = text(event(\"hook\"));",
        "        if (hook.contains(\"sendChatMessage\")) {",
        "            String msg = text(event(\"arg0\"));",
        "            if (msg.startsWith(\"!cancel\")) { cancelled = msg; editEvent(\"cancelled\", true); }",
        "            else if (msg.startsWith(\"!rewrite\")) editEvent(\"arg0\", \"!rewritten\");",
        "        }",
        "        if (hook.contains(\"getVersion\")) editEvent(\"returnValue\", \"hooked-\" + text(event(\"returnValue\")));",
        "    }",
        "}");

    private ScriptClassesGameTest() { }

    static void phases() {
        DevTest.PHASES.add(new DevTest.Phase("Scripts: own classes and hooks into game methods", 160, () -> {
            saved = enabled = false;
            error = null;
            try {
                EasyScripts.store().saveJava(NAME, SOURCE, EasyScripts.store().names().contains(NAME) ? EasyScripts.store().read(NAME).revision : "");
                EasyScripts.reload();
                saved = true;
            } catch (Exception e) {
                error = e.toString();
            }
        }, t -> {
            Module m = Gale.modules().get(NAME);
            if (saved && !enabled && m != null) {
                m.setEnabled(true);
                enabled = true;
            }
            if (!enabled || mc.thePlayer == null) return;
            if (t == 100) mc.thePlayer.sendChatMessage("!cancel me");
            if (t == 110) mc.thePlayer.sendChatMessage("!rewrite this");
        }, () -> {
            Module m = Gale.modules().get(NAME);
            DevTest.check("a Java script with classes of its own compiles and loads", error == null && m != null, error);
            if (m == null) return;
            String out = String.valueOf(m.getSetting("Out").getValue());
            String[] p = out.split("\\|", -1);
            boolean ok = p.length == 7;
            DevTest.check("its own GuiScreen subclass opens and its overrides run (initGui, drawScreen)", ok && num(p[1]) >= 1 && num(p[0]) > 5, out);
            DevTest.check("the hook into EntityPlayerSP.sendChatMessage is put in as the game starts", ok && p[5].equals("applied"), out);
            DevTest.check("a head hook cancels the method (the message never goes out)", ok && p[2].equals("!cancel me") && !p[3].startsWith("!cancel"), out);
            DevTest.check("a head hook changes an argument (the message goes out rewritten)", ok && p[3].equals("!rewritten"), out);
            DevTest.check("a return hook changes the value (Minecraft.getVersion)", ok && p[6].equals("applied") && p[4].startsWith("hooked-") && mc.getVersion().startsWith("hooked-"), out);
            m.setEnabled(false);
        }));
    }

    private static double num(String s) {
        try {
            return Double.parseDouble(s);
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }
}
