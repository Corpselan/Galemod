package gale.devtest;

import com.google.gson.*;
import gale.easy.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Integration tests for generated Java, storage, reload failures and the local editor protocol; no game required. */
public final class EasyCoreTest {
    private static int checks;
    private static final JsonParser PARSER=new JsonParser();
    private static JsonObject json(String s){return PARSER.parse(s.replace('\'','"')).getAsJsonObject();}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
    private static void rejects(Runnable r,String message){try{r.run();}catch(RuntimeException e){checks++;return;}throw new AssertionError(message);}
    private static final String COUNTER="{'version':1,'title':'Counter','stacks':[{'event':'enable','body':[{'op':'set','args':{'name':'count','value':0}},{'op':'repeat','args':{'count':5},'body':[{'op':'change','args':{'name':'count','value':1}},{'op':'listAdd','args':{'name':'numbers','value':{'op':'get','args':{'name':'count'}}}}]},{'op':'print','args':{'text':{'op':'listSize','args':{'name':'numbers'}}}},{'op':'print','args':{'text':{'op':'listItem','args':{'name':'numbers','index':3}}}}]}]}";
    private static final class Host implements GaleScript.Host {
        final List<String> messages=new ArrayList<>();
        @Override public Object sense(String n){switch(n){case "name":return "GaleDev";case "health":return 20d;case "fps":return 144d;case "moving":case "onGround":case "inWorld":return true;default:return 0d;}}
        @Override public void print(String t){messages.add(t);}
        @Override public void hud(String t,int x,int y,int c){messages.add(t);}
        @Override public void sprint(boolean e){messages.add("sprint="+e);}
    }
    public static void main(String[] args)throws Exception{
        Path root=Paths.get(args.length>1?args[1]:"build/easy-test").toAbsolutePath();Files.createDirectories(root);
        if(args.length>0&&args[0].equals("--serve")){serve(root);return;}
        ScriptStore store=new ScriptStore(Files.createTempDirectory(root,"store-"));
        JsonObject project=json(COUNTER);
        ScriptStore.Entry entry=store.save("Counter",project,"");
        check(store.names().equals(Collections.singletonList("Counter")),"project discovery");
        check(store.read("Counter").source.contains("extends GaleScript"),"Java source regenerates on read");
        check(store.read("Counter").revision.equals(entry.revision),"stable revision");
        try{store.save("Counter",project,"");throw new AssertionError("overwrite accepted");}catch(IllegalStateException expected){checks++;}
        store.save("Counter",project,entry.revision);
        rejects(()->EasyGenerator.name("../Escape"),"path traversal");
        rejects(()->EasyGenerator.name("class"),"reserved Java name");
        rejects(()->EasyGenerator.name("CON"),"reserved Windows filename");
        rejects(()->EasyGenerator.generate("Bad",json("{'version':1,'stacks':[{'event':'oops','body':[]}]}")),"invalid event");
        rejects(()->EasyGenerator.generate("Bad",json("{'version':1,'stacks':[{'event':'enable','body':[{'op':'oops','args':{}}]}]}")),"invalid opcode");
        Path cache=root.resolve("compiler");
        String cp=ScriptCompiler.classpath()+File.pathSeparator+System.getProperty("java.class.path");
        try(ScriptCompiler.Result result=ScriptCompiler.compile("Counter",entry.source,cache,cp)){
            check(result.ok(),"generated source compiles: "+result.errors);
            GaleScript script=result.instantiate();Host host=new Host();script.attach(host);script.beginEvent();script.onEnable();
            check(host.messages.equals(Arrays.asList("5","3")),"variables + loops + lists: "+host.messages);
        }
        try(ScriptCompiler.Result bad=ScriptCompiler.compile("Counter","public class Counter extends gale.easy.GaleScript { broken syntax }",cache,cp)){
            check(!bad.ok()&&!bad.errors.isEmpty(),"compile diagnostics retained");
        }
        String special="中文 \"quote\" \\ path\nnew line\tend";
        JsonObject quoted=json("{'version':1,'stacks':[{'event':'enable','body':[{'op':'print','args':{}}]}]}");
        quoted.getAsJsonArray("stacks").get(0).getAsJsonObject().getAsJsonArray("body").get(0).getAsJsonObject().getAsJsonObject("args").addProperty("text",special);
        try(ScriptCompiler.Result r=ScriptCompiler.compile("Quoted",EasyGenerator.generate("Quoted",quoted),cache,cp)){
            check(r.ok(),"quoted text compiles: "+r.errors);GaleScript s=r.instantiate();Host h=new Host();s.attach(h);s.beginEvent();s.onEnable();check(h.messages.get(0).equals(special),"Unicode, quote and backslash round trip");
        }
        JsonObject bounded=json("{'version':1,'stacks':[{'event':'enable','body':[{'op':'repeat','args':{'count':999999},'body':[{'op':'change','args':{'name':'n','value':1}}]},{'op':'print','args':{'text':{'op':'get','args':{'name':'n'}}}}]}]}");
        try(ScriptCompiler.Result r=ScriptCompiler.compile("Bounded",EasyGenerator.generate("Bounded",bounded),cache,cp)){
            check(r.ok(),"bounded loop compiles");GaleScript s=r.instantiate();Host h=new Host();s.attach(h);s.beginEvent();s.onEnable();check(h.messages.equals(Collections.singletonList("1000")),"loop clamped to 1000");
        }
        JsonObject budget=json("{'version':1,'stacks':[{'event':'enable','body':[{'op':'repeat','args':{'count':1000},'body':[{'op':'repeat','args':{'count':1000},'body':[]}]}]}]}");
        try(ScriptCompiler.Result r=ScriptCompiler.compile("Budget",EasyGenerator.generate("Budget",budget),cache,cp)){
            check(r.ok(),"budget test compiles");GaleScript s=r.instantiate();s.attach(new Host());s.beginEvent();rejects(s::onEnable,"nested loop budget");
        }
        JsonObject deep=json("{'version':1,'stacks':[{'event':'enable','body':[]}]}");JsonArray body=deep.getAsJsonArray("stacks").get(0).getAsJsonObject().getAsJsonArray("body");
        for(int i=0;i<40;i++){JsonObject n=json("{'op':'repeat','args':{'count':1},'body':[]}");body.add(n);body=n.getAsJsonArray("body");}
        rejects(()->EasyGenerator.generate("Deep",deep),"deep block nesting");
        EasyCustomizationTest.run(root);
        if(args.length>0&&args[0].equals("--core-only")){System.out.println("PASS: "+checks+" core integration checks (Java 8). HTTP checks not run.");return;}
        try(EditorServer server=new EditorServer((a,q)->{JsonObject response=new JsonObject();response.addProperty("action",a);return response;})){
            server.start();String url=server.url();
            check(http(url,"GET",null,null)==200,"editor HTML served");
            check(http(url.replace("index.html","editor.js"),"GET",null,null)==200,"editor JS served");
            check(http(url.replace("index.html","api/list"),"POST","{}",null)==200,"same-origin API");
            check(http(url.replace("index.html","api/list"),"POST","{}","https://example.org")==403,"cross-origin rejected");
            check(http(url.replace("index.html","api/list"),"GET",null,null)==405,"GET cannot mutate");
            check(http(url.substring(0,url.indexOf('/',7))+"/wrong/index.html","GET",null,null)==404,"missing capability rejected");
            check(http(url.replace("index.html","../style.css"),"GET",null,null)==404,"resource traversal rejected");
        }
        System.out.println("PASS: "+checks+" integration checks (Java 8, generation, execution, storage, HTTP).");
    }
    private static int http(String url,String method,String body,String origin)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod(method);c.setConnectTimeout(3000);c.setReadTimeout(3000);
        if(origin!=null)c.setRequestProperty("Origin",origin);
        if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream out=c.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}}
        try{return c.getResponseCode();}finally{c.disconnect();}
    }
    private static void serve(Path root)throws Exception{
        ScriptStore store=new ScriptStore(root);Map<String,ScriptCompiler.Result> compiled=new HashMap<>();Set<String> enabled=new HashSet<>();Map<String,String> errors=new HashMap<>();
        EditorServer server=new EditorServer((action,q)->{
            JsonObject response=new JsonObject();String name=EasyGenerator.str(q,"name","");
            switch(action){
                case "list":{
                    JsonArray list=new JsonArray();for(String n:store.names()){JsonObject item=new JsonObject();item.addProperty("name",n);item.addProperty("enabled",enabled.contains(n));item.addProperty("loaded",compiled.containsKey(n));item.addProperty("error",errors.get(n));list.add(item);}response.add("scripts",list);response.addProperty("compiler",true);response.addProperty("loading",false);break;
                }
                case "read":{ScriptStore.Entry e=store.read(name);response.add("project",e.project);response.addProperty("source",e.source);response.addProperty("revision",e.revision);break;}
                case "preview":response.addProperty("source",EasyGenerator.generate(name,q.getAsJsonObject("project")));break;
                case "save":{
                    ScriptStore.Entry e=store.save(name,q.getAsJsonObject("project"),EasyGenerator.str(q,"revision",""));response.addProperty("revision",e.revision);
                    ScriptCompiler.Result r=ScriptCompiler.compile(name,e.source,root.resolve(".compiled"),ScriptCompiler.classpath()+File.pathSeparator+System.getProperty("java.class.path"));
                    if(r.ok()){ScriptCompiler.Result old=compiled.put(name,r);if(old!=null)old.close();errors.remove(name);}else errors.put(name,String.join("\n",r.errors));break;
                }
                case "toggle":{
                    if(!compiled.containsKey(name))throw new IllegalArgumentException("not compiled");
                    if(!enabled.remove(name)){GaleScript s=compiled.get(name).instantiate();s.attach(new Host());s.beginEvent();s.onEnable();enabled.add(name);}response.addProperty("enabled",enabled.contains(name));break;
                }
                case "reload":case "folder":break;
                default:throw new IllegalArgumentException(action);
            }return response;
        });
        server.start();System.out.println("EDITOR_URL="+server.url());System.out.flush();new java.util.concurrent.CountDownLatch(1).await();
    }
}
