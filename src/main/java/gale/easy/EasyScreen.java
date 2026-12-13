package gale.easy;

import gale.Gale;
import net.minecraft.client.gui.*;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.cef.browser.GaleBrowser;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;

/** Embedded Chromium editor, with browser pixels and native input in the Minecraft window. */
public final class EasyScreen extends GuiScreen {
    private final GuiScreen parent;
    private EmbeddedEditor editor;
    private String error="";
    private int mouseX,mouseY,lastButton=-1,clickCount;
    private long lastClick;
    public EasyScreen(GuiScreen parent){this.parent=parent;}
    @Override public void initGui(){
        Keyboard.enableRepeatEvents(true);buttonList.clear();
        buttonList.add(new GuiButton(0,4,2,64,20,"Back"));
        buttonList.add(new GuiButton(1,72,2,124,20,"Open in browser"));
        try{
            if(editor==null)editor=new EmbeddedEditor(EasyScripts.editorUrl()+"?embedded=1",browserWidth(),browserHeight());
            else editor.resize(browserWidth(),browserHeight());
        }catch(Throwable t){error=t.toString();Gale.LOG.error("Easy editor unavailable",t);}
    }
    // CSS uses a consistent logical resolution across Minecraft GUI scale settings.
    private int browserWidth(){return Math.max(960,Math.min(1920,mc.displayWidth));}
    private int browserHeight(){return Math.max(300,Math.round(browserWidth()*height/(float)Math.max(1,width)));}
    private GaleBrowser browser(){return editor==null?null:editor.browser();}
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();
        boolean drawn=false;
        if(editor!=null)try{drawn=editor.draw(width,height,0);}catch(Throwable t){error=t.toString();}
        for(GuiButton button:buttonList)button.visible=!drawn;
        if(!drawn){
            drawCenteredString(fontRendererObj,"Gale Scripts / Easy Mode",width/2,height/2-24,0xffffff);
            String message=error.isEmpty()?(editor==null?"Preparing editor":editor.status()):error;
            for(String line:fontRendererObj.listFormattedStringToWidth(message,Math.max(80,width-40))){drawCenteredString(fontRendererObj,line,width/2,height/2,0xffcc80);}
            drawCenteredString(fontRendererObj,"First launch downloads Chromium. Please wait.",width/2,height/2+24,0xaaaaaa);
        }
        if(!drawn){drawRect(0,0,width,24,0xff151b2b);super.drawScreen(x,y,partial);}
    }
    private int mods(){int m=0;if(isCtrlKeyDown())m|=InputEvent.CTRL_DOWN_MASK;if(isShiftKeyDown())m|=InputEvent.SHIFT_DOWN_MASK;if(Keyboard.isKeyDown(Keyboard.KEY_LMENU)||Keyboard.isKeyDown(Keyboard.KEY_RMENU))m|=InputEvent.ALT_DOWN_MASK;return m;}
    @Override public void handleMouseInput()throws IOException{
        super.handleMouseInput();GaleBrowser b=browser();if(b==null)return;
        int sx=Mouse.getEventX()*width/mc.displayWidth,sy=height-Mouse.getEventY()*height/mc.displayHeight-1;
        mouseX=Math.round(sx*(float)browserWidth()/width);mouseY=Math.round(sy*(float)browserHeight()/Math.max(1,height));
        b.mouseMove(mouseX,mouseY,mods(),false);
        int wheel=Mouse.getEventDWheel(),button=Mouse.getEventButton();
        if(wheel!=0)b.wheel(mouseX,mouseY,mods(),-Integer.signum(wheel));
        if(button>=0&&button<3){
            boolean down=Mouse.getEventButtonState();
            if(down){long now=System.currentTimeMillis();clickCount=button==lastButton&&now-lastClick<400?Math.min(3,clickCount+1):1;lastClick=now;lastButton=button;}
            b.mouseButton(mouseX,mouseY,mods(),button==0?1:button==1?3:2,down,Math.max(1,clickCount));
        }
    }
    @Override public void handleKeyboardInput()throws IOException{
        int key=Keyboard.getEventKey();char c=Keyboard.getEventCharacter();boolean down=Keyboard.getEventKeyState();
        if(key==Keyboard.KEY_ESCAPE&&down){mc.displayGuiScreen(parent);return;}
        GaleBrowser b=browser();if(b==null){super.handleKeyboardInput();return;}
        b.key(awtKey(key,c),c==0?KeyEvent.CHAR_UNDEFINED:c,mods(),down,key&127);
    }
    private static int awtKey(int key,char c){
        String name=Keyboard.getKeyName(key);if(name==null)return KeyEvent.VK_UNDEFINED;
        switch(name){case "BACK":return KeyEvent.VK_BACK_SPACE;case "RETURN":case "NUMPADENTER":return KeyEvent.VK_ENTER;case "LMENU":case "RMENU":return KeyEvent.VK_ALT;case "LCONTROL":case "RCONTROL":return KeyEvent.VK_CONTROL;case "LSHIFT":case "RSHIFT":return KeyEvent.VK_SHIFT;case "CAPITAL":return KeyEvent.VK_CAPS_LOCK;case "PRIOR":return KeyEvent.VK_PAGE_UP;case "NEXT":return KeyEvent.VK_PAGE_DOWN;case "EQUALS":return KeyEvent.VK_EQUALS;case "LBRACKET":return KeyEvent.VK_OPEN_BRACKET;case "RBRACKET":return KeyEvent.VK_CLOSE_BRACKET;case "GRAVE":return KeyEvent.VK_BACK_QUOTE;case "APOSTROPHE":return KeyEvent.VK_QUOTE;}
        try{return KeyEvent.class.getField("VK_"+name).getInt(null);}catch(Exception e){return c==0?KeyEvent.VK_UNDEFINED:KeyEvent.getExtendedKeyCodeForChar(Character.toUpperCase(c));}
    }
    @Override protected void actionPerformed(GuiButton b){if(b.id==0)mc.displayGuiScreen(parent);if(b.id==1)try{java.awt.Desktop.getDesktop().browse(new java.net.URI(EasyScripts.editorUrl()));}catch(Exception e){error=e.toString();}}
    @Override public void onGuiClosed(){if(editor!=null){editor.close();editor=null;}Keyboard.enableRepeatEvents(false);}
    public void back(){mc.displayGuiScreen(parent);}
    @Override public boolean doesGuiPauseGame(){return false;}
}
