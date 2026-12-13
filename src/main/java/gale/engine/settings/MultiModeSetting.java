package gale.engine.settings;

import gale.engine.ClientManagers;
import gale.engine.font.CustomFontUtil;
import gale.engine.font.FontManager;
import gale.engine.modules.ModuleToggleListener;
import gale.engine.modules.modes.AbstractSubMode;
import gale.engine.render.RenderUtil;
import gale.engine.settings.property.BooleanProperty;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import gale.engine.modules.Module;

public class MultiModeSetting extends Setting implements ModuleToggleListener {
   private final List modeProperties;
   private int dragToggleState;
   private final ConcurrentHashMap modeWidthCache;
   private final boolean[] enabledStates;
   private int labelWidth;
   private static final int SEPARATOR_WIDTH;
   private final Module ownerModule;
   private int renderedHeight;
   private final List subModes;

   @Override
   public int getHeight() {
      return this.renderedHeight;
   }

   public MultiModeSetting(Module module, String str, BiFunction[] biFunctions) {
       super(module, null, str);
      this.modeProperties = new ArrayList();
      this.subModes = new ArrayList();
      this.labelWidth = -1;
      this.modeWidthCache = new ConcurrentHashMap();
      this.dragToggleState = 0;
      this.renderedHeight = 0;
      this.ownerModule = module;
      this.enabledStates = new boolean[biFunctions.length];

      for (int i = 0; i < biFunctions.length; i++) {
         int n = i;
         String name = ((AbstractSubMode)biFunctions[i].apply(null, null)).getName();
         SettingGroup doubleValue = (SettingGroup)(new SettingGroup(module, str + name + "Group_MCSV", true)).withDisplayName(name);
         doubleValue.visibleWhen(() -> this.isSubModeGroupVisible(n, doubleValue));
         AbstractSubMode subMode = (AbstractSubMode)biFunctions[i].apply(module, doubleValue);
         subMode.setVisibilitySupplier(() -> this.enabledStates[n]);
         this.subModes.add(subMode);
         List modeProperties2 = this.modeProperties;
         BooleanProperty booleanProperty2 = (BooleanProperty)new BooleanProperty(this, subMode.getName(), false).withValueSupplier(() -> this.enabledStates[n]);
         Consumer consumer = obj -> {
            this.enabledStates[n] = (Boolean)(obj);
            if (this.ownerModule.isToggled()) {
               boolean flag = (Boolean)(obj);
               subMode.setEnabled(flag);
            }
         };
         modeProperties2.add(booleanProperty2.withOnValueApplied(consumer));
      }

      module.getToggleListeners().add(this);
   }

   public MultiModeSetting(Module module, String str, SettingGroup doubleValue, BiFunction[] biFunctions) {
       super(module, doubleValue, str);
      this.modeProperties = new ArrayList();
      this.subModes = new ArrayList();
      this.labelWidth = -1;
      this.modeWidthCache = new ConcurrentHashMap();
      this.dragToggleState = 0;
      this.renderedHeight = 0;
      this.ownerModule = module;
      this.enabledStates = new boolean[biFunctions.length];

      for (int i = 0; i < biFunctions.length; i++) {
         int n = i;
         String name = ((AbstractSubMode)biFunctions[i].apply(null, null)).getName();
         SettingGroup doubleValue2 = (SettingGroup)(new SettingGroup(module, str + name + "Group_MCSV", true)).withDisplayName(name);
         doubleValue2.visibleWhen(() -> this.isNestedSubModeGroupVisible(n, doubleValue2));
         AbstractSubMode subMode = (AbstractSubMode)biFunctions[i].apply(module, doubleValue2);
         subMode.setVisibilitySupplier(() -> this.enabledStates[n]);
         this.subModes.add(subMode);
         List modeProperties2 = this.modeProperties;
         BooleanProperty booleanProperty2 = (BooleanProperty)new BooleanProperty(this, subMode.getName(), false).withValueSupplier(() -> this.enabledStates[n]);
         Consumer consumer = obj -> {
            this.enabledStates[n] = (Boolean)(obj);
            if (this.ownerModule.isToggled()) {
               boolean flag = (Boolean)(obj);
               subMode.setEnabled(flag);
            }
         };
         modeProperties2.add(booleanProperty2.withOnValueApplied(consumer));
      }

      module.getToggleListeners().add(this);
   }

   @Override
   public void renderTooltip() {
      this.drawDescriptionTooltip(this.labelWidth);
   }

   @Override
   public void render(int n, int n2, int n3, int n4, int n5, int n6, CustomFontUtil customFontUtil, boolean flag) {
      customFontUtil = FontManager.consolas30MultiMode;
      super.render(n, n2, n3, n4, n5, n6, customFontUtil, flag);
      if (flag) {
         String str = this.getDisplayName() + ": ";
         int colorInt = ClientManagers.moduleManager.clickGui.textColor.getColorInt((byte)0);
         int colorInt2 = ClientManagers.moduleManager.clickGui.hoverTextColor.getColorInt((byte)0);
         double d = (double)n3;
         customFontUtil.drawString(str, d, (double)n4, colorInt);
         if (this.consumeLabelDirty(this.labelWidth == -1)) {
            this.labelWidth = (int)customFontUtil.getStringWidth(str);
            this.modeWidthCache.clear();

            for (AbstractSubMode subMode : (Iterable<AbstractSubMode>)(this.subModes)) {
               this.modeWidthCache.put(subMode.getName(), (int)customFontUtil.getStringWidth(subMode.getName()));
            }
         }

         int n7 = n3 + this.labelWidth;
         int n8 = n4;

         for (int i = 0; i < this.subModes.size(); i++) {
            String name3 = ((AbstractSubMode)this.subModes.get(i)).getName();
            if (!name3.isEmpty()) {
               Integer num = (Integer)this.modeWidthCache.get(name3);
               if (num != null) {
                  if (n7 + num + (i < this.subModes.size() - 1 ? SEPARATOR_WIDTH : 0) > n5) {
                     n8 += (int)(customFontUtil.getFontHeight() + 1.0F);
                     n7 = n3 + this.labelWidth;
                  }

                  int n9 = this.enabledStates[i]
                     ? RenderUtil.getHoveredColor(colorInt2, 0.1294, n, n2, n7 - 6, n8, num + 12, (int)(customFontUtil.getFontHeight() + 1.0F))
                     : RenderUtil.getHoveredColor(colorInt, 0.2, n, n2, n7 - 6, n8, num + 12, (int)(customFontUtil.getFontHeight() + 1.0F));
                  d = (double)n7;
                  customFontUtil.drawString(name3, d, (double)n8, n9);
                  n7 += num;
                  if (i < this.subModes.size() - 1) {
                     d = (double)n7;
                     double d6 = (double)n8;
                     double d7 = d;
                     customFontUtil.drawString(", ", d7, d6, colorInt);
                     n7 += SEPARATOR_WIDTH;
                  }

                  if (i > 150) {
                     customFontUtil = FontManager.consolas30MultiOption;
                  }
               }
            }
         }

         this.renderedHeight = (int)((float)n8 + customFontUtil.getFontHeight() + 12.0F - (float)n4);
      }
   }

   private boolean isNestedSubModeGroupVisible(int n, SettingGroup doubleValue) {
      return this.enabledStates[n] && doubleValue.hasVisibleChildren();
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
      super.mouseClicked(mouseX, mouseY, mouseButton);
      boolean flag = false;
      if (mouseButton == 0 || mouseButton == 1) {
         String str = this.getDisplayName() + ": ";
         float renderX2 = (float)this.renderX;
         int n = (int)(renderX2 + this.renderFont.getStringWidth(str));
         int renderY2 = this.renderY;

         for (int i = 0; i < this.subModes.size(); i++) {
            AbstractSubMode subMode = (AbstractSubMode)this.subModes.get(i);
            String name = subMode.getName();
            if (!name.isEmpty()) {
               int stringWidth = (int)this.renderFont.getStringWidth(name);
               renderX2 = (float)(n + stringWidth);
               CustomFontUtil renderFont2 = this.renderFont;
               String str2;
               if (i < this.subModes.size() - 1) {
                  str2 = ", ";
               } else {
                  str2 = "";
               }

               if (renderX2 + renderFont2.getStringWidth(str2) > (float)this.boundsWidth) {
                  renderY2 += (int)this.renderFont.getFontHeight() + 1;
                  renderX2 = (float)this.renderX;
                  n = (int)(renderX2 + this.renderFont.getStringWidth(str));
               }

               if (RenderUtil.isHovered((float)(n - 6), (float)renderY2, (float)(stringWidth + 12), (float)((int)(this.renderFont.getFontHeight() + 1.0F)), mouseX, mouseY)) {
                  this.dragToggleState = this.enabledStates[i] ? 1 : 2;
                  boolean flag2 = !this.enabledStates[i];
                  this.enabledStates[i] = flag2;
                  if (this.ownerModule.isToggled()) {
                     subMode.setEnabled(flag2);
                  }

                  this.notifyValueChanged();
                  this.notifyUserChanged();
                  flag = true;
                  break;
               }

               n += (int)this.renderFont.getStringWidth(name);
               if (i < this.subModes.size() - 1) {
                  String str4 = ", ";
                  n += (int)this.renderFont.getStringWidth(str4);
               }
            }
         }
      }

      return flag;
   }

   @Override
   public Setting withDisplayName(String str) {
      return this.named(str);
   }

   @Override
   public void onModuleToggled(boolean flag) {

      for (int i = 0; i < this.subModes.size(); i++) {
         if (this.enabledStates[i]) {
            ((AbstractSubMode)this.subModes.get(i)).setEnabled(flag);
         }
      }
   }

   public MultiModeSetting named(String str) {
      this.setDisplayName(str);
      return this;
   }

   /** Gale: a mode switched on or off from Gale's settings screen (as a click on it in Augustus's GUI). */
   public void setModeEnabled(int index, boolean on) {
      if (this.enabledStates[index] == on) {
         return;
      }

      this.enabledStates[index] = on;
      if (this.ownerModule.isToggled()) {
         ((AbstractSubMode)this.subModes.get(index)).setEnabled(on);
      }
   }

   /** Gale: a mode on from the start (Augustus starts with none, so a module like Velocity did nothing at first). */
   public MultiModeSetting enabledByDefault(int index) {
      this.enabledStates[index] = true;
      ((BooleanProperty)this.modeProperties.get(index)).setDefaultValue(true);
      return this;
   }

   public boolean[] getEnabledStates() {
      return this.enabledStates;
   }

   @Override
   public void resetToDefault() {

      for (BooleanProperty booleanProperty : (Iterable<BooleanProperty>)(this.modeProperties)) {
         booleanProperty.resetToDefault();
      }
   }

   static {
      String str = ", ";
      SEPARATOR_WIDTH = (int)FontManager.consolas30.getStringWidth(str);
   }

   private boolean isSubModeGroupVisible(int n, SettingGroup doubleValue) {
      return this.enabledStates[n] && doubleValue.hasVisibleChildren();
   }

   @Override
   public Setting withVisibility(SettingVisibilityCondition condition) {
      return this.visibleWhen(condition);
   }

   public List getSubModes() {
      return this.subModes;
   }

   @Override
   public void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
      if (this.dragToggleState != 0) {
         if (clickedMouseButton == 0 || clickedMouseButton == 1) {
            String str = this.getDisplayName() + ": ";
            float renderX2 = (float)this.renderX;
            int n = (int)(renderX2 + this.renderFont.getStringWidth(str));
            int renderY2 = this.renderY;

            for (int i = 0; i < this.subModes.size(); i++) {
               AbstractSubMode subMode = (AbstractSubMode)this.subModes.get(i);
               String name = subMode.getName();
               if (!name.isEmpty()) {
                  int stringWidth = (int)this.renderFont.getStringWidth(name);
                  renderX2 = (float)(n + stringWidth);
                  CustomFontUtil renderFont2 = this.renderFont;
                  String str2;
                  if (i < this.subModes.size() - 1) {
                     str2 = ", ";
                  } else {
                     str2 = "";
                  }

                  if (renderX2 + renderFont2.getStringWidth(str2) > (float)this.boundsWidth) {
                     renderY2 += (int)this.renderFont.getFontHeight() + 1;
                     renderX2 = (float)this.renderX;
                     n = (int)(renderX2 + this.renderFont.getStringWidth(str));
                  }

                  if (RenderUtil.isHovered((float)(n - 6), (float)renderY2, (float)(stringWidth + 12), (float)((int)(this.renderFont.getFontHeight() + 1.0F)), mouseX, mouseY)
                     && this.enabledStates[i] == (this.dragToggleState == 1)) {
                     boolean flag = !this.enabledStates[i];
                     this.enabledStates[i] = flag;
                     if (this.ownerModule.isToggled()) {
                        subMode.setEnabled(flag);
                     }

                     this.notifyValueChanged();
                     this.notifyUserChanged();
                     break;
                  }

                  n += (int)this.renderFont.getStringWidth(name);
                  if (i < this.subModes.size() - 1) {
                     String str4 = ", ";
                     n += (int)this.renderFont.getStringWidth(str4);
                  }
               }
            }
         }
      }
   }

   @Override
   public void mouseReleased(int mouseX, int mouseY, int state) {
      this.dragToggleState = 0;
   }

   public MultiModeSetting visibleWhen(SettingVisibilityCondition condition) {
      this.visibilityCondition = condition;
      return this;
   }

}
