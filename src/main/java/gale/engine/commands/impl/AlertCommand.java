package gale.engine.commands.impl;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Augustus's ".alert" list (names it warns about). The port has no Augustus commands, so the list stays empty unless
 * something adds to it; the target filters only ask {@link #hasAlert(String)}.
 */
public class AlertCommand {
   private final Set<String> names = ConcurrentHashMap.newKeySet();

   public boolean hasAlert(String name) {
      return name != null && this.names.contains(name.toLowerCase(Locale.ROOT));
   }

   public void add(String name) {
      if (name != null) {
         this.names.add(name.toLowerCase(Locale.ROOT));
      }
   }

   public void remove(String name) {
      if (name != null) {
         this.names.remove(name.toLowerCase(Locale.ROOT));
      }
   }
}
