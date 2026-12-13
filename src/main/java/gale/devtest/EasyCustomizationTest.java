package gale.devtest;

import gale.easy.*;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/** Exercises generated custom calls, metadata, event values and editable Java storage. */
public final class EasyCustomizationTest {
    private static int checks;
    private static JsonObject json(String text){return new JsonParser().parse(text.replace('\'','"')).getAsJsonObject();}
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    private static void rejects(Runnable action,String label){try{action.run();}catch(RuntimeException e){checks++;return;}throw new AssertionError(label);}
    private static final class Host implements GaleScript.Host {
        final List<String> messages=new ArrayList<>();final Map<String,Object> event=new HashMap<>();int drawings;
        public Object sense(String name){return 20d;}public void print(String text){messages.add(text);}public void hud(String t,int x,int y,int c){}public void sprint(boolean value){}
        public Object setting(String name){return 3d;}public Object event(String name){return event.get(name);}public void editEvent(String name,Object value){event.put(name,value);}public void draw(String shape,Object[] args){drawings++;}
    }
    public static void run(Path root)throws Exception{
        checks=0;
        JsonObject p=json("{'version':1,'category':'RENDER','description':'Custom dashboard','settings':[{'name':'Scale','type':'number','value':2,'min':0.1,'max':5,'step':0.1},{'name':'Accent','type':'color','value':'#80ff00ff'},{'name':'Mode','type':'choice','value':'A','options':['A','B']},{'name':'Title','type':'text','value':'Gale'},{'name':'Visible','type':'boolean','value':true}], 'functions':[{'name':'双倍','parameters':[{'name':'value','type':'number'}],'returnType':'number','body':[],'result':{'op':'mul','args':{'a':{'op':'argument','args':{'name':'value'}},'b':2}}},{'name':'outer','parameters':[{'name':'value','type':'number'}],'returnType':'number','body':[],'result':{'op':'add','args':{'a':{'op':'argument','args':{'name':'value'}},'b':{'op':'result:双倍','args':{'value':{'op':'add','args':{'a':{'op':'argument','args':{'name':'value'}},'b':1}}}}}}}], 'stacks':[{'event':'enable','body':[{'op':'print','args':{'text':{'op':'result:双倍','args':{'value':'7'}}}},{'op':'print','args':{'text':{'op':'result:outer','args':{'value':4}}}},{'op':'print','args':{'text':{'op':'setting:Scale','args':{}}}}]},{'event':'render','body':[{'op':'rounded','args':{'x':20,'y':20,'width':100,'height':50,'radius':5,'color':'#80112233'}}]},{'event':'input','body':[{'op':'editEvent','args':{'name':'forward','value':0.5}}]}]}");
        String source=EasyGenerator.generate("CustomProject",p);
        try(ScriptCompiler.Result r=ScriptCompiler.compile("CustomProject",source,root.resolve("custom-compiler"),ScriptCompiler.classpath())){
            check(r.ok(),"custom block source compiles: "+r.errors);GaleScript s=r.instantiate();Host h=new Host();s.attach(h);s.beginEvent();s.onEnable();
            check(h.messages.equals(Arrays.asList("14","14","3")),"typed arguments, nested calls, argument scope and live settings: "+h.messages);
            check(s.category().equals("RENDER")&&s.description().equals("Custom dashboard"),"module metadata");
            check(s.settings().size()==5&&s.settings().get(0).min==.1&&s.settings().get(2).options.length==2,"five parameter control types");
            s.beginEvent();s.onRender();check(h.drawings==1,"HUD shape dispatch");s.beginEvent();s.onEvent("input");check(h.event.get("forward").equals(.5),"editable event context");
        }
        check(GaleScript.colorValue("#80112233")==0x80112233&&GaleScript.colorValue("#112233")==0xff112233,"ARGB transparency survives");
        JsonObject recursion=json("{'version':1,'functions':[{'name':'loop','parameters':[],'returnType':'number','body':[],'result':{'op':'result:loop','args':{}}}],'stacks':[{'event':'enable','body':[{'op':'print','args':{'text':{'op':'result:loop','args':{}}}}]}]}");
        try(ScriptCompiler.Result r=ScriptCompiler.compile("Recursion",EasyGenerator.generate("Recursion",recursion),root.resolve("custom-compiler"),ScriptCompiler.classpath())){
            check(r.ok(),"recursive block source compiles");GaleScript s=r.instantiate();s.attach(new Host());s.beginEvent();try{s.onEnable();throw new AssertionError("Unbounded recursion");}catch(IllegalStateException expected){check(expected.getMessage().contains("64"),"recursive calls stop at 64");}
        }
        JsonObject bad=json("{'version':1,'stacks':[{'event':'enable','body':[{'op':'print','args':{'text':{'op':'argument','args':{'name':'missing'}}}}]}]}");rejects(()->EasyGenerator.generate("InvalidArg",bad),"argument outside definition");
        JsonObject duplicate=new JsonParser().parse(p.toString()).getAsJsonObject();duplicate.getAsJsonArray("settings").add(json("{'name':'s c a l e','type':'text','value':'x'}"));rejects(()->EasyGenerator.generate("Duplicate",duplicate),"parameter names normalize consistently");
        rejects(()->ScriptSetting.number("Bad",1,0,5,0),"nonpositive slider step");rejects(()->ScriptSetting.choice("Bad","C","A","B"),"invalid choice default");
        ScriptStore store=new ScriptStore(Files.createTempDirectory(root,"custom-store-"));ScriptStore.Entry entry=store.save("CustomProject",p,"");check(store.read("CustomProject").source.equals(source),"custom definitions persist and regenerate");
        try{store.saveJava("CustomProject","class CustomProject {}","");throw new AssertionError("Java overwrote blocks");}catch(IllegalArgumentException expected){checks++;}
        String java="public final class HandMade extends gale.easy.GaleScript { public void onEnable(){print(\"Java editable\");} }";
        ScriptStore.Entry raw=store.saveJava("HandMade",java,"");check(store.read("HandMade").project==null&&store.read("HandMade").source.equals(java),"Java source editor save/read");
        try{store.saveJava("HandMade",java,"");throw new AssertionError("Java conflict ignored");}catch(IllegalStateException expected){checks++;}
        check(store.saveJava("HandMade",java,raw.revision).revision.equals(raw.revision),"Java revision-aware update");
        try{store.save("HandMade",p,"");throw new AssertionError("Blocks overwrote Java");}catch(IllegalArgumentException expected){checks++;}
        try(ScriptCompiler.Result r=ScriptCompiler.compile("HandMade",java,root.resolve("custom-compiler"),ScriptCompiler.classpath())){check(r.ok(),"hand-written Java compiles");GaleScript s=r.instantiate();Host h=new Host();s.attach(h);s.beginEvent();s.onEnable();check(h.messages.equals(Collections.singletonList("Java editable")),"hand-written Java executes");}
        System.out.println("PASS: "+checks+" customization checks (functions, types, recursion, controls, HUD, events, Java editing).");
    }
}
