package gale.engine.clickgui;

import gale.Gale;
import gale.engine.font.CustomFontUtil;
import gale.engine.settings.Setting;
import gale.engine.settings.SettingChangeListener;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * What the ported settings use from Augustus's ClickGui window. Setting change listeners stay deferred as in Augustus
 * (queued when a value changes, run on the next tick), which some modules rely on (Scaffold's Preset).
 */
public class MainClickGuiWindow {
   private static final ConcurrentLinkedQueue<SettingChangeListener> PENDING_SETTING_LISTENERS = new ConcurrentLinkedQueue<>();
   public Setting contextMenuSetting;
   public int contextMenuX;
   public int contextMenuY;

   public static void enqueueSettingChangeListener(SettingChangeListener listener) {
      PENDING_SETTING_LISTENERS.add(listener);
   }

   /** Runs the queued setting change listeners (AugPort calls this every tick, Augustus did it while drawing its GUI). */
   public static void runPendingSettingListeners() {
      SettingChangeListener listener;
      int guard = 0;
      while ((listener = PENDING_SETTING_LISTENERS.poll()) != null && guard++ < 512) {
         try {
            listener.onChanged();
         } catch (Throwable t) {
            Gale.LOG.error("[Engine] setting change listener threw", t);
         }
      }
   }

   public static void drawTooltip(CustomFontUtil font, String text, int x, int y) {
   }
}
