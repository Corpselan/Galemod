package gale.engine.modules.combat;

import java.awt.Color;
import java.util.Random;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.StringValue;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C02PacketUseEntity;

/**
 * Slinky's Sprint Reset (dev.slinky.module.impl.SprintResetModule), from the Raven B4 script SprintReset.java: after
 * you hit someone it waits Delay ticks, then stops your sprint for StopDuration ticks so the next hit has sprint
 * knockback again. Modes: WTap (let go of W), Sneak (hold sneak), NoStop (let go of sprint and stop sprinting).
 * Randomize varies them the way Slinky does. Damaged: only once you have been hit after your hit. HoldingWeapon: only
 * with a sword. At most one reset every half second. Hits are heard as they go out (so KillAura's count too).
 */
public class SprintReset extends Module implements UpdateListener, PacketListener {
   private final StringValue mode;
   private final DoubleValue delay;
   private final DoubleValue stopDuration;
   private final BooleanValue randomize;
   private final BooleanValue damaged;
   private final BooleanValue holdingWeapon;
   // SprintResetModule.State
   private int phase;
   private int sampleCount;
   private float timer;
   private double lastSampleTime;
   private boolean haveState;
   private boolean attacked;
   private KeyBinding heldKey;
   // Slinky's RecoveredRandom and its smooth curves { since, left, right }
   private int ra;
   private int rb;
   private int rc;
   private int rd;
   private final double[] delayRandom = new double[3];
   private final double[] durationRandom = new double[3];
   private final double[] gateRandom = new double[3];

   public SprintReset() {
      super("SprintReset", "SprintReset", new Color(230, 120, 60), Categorys.COMBAT);
      this.mode = new StringValue(this, "Mode", "WTap", new String[]{"WTap", "Sneak", "NoStop"});
      this.delay = new DoubleValue(this, "Delay", 4.0, 0.0, 8.0, 0);
      this.stopDuration = new DoubleValue(this, "StopDuration", 2.0, 1.0, 6.0, 0);
      this.randomize = new BooleanValue(this, "Randomize", true);
      this.damaged = new BooleanValue(this, "Damaged", false);
      this.holdingWeapon = new BooleanValue(this, "HoldingWeapon", false);
      Random seed = new Random();
      this.ra = seed.nextInt();
      this.rb = seed.nextInt();
      this.rc = seed.nextInt();
      this.rd = seed.nextInt();
      if ((this.ra | this.rb | this.rc | this.rd) == 0) {
         this.rd = 1;
      }
   }

   @Override
   public void onEnable() {
      this.attacked = false;
   }

   @Override
   public void onDisable() {
      this.reset();
      if (this.heldKey != null) {
         restore(this.heldKey);
      }

      this.heldKey = null;
      this.attacked = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
      this.toggleEventSubscription((byte)26);
   }

   // a hit of yours going out
   @Override
   public void onPacket2(EventPacket event) {
      if (event.getPacket() instanceof C02PacketUseEntity && ((C02PacketUseEntity)event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK) {
         this.attacked = true;
      }
   }

   // Slinky's tick, before the game reads your keys for the tick
   @Override
   public void onUpdate(EventUpdate event) {
      boolean ready = mc.thePlayer != null && mc.currentScreen == null;
      boolean weaponAllowed = !this.holdingWeapon.getValue() || ready && holdingSword();
      this.update(
         ready, now(), ready && this.attacked, ready ? mc.thePlayer.hurtTime : 0, (float)this.delay.getValue(), (float)this.stopDuration.getValue(),
         this.randomize.getValue(), this.damaged.getValue(), weaponAllowed
      );
      this.attacked = false;
   }

   private void update(boolean ready, double now, boolean hit, int damage, float delay, float duration, boolean randomize, boolean waitDamage, boolean weaponAllowed) {
      if (!ready) {
         this.reset();
         return;
      }

      // a hit to answer, at most every half second
      if (now - this.lastSampleTime >= 0.5 && hit) {
         this.lastSampleTime = now;
         this.haveState = true;
      }

      this.sampleCount++;
      if (damage == 10) {
         this.sampleCount = 0;
      }

      if (this.timer > 0.0F) {
         this.timer += -1.0F;
         if (this.timer > 0.0F) {
            if (this.phase == 2) {
               this.apply(true);
            }

            return;
         }
      }

      if (this.phase == 2) {
         this.apply(false);
         this.phase = 0;
      } else if (this.phase == 1) {
         this.apply(true);
         this.phase = 2;
         this.haveState = false;
         if (randomize) {
            float sample = this.smooth(this.durationRandom, 0.0F, 1.0F, 30.0, now);
            duration = Math.max(0.0F, duration - sample);
            if (this.gate(this.gateRandom, 0.05F, 0.1F, 30.0, now)) {
               duration += this.interval(1.0F, 2.0F);
            }
         }

         this.timer += duration;
      } else {
         if (randomize) {
            delay += this.smooth(this.delayRandom, 0.0F, 2.0F, 5.0, now);
         }

         if (this.haveState && (!waitDamage || this.sampleCount == 0) && weaponAllowed) {
            this.timer += delay;
            this.phase = 1;
         }
      }
   }

   private void reset() {
      if (this.phase == 2) {
         this.apply(false);
      }

      this.phase = 0;
      this.haveState = false;
      this.timer = 0.0F;
   }

   /** Holding the sprint off right now (NoStop mode, during the stop): B4's Sprint leaves the key alone then. */
   public boolean holdsSprint() {
      return this.phase == 2 && this.modeIndex() == 2;
   }

   private int modeIndex() {
      String m = this.mode.getSelectedValue();
      return "Sneak".equals(m) ? 1 : ("NoStop".equals(m) ? 2 : 0);
   }

   private static KeyBinding key(int mode) {
      return mode == 1 ? mc.gameSettings.keyBindSneak : (mode == 2 ? mc.gameSettings.keyBindSprint : mc.gameSettings.keyBindForward);
   }

   // the stop: the mode's key held the way it needs (sneak down, W or sprint up), or back to your finger
   private void apply(boolean active) {
      int mode = this.modeIndex();
      KeyBinding key = key(mode);
      if (this.heldKey != null && this.heldKey != key) {
         restore(this.heldKey);
         this.heldKey = null;
      }

      if (mode == 2 && mc.thePlayer != null) {
         mc.thePlayer.setSprinting(!active);
      }

      if (active) {
         setPressed(key, mode == 1);
         this.heldKey = key;
      } else {
         restore(key);
         this.heldKey = null;
      }
   }

   private static void restore(KeyBinding key) {
      setPressed(key, mc.currentScreen == null && GameSettings.isKeyDown(key));
   }

   private static void setPressed(KeyBinding key, boolean pressed) {
      if (key.getKeyCode() != 0) {
         KeyBinding.setKeyBindState(key.getKeyCode(), pressed);
      }
   }

   // Slinky's Weapons module as it comes: swords
   private static boolean holdingSword() {
      ItemStack held = mc.thePlayer.getHeldItem();
      return held != null && held.getItem() instanceof ItemSword;
   }

   // ===================================================================== Slinky's random numbers

   private static double now() {
      return (double)System.nanoTime() / 1.0E9;
   }

   private int nextRandom() {
      int sum = this.rd + this.ra;
      int rotated = Integer.rotateLeft(this.rb ^ this.rd, 11);
      int nextB = this.rc ^ this.ra ^ this.rb;
      int nextA = this.ra ^ this.rb ^ this.rd;
      int nextC = this.rc ^ this.ra ^ this.rb << 9;
      this.ra = nextA;
      this.rb = nextB;
      this.rc = nextC;
      this.rd = rotated;
      return sum;
   }

   private float interval(float low, float high) {
      float width = high - low;
      float value = (float)(this.nextRandom() >>> 8);
      value *= 5.9604645E-8F;
      value *= width;
      return value + low;
   }

   private float smooth(double[] s, float low, float high, double duration, double now) {
      if (now > s[0] + duration) {
         s[0] = now;
         if ((float)s[1] == 0.0F && (float)s[2] == 0.0F) {
            do {
               s[1] = this.interval(0.0F, 1.0F);
               s[2] = this.interval(0.0F, 1.0F);
            } while (0.2 > (double)Math.abs((float)s[1] - (float)s[2]));
         } else {
            s[1] = s[2];
            do {
               s[2] = this.interval(0.0F, 1.0F);
            } while (0.2 > (double)Math.abs((float)s[1] - (float)s[2]));
         }
      }

      double phase = (now - s[0]) / duration;
      double curve = (double)((float)s[2] - (float)s[1]) * phase + (double)(float)s[1];
      return (float)((double)(high - low) * curve + (double)low);
   }

   private boolean gate(double[] s, float low, float high, double duration, double now) {
      float comparison = this.interval(0.0F, 1.0F);
      return this.smooth(s, low, high, duration, now) > comparison;
   }

   @Override
   public String getDebugStatus() {
      return this.phase == 2 ? "stopping " + (int)Math.ceil(this.timer) + "t" : (this.phase == 1 ? "waiting " + (int)Math.ceil(this.timer) + "t" : "idle");
   }
}
