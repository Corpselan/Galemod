package gale.devtest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gale.Gale;
import gale.easy.EasyScripts;
import gale.module.Module;
import net.minecraft.client.Minecraft;

/**
 * The powerful script features, in a world: a block project that registers its own module (with a setting) and a
 * chat command as it loads, runs timers, shares data and calls a block through script:callScript, hooks Augustus's
 * engine events (click, tick, motion with a getter field), reaches game objects through the Java blocks (field,
 * static method, constructor + method, field write), and holds and releases a packet. Plus the separate BlockDebug.
 */
final class ScriptPowerGameTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "PowerBlocksTest";
    private static final String SUB = "PowerSub";
    private static boolean saved, enabled;
    private static int activeTicks, screenTicks;
    private static String error;

    private ScriptPowerGameTest() { }

    private static JsonObject node(String op, Object... kv) {
        JsonObject n = new JsonObject();
        n.addProperty("op", op);
        JsonObject args = new JsonObject();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            Object v = kv[i + 1];
            if (v instanceof JsonObject) args.add((String) kv[i], (JsonObject) v);
            else if (v instanceof Number) args.addProperty((String) kv[i], (Number) v);
            else if (v instanceof Boolean) args.addProperty((String) kv[i], (Boolean) v);
            else args.addProperty((String) kv[i], String.valueOf(v));
        }
        n.add("args", args);
        return n;
    }

    private static JsonObject get(String var) { return node("get", "name", var); }

    private static JsonObject set(String var, Object value) { return node("set", "name", var, "value", value); }

    private static JsonObject join(Object... parts) {
        JsonObject acc = null;
        for (Object p : parts) {
            Object v = p instanceof String && ((String) p).startsWith("$") ? get(((String) p).substring(1)) : p;
            acc = acc == null ? node("join", "a", "", "b", v) : node("join", "a", acc, "b", v);
        }
        return acc;
    }

    private static JsonArray body(JsonObject... nodes) {
        JsonArray a = new JsonArray();
        for (JsonObject n : nodes) a.add(n);
        return a;
    }

    private static JsonObject stack(String event, JsonArray body) {
        JsonObject s = new JsonObject();
        s.addProperty("event", event);
        s.add("body", body);
        s.addProperty("x", 35);
        s.addProperty("y", 35);
        return s;
    }

    private static JsonObject ifThen(JsonObject condition, JsonArray then) {
        JsonObject n = node("if", "condition", condition);
        n.add("body", then);
        n.add("otherwise", new JsonArray());
        return n;
    }

    static JsonObject project() {
        JsonObject player = node("api:java:player");
        JsonArray stacks = new JsonArray();
        stacks.add(stack("load", body(
            node("do:script:module", "a0", SUB, "a1", "RENDER", "a2", "脚本注册的模块"),
            node("do:script:moduleNumber", "a0", SUB, "a1", "Amount", "a2", 3, "a3", 0, "a4", 10, "a5", 1),
            node("do:script:command", "a0", "powertest", "a1", "测试命令"),
            set("loaded", 1))));
        stacks.add(stack("enable", body(
            node("do:script:after", "a0", 5, "a1", "Bump"),
            node("do:script:every", "a0", 2, "a1", "Count"),
            node("do:script:share", "a0", "powerKey", "a1", 42))));
        stacks.add(stack("augClick", body(node("change", "name", "augClicks", "value", 1))));
        stacks.add(stack("augTick", body(node("change", "name", "augTicks", "value", 1))));
        stacks.add(stack("augMotion", body(set("motionYaw", node("event", "name", "yaw")))));
        stacks.add(stack("command", body(set("cmdArgs", node("event", "name", "args")))));
        stacks.add(stack("moduleEnable", body(set("subOn", node("event", "name", "module")))));
        stacks.add(stack("packetSend", body(ifThen(
            node("eq", "a", node("api:packet:name", "a0", node("api:packet:current")), "b", "C0APacketAnimation"),
            body(node("do:packet:hold"), node("change", "name", "heldSeen", "value", 1))))));
        stacks.add(stack("tick", body(
            set("px", node("api:java:get", "a0", player, "a1", "posX")),
            set("fps", node("api:java:callStatic", "a0", "Minecraft", "a1", "getDebugFPS")),
            set("bpY", node("api:java:call", "a0", node("api:java:new", "a0", "BlockPos", "a1", 1, "a2", 2, "a3", 3), "a1", "getY")),
            node("do:java:set", "a0", player, "a1", "fallDistance", "a2", 0.5),
            set("fall", node("api:java:get", "a0", player, "a1", "fallDistance")),
            set("shared", node("api:script:shared", "a0", "powerKey")),
            set("twice", node("api:script:callScript", "a0", NAME, "a1", "Twice", "a2", 21)),
            set("amount", node("api:util:getSetting", "a0", SUB, "a1", "Amount")),
            node("do:util:setSetting", "a0", NAME, "a1", "Out", "a2", join(
                "$loaded", "|", "$bumped", "|", "$counted", "|", "$shared", "|", "$twice", "|", "$augClicks", "|", "$augTicks", "|",
                "$motionYaw", "|", "$px", "|", "$bpY", "|", "$fall", "|", "$cmdArgs", "|", "$subOn", "|", "$amount", "|",
                "$heldSeen", "|", "$released", "|", "$fps"))))) ;
        JsonArray functions = new JsonArray();
        functions.add(function("Bump", "void", null, body(set("bumped", 1)), null));
        functions.add(function("Count", "void", null, body(
            node("change", "name", "counted", "value", 1),
            ifThen(node("gt", "a", node("api:packet:held"), "b", 0), body(node("do:packet:release"), node("change", "name", "released", "value", 1)))), null));
        functions.add(function("Twice", "number", "n", body(), node("mul", "a", node("argument", "name", "n"), "b", 2)));
        JsonObject setting = new JsonObject();
        setting.addProperty("name", "Out");
        setting.addProperty("type", "text");
        setting.addProperty("value", "");
        JsonArray settings = new JsonArray();
        settings.add(setting);
        JsonObject p = new JsonObject();
        p.addProperty("version", 1);
        p.addProperty("title", NAME);
        p.addProperty("category", "SCRIPTS");
        p.add("settings", settings);
        p.add("functions", functions);
        p.add("stacks", stacks);
        return p;
    }

    private static JsonObject function(String name, String type, String param, JsonArray body, JsonObject result) {
        JsonObject f = new JsonObject();
        f.addProperty("name", name);
        f.addProperty("returnType", type);
        JsonArray params = new JsonArray();
        if (param != null) {
            JsonObject p = new JsonObject();
            p.addProperty("name", param);
            p.addProperty("type", "number");
            params.add(p);
        }
        f.add("parameters", params);
        f.add("body", body);
        if (result != null) f.add("result", result);
        return f;
    }

    static void phases() {
        DevTest.PHASES.add(new DevTest.Phase("Scripts: modules, commands, timers, engine hooks, Java, packets", 260, () -> {
            saved = enabled = false;
            activeTicks = screenTicks = 0;
            error = null;
            try {
                EasyScripts.store().save(NAME, project(), EasyScripts.store().names().contains(NAME) ? EasyScripts.store().read(NAME).revision : "");
                EasyScripts.reload();
                saved = true;
            } catch (Exception e) {
                error = e.toString();
            }
            Module debug = Gale.modules().get("BlockDebug");
            if (debug != null) debug.setEnabled(true);
        }, t -> {
            Module m = Gale.modules().get(NAME);
            if (saved && !enabled && m != null) {
                m.setEnabled(true);
                enabled = true;
            }
            if (!enabled || mc.thePlayer == null) return;
            if (gale.engine.EngineSetup.isActive()) activeTicks++;
            if (mc.currentScreen != null) screenTicks++;
            if (t == 120) mc.thePlayer.sendChatMessage(".powertest alpha beta");
            if (t == 130) {
                Module sub = Gale.modules().get(SUB);
                if (sub != null) sub.setEnabled(true);
            }
            if (t == 140 || t == 150) mc.thePlayer.swingItem();
        }, () -> {
            Module m = Gale.modules().get(NAME);
            DevTest.check("the powerful block project compiles and loads", error == null && m != null, error);
            Module debug = Gale.modules().get("BlockDebug");
            DevTest.check("BlockDebug is a module of its own (AutoBlock untouched)", debug != null && debug.isEnabled(), "");
            if (debug != null) debug.setEnabled(false);
            if (m == null) return;
            String out = String.valueOf(m.getSetting("Out").getValue());
            String[] p = out.split("\\|", -1);
            boolean ok = p.length == 17;
            DevTest.check("the script registered its own module and setting on load", ok && p[0].equals("1") && Gale.modules().get(SUB) != null && p[13].equals("3"), out);
            DevTest.check("timers: after 5 ticks once, every 2 ticks", ok && p[1].equals("1") && num(p[2]) > 20, out);
            DevTest.check("shared data and calling a block through script:callScript", ok && p[3].equals("42") && p[4].equals("42"), out);
            DevTest.check("Augustus engine events reach the script (click, tick)", ok && num(p[5]) > 10 && num(p[6]) > 10, out
                + " | engine active " + gale.engine.EngineSetup.isActive() + ", click hooked " + gale.easy.EngineTap.WANTED[7]
                + ", active ticks " + activeTicks + ", ticks with a screen " + screenTicks + ", screen " + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
            DevTest.check("an engine event's getter field (EventMotion yaw)", ok && !p[7].isEmpty() && Math.abs(num(p[7]) - mc.thePlayer.rotationYaw) < 360, out);
            DevTest.check("Java blocks: player field, constructor + method, field write, static method", ok
                && Math.abs(num(p[8]) - mc.thePlayer.posX) < 2 && p[9].equals("2") && Math.abs(num(p[10]) - 0.5) < 1e-6 && num(p[16]) >= 0, out);
            DevTest.check("a chat command reaches the script (.powertest alpha beta)", ok && p[11].equals("alpha beta"), out);
            DevTest.check("switching the script's module fires moduleEnable", ok && p[12].equals(SUB), out);
            DevTest.check("packets held in the send event and released by a timer", ok && num(p[14]) >= 1 && num(p[15]) >= 1, out);
            Module sub = Gale.modules().get(SUB);
            if (sub != null) sub.setEnabled(false);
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
