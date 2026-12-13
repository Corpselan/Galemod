package org.cef.browser;

import org.cef.CefBrowserSettings;
import org.cef.CefClient;
import org.cef.callback.CefDragData;
import org.cef.handler.CefRenderHandler;
import org.cef.handler.CefScreenInfo;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.lang.reflect.Field;

/** Native JCEF OSR surface; pixels are copied before the native paint callback returns.
 * Lives in org.cef.browser because JCEF's native browser base is package-private.
 * Does not create an AWT window or a second OpenGL context.
 */
public final class GaleBrowser extends CefBrowser_N implements CefRenderHandler {
    public static final class Frame {
        public final int width,height;
        public final byte[] bgra;
        Frame(int w,int h,byte[] data){width=w;height=h;bgra=data;}
    }
    private final Canvas input=new Canvas();
    private volatile int width,height;
    private final AtomicReference<Frame> pending=new AtomicReference<>();
    private byte[] base,popupPixels;
    private int baseWidth,baseHeight,popupWidth,popupHeight;
    private Rectangle popupRect=new Rectangle();
    private boolean popupVisible;
    private int buttons;
    private volatile Frame latest;
    private static final Field SCANCODE=scanField();
    private static Field scanField(){try{Field field=KeyEvent.class.getDeclaredField("scancode");field.setAccessible(true);return field;}catch(Exception e){return null;}}

    public GaleBrowser(CefClient client,String url,int w,int h){
        super(client,url,null,null,null,settings());width=w;height=h;
    }
    private static CefBrowserSettings settings(){CefBrowserSettings s=new CefBrowserSettings();s.windowless_frame_rate=30;return s;}
    @Override public void createImmediately(){createBrowser(getClient(),0,getUrl(),true,false,null,getRequestContext());}
    @Override public Component getUIComponent(){return input;}
    @Override public CefRenderHandler getRenderHandler(){return this;}
    @Override protected CefBrowser_N createDevToolsBrowser(CefClient c,String u,CefRequestContext r,CefBrowser_N p,Point at){throw new UnsupportedOperationException("DevTools window is not used by the editor");}
    public void resize(int w,int h){if(width==w&&height==h)return;width=w;height=h;wasResized(w,h);}
    public Frame pollFrame(){return pending.getAndSet(null);}
    public boolean hasFrame(){return latest!=null;}
    @Override public Rectangle getViewRect(CefBrowser b){return new Rectangle(0,0,width,height);}
    @Override public Point getScreenPoint(CefBrowser b,Point p){return p;}
    @Override public boolean getScreenInfo(CefBrowser b,CefScreenInfo s){s.Set(1,32,8,false,getViewRect(b),getViewRect(b));return true;}
    @Override public synchronized void onPopupShow(CefBrowser b,boolean show){popupVisible=show;if(!show)popupPixels=null;publish();}
    @Override public synchronized void onPopupSize(CefBrowser b,Rectangle r){popupRect=new Rectangle(r);}
    @Override public synchronized void onPaint(CefBrowser b,boolean popup,Rectangle[] dirty,ByteBuffer pixels,int w,int h){
        if(w<1||h<1||w>8192||h>8192)return;
        byte[] data=new byte[w*h*4];pixels.duplicate().get(data);
        if(popup){popupPixels=data;popupWidth=w;popupHeight=h;}else{base=data;baseWidth=w;baseHeight=h;}
        publish();
    }
    private void publish(){
        if(base==null)return;
        byte[] data=base;
        if(popupVisible&&popupPixels!=null){
            data=base.clone();
            for(int y=0;y<popupHeight;y++){
                int dy=popupRect.y+y,x=Math.max(0,popupRect.x),sx=Math.max(0,-popupRect.x);
                int length=Math.min(popupWidth-sx,baseWidth-x);
                if(dy>=0&&dy<baseHeight&&length>0)System.arraycopy(popupPixels,(y*popupWidth+sx)*4,data,(dy*baseWidth+x)*4,length*4);
            }
        }
        Frame frame=new Frame(baseWidth,baseHeight,data);latest=frame;pending.set(frame);
    }
    public void mouseMove(int x,int y,int mods,boolean leave){sendMouseEvent(new MouseEvent(input,leave?MouseEvent.MOUSE_EXITED:buttons==0?MouseEvent.MOUSE_MOVED:MouseEvent.MOUSE_DRAGGED,System.currentTimeMillis(),mods|buttons,x,y,0,false,0));}
    public void mouseButton(int x,int y,int mods,int button,boolean down,int clicks){
        int mask=InputEvent.getMaskForButton(button);if(down)buttons|=mask;else buttons&=~mask;
        sendMouseEvent(new MouseEvent(input,down?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_RELEASED,System.currentTimeMillis(),mods|buttons,x,y,clicks,false,button));
        if(!down)sendMouseEvent(new MouseEvent(input,MouseEvent.MOUSE_CLICKED,System.currentTimeMillis(),mods|buttons,x,y,clicks,false,button));
        if(down)setFocus(true);
    }
    public void wheel(int x,int y,int mods,int amount){sendMouseWheelEvent(new MouseWheelEvent(input,MouseEvent.MOUSE_WHEEL,System.currentTimeMillis(),mods|buttons,x,y,0,false,MouseWheelEvent.WHEEL_UNIT_SCROLL,3,amount));}
    public void key(int code,char ch,int mods,boolean down){
        key(code,ch,mods,down,scanCode(code));
    }
    public void key(int code,char ch,int mods,boolean down,int scan){
        KeyEvent event=new KeyEvent(input,down?KeyEvent.KEY_PRESSED:KeyEvent.KEY_RELEASED,System.currentTimeMillis(),mods,code,ch);
        // JCEF on Windows reads AWT's private hardware scancode, not getKeyCode().
        if(SCANCODE!=null)try{SCANCODE.setLong(event,scan);}catch(IllegalAccessException e){throw new IllegalStateException(e);}
        sendKeyEvent(event);
        if(down&&ch!=0&&ch!=KeyEvent.CHAR_UNDEFINED&&(mods&(InputEvent.CTRL_DOWN_MASK|InputEvent.ALT_DOWN_MASK))==0)sendKeyEvent(new KeyEvent(input,KeyEvent.KEY_TYPED,System.currentTimeMillis(),mods,KeyEvent.VK_UNDEFINED,ch));
    }
    private static int scanCode(int code){
        String letters="ABCDEFGHIJKLMNOPQRSTUVWXYZ";int i=letters.indexOf(code);int[] scans={30,48,46,32,18,33,34,35,23,36,37,38,50,49,24,25,16,19,31,20,22,47,17,45,21,44};if(i>=0)return scans[i];
        if(code>=KeyEvent.VK_1&&code<=KeyEvent.VK_9)return code-KeyEvent.VK_1+2;if(code==KeyEvent.VK_0)return 11;
        switch(code){case KeyEvent.VK_BACK_SPACE:return 14;case KeyEvent.VK_ENTER:return 28;case KeyEvent.VK_TAB:return 15;case KeyEvent.VK_SPACE:return 57;case KeyEvent.VK_LEFT:return 75;case KeyEvent.VK_RIGHT:return 77;case KeyEvent.VK_UP:return 72;case KeyEvent.VK_DOWN:return 80;case KeyEvent.VK_DELETE:return 83;case KeyEvent.VK_HOME:return 71;case KeyEvent.VK_END:return 79;case KeyEvent.VK_CONTROL:return 29;case KeyEvent.VK_SHIFT:return 42;case KeyEvent.VK_ALT:return 56;default:return 0;}
    }
    @Override public CompletableFuture<BufferedImage> createScreenshot(boolean nativeResolution){
        Frame f=latest;if(f==null){CompletableFuture<BufferedImage> r=new CompletableFuture<>();r.completeExceptionally(new IllegalStateException("Browser has not painted"));return r;}
        BufferedImage image=new BufferedImage(f.width,f.height,BufferedImage.TYPE_INT_ARGB);
        int[] argb=new int[f.width*f.height];for(int i=0;i<argb.length;i++){int o=i*4;argb[i]=((f.bgra[o+3]&255)<<24)|((f.bgra[o+2]&255)<<16)|((f.bgra[o+1]&255)<<8)|(f.bgra[o]&255);}
        image.setRGB(0,0,f.width,f.height,argb,0,f.width);return CompletableFuture.completedFuture(image);
    }
    @Override public boolean onCursorChange(CefBrowser b,int c){return true;}
    @Override public boolean startDragging(CefBrowser b,CefDragData d,int mask,int x,int y){return false;}
    @Override public void updateDragCursor(CefBrowser b,int op){}
    @Override public void addOnPaintListener(Consumer<CefPaintEvent> c){}
    @Override public void setOnPaintListener(Consumer<CefPaintEvent> c){}
    @Override public void removeOnPaintListener(Consumer<CefPaintEvent> c){}
}
