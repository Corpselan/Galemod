package gale.engine.modules;

import gale.Gale;
import gale.engine.EngineGaleModule;
import gale.engine.EngineSetup;
import gale.engine.events.EventManager;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.property.BooleanProperty;
import gale.engine.settings.property.IntegerProperty;
import gale.engine.utils.animation.AnimationUtil;
import gale.engine.utils.interfaces.MC;
import java.awt.Color;
import java.util.ArrayList;

/**
 * Augustus's module base, rewritten for the port. The modules (gale.engine.modules.*) run on it unchanged: settings,
 * event subscriptions by id and priority, onEnable/onDisable and isToggled behave as in Augustus.
 *
 * <p>Each real module gets a Gale module ({@link AugGaleModule}, named "Aug" + name) that Gale lists, binds, saves and
 * switches; switching it runs Augustus's toggle order here: event subscriptions change first (with the old state),
 * then the state flips, then onEnable / onDisable. Stand-in modules made with {@link #Module(String)} (Augustus's
 * modules the ported ones look at but that were not ported) have no Gale module and stay off.</p>
 */
public abstract class Module extends AbstractFeature implements MC, Comparable {
   public final BooleanProperty mT;
   private final BooleanProperty mC;
   private final IntegerProperty mK;
   private String name;
   private String displayName;
   private String germanName;
   private String description;
   private final Categorys categorys;
   private Color color;
   private final ArrayList settings;
   private final ArrayList toggleListeners;
   private String rawSuffix;
   public AnimationUtil toggleAnimation;
   public boolean alwaysEnabled;
   private long lastToggleTimeMs;
   private boolean toggledByKey;
   private boolean hiddenInGui;
   private boolean hiddenFromConfig;
   private boolean toggleLocked;
   private boolean engineToggled;
   private final EngineGaleModule galeModule;
   private final BooleanValue loadFromConfig;
   private final BooleanValue showInArrayList;
   private final BooleanValue toggleSound;
   private final BooleanValue keyHoldMode;

   /** A stand-in for one of Augustus's modules that was not ported: no Gale module, always off. */
   public Module(String str) {
      super(null, str);
      this.mT = new BooleanProperty(this, "M_T", false);
      this.mC = new BooleanProperty(this, "M_C", true);
      this.mK = new IntegerProperty(this, "M_K", 0);
      this.name = str;
      this.displayName = str;
      this.germanName = str;
      this.description = "";
      this.categorys = Categorys.MISC;
      this.color = Color.GREEN;
      this.settings = new ArrayList();
      this.toggleListeners = new ArrayList();
      this.rawSuffix = "";
      this.toggleAnimation = new AnimationUtil(0.0F, 0.0F, 0.0F, 0.0F);
      this.lastToggleTimeMs = System.currentTimeMillis();
      this.loadFromConfig = new BooleanValue("LoadFromConfig", true);
      this.showInArrayList = new BooleanValue("ShowInArrayList", true);
      this.toggleSound = new BooleanValue("ToggleSound", true);
      this.keyHoldMode = new BooleanValue("KeyHoldMode", false);
      this.galeModule = null;
   }

   public Module(String str, String str2, Color color2, Categorys categorys2) {
      this(str, str2, false, color2, categorys2);
   }

   public Module(String str, String str2, boolean alwaysOn, Color color2, Categorys categorys2) {
      super(null, str);
      this.mT = new BooleanProperty(this, "M_T", false);
      this.mC = new BooleanProperty(this, "M_C", true);
      this.mK = new IntegerProperty(this, "M_K", 0);
      this.name = str;
      this.displayName = str;
      this.germanName = str2;
      this.description = "";
      this.categorys = categorys2;
      this.color = color2;
      this.settings = new ArrayList();
      this.toggleListeners = new ArrayList();
      this.rawSuffix = "";
      this.toggleAnimation = new AnimationUtil(0.0F, 0.0F, 0.0F, 0.0F);
      this.lastToggleTimeMs = System.currentTimeMillis();
      this.loadFromConfig = new BooleanValue("LoadFromConfig", true);
      this.showInArrayList = new BooleanValue("ShowInArrayList", true);
      this.toggleSound = new BooleanValue("ToggleSound", true);
      this.keyHoldMode = new BooleanValue("KeyHoldMode", false);
      this.alwaysEnabled = alwaysOn;
      this.galeModule = new EngineGaleModule(this, EngineSetup.galeName(str), EngineSetup.galeCategory(categorys2));
   }

   /** The Gale module standing for this one (null for a stand-in). */
   public EngineGaleModule getGaleModule() {
      return this.galeModule;
   }

   public void onClientInit() {
   }

   // ------------------------------------------------------------------ toggling

   public void toggle() {
      this.toggle(true);
   }

   public void toggle(boolean sort) {
      this.setToggled(!this.isToggled(), sort);
   }

   public abstract void onEnable();

   public abstract void onDisable();

   public abstract void updateEventSubscriptions();

   /** Called by the Gale module when Gale switches it: Augustus's toggle order. */
   public final void galeSwitched(boolean on) {
      if (on == this.engineToggled) {
         return;
      }

      if (on) {
         this.lastToggleTimeMs = System.currentTimeMillis();
      }

      // with the old state: subscribe when switching on, unsubscribe when switching off
      this.updateEventSubscriptions();
      this.engineToggled = on;
      this.mT.setValue(on);
      try {
         if (on) {
            this.onEnable();
         } else {
            this.onDisable();
         }
      } catch (Throwable t) {
         Gale.LOG.error("[Engine] {} threw in {}", this.name, on ? "onEnable" : "onDisable", t);
      }

      for (Object listener : this.toggleListeners) {
         try {
            ((ModuleToggleListener)listener).onModuleToggled(on);
         } catch (Throwable t) {
            Gale.LOG.error("[Engine] toggle listener of {} threw", this.name, t);
         }
      }

      EngineSetup.onModuleSwitched(this, on);
   }

   public void toggleEventSubscription(int id, int priority) {
      if (this.engineToggled) {
         EventManager.getEventBus().unsubscribe(id, this);
      } else {
         EventManager.getEventBus().subscribe(id, this, priority);
      }
   }

   public void toggleEventSubscription(int id) {
      this.toggleEventSubscription(id, (byte)0);
   }

   public boolean isToggled() {
      return this.engineToggled;
   }

   public void setToggled(boolean flag) {
      this.setToggled(flag, true);
   }

   public void setToggled(boolean flag, boolean sort) {
      if (this.toggleLocked || flag == this.engineToggled) {
         return;
      }

      if (this.galeModule != null) {
         this.galeModule.setEnabled(flag);
      } else if (!flag) {
         this.galeSwitched(false);
      }

      this.toggledByKey = false;
   }

   public void setToggleLocked(boolean flag) {
      this.toggleLocked = flag;
   }

   // ------------------------------------------------------------------ names and display

   public Color getColor() {
      return this.color;
   }

   public void setColor(Color color2) {
      this.color = color2;
   }

   public String getName2() {
      return this.name;
   }

   public void setName(String str) {
      this.name = str;
      this.displayName = str;
   }

   public String getFullDisplayName() {
      return this.rawSuffix.isEmpty() ? this.displayName : this.displayName + " " + this.rawSuffix;
   }

   public String getFormattedSuffix() {
      return this.rawSuffix.isEmpty() ? "" : " " + this.rawSuffix;
   }

   public String getDisplayName() {
      return this.displayName;
   }

   public void updateDisplayName() {
   }

   public double getNameWidth() {
      return mc.fontRendererObj == null ? 0.0 : (double)mc.fontRendererObj.getStringWidth(this.displayName);
   }

   public void setSuffix(String str) {
      this.rawSuffix = str == null ? "" : str;
   }

   public String getRawSuffix() {
      return this.rawSuffix;
   }

   /** One-line "what am I doing right now"; modules override for more detail (shown as the Gale module's info). */
   public String getDebugStatus() {
      return this.rawSuffix == null ? "" : this.rawSuffix;
   }

   public String getGermanName() {
      return this.germanName;
   }

   public String getDescription() {
      return this.description;
   }

   public void setDescription(String str) {
      this.description = str;
   }

   public double getFullDisplayWidth() {
      return this.getNameWidth();
   }

   public double getDisplayHeight() {
      return mc.fontRendererObj == null ? 9.0 : (double)mc.fontRendererObj.FONT_HEIGHT;
   }

   public int compareDisplayOrder(Module module) {
      return Double.compare(module.getNameWidth(), this.getNameWidth());
   }

   @Override
   public int compareTo(Object other) {
      return other instanceof Module ? this.compareDisplayOrder((Module)other) : 0;
   }

   // ------------------------------------------------------------------ keys, flags, settings

   public int getKeyCode() {
      return this.galeModule != null ? this.galeModule.getKey() : (Integer)this.mK.getValue();
   }

   public void setKeyCode(int n) {
      this.mK.setValue(n);
      if (this.galeModule != null) {
         this.galeModule.setKey(n);
      }
   }

   public void setToggleSoundEnabled(boolean flag) {
      this.toggleSound.setValue(flag);
   }

   public boolean isToggleSoundEnabled() {
      return this.toggleSound.getValue();
   }

   public void setKeyHoldMode(boolean flag) {
      this.keyHoldMode.setValue(flag);
      if (this.galeModule != null) {
         this.galeModule.setBindMode(flag ? gale.module.Module.BindMode.HOLD : gale.module.Module.BindMode.TOGGLE);
      }
   }

   public boolean isKeyHoldMode() {
      return this.keyHoldMode.getValue();
   }

   public Categorys getCategorys() {
      return this.categorys;
   }

   public boolean isLoadFromConfig() {
      return (Boolean)this.mC.getValue();
   }

   public void setLoadFromConfig(boolean flag) {
      this.mC.setValue(flag);
      this.loadFromConfig.setValue(flag);
   }

   public ArrayList getSettings() {
      return this.settings;
   }

   public boolean isShownInArrayList() {
      return this.showInArrayList.getValue();
   }

   public void setShowInArrayList(boolean flag) {
      this.showInArrayList.setValue(flag);
      if (this.galeModule != null) {
         this.galeModule.setHidden(!flag);
      }
   }

   public long getLastToggleTimeMs() {
      return this.lastToggleTimeMs;
   }

   public boolean isToggledByKey() {
      return this.toggledByKey;
   }

   public void setToggledByKey(boolean flag) {
      this.toggledByKey = flag;
   }

   public ArrayList getToggleListeners() {
      return this.toggleListeners;
   }

   public boolean isHiddenInGui() {
      return this.hiddenInGui;
   }

   public boolean isHiddenFromConfig() {
      return this.hiddenFromConfig;
   }

   public void markHidden() {
      this.hiddenInGui = true;
      this.hiddenFromConfig = true;
   }

   public void setHiddenInGui(boolean flag) {
      this.hiddenInGui = flag;
   }

   public void sendChatMessage2(String str) {
      gale.util.ChatUtil.print(str);
   }

   public void sendChatMessage(double d) {
      gale.util.ChatUtil.print(String.valueOf(d));
   }
}
