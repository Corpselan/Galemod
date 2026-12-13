package gale.easy;

import com.google.gson.*;
import java.util.*;

/** The editor's versioned block format. Generation and validation share one implementation. */
public final class EasyGenerator {
    public static final Set<String> EVENTS = new LinkedHashSet<>(Arrays.asList("enable", "disable", "tick", "render", "key", "chat", "join", "load"));
    /** Gale's own hooks beyond the basic ones. */
    public static final Set<String> GALE_EVENTS=new LinkedHashSet<>(Arrays.asList("update","postUpdate","motion","input","attack","mouse","screen","worldRender","leave","packetSend","packetReceive",
        "tickPost","frame","flag","bedwarsAlert","blockBreakAnim","entityJoin","entityStatus","explosion","irc","knockback","locraw","serverConnect","serverDisconnect",
        "command","moduleEnable","moduleDisable","hook"));
    /** Every event delivered through onEvent: Gale's hooks, then Augustus's engine events ("augClick"...). */
    public static final Set<String> EXTRA_EVENTS=new LinkedHashSet<>(GALE_EVENTS);
    static { EXTRA_EVENTS.addAll(EngineTap.labels().keySet()); }
    private final Map<String,JsonObject> functions=new LinkedHashMap<>();
    private Set<String> parameters=Collections.emptySet();
    /** The return type of the custom block being written (null inside an event). */
    private String returning;
    private final Set<String> settingNames=new HashSet<>();
    private static final Set<String> RESERVED=new HashSet<>(Arrays.asList(("abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null").split(" ")));
    private int nodes, serial;
    private final StringBuilder out = new StringBuilder();

    public static String name(String name) {
        if (name == null || !name.matches("[A-Za-z][A-Za-z0-9_]{0,47}")
                || RESERVED.contains(name)
                || name.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])"))
            throw new IllegalArgumentException("脚本名须以英文字母开头，使用字母、数字或下划线，最多 48 字符");
        return name;
    }

    public static String generate(String name, JsonObject project) {
        name(name);
        EasyGenerator g = new EasyGenerator();
        if (project == null || project.get("version").getAsInt() != 1) throw new IllegalArgumentException("不支持的项目版本");
        g.out.append("import gale.easy.GaleScript;\nimport gale.easy.ScriptSetting;\nimport java.util.*;\n\npublic final class ").append(name).append(" extends GaleScript {\n");
        g.declarations(project);
        JsonArray stacks = project.getAsJsonArray("stacks");
        if (stacks == null || stacks.size() > 64) throw new IllegalArgumentException("事件数量不能超过 64");
        for (String event : EVENTS) {
            g.out.append("    @Override public void on").append(Character.toUpperCase(event.charAt(0))).append(event.substring(1)).append("() {\n");
            for (JsonElement element : stacks) {
                JsonObject stack = element.getAsJsonObject();
                String type = str(stack, "event", "");
                if (!EVENTS.contains(type)&&!EXTRA_EVENTS.contains(type)) throw new IllegalArgumentException("未知事件: " + type);
                if (type.equals(event)) g.statements(stack.getAsJsonArray("body"), 2, 0);
            }
            g.out.append("    }\n");
        }
        // only the events with blocks are hooked (an unused hook costs nothing)
        Set<String> used=new LinkedHashSet<>();
        for(JsonElement e:stacks)used.add(str(e.getAsJsonObject(),"event",""));
        StringJoiner list=new StringJoiner(", ");
        for(String event:used)list.add(quote(event));
        g.out.append("    private static final Set<String> EVENTS = new HashSet<>(Arrays.asList(").append(list).append("));\n");
        g.out.append("    @Override public Set<String> events() { return EVENTS; }\n");
        g.out.append("    @Override public void onEvent(String event) {\n        switch (event) {\n");
        for(String event:EXTRA_EVENTS)if(used.contains(event))g.out.append("        case ").append(quote(event)).append(": event_").append(event).append("(); break;\n");
        g.out.append("        }\n    }\n");
        for(String event:EXTRA_EVENTS){if(!used.contains(event))continue;g.out.append("    private void event_").append(event).append("() {\n");for(JsonElement e:stacks){JsonObject s=e.getAsJsonObject();if(event.equals(str(s,"event","")))g.statements(s.getAsJsonArray("body"),2,0);}g.out.append("    }\n");}
        g.emitFunctions();
        return g.out.append("}\n").toString();
    }

    private static JsonArray array(JsonObject o,String name){return o.has(name)?o.getAsJsonArray(name):new JsonArray();}
    private static String type(JsonObject o,String key,String fallback){String t=str(o,key,fallback);if(!Arrays.asList("text","number","boolean","void","any").contains(t))throw new IllegalArgumentException("未知参数类型: "+t);return t;}
    private static String label(String value){if(value.trim().isEmpty()||value.length()>64)throw new IllegalArgumentException("名称须为 1–64 字符");return value;}
    private void declarations(JsonObject project){
        String category=str(project,"category","SCRIPTS");
        if(!Arrays.asList("COMBAT","MOVEMENT","PLAYER","WORLD","RENDER","MINIGAMES","OPTIMIZE","ASSIST","SCRIPTS","EXTENSIONS","CLIENT").contains(category))throw new IllegalArgumentException("未知模块分类");
        out.append("    @Override public String category() { return ").append(quote(category)).append("; }\n");
        out.append("    @Override public String description() { return ").append(quote(str(project,"description","Gale 自定义积木脚本"))).append("; }\n");
        JsonArray settings=array(project,"settings");if(settings.size()>160)throw new IllegalArgumentException("最多 160 个脚本参数");
        out.append("    @Override public List<ScriptSetting> settings() { return Arrays.asList(");int index=0;
        for(JsonElement element:settings){JsonObject s=element.getAsJsonObject();String n=label(str(s,"name","")),t=str(s,"type","text");
            String normalized=n.replace(" ","").toLowerCase(Locale.ROOT);if(!settingNames.add(normalized))throw new IllegalArgumentException("重复脚本参数: "+n);
            if(index++>0)out.append(", ");String q=quote(n);String v=s.has("value")?s.get("value").getAsString():"";
            switch(t){
                case "boolean":if(!v.equals("true")&&!v.equals("false"))throw new IllegalArgumentException("开关默认值无效");out.append("ScriptSetting.toggle(").append(q).append(", ").append(v).append(")");break;
                case "number":{double d=s.get("value").getAsDouble(),min=s.get("min").getAsDouble(),max=s.get("max").getAsDouble(),step=s.get("step").getAsDouble();ScriptSetting.number(n,d,min,max,step);out.append("ScriptSetting.number(").append(q).append(", ").append(d).append(", ").append(min).append(", ").append(max).append(", ").append(step).append(")");break;}
                case "text":out.append("ScriptSetting.text(").append(q).append(", ").append(quote(v)).append(")");break;
                case "color":ScriptSetting.color(n,v);out.append("ScriptSetting.color(").append(q).append(", ").append(quote(v)).append(")");break;
                case "choice":{List<String> options=new ArrayList<>();for(JsonElement e:array(s,"options"))options.add(e.getAsString());ScriptSetting.choice(n,v,options.toArray(new String[0]));out.append("ScriptSetting.choice(").append(q).append(", ").append(quote(v));for(String option:options)out.append(", ").append(quote(option));out.append(")");break;}
                default:throw new IllegalArgumentException("未知脚本参数类型: "+t);
            }
        }
        out.append("); }\n");
        JsonArray definitions=array(project,"functions");if(definitions.size()>256)throw new IllegalArgumentException("最多 256 个自定义积木");
        for(JsonElement element:definitions){JsonObject f=element.getAsJsonObject();String n=label(str(f,"name",""));if(functions.put(n,f)!=null)throw new IllegalArgumentException("重复自定义积木: "+n);type(f,"returnType","void");JsonArray params=array(f,"parameters");if(params.size()>16)throw new IllegalArgumentException("每个自定义积木最多 16 个参数");Set<String> seen=new HashSet<>();for(JsonElement e:params){JsonObject p=e.getAsJsonObject();String pn=label(str(p,"name",""));if(!seen.add(pn)||type(p,"type","text").equals("void"))throw new IllegalArgumentException("自定义积木参数重复或类型无效");}}
    }
    private void emitFunctions(){
        out.append("    @Override protected Object customBlock(String name, Object[] values) {\n        switch (name) {\n");
        int index=0;
        for(String n:functions.keySet())out.append("        case ").append(quote(n)).append(": return block_").append(index++).append("(values);\n");
        out.append("        default: return super.customBlock(name, values);\n        }\n    }\n");
        index=0;
        for(Map.Entry<String,JsonObject> entry:functions.entrySet()){
            JsonObject f=entry.getValue();JsonArray params=array(f,"parameters");parameters=new HashSet<>();StringJoiner names=new StringJoiner(", "),types=new StringJoiner(", ");
            for(JsonElement e:params){JsonObject p=e.getAsJsonObject();String n=str(p,"name","");parameters.add(n);names.add(quote(n));types.add(quote(str(p,"type","text")));}
            out.append("    private Object block_").append(index++).append("(Object[] values) {\n        bindArguments(new String[]{").append(names).append("}, new String[]{").append(types).append("}, values);\n");
            returning=type(f,"returnType","void");statements(f.getAsJsonArray("body"),2,0);returning=null;String result=type(f,"returnType","void");
            out.append("        return ").append(result.equals("void")?"\"\"":"coerce("+quote(result)+", "+expr(f.get("result"),0)+")").append(";\n    }\n");
        }
        parameters=Collections.emptySet();
    }
    private String customCall(String name,JsonObject args,int depth,boolean value){
        JsonObject f=functions.get(name);if(f==null)throw new IllegalArgumentException("未知自定义积木: "+name);
        if(value&&type(f,"returnType","void").equals("void"))throw new IllegalArgumentException("无返回值积木不能放入输入槽");
        StringBuilder b=new StringBuilder("callBlock(").append(quote(name));for(JsonElement e:array(f,"parameters"))b.append(", ").append(arg(args,str(e.getAsJsonObject(),"name",""),depth));return b.append(")").toString();
    }

    /** An API block: values a0, a1... in order; trailing empty ones are left out (optional arguments). */
    private String apiCall(String key,JsonObject args,int depth){
        if(!key.matches("[A-Za-z0-9_.:$#,()\\[\\] ]{1,200}")||!EasyApi.has(key))throw new IllegalArgumentException("未知 API 积木: "+key);
        List<JsonElement> values=new ArrayList<>();for(int i=0;args.has("a"+i);i++)values.add(args.get("a"+i));
        if(key.startsWith("gale:"))while(!values.isEmpty()&&isBlank(values.get(values.size()-1)))values.remove(values.size()-1);
        StringBuilder b=new StringBuilder("api(").append(quote(key));for(JsonElement v:values)b.append(", ").append(expr(v,depth+1));return b.append(")").toString();
    }
    private static boolean isBlank(JsonElement e){return e==null||e.isJsonNull()||e.isJsonPrimitive()&&e.getAsJsonPrimitive().isString()&&e.getAsString().isEmpty();}
    private void count(int depth) {
        if (++nodes > 32768 || depth > 64) throw new IllegalArgumentException("项目过大（最多 32768 块）或嵌套超过 64 层");
    }
    private void line(int indent, String text) {
        for (int i = 0; i < indent; i++) out.append("    ");
        out.append(text).append('\n');
    }
    private void statements(JsonArray body, int indent, int depth) {
        if (body == null) throw new IllegalArgumentException("缺少积木列表");
        for (JsonElement element : body) {
            count(depth);
            JsonObject n = element.getAsJsonObject();
            String op = str(n, "op", "");
            JsonObject a = n.has("args") ? n.getAsJsonObject("args") : new JsonObject();
            line(indent, "step();");
            if(op.startsWith("custom:")){line(indent,customCall(op.substring(7),a,depth,false)+";");continue;}
            if(op.startsWith("do:")){line(indent,apiCall(op.substring(3),a,depth)+";");continue;}
            switch (op) {
                case "rect":case "rounded":case "circle":case "gradient":case "scaledText": {
                    String[] fields=op.equals("circle")?new String[]{"x","y","radius","color"}:op.equals("scaledText")?new String[]{"text","x","y","scale","color"}:op.equals("rounded")?new String[]{"x","y","width","height","radius","color"}:op.equals("gradient")?new String[]{"x","y","width","height","color","bottom"}:new String[]{"x","y","width","height","color"};
                    StringBuilder call=new StringBuilder("draw(").append(quote(op));for(String field:fields)call.append(", ").append(arg(a,field,depth));line(indent,call.append(");").toString());break;
                }
                case "editEvent":line(indent,"editEvent("+quote(str(a,"name",""))+", "+arg(a,"value",depth)+");");break;
                // a note (kept from a converted script): does nothing
                case "note":break;
                // leave the event, or give the custom block's value (if (true): code after it stays reachable for javac)
                case "return":
                    if(returning==null)line(indent,"if (true) return;");
                    else line(indent,"if (true) return "+(returning.equals("void")?"\"\"":"coerce("+quote(returning)+", "+arg(a,"value",depth)+")")+";");
                    break;
                case "module":line(indent,"module(text("+arg(a,"name",depth)+"), truth("+arg(a,"value",depth)+"));");break;
                case "print": line(indent, "print(" + arg(a,"text",depth) + ");"); break;
                case "hud": line(indent, "hud(" + arg(a,"text",depth) + ", number(" + arg(a,"x",depth) + "), number(" + arg(a,"y",depth) + "), text(" + arg(a,"color",depth) + "));"); break;
                case "sprint": line(indent,"sprint(truth(" + arg(a,"value",depth) + "));"); break;
                case "set": line(indent,"set(" + quote(str(a,"name","value")) + ", " + arg(a,"value",depth) + ");"); break;
                case "change": line(indent,"change(" + quote(str(a,"name","value")) + ", number(" + arg(a,"value",depth) + "));"); break;
                case "listAdd": line(indent,"listAdd(" + quote(str(a,"name","items")) + ", " + arg(a,"value",depth) + ");"); break;
                case "listClear": line(indent,"listClear(" + quote(str(a,"name","items")) + ");"); break;
                case "if":
                    line(indent,"if (truth(" + arg(a,"condition",depth) + ")) {");
                    statements(n.getAsJsonArray("body"),indent+1,depth+1);
                    line(indent,"} else {");
                    statements(n.has("otherwise") ? n.getAsJsonArray("otherwise") : new JsonArray(),indent+1,depth+1);
                    line(indent,"}"); break;
                case "repeat": {
                    int id = serial++;
                    line(indent,"for (int i"+id+" = 0, n"+id+" = limit("+arg(a,"count",depth)+"); i"+id+" < n"+id+"; i"+id+"++) {");
                    line(indent+1,"step();"); statements(n.getAsJsonArray("body"),indent+1,depth+1); line(indent,"}"); break;
                }
                case "until": {
                    int id = serial++;
                    line(indent,"for (int i"+id+" = 0; i"+id+" < 1000 && !truth("+arg(a,"condition",depth)+"); i"+id+"++) {");
                    line(indent+1,"step();"); statements(n.getAsJsonArray("body"),indent+1,depth+1); line(indent,"}"); break;
                }
                default: throw new IllegalArgumentException("未知动作积木: " + op);
            }
        }
    }
    private String arg(JsonObject args, String key, int depth) {
        if (!args.has(key)) throw new IllegalArgumentException("缺少参数: " + key);
        return expr(args.get(key),depth+1);
    }
    private String expr(JsonElement e, int depth) {
        count(depth);
        if (e == null || e.isJsonNull()) return "\"\"";
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean() ? "true" : "false";
            if (p.isNumber()) {
                double n = p.getAsDouble();
                if (!Double.isFinite(n)) throw new IllegalArgumentException("数字必须有限");
                return Double.toString(n);
            }
            return quote(p.getAsString());
        }
        JsonObject n = e.getAsJsonObject();
        String op = str(n,"op","");
        JsonObject a = n.has("args") ? n.getAsJsonObject("args") : new JsonObject();
        if(op.startsWith("result:"))return customCall(op.substring(7),a,depth,true);
        if(op.startsWith("api:"))return apiCall(op.substring(4),a,depth);
        if(op.startsWith("setting:")){String key=op.substring(8);if(!settingNames.contains(key.replace(" ","").toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("未知脚本参数: "+key);return "setting("+quote(key)+")";}
        switch (op) {
            case "argument":{String key=str(a,"name","");if(!parameters.contains(key))throw new IllegalArgumentException("当前定义中没有参数: "+key);return "argument("+quote(key)+")";}
            case "setting":{String key=str(a,"name","");if(!settingNames.contains(key.replace(" ","").toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("未知脚本参数: "+key);return "setting("+quote(key)+")";}
            case "event":return "event("+quote(str(a,"name",""))+")";
            case "choose":return "(truth("+arg(a,"condition",depth)+") ? (Object)("+arg(a,"a",depth)+") : (Object)("+arg(a,"b",depth)+"))";
            case "math":{String fn=str(a,"fn","abs");if(!fn.matches("[a-zA-Z0-9]{1,16}"))throw new IllegalArgumentException("未知数学运算: "+fn);return "math("+quote(fn)+", "+(a.has("a")?arg(a,"a",depth):"0d")+", "+(a.has("b")?arg(a,"b",depth):"0d")+")";}
            case "b4setting":return "b4setting("+arg(a,"name",depth)+")";
            // a note standing where a value goes (kept from a converted script): an empty value
            case "noteValue":return "\"\"";
            case "get": return "get("+quote(str(a,"name","value"))+")";
            case "sense": {
                String key = str(a,"name","");
                if (!Arrays.asList("health","maxHealth","armor","name","x","y","z","yaw","pitch","speed","onGround","moving","sneaking","ticks","fps","key","chat","inWorld","screenWidth","screenHeight","targetName","targetHealth","targetMaxHealth","targetDistance","hasTarget").contains(key)) throw new IllegalArgumentException("未知感知值: "+key);
                return "sense("+quote(key)+")";
            }
            case "listItem": return "listItem("+quote(str(a,"name","items"))+", number("+arg(a,"index",depth)+"))";
            case "listSize": return "listSize("+quote(str(a,"name","items"))+")";
            case "not": return "(!truth("+arg(a,"value",depth)+"))";
            case "and": return "(truth("+arg(a,"a",depth)+") && truth("+arg(a,"b",depth)+"))";
            case "or": return "(truth("+arg(a,"a",depth)+") || truth("+arg(a,"b",depth)+"))";
            case "add": case "sub": case "mul": case "div": case "mod":
            case "eq": case "lt": case "gt": case "join": case "contains": case "plus":
                return "op("+quote(op)+", "+arg(a,"a",depth)+", "+arg(a,"b",depth)+")";
            default: throw new IllegalArgumentException("未知数值积木: "+op);
        }
    }
    public static String str(JsonObject o, String key, String fallback) { return o.has(key) ? o.get(key).getAsString() : fallback; }
    public static String quote(String s) {
        if (s.length() > 8192) throw new IllegalArgumentException("文字最多 8192 字符");
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 32 || c > 126) b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }
}
