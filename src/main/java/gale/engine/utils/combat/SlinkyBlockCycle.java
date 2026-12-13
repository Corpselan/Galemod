package gale.engine.utils.combat;

/** Tick state ported from openslinky/src/modules/combat/auto_block.cpp. No attack/re-block callback. */
public final class SlinkyBlockCycle {
   private int cooldown, heldTicks, lagTicks, lastTarget;
   private int ticksSinceAttack;
   private boolean blocking;

   public void reset() {
      this.cooldown = this.heldTicks = this.lagTicks = this.lastTarget = this.ticksSinceAttack = 0;
      this.blocking = false;
   }

   public void step(boolean eligible, boolean targetInRange, int targetId, int hurtTime,
         int playerTick, int lastAttackTick, int maximumHoldTicks, int maximumLagTicks,
         boolean rollLag, boolean flushOnAttack, boolean reblockImmediately) {
      if (this.cooldown > 0) this.cooldown--;
      if (hurtTime == 10) this.cooldown = 0;
      boolean resetForAttack = false;
      if (++this.ticksSinceAttack >= 10 && (long)playerTick == (long)lastAttackTick + 1) {
         this.ticksSinceAttack = 0;
         resetForAttack = true;
      }
      if (targetId != this.lastTarget) {
         this.lastTarget = targetId;
         this.ticksSinceAttack = 0;
         resetForAttack = true;
      }
      if (this.lagTicks > 0) {
         if (flushOnAttack && resetForAttack) this.lagTicks = 0;
         else this.lagTicks--;
         if (reblockImmediately && this.lagTicks == 0) this.cooldown = 0;
      }
      if (this.blocking) {
         if (++this.heldTicks >= Math.max(1, maximumHoldTicks) || !eligible) {
            this.blocking = false;
            if (rollLag) this.lagTicks = Math.max(1, maximumLagTicks);
         }
      } else if (this.cooldown == 0 && eligible && targetInRange) {
         this.blocking = true;
         this.cooldown = 10;
         this.heldTicks = this.lagTicks = 0;
      }
   }

   public boolean isBlocking() { return this.blocking; }
   public int getHeldTicks() { return this.heldTicks; }
   public int getCooldownTicks() { return this.cooldown; }
   public int getLagTicks() { return this.lagTicks; }
}
