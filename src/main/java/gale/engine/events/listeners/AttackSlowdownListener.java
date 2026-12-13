package gale.engine.events.listeners;


import gale.engine.events.AttackSlowdownStage;
import gale.engine.events.EventAttackSlowdown;
import gale.engine.events.EventManager;
public interface AttackSlowdownListener {
   EventAttackSlowdown ATTACK_SLOWDOWN_EVENT = new EventAttackSlowdown();

   default void onAttackSlowdown(EventAttackSlowdown event) {
   }

   static EventAttackSlowdown onAttackSlowdown(AttackSlowdownStage attackSlowdownStage, boolean flag) {
      EventAttackSlowdown.reset(ATTACK_SLOWDOWN_EVENT, attackSlowdownStage);
      ATTACK_SLOWDOWN_EVENT.setSimulated(flag);
      EventManager.getEventBus().post(2, ATTACK_SLOWDOWN_EVENT);
      return ATTACK_SLOWDOWN_EVENT;
   }

   default void onAttackSlowdown2(EventAttackSlowdown event) {
   }

   static EventAttackSlowdown onAttackSlowdown3(AttackSlowdownStage attackSlowdownStage) {
      return onAttackSlowdown(attackSlowdownStage, false);
   }
}
