package gale.easy;

import gale.Gale;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.*;
import org.cef.handler.*;
import org.cef.network.CefRequest;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

/** Coordinates the native browser with Minecraft's render thread. */
public final class EmbeddedEditor implements AutoCloseable {
    private final CompletableFuture<CefApp> runtime;
    private final String url;
    private CefClient client;
    private GaleBrowser browser;
    private int texture,w,h,textureW,textureH;
    private ByteBuffer upload;
    private volatile String error="";
    private boolean closed;
    public EmbeddedEditor(String url,int width,int height){
        this.url=url;w=width;h=height;
        runtime=ChromiumRuntime.start(new File(Gale.config().dir(),"browser/146.0.10"));
    }
    public String status(){return !error.isEmpty()?error:ChromiumRuntime.status;}
    public GaleBrowser browser(){return browser;}
    public void resize(int width,int height){w=width;h=height;if(browser!=null)browser.resize(w,h);}
    private void initialize(){
        if(browser!=null||!runtime.isDone()||closed||!error.isEmpty())return;
        try{
            client=runtime.join().createClient();
            client.addRequestHandler(new CefRequestHandlerAdapter(){
                @Override public boolean onBeforeBrowse(CefBrowser b,CefFrame f,CefRequest r,boolean gesture,boolean redirect){return !r.getURL().equals(url);}
                @Override public boolean onOpenURLFromTab(CefBrowser b,CefFrame f,String target,boolean gesture){return true;}
            });
            client.addLoadHandler(new CefLoadHandlerAdapter(){
                @Override public void onLoadError(CefBrowser b,CefFrame f,ErrorCode code,String message,String failed){error="Editor: "+message;}
            });
            browser=new GaleBrowser(client,url,w,h);browser.createImmediately();browser.setFocus(true);
        }catch(Throwable t){error=t.toString();Gale.LOG.error("Chromium editor failed",t);}
    }
    public boolean draw(int width,int height,int top){
        initialize();if(browser==null)return false;
        GaleBrowser.Frame frame=browser.pollFrame();
        if(frame!=null){
            if(texture==0)texture=GlStateManager.generateTexture();
            GlStateManager.bindTexture(texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
            if(upload==null||upload.capacity()<frame.bgra.length)upload=BufferUtils.createByteBuffer(frame.bgra.length);
            upload.clear();upload.put(frame.bgra);upload.flip();
            if(textureW!=frame.width||textureH!=frame.height){
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGBA,frame.width,frame.height,0,GL12.GL_BGRA,GL11.GL_UNSIGNED_BYTE,upload);
                textureW=frame.width;textureH=frame.height;
            }else GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,frame.width,frame.height,GL12.GL_BGRA,GL11.GL_UNSIGNED_BYTE,upload);
        }
        if(texture==0)return false;
        GlStateManager.disableDepth();GlStateManager.disableLighting();GlStateManager.disableBlend();GlStateManager.enableTexture2D();
        GlStateManager.color(1,1,1,1);GlStateManager.bindTexture(texture);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0,0);GL11.glVertex2f(0,top);
        GL11.glTexCoord2f(0,1);GL11.glVertex2f(0,height);
        GL11.glTexCoord2f(1,1);GL11.glVertex2f(width,height);
        GL11.glTexCoord2f(1,0);GL11.glVertex2f(width,top);
        GL11.glEnd();GlStateManager.enableAlpha();GlStateManager.enableDepth();
        return true;
    }
    @Override public void close(){closed=true;if(browser!=null){browser.setCloseAllowed();browser.close(true);browser=null;}if(client!=null){client.dispose();client=null;}if(texture!=0){GlStateManager.deleteTexture(texture);texture=0;}}
}
