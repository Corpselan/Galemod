package gale.engine;

import gale.Gale;
import gale.engine.modules.Module;
import gale.engine.settings.ActionSetting;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.ColorSetting;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.EnumSettingOption;
import gale.engine.settings.MultiOptionSetting;
import gale.engine.settings.NamedOptionSetting;
import gale.engine.settings.RangeSetting;
import gale.engine.settings.SelectableOption;
import gale.engine.settings.Setting;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.StringValue;
import gale.module.ModuleManager;
import gale.module.setting.BoolSetting;
import gale.module.setting.ModeSetting;
import gale.module.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Shows each ported module's Augustus settings as Gale settings on its {@link AugGaleModule}, in Augustus's order:
 * booleans, numbers, modes, ranges (low-high), colours, multi-option lists (one switch per option) and buttons.
 * Augustus groups become a "▸ Group" switch that folds its settings in and out, and every setting keeps Augustus's own
 * visibility rule. Graph and noise-curve settings have no Gale form and keep their Augustus values.
 *
 * <p>Values flow both ways: changing a Gale setting (GUI, /gale set, config load) writes the Augustus setting;
 * Augustus changing its own value (presets, code) is copied back to Gale on the next tick ({@link #pull()}).</p>
 */
final class SettingBridge {
   private interface Binding {
      /** Copies the Augustus value to Gale if Augustus changed it since the last copy. */
      void pull();
   }

   private static final List<Binding> BINDINGS = new ArrayList<>();

   private SettingBridge() {
   }

   static void link(Module module) {
      EngineGaleModule gale = module.getGaleModule();
      if (gale == null) {
         return;
      }

      Set<String> used = new HashSet<>();
      // Scaffold also carries its Sprint mode's settings (OpenB4's Scaffold): those keep their names, a clashing one of
      // Augustus's gets a number ("SafeWalk 2")
      if (module == Engine.getInstance().getModuleManager().scaffold) used.addAll(ScaffoldSprint.sprintSettingKeys());
      for (Object setting : new ArrayList<Object>(module.getSettings())) {
         try {
            add(gale, (Setting)setting, () -> true, used);
         } catch (Throwable t) {
            Gale.LOG.error("[Engine] {}: setting {} could not be linked", module.getName2(), ((Setting)setting).getName(), t);
         }
      }
   }

   static void pull() {
      for (Binding b : BINDINGS) {
         try {
            b.pull();
         } catch (Throwable ignored) {
         }
      }
   }

   private static String unique(String name, Set<String> used) {
      String n = name == null || name.isEmpty() ? "Setting" : name;
      String candidate = n;
      int i = 2;
      while (!used.add(ModuleManager.key(candidate))) {
         candidate = n + " " + i++;
      }

      return candidate;
   }

   private static String label(Setting setting) {
      String display = setting.getDisplayName();
      return display == null || display.isEmpty() ? setting.getName() : display;
   }

   private static void add(EngineGaleModule gale, Setting setting, BooleanSupplier parentVisible, Set<String> used) {
      BooleanSupplier visible = () -> parentVisible.getAsBoolean() && setting.isVisible();
      if (setting instanceof SettingGroup) {
         SettingGroup group = (SettingGroup)setting;
         BoolSetting header = gale.addSetting(new BoolSetting(unique("▸ " + label(group), used), group.isExpanded()));
         header.visibleWhen(visible);
         header.onChange(v -> group.setExpanded(v));
         BINDINGS.add(new Binding() {
            private boolean last = group.isExpanded();

            @Override
            public void pull() {
               boolean now = group.isExpanded();
               if (now != this.last) {
                  this.last = now;
                  header.set(now);
               }
            }
         });
         BooleanSupplier childVisible = () -> visible.getAsBoolean() && group.isExpanded();
         for (Object child : new ArrayList<Object>(group.getChildren())) {
            add(gale, (Setting)child, childVisible, used);
         }
      } else if (setting instanceof BooleanValue) {
         BooleanValue b = (BooleanValue)setting;
         BoolSetting g = gale.addSetting(new BoolSetting(unique(label(b), used), b.getValue()));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (b.getValue() != v) {
               b.setValue(v);
            }
         });
         BINDINGS.add(new Binding() {
            private boolean last = b.getValue();

            @Override
            public void pull() {
               boolean now = b.getValue();
               if (now != this.last) {
                  this.last = now;
                  g.set(now);
               }
            }
         });
      } else if (setting instanceof DoubleValue) {
         DoubleValue d = (DoubleValue)setting;
         double step = Math.pow(10.0, -Math.max(0, Math.min(d.getDecimalPlaces(), 4)));
         NumberSetting g = gale.addSetting(new NumberSetting(unique(label(d), used), d.getValue(), d.getMinValue(), d.getMaxValue(), step));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (d.getValue() != v) {
               d.setValue(v);
            }
         });
         BINDINGS.add(new Binding() {
            private double last = d.getValue();

            @Override
            public void pull() {
               double now = d.getValue();
               if (now != this.last) {
                  this.last = now;
                  g.set(now);
               }
            }
         });
      } else if (setting instanceof StringValue) {
         StringValue s = (StringValue)setting;
         String[] options = s.getOptions();
         if (options == null || options.length == 0) {
            return;
         }

         String current = Arrays.asList(options).contains(s.getSelectedValue()) ? s.getSelectedValue() : options[0];
         ModeSetting g = gale.addSetting(new ModeSetting(unique(label(s), used), current, options));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (!v.equals(s.getSelectedValue())) {
               s.setSelectedValue(v);
            }
         });
         BINDINGS.add(new Binding() {
            private String last = s.getSelectedValue();

            @Override
            public void pull() {
               String now = s.getSelectedValue();
               if (now != null && !now.equals(this.last)) {
                  this.last = now;
                  if (g.getModes().contains(now)) {
                     g.set(now);
                  }
               }
            }
         });
      } else if (setting instanceof RangeSetting) {
         RangeSetting r = (RangeSetting)setting;
         double step = Math.pow(10.0, -Math.max(0, Math.min(r.min.getDecimalPlaces(), 4)));
         gale.module.setting.RangeSetting g = gale.addSetting(new gale.module.setting.RangeSetting(
            unique(label(r), used), r.getMinValue(), r.getMaxValue(), r.min.getMinValue(), r.min.getMaxValue(), step));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (r.getMinValue() != v[0]) {
               r.setMinValue(v[0]);
            }

            if (r.getMaxValue() != v[1]) {
               r.setMaxValue(v[1]);
            }
         });
         BINDINGS.add(new Binding() {
            private double lastLow = r.getMinValue();
            private double lastHigh = r.getMaxValue();

            @Override
            public void pull() {
               double low = r.getMinValue();
               double high = r.getMaxValue();
               if (low != this.lastLow || high != this.lastHigh) {
                  this.lastLow = low;
                  this.lastHigh = high;
                  g.set(low, high);
               }
            }
         });
      } else if (setting instanceof ColorSetting) {
         ColorSetting c = (ColorSetting)setting;
         gale.module.setting.ColorSetting g = gale.addSetting(new gale.module.setting.ColorSetting(unique(label(c), used), c.bridgeGetArgb()));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (c.bridgeGetArgb() != v) {
               c.bridgeSetArgb(v);
            }
         });
         BINDINGS.add(new Binding() {
            private int last = c.bridgeGetArgb();

            @Override
            public void pull() {
               int now = c.bridgeGetArgb();
               if (now != this.last) {
                  this.last = now;
                  g.setValue(now);
               }
            }
         });
      } else if (setting instanceof MultiOptionSetting) {
         MultiOptionSetting m = (MultiOptionSetting)setting;
         for (SelectableOption option : m.getOptions()) {
            BoolSetting g = gale.addSetting(new BoolSetting(unique(label(m) + ": " + option.getName(), used), option.isSelected()));
            g.visibleWhen(() -> visible.getAsBoolean() && option.isVisible());
            g.onChange(v -> {
               if (option.isSelected() != v) {
                  option.setSelected(v);
               }
            });
            BINDINGS.add(new Binding() {
               private boolean last = option.isSelected();

               @Override
               public void pull() {
                  boolean now = option.isSelected();
                  if (now != this.last) {
                     this.last = now;
                     g.set(now);
                  }
               }
            });
         }
      } else if (setting instanceof gale.engine.settings.MultiModeSetting) {
         // several modes that can be on at once (Velocity's): one switch per mode
         gale.engine.settings.MultiModeSetting mm = (gale.engine.settings.MultiModeSetting)setting;
         java.util.List<?> modes = mm.getSubModes();
         for (int i = 0; i < modes.size(); i++) {
            final int index = i;
            String name = ((gale.engine.modules.modes.AbstractSubMode)modes.get(i)).getName();
            BoolSetting g = gale.addSetting(new BoolSetting(unique(label(mm) + ": " + name, used), mm.getEnabledStates()[i]));
            g.visibleWhen(visible::getAsBoolean);
            g.onChange(v -> mm.setModeEnabled(index, v));
            BINDINGS.add(new Binding() {
               private boolean last = mm.getEnabledStates()[index];

               @Override
               public void pull() {
                  boolean now = mm.getEnabledStates()[index];
                  if (now != this.last) {
                     this.last = now;
                     g.set(now);
                  }
               }
            });
         }
      } else if (setting instanceof NamedOptionSetting) {
         NamedOptionSetting n = (NamedOptionSetting)setting;
         EnumSettingOption[] options = n.getOptions();
         if (options == null || options.length == 0) {
            return;
         }

         String[] names = new String[options.length];
         for (int i = 0; i < options.length; i++) {
            names[i] = options[i].getDisplayName();
         }

         EnumSettingOption selected = n.getSelectedOption();
         ModeSetting g = gale.addSetting(new ModeSetting(unique(label(n), used), selected == null ? names[0] : selected.getDisplayName(), names));
         g.visibleWhen(visible);
         g.onChange(v -> {
            for (EnumSettingOption option : n.getOptions()) {
               if (option.getDisplayName().equals(v) && option != n.getSelectedOption()) {
                  n.setSelectedOption(option);
               }
            }
         });
         BINDINGS.add(new Binding() {
            private EnumSettingOption last = n.getSelectedOption();

            @Override
            public void pull() {
               EnumSettingOption now = n.getSelectedOption();
               if (now != this.last) {
                  this.last = now;
                  if (now != null && g.getModes().contains(now.getDisplayName())) {
                     g.set(now.getDisplayName());
                  }
               }
            }
         });
      } else if (setting instanceof ActionSetting) {
         ActionSetting a = (ActionSetting)setting;
         BoolSetting g = gale.addSetting(new BoolSetting(unique("▶ " + label(a), used), false));
         g.visibleWhen(visible);
         g.onChange(v -> {
            if (v) {
               a.runAction();
               g.set(false);
            }
         });
      }
      // GraphSetting, noise settings, text labels: no Gale form (they keep their Augustus values)
   }
}
