package gale.ui;

import gale.Gale;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chinese names for settings and their options in the settings screens (assets/galemod/lang/settings_zh.txt, one
 * "English=中文" per line). Only what is shown changes: configs, scripts and commands keep the English names, so saved
 * settings stay as they are. A name with no entry is shown as it is.
 */
public final class Lang {
   private static final String FILE = "/assets/galemod/lang/settings_zh.txt";
   private static final String GROUP = "▸ ";
   private static Map<String, String> names;

   private Lang() {
   }

   /** The Chinese name of a setting or option, or the name itself when there is none. */
   public static String t(String name) {
      if (name == null || name.isEmpty()) {
         return name;
      }

      Map<String, String> map = map();
      String zh = map.get(name);
      if (zh != null) {
         return zh;
      }

      // the engine's setting groups are shown as "▸ Name"
      if (name.startsWith(GROUP)) {
         String inner = map.get(name.substring(GROUP.length()));
         if (inner != null) {
            return GROUP + inner;
         }
      }

      return name;
   }

   public static List<String> t(List<String> list) {
      List<String> out = new ArrayList<String>(list.size());
      for (String s : list) {
         out.add(t(s));
      }

      return out;
   }

   private static synchronized Map<String, String> map() {
      if (names == null) {
         names = new HashMap<String, String>();
         try (InputStream in = Lang.class.getResourceAsStream(FILE)) {
            if (in != null) {
               BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
               String line;
               while ((line = reader.readLine()) != null) {
                  int eq = line.indexOf('=');
                  if (line.isEmpty() || line.startsWith("#") || eq <= 0) {
                     continue;
                  }

                  String zh = line.substring(eq + 1).trim();
                  if (!zh.isEmpty()) {
                     names.put(line.substring(0, eq).trim(), zh);
                  }
               }
            }
         } catch (Exception e) {
            Gale.LOG.error("[Lang] could not read {}", FILE, e);
         }
      }

      return names;
   }
}
