package gale.engine.modules.combat;

import java.awt.Color;
import gale.engine.events.EventMoveInput;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.play.client.C02PacketUseEntity;

/**
 * Vape v4's WTap (gg.vape.module.combat.WTap), from the Raven B4 script VapeWTap.java: when you hit a player it lets
 * go of W for a moment and presses it again (if you still hold it), so you sprint again and the next hit has sprint
 * knockback. SelectHits: not when they cannot take the hit yet (their hurt time above 4). W also stays up until the
 * game has read your keys once without it.
 */
public class WTap extends Module implements UpdateListener, PacketListener, MoveInputListener {
   private final DoubleValue chance;
   private final DoubleValue releaseDelay;
   private final DoubleValue rePressDelay;
   private final BooleanValue selectHits;
   private boolean releasePending;
   private boolean rePressPending;
   private boolean movedWithoutW;
   private long releaseTimer;
   private long rePressTimer;

   public WTap() {
      super("WTap", "WTap", new Color(90, 160, 230), Categorys.COMBAT);
      this.chance = new DoubleValue(this, "Chance", 90.0, 0.0, 100.0, 0);
      this.releaseDelay = new DoubleValue(this, "ReleaseDelay", 0.0, 0.0, 500.0, 0);
      this.rePressDelay = new DoubleValue(this, "RePressDelay", 0.0, 0.0, 500.0, 0);
      this.selectHits = new BooleanValue(this, "SelectHits", true);
   }

   @Override
   public void onEnable() {
      this.releasePending = this.rePressPending = false;
   }

   @Override
   public void onDisable() {
      // W back the way your finger has it
      if (this.rePressPending && mc.currentScreen == null) {
         setForward(GameSettings.isKeyDown(mc.gameSettings.keyBindForward));
      }

      this.releasePending = this.rePressPending = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
      this.toggleEventSubscription((byte)26);
      this.toggleEventSubscription((byte)21);
   }

   // Vape's onPreAttack: a hit on another player
   @Override
   public void onPacket2(EventPacket event) {
      if (!(event.getPacket() instanceof C02PacketUseEntity) || mc.theWorld == null) {
         return;
      }

      C02PacketUseEntity attack = (C02PacketUseEntity)event.getPacket();
      if (attack.getAction() != C02PacketUseEntity.Action.ATTACK) {
         return;
      }

      Entity entity = attack.getEntityFromWorld(mc.theWorld);
      if (!(entity instanceof EntityOtherPlayerMP) || this.releasePending || this.rePressPending) {
         return;
      }

      if (this.selectHits.getValue() && ((EntityLivingBase)entity).hurtTime + 10 > 14) {
         return;
      }

      if (this.chance.getValue() >= Math.random() * 100.0) {
         this.releasePending = true;
         this.releaseTimer = System.currentTimeMillis();
         this.handleRelease();
      }
   }

   // Vape's onTick, at the start of a tick
   @Override
   public void onUpdate(EventUpdate event) {
      if (mc.currentScreen != null) {
         return;
      }

      if (this.releasePending) {
         this.handleRelease();
         return;
      }

      if (this.rePressPending) {
         this.handleRePress();
      }
   }

   // the game has read the movement keys for this tick: once with W up is what the sprint needs to stop
   @Override
   public void onMoveInput3(EventMoveInput event) {
      if (this.rePressPending) {
         this.movedWithoutW = true;
      }
   }

   private void handleRelease() {
      if (System.currentTimeMillis() - this.releaseTimer < (long)this.releaseDelay.getValue()) {
         return;
      }

      setForward(false);
      this.releasePending = false;
      this.rePressTimer = System.currentTimeMillis();
      this.rePressPending = true;
      this.movedWithoutW = false;
   }

   private void handleRePress() {
      if (System.currentTimeMillis() - this.rePressTimer < (long)this.rePressDelay.getValue() || !this.movedWithoutW) {
         return;
      }

      if (GameSettings.isKeyDown(mc.gameSettings.keyBindForward)) {
         setForward(true);
      }

      this.rePressPending = false;
   }

   private static void setForward(boolean pressed) {
      KeyBinding key = mc.gameSettings.keyBindForward;
      if (key.getKeyCode() != 0) {
         KeyBinding.setKeyBindState(key.getKeyCode(), pressed);
      }
   }

   @Override
   public String getDebugStatus() {
      return this.releasePending ? "release pending" : (this.rePressPending ? "W up" : "idle");
   }
}
