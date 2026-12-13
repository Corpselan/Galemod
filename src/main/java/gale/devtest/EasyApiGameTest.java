package gale.devtest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import gale.Gale;
import gale.easy.EasyApi;
import gale.easy.EasyGenerator;
import gale.easy.EasyScripts;
import gale.module.Module;
import gale.script.Functions;
import net.minecraft.client.Minecraft;

/**
 * Block scripts can call every API of the client: a block project that reads the player through Raven B4's API
 * (client.getPlayer, Entity.getHealth / getPosition, Vec3's field), builds a Vec3, calls Gale's functions (version,
 * help), counts a list, sets its own setting and watches packets going out. Saved, compiled and run in the world.
 */
final class EasyApiGameTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "ApiBlocksTest";
    private static boolean saved, enabled;
    private static String error;

    private EasyApiGameTest() { }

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

    private static JsonObject join(Object... parts) {
        JsonObject acc = null;
        for (Object p : parts) {
            Object v = p instanceof String && ((String) p).startsWith("$") ? node("get", "name", ((String) p).substring(1)) : p;
            acc = acc == null ? node("join", "a", "", "b", v) : node("join", "a", acc, "b", v);
        }
        return acc;
    }

    private static JsonObject project() {
        JsonObject player = node("api:b4:client.getPlayer()");
        JsonArray tick = new JsonArray();
        tick.add(node("set", "name", "h", "value", node("api:b4m:Entity.getHealth()", "a0", player)));
        tick.add(node("set", "name", "x", "value", node("api:b4f:Vec3.x", "a0", node("api:b4m:Entity.getPosition()", "a0", player))));
        tick.add(node("set", "name", "vy", "value", node("api:b4f:Vec3.y", "a0", node("api:b4new:Vec3(double,double,double)", "a0", 1, "a1", 2, "a2", 3))));
        tick.add(node("set", "name", "ver", "value", node("api:gale:version")));
        tick.add(node("set", "name", "n", "value", node("api:util:size", "a0", node("api:gale:help"))));
        tick.add(node("do:util:setSetting", "a0", NAME, "a1", "Out", "a2", join("$h", "|", "$x", "|", "$vy", "|", "$ver", "|", "$n", "|", "$sent")));
        JsonObject ifC03 = node("if", "condition", node("contains", "a", node("event", "name", "packetName"), "b", "C03"));
        JsonArray then = new JsonArray();
        then.add(node("set", "name", "sent", "value", 1));
        ifC03.add("body", then);
        ifC03.add("otherwise", new JsonArray());
        JsonArray send = new JsonArray();
        send.add(ifC03);
        JsonArray stacks = new JsonArray();
        stacks.add(stack("tick", tick));
        stacks.add(stack("packetSend", send));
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
        p.add("functions", new JsonArray());
        p.add("stacks", stacks);
        return p;
    }

    private static JsonObject stack(String event, JsonArray body) {
        JsonObject s = new JsonObject();
        s.addProperty("event", event);
        s.add("body", body);
        s.addProperty("x", 35);
        s.addProperty("y", 35);
        return s;
    }

    static void phases() {
        DevTest.PHASES.add(new DevTest.Phase("Engine block scripts call the client's whole API", 400, () -> {
            saved = enabled = false;
            error = null;
            try {
                JsonObject catalog = EasyApi.catalog();
                DevTest.check("the block catalog lists Gale's functions and Raven B4's API",
                    catalog.getAsJsonArray("gale").size() == Functions.all().size() && catalog.getAsJsonArray("b4").size() > 300,
                    catalog.getAsJsonArray("gale").size() + " Gale functions, " + catalog.getAsJsonArray("b4").size() + " B4 members");
                boolean rejected;
                try {
                    JsonObject bad = project();
                    bad.getAsJsonArray("stacks").get(0).getAsJsonObject().getAsJsonArray("body").add(node("do:b4:client.noSuchThing()"));
                    EasyGenerator.generate(NAME, bad);
                    rejected = false;
                } catch (IllegalArgumentException e) {
                    rejected = true;
                }
                DevTest.check("an API block the client does not have is refused", rejected, "");
                EasyScripts.store().save(NAME, project(), EasyScripts.store().names().contains(NAME) ? EasyScripts.store().read(NAME).revision : "");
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
        }, () -> {
            Module m = Gale.modules().get(NAME);
            DevTest.check("the API block project compiles and loads", error == null && m != null, error);
            if (m == null) return;
            String out = String.valueOf(m.getSetting("Out").getValue());
            String[] p = out.split("\\|", -1);
            boolean ok = p.length == 6;
            DevTest.check("B4 API blocks read the player (client.getPlayer → Entity.getHealth / getPosition → Vec3.x)",
                ok && Math.abs(Double.parseDouble(p[0]) - mc.thePlayer.getHealth()) < 0.01 && Math.abs(Double.parseDouble(p[1]) - mc.thePlayer.posX) < 2, out);
            DevTest.check("a B4 constructor and field block (new Vec3(1, 2, 3).y)", ok && p[2].equals("2"), out);
            DevTest.check("Gale function blocks (version, help) and list size", ok && p[3].equals(Gale.VERSION) && Double.parseDouble(p[4]) > 50, out);
            DevTest.check("the packet-sent event sees C03 packets", ok && p[5].equals("1"), out);
            m.setEnabled(false);
        }));
    }
}
