package gale.devtest;

import gale.Gale;
import gale.core.Scheduler;
import gale.easy.*;
import gale.event.Priority;
import gale.event.impl.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import org.cef.*;
import org.cef.browser.*;
import org.cef.handler.CefDisplayHandlerAdapter;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;

/** Drives real editor forms and then verifies HUD/input/update callbacks in a local flat world. */
public final class EasyCustomizationInGameTest {
    private static final Minecraft mc=Minecraft.getMinecraft();
    private static final List<String> report=new ArrayList<>();
    private static final String suffix=Long.toString(System.currentTimeMillis(),36),PROJECT="CustomBlocks"+suffix,JAVA="CustomJava"+suffix;
    private static GaleBrowser browser;
    private static int phase,ticks,last,worldTicks;
    private static boolean done,pause;
    private static String testJS;
    public static void start(){
        pause=mc.gameSettings.pauseOnLostFocus;
        try(java.io.InputStream in=EasyCustomizationInGameTest.class.getResourceAsStream("/gale/devtest/customization-test.js")){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] data=new byte[8192];int n;while((n=in.read(data))!=-1)out.write(data,0,n);testJS=new String(out.toByteArray(),StandardCharsets.UTF_8);}catch(Exception e){throw new RuntimeException(e);}
        Gale.BUS.listen(TickEvent.Post.class,Priority.MONITOR,e->step(),"customtest");
    }
    private static void line(String s){report.add(s);Gale.LOG.info("[customtest] "+s);}
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);line("PASS "+text);}
    private static Object script(gale.module.Module m)throws Exception{Field field=m.getClass().getDeclaredField("script");field.setAccessible(true);return field.get(m);}
    private static void step(){
        if(done)return;ticks++;
        try{
            if(ticks>9000)throw new AssertionError("customization test timed out at phase "+phase);
            if(phase==0&&ticks>40&&mc.currentScreen instanceof GuiMainMenu){EasyScripts.open();phase=1;}
            if(phase==1&&mc.currentScreen instanceof EasyScreen){Field f=EasyScreen.class.getDeclaredField("editor");f.setAccessible(true);EmbeddedEditor e=(EmbeddedEditor)f.get(mc.currentScreen);if(e!=null&&e.browser()!=null&&e.browser().hasFrame()){
                browser=e.browser();browser.getClient().addDisplayHandler(new CefDisplayHandlerAdapter(){
                    @Override public boolean onConsoleMessage(CefBrowser b,CefSettings.LogSeverity level,String message,String source,int line){if(message.startsWith("CUSTOMTEST:")){Scheduler.main(()->receive(message.substring(11)));return true;}if(level==CefSettings.LogSeverity.LOGSEVERITY_ERROR)Gale.LOG.warn("[customtest JS] "+message);return false;}
                });phase=2;
            }}
            if(phase==2&&ticks-last>20){last=ticks;browser.executeJavaScript("window.customProjectName="+EasyGenerator.quote(PROJECT)+";window.customJavaName="+EasyGenerator.quote(JAVA)+";window.customJavaSource="+EasyGenerator.quote(javaSource())+";"+testJS,browser.getURL(),0);}
            if(phase==3&&mc.theWorld!=null&&mc.thePlayer!=null){worldTicks++;if(worldTicks>50){gale.module.Module module=Gale.modules().get(JAVA);Object s=script(module);Class<?> c=s.getClass();check(module.isEnabled(),"custom Java module remains enabled in the world");check(c.getField("frames").getInt(s)>5,"custom HUD draws during real HUD render callbacks");check(c.getField("inputs").getInt(s)>5,"input events expose editable values");check(c.getField("updates").getInt(s)>5,"player update callbacks run in game");phase=4;Scheduler.later(2,()->ScreenShotHelper.saveScreenshot(mc.mcDataDir,"easy-custom-hud.png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer()));Scheduler.later(8,()->finish(null));}}
        }catch(Throwable t){finish(t);}
    }
    private static void receive(String message){
        if(done)return;
        try{JsonObject data=new JsonParser().parse(message).getAsJsonObject();String kind=data.get("kind").getAsString();
            if(kind.equals("pass"))line("PASS "+data.get("value").getAsString());
            if(kind.equals("shot"))Scheduler.later(2,()->ScreenShotHelper.saveScreenshot(mc.mcDataDir,data.get("value").getAsString(),mc.displayWidth,mc.displayHeight,mc.getFramebuffer()));
            if(kind.equals("fail"))throw new AssertionError(data.get("value").getAsString());
            if(kind.equals("settings")){gale.module.Module m=Gale.modules().get(PROJECT);check(m.getCategory()==gale.module.Category.RENDER,"custom category is reflected in ModuleManager");check(m.getSetting("Scale").getValue().equals(2.5),"parameter panel changes the real module setting");Scheduler.later(2,()->ScreenShotHelper.saveScreenshot(mc.mcDataDir,"easy-custom-blocks.png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer()));}
            if(kind.equals("world")){phase=3;Gale.modules().get(PROJECT).setEnabled(false);mc.gameSettings.pauseOnLostFocus=false;mc.launchIntegratedServer("GaleEasyCustomizationValidation","Gale script customization validation",new WorldSettings(424242,WorldSettings.GameType.CREATIVE,false,false,WorldType.FLAT));}
        }catch(Throwable t){finish(t);}
    }
    private static String javaSource(){return "import gale.easy.*; import java.util.*; public final class "+JAVA+" extends GaleScript { public int frames,inputs,updates; public String category(){return \"RENDER\";} public List<ScriptSetting> settings(){return Arrays.asList(ScriptSetting.number(\"X\",24,0,500,1),ScriptSetting.color(\"Accent\",\"#a28aff\"));} public void onEnable(){print(\"Java customization ready\");} public void onRender(){frames++; draw(\"rounded\",setting(\"X\"),24,180,65,8,\"#dd151b2c\");draw(\"scaledText\",\"Custom Gale HUD\",36,35,1.2,setting(\"Accent\"));hud(op(\"join\",\"Health: \",sense(\"health\")),36,56,\"#ffffff\");draw(\"rect\",36,75,156,5,setting(\"Accent\"));} public void onEvent(String event){if(event.equals(\"input\")){inputs++;editEvent(\"forward\",0d);}if(event.equals(\"update\"))updates++;} }";}
    private static void finish(Throwable failure){
        if(done)return;done=true;if(failure!=null){line("FAIL "+failure);Gale.LOG.error("[customtest] failed",failure);}else line("PASS all customization in-game checks");
        mc.gameSettings.pauseOnLostFocus=pause;
        try{Files.write(mc.mcDataDir.toPath().resolve("gale-customization-test.txt"),report,StandardCharsets.UTF_8);for(String name:new String[]{PROJECT,JAVA}){gale.module.Module m=Gale.modules().get(name);if(m!=null)m.setEnabled(false);}Files.deleteIfExists(EasyScripts.store().root().resolve(PROJECT+".gale.json"));Files.deleteIfExists(EasyScripts.store().root().resolve(JAVA+".java"));EasyScripts.reload();}catch(Exception e){Gale.LOG.error("Custom test cleanup",e);}
        Scheduler.later(10,mc::shutdown);
    }
}
