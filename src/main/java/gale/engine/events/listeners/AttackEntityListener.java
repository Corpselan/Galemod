package gale.engine.events.listeners;

import gale.engine.events.EventAttackEntity;
import gale.engine.events.EventManager;
import gale.engine.lib.events.StateTypes;
import net.minecraft.entity.Entity;

public interface AttackEntityListener {
   EventAttackEntity ATTACK_ENTITY_EVENT = new EventAttackEntity();

   default void onAttackEntity() {
   }

   static void onAttackEntity(Entity entity, StateTypes stateTypes) {
      EventAttackEntity.reset(ATTACK_ENTITY_EVENT, entity, stateTypes);
      EventManager.getEventBus().post(1, ATTACK_ENTITY_EVENT);
   }

   void onAttackEntity(EventAttackEntity event);
}
