package gale.devtest;

import gale.easy.*;
import com.google.gson.*;
import org.cef.*;
import org.cef.browser.*;
import org.cef.handler.*;
import java.io.File;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import java.awt.event.*;

/** Checks Chromium's native initialization and local page rendering without starting Minecraft. */
public final class EasyBrowserSmoke {
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]);
        CefApp app=ChromiumRuntime.start(new File(root,"run/galemod/browser/146.0.10")).get(10,TimeUnit.MINUTES);
        try(EditorServer server=new EditorServer((action,request)->{
            JsonObject response=new JsonObject();response.add("scripts",new JsonArray());response.addProperty("loading",false);response.addProperty("compiler",true);return response;
        })){
            server.start();CefClient client=app.createClient();CompletableFuture<String> ready=new CompletableFuture<>();BlockingQueue<String> messages=new LinkedBlockingQueue<>();
            client.addDisplayHandler(new CefDisplayHandlerAdapter(){
                @Override public boolean onConsoleMessage(CefBrowser b,CefSettings.LogSeverity s,String message,String source,int line){System.out.println("JS: "+message);if(message.equals("SMOKE_READY"))ready.complete(message);else if(message.startsWith("SMOKE_"))messages.add(message);return false;}
            });
            client.addLoadHandler(new CefLoadHandlerAdapter(){
                @Override public void onLoadEnd(CefBrowser b,CefFrame f,int status){if(f.isMain())b.executeJavaScript("setTimeout(()=>{if(document.getElementById('connection').textContent.includes('Gale'))console.log('SMOKE_READY');else console.error(document.body.innerText);},1200)",b.getURL(),0);}
            });
            GaleBrowser browser=new GaleBrowser(client,server.url(),1440,820);browser.createImmediately();ready.get(45,TimeUnit.SECONDS);
            File image=new File(root,"build/easy-browser-smoke.png");ImageIO.write(browser.createScreenshot(true).get(),"png",image);
            System.out.println("PASS native Chromium initialized; editor HTML/CSS/JavaScript painted and connected to local HTTP API. Screenshot: "+image);
            browser.executeJavaScript("document.getElementById('new').click();setTimeout(()=>{document.getElementById('name').focus();console.log('SMOKE_FOCUSED');},150)",browser.getURL(),0);
            if(!"SMOKE_FOCUSED".equals(messages.poll(10,TimeUnit.SECONDS)))throw new AssertionError("input focus");
            browser.key(KeyEvent.VK_A,'a',InputEvent.CTRL_DOWN_MASK,true);browser.key(KeyEvent.VK_A,'a',InputEvent.CTRL_DOWN_MASK,false);
            for(char ch:"SmokeName".toCharArray()){int code=KeyEvent.getExtendedKeyCodeForChar(Character.toUpperCase(ch));browser.key(code,ch,0,true);browser.key(code,ch,0,false);}
            browser.executeJavaScript("setTimeout(()=>console.log('SMOKE_VALUE:'+document.getElementById('name').value),300)",browser.getURL(),0);
            String value=messages.poll(10,TimeUnit.SECONDS);if(!"SMOKE_VALUE:SmokeName".equals(value))throw new AssertionError("Keyboard value: "+value);
            System.out.println("PASS native keyboard selects and replaces project name");
            browser.setCloseAllowed();browser.close(true);client.dispose();
        }finally{app.dispose();}
    }
}
