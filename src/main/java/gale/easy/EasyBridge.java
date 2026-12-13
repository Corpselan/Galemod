package gale.easy;

import com.google.gson.*;
import gale.Gale;
import gale.core.Scheduler;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicInteger;

/** In-process CEF queries. Browser callbacks never access the Minecraft state off-thread. */
public final class EasyBridge {
    public static final String URL="mod://galemod/easy/index.html";
    private static volatile Object activeBrowser;
    private static Object registeredProvider;
    private static final AtomicInteger pending=new AtomicInteger();
    private EasyBridge(){ }
    public static void register(Object provider)throws Exception{
        if(registeredProvider==provider)return;
        Class<?> handler=Class.forName("net.montoyo.mcef.api.IJSQueryHandler");
        Object proxy=Proxy.newProxyInstance(handler.getClassLoader(),new Class<?>[]{handler},(self,method,args)->{
            if(method.getDeclaringClass()==Object.class){
                switch(method.getName()){case "hashCode":return System.identityHashCode(self);case "equals":return self==args[0];default:return "GaleEasyBridge";}
            }
            if(method.getName().equals("cancelQuery"))return null;
            if(!method.getName().equals("handleQuery"))return false;
            Object browser=args[0];String request=(String)args[2];boolean persistent=(Boolean)args[3];Object callback=args[4];
            if(browser!=activeBrowser||persistent)return false;
            String url=(String)Class.forName("net.montoyo.mcef.api.IBrowser").getMethod("getURL").invoke(browser);
            if(!URL.equals(url))return false;
            if(request==null||request.length()>ScriptStore.MAX_BYTES){failure(callback,"请求过大");return true;}
            JsonObject envelope;
            try{
                envelope=new JsonParser().parse(request).getAsJsonObject();
                if(!"gale.easy".equals(envelope.get("protocol").getAsString())||envelope.get("version").getAsInt()!=1)return false;
            }catch(RuntimeException e){failure(callback,"无效请求");return true;}
            if(pending.incrementAndGet()>16){pending.decrementAndGet();failure(callback,"编辑器请求繁忙，请稍后重试");return true;}
            Scheduler.main(()->{
                try{
                    if(browser!=activeBrowser)return;
                    JsonObject response=EasyScripts.handleMain(envelope.get("action").getAsString(),envelope.getAsJsonObject("body"));
                    Class.forName("net.montoyo.mcef.api.IJSQueryCallback").getMethod("success",String.class).invoke(callback,response.toString());
                }catch(Throwable t){failure(callback,t.getMessage()==null?t.toString():t.getMessage());}
                finally{pending.decrementAndGet();}
            });
            return true;
        });
        Class.forName("net.montoyo.mcef.api.API").getMethod("registerJSQueryHandler",handler).invoke(provider,proxy);
        registeredProvider=provider;
    }
    private static void failure(Object callback,String message){
        try{Class.forName("net.montoyo.mcef.api.IJSQueryCallback").getMethod("failure",int.class,String.class).invoke(callback,400,message);}
        catch(Throwable t){Gale.LOG.debug("Easy browser callback unavailable",t);}
    }
    public static void attach(Object browser){activeBrowser=browser;}
    public static void detach(Object browser){if(activeBrowser==browser)activeBrowser=null;}
}
