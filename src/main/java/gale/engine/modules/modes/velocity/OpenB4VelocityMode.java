package gale.engine.modules.modes.velocity;

import gale.engine.ClientManagers;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.SettingGroup;
import java.util.function.BiFunction;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;

/**
 * OpenB4's Velocity (xyz.daikirai.module.combat.VelocityModule): on the tick the hit lands (hurtTime == maxHurtTime,
 * before the player moves) it scales the knockback already applied to the motion. Not in it: the fireball and
 * AntiKnockback checks (neither exists here).
 */
public class OpenB4VelocityMode extends VelocityMode implements UpdateListener {
   private final SettingGroup options;
   private final DoubleValue horizontal;
   private final DoubleValue vertical;
   private final DoubleValue chance;
   private final BooleanValue onlyWhileTargeting;
   private final BooleanValue disableWhileHoldingS;

   public OpenB4VelocityMode(Velocity velocity, SettingGroup group) {
      super(velocity, group, "OpenB4");
      this.options = new SettingGroup(this.parentModule, "OpenB4Options", true, this.modeSetting).visibleWhen(() -> this.isSelected());
      this.horizontal = new DoubleValue(this.parentModule, "B4Horizontal", 100.0, 0.0, 100.0, 0, this.options);
      this.vertical = new DoubleValue(this.parentModule, "B4Vertical", 100.0, 0.0, 100.0, 0, this.options);
      this.chance = new DoubleValue(this.parentModule, "B4Chance", 100.0, 0.0, 100.0, 0, this.options);
      this.onlyWhileTargeting = new BooleanValue(this.parentModule, "B4OnlyWhileTargeting", false, this.options);
      this.disableWhileHoldingS = new BooleanValue(this.parentModule, "B4DisableWhileHoldingS", false, this.options);
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new OpenB4VelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   // pre-update: the knockback packet has set the motion, the player has not moved yet (B4's LivingUpdateEvent)
   @Override
   public void onUpdate(EventUpdate event) {
      if (mc.thePlayer == null || mc.theWorld == null || !this.canApplyVelocity()) {
         return;
      }
      if (mc.thePlayer.maxHurtTime <= 0 || mc.thePlayer.hurtTime != mc.thePlayer.maxHurtTime) {
         return;
      }
      if (this.onlyWhileTargeting.getValue() && !targeting()) {
         return;
      }
      if (this.disableWhileHoldingS.getValue() && GameSettings.isKeyDown(mc.gameSettings.keyBindBack)) {
         return;
      }
      if (this.chance.getValue() != 100.0 && !(Math.random() < this.chance.getValue() / 100.0)) {
         return;
      }
      if (this.horizontal.getValue() != 100.0) {
         double d = this.horizontal.getValue() / 100.0;
         mc.thePlayer.motionX *= d;
         mc.thePlayer.motionZ *= d;
      }
      if (this.vertical.getValue() != 100.0) {
         mc.thePlayer.motionY *= this.vertical.getValue() / 100.0;
      }
   }

   // B4's PlayerUtils.targetMatches(1): KillAura's target or the entity under the crosshair is a player or a mob
   private static boolean targeting() {
      Entity aura = ClientManagers.moduleManager.killAura.isToggled() ? ClientManagers.moduleManager.killAura.target : null;
      Entity crosshair = mc.objectMouseOver != null ? mc.objectMouseOver.entityHit : null;
      return playerOrMob(aura) || playerOrMob(crosshair);
   }

   private static boolean playerOrMob(Entity e) {
      return e instanceof EntityPlayer || e instanceof EntityMob || e instanceof EntityGolem || e instanceof EntitySlime;
   }
}
