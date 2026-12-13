package gale.engine.modules.render;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's NameTags, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with NameTags switched off (or, where noted, use Gale's equivalent).
 */
public class NameTags extends Module {

   public NameTags() {
      super("NameTags");
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }
}
