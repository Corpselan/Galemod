package gale.devtest;

import gale.Gale;
import gale.core.Scheduler;
import gale.easy.*;
import gale.event.Priority;
import gale.event.impl.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ScreenShotHelper;
import org.cef.CefSettings;
import org.cef.browser.*;
import org.cef.handler.CefDisplayHandlerAdapter;
import com.google.gson.*;
import java.awt.event.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Runs through the real CEF renderer, native input, HTTP API and game module lifecycle. */
public final class EasyInGameTest {
    private static final Minecraft mc=Minecraft.getMinecraft();
    private static final List<String> report=new ArrayList<>();
    private static final String NAME="EasySmoke"+Long.toString(System.currentTimeMillis(),36);
    private static GaleBrowser browser;
    private static int phase,ticks,last;
    private static boolean done;
    public static void start(){if(Boolean.getBoolean("gale.customtest")){EasyCustomizationInGameTest.start();return;}Thread.setDefaultUncaughtExceptionHandler((thread,error)->Gale.LOG.error("[easytest uncaught] "+thread,error));Gale.BUS.listen(TickEvent.Post.class,Priority.MONITOR,e->step(),"easytest");}
    private static void line(String message){report.add(message);Gale.LOG.info("[easytest] "+message);}
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);line("PASS "+label);}
    private static void step(){
        if(done)return;ticks++;
        try{
            if(ticks>12000)throw new AssertionError("Editor timed out at phase "+phase+": "+ChromiumRuntime.status);
            if(phase==0&&ticks>40&&mc.currentScreen instanceof GuiMainMenu){EasyScripts.open();phase=1;}
            if(phase==1&&mc.currentScreen instanceof EasyScreen){
                Field f=EasyScreen.class.getDeclaredField("editor");f.setAccessible(true);EmbeddedEditor editor=(EmbeddedEditor)f.get(mc.currentScreen);
                if(editor!=null&&editor.browser()!=null&&editor.browser().hasFrame()){
                    browser=editor.browser();browser.getClient().addDisplayHandler(new CefDisplayHandlerAdapter(){
                        @Override public boolean onConsoleMessage(CefBrowser b,CefSettings.LogSeverity s,String message,String source,int line){
                            if(message.startsWith("EASYTEST:")){Scheduler.main(()->receive(message.substring(9)));return true;}
                            if(s==CefSettings.LogSeverity.LOGSEVERITY_ERROR)Gale.LOG.warn("[easytest JS] "+message);return false;
                        }
                    });phase=2;last=0;
                }
            }
            if(phase==2&&ticks-last>20){last=ticks;js("if(document.getElementById('connection')&&document.getElementById('connection').textContent.indexOf('Gale')>=0)report('new',rect('#new'));");}
            if(phase==7&&ticks-last>10){
                last=ticks;gale.module.Module m=Gale.modules().get(NAME);
                js("fetch('api/list',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'}).then(r=>r.json()).then(r=>{let s=r.scripts.find(s=>s.name==='"+NAME+"');if(s&&s.error)report('error',s.error);});");
                if(m!=null){check(!m.isEnabled(),"saved project compiled and registered in Minecraft");check(Files.exists(EasyScripts.store().root().resolve("exports").resolve(NAME+".java")),"frontend exports generated Java to the script folder");phase=8;last=ticks;}
            }
            // the script library: open the saved script's details, then its enable button (polled: the list refreshes on its own)
            if(phase==8&&ticks-last>20){last=ticks;js("try{let m=document.getElementById('modal');if(m&&!m.hidden){report('diag','dialog open: '+document.getElementById('modalContent').textContent.slice(0,120));return;}"
                +"let t=document.getElementById('toggleSelected');if(t&&!document.getElementById('details').hidden){t.scrollIntoView({block:'center'});setTimeout(()=>report('toggle',rect('#toggleSelected')),100);return;}"
                +"let row=document.querySelector('[data-script=\""+NAME+"\"]');if(!row){report('diag','no library row yet; rows='+document.querySelectorAll('[data-script]').length);return;}row.click();report('diag','clicked the library row');}catch(e){report('diag','error '+e);}");}
            if(phase==9&&ticks%100==0){gale.module.Module m=Gale.modules().get(NAME);line("note waiting for enable: module "+(m==null?"missing":m.isEnabled()?"on":"off"));js("let t=document.getElementById('toggleSelected');report('diag','button='+(t?t.textContent+' '+JSON.stringify(rect('#toggleSelected')):'none')+' toast='+document.getElementById('toast').textContent+' error='+document.querySelector('#details .error-text').textContent);");}
            if(phase==9&&ticks-last>15){last=ticks;gale.module.Module m=Gale.modules().get(NAME);if(m!=null&&m.isEnabled()){check(true,"frontend enabled the compiled script");phase=10;shot("easy-02-library");js("document.getElementById('toggleSelected').scrollIntoView({block:'center'});setTimeout(()=>report('off',rect('#toggleSelected')),100);");}}
            if(phase==11&&ticks-last>15){last=ticks;gale.module.Module m=Gale.modules().get(NAME);if(m!=null&&!m.isEnabled()){check(true,"frontend disabled the compiled script");mc.resize(1280,800);phase=12;last=ticks;}}
            if(phase==12&&ticks-last>30&&browser.createScreenshot(true).get().getWidth()==1280&&browser.createScreenshot(true).get().getHeight()==800){check(true,"Chromium repaints at the resized 1280 x 800 resolution");phase=14;shot("easy-03-resized");Scheduler.later(8,()->{mc.displayGuiScreen(new GuiMainMenu());EasyScripts.open();phase=13;});}
            if(phase==13&&mc.currentScreen instanceof EasyScreen){Field f=EasyScreen.class.getDeclaredField("editor");f.setAccessible(true);EmbeddedEditor e=(EmbeddedEditor)f.get(mc.currentScreen);if(e!=null&&e.browser()!=null&&e.browser().hasFrame()){check(true,"editor closes and reopens with a fresh browser");finish(null);}}
        }catch(Throwable t){finish(t);}
    }
    private static void js(String code){browser.executeJavaScript("(()=>{function report(k,v){console.log('EASYTEST:'+JSON.stringify({kind:k,value:v}));}function rect(s){let r=document.querySelector(s).getBoundingClientRect();return [Math.round(r.x+r.width/2),Math.round(r.y+r.height/2)];}"+code+"})()",browser.getURL(),0);}
    private static void receive(String message){
        if(done)return;
        try{
            JsonObject data=new JsonParser().parse(message).getAsJsonObject();String k=data.get("kind").getAsString();JsonElement value=data.get("value");
            if(k.equals("error"))throw new AssertionError(value.getAsString());
            if(k.equals("diag")){line("note "+value.getAsString());return;}
            if(k.equals("convert")){check(value.getAsBoolean(),"the Java / B4 converter (convert.js) loads and turns a Java script into blocks");return;}
            if(k.equals("new")&&phase==2){check(true,"Chromium paints editor and connects to game API");js("try{let r=GaleConvert.convert('import gale.easy.GaleScript; public final class T extends GaleScript { @Override public void onTick() { print(\\\"hi\\\"); } }','T',{gale:[],b4:[],util:[],classes:[]});report('convert',!!(r&&r.project&&r.project.stacks.length));}catch(e){report('diag','convert: '+e);report('convert',false);}");shot("easy-00-welcome");phase=3;click(value);Scheduler.later(10,()->js("galeEditor.selectCategory('events');setTimeout(()=>report('event',[...galeEditor.flyoutPoint('event:enable'),...galeEditor.areaPoint(0.6,0.35)]),500);"));}
            else if(k.equals("event")&&phase==3){phase=4;drag(value,()->js("report('stack',galeEditor.count('event:enable'));"));}
            else if(k.equals("stack")&&phase==4){check(value.getAsInt()==1,"native mouse drag creates an event stack");js("galeEditor.selectCategory('b4client');setTimeout(()=>{let n=galeEditor.flyoutCount();if(n>20)report('apicount',n);else fetch('api/catalog',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'}).then(r=>r.text()).then(t=>report('apidebug',n+' | toast: '+document.getElementById('toast').textContent+' | catalog: '+t.slice(0,300))).catch(e=>report('apidebug',n+' | fetch failed '+e));},1500);");}
            else if(k.equals("apidebug")&&phase==4)throw new AssertionError("API palette empty: "+value.getAsString());
            else if(k.equals("apicount")&&phase==4){check(value.getAsInt()>20,"the B4 client API is in the block palette ("+value.getAsInt()+" blocks)");shot("easy-01b-api");phase=5;js("galeEditor.selectCategory('client');setTimeout(()=>{let h=galeEditor.blockRect('event:enable');report('action',[...galeEditor.flyoutPoint('print'),h[0]+14,h[3]+14]);},500);");}
            else if(k.equals("action")&&phase==5){phase=6;drag(value,()->js("report('blocks',galeEditor.attached('print'));"));}
            else if(k.equals("blocks")&&phase==6){
                check(value.getAsInt()==1,"native mouse drag inserts an action into the event");shot("easy-01-blocks");
                js("document.getElementById('name').focus();report('name',rect('#name'));");
            }
            else if(k.equals("name")&&phase==6){
                click(value);browser.key(KeyEvent.VK_A,'a',InputEvent.CTRL_DOWN_MASK,true);browser.key(KeyEvent.VK_A,'a',InputEvent.CTRL_DOWN_MASK,false);
                for(char c:NAME.toCharArray()){int key=KeyEvent.getExtendedKeyCodeForChar(Character.toUpperCase(c));browser.key(key,c,0,true);browser.key(key,c,0,false);}
                Scheduler.later(15,()->js("report('typed',document.getElementById('name').value);"));
            }
            else if(k.equals("typed")&&phase==6){check(NAME.equals(value.getAsString()),"native keyboard edits the project name: "+value.getAsString());js("document.getElementById('previewToggle').click();document.getElementById('arrange').click();setTimeout(()=>report('export',rect('#exportJava')),300);");}
            else if(k.equals("export")&&phase==6){click(value);shot("easy-01-blocks");Scheduler.later(15,()->js("report('save',rect('#save'));"));}
            else if(k.equals("save")&&phase==6){phase=7;click(value);last=ticks;}
            else if(k.equals("toggle")&&phase==8){line("note enable button at "+value);phase=9;click(value);last=ticks;}
            else if(k.equals("off")&&phase==10){phase=11;click(value);last=ticks;}
        }catch(Throwable t){finish(t);}
    }
    private static void click(JsonElement element){JsonArray a=element.getAsJsonArray();int x=a.get(0).getAsInt(),y=a.get(1).getAsInt();browser.mouseMove(x,y,0,false);browser.mouseButton(x,y,0,1,true,1);browser.mouseButton(x,y,0,1,false,1);}
    private static void drag(JsonElement element,Runnable after){
        JsonArray a=element.getAsJsonArray();int x=a.get(0).getAsInt(),y=a.get(1).getAsInt(),tx=a.get(2).getAsInt(),ty=a.get(3).getAsInt();
        browser.mouseMove(x,y,0,false);browser.mouseButton(x,y,0,1,true,1);
        for(int i=1;i<=10;i++){final int step=i;Scheduler.later(i,()->browser.mouseMove(x+(tx-x)*step/10,y+(ty-y)*step/10,0,false));}
        Scheduler.later(12,()->browser.mouseButton(tx,ty,0,1,false,1));Scheduler.later(20,after);
    }
    private static void shot(String name){Scheduler.later(2,()->ScreenShotHelper.saveScreenshot(mc.mcDataDir,name+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer()));}
    private static void finish(Throwable failure){
        if(done)return;done=true;if(failure!=null){line("FAIL "+failure);Gale.LOG.error("[easytest] failed",failure);}else line("PASS all in-game browser checks");
        try{Files.write(mc.mcDataDir.toPath().resolve("gale-easy-test.txt"),report,StandardCharsets.UTF_8);}catch(Exception e){Gale.LOG.error("Test report",e);}
        Scheduler.later(5,()->{mc.displayGuiScreen(null);mc.shutdown();});
    }
}
