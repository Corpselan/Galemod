package gale.engine.modules.combat;

import java.awt.Color;
import java.util.function.BiFunction;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.events.EventPacket;
import gale.engine.utils.LicenseTimestampStore;
import gale.engine.ClientManagers;
import gale.engine.settings.MultiModeSetting;
import gale.engine.settings.MultiOptionSetting;
import gale.engine.events.EventPacketDelay;
import gale.engine.settings.options.VelocityLagTimingOption;
import gale.engine.modules.modes.velocity.PushGroundVelocityMode;
import gale.engine.modules.modes.velocity.KarhuVelocityMode;
import gale.engine.modules.modes.velocity.FenceVelocityMode;
import gale.engine.modules.modes.velocity.PushVelocityMode;
import gale.engine.modules.modes.velocity.PolarBlockVelocityMode;
import gale.engine.modules.modes.velocity.ReverseVelocityMode;
import gale.engine.modules.modes.velocity.SpoofVelocityMode;
import gale.engine.modules.modes.velocity.HypixelTestVelocityMode;
import gale.engine.modules.modes.velocity.BasicVelocityMode;
import gale.engine.modules.modes.velocity.IntavePolarFlagVelocityMode;
import gale.engine.modules.modes.velocity.LegitVelocityMode;
import gale.engine.modules.modes.velocity.IntaveVelocityMode;
import gale.engine.modules.modes.velocity.WaterVelocityMode;
import gale.engine.modules.modes.velocity.LadderVelocityMode;
import gale.engine.modules.modes.velocity.OldMinemenVelocityMode;
import gale.engine.modules.modes.velocity.Grim117VelocityMode;
import gale.engine.modules.modes.velocity.BoundingBoxVelocityMode;
import gale.engine.modules.modes.velocity.Intave13VelocityMode;
import gale.engine.modules.modes.velocity.SafeWalkVelocityMode;
import gale.engine.modules.modes.velocity.CustomMotionVelocityMode;
import gale.engine.events.listeners.PacketDelayListener;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.EventMoveInput;
import gale.engine.events.listeners.TickListener;
import gale.engine.settings.options.VelocityCancelPacketOption;
import gale.engine.events.listeners.PacketListener;
import gale.engine.settings.SettingVisibilityCondition;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.StringValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.DoubleValue;
import gale.engine.utils.TimeHelper;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S29PacketSoundEffect;

public class Velocity extends Module implements MoveInputListener, PacketListener, TickListener, PacketDelayListener {
   public final MultiModeSetting mode;
   public final BooleanValue notWhileSPressed;
   public final BooleanValue notWhileLongJump;
   public final BooleanValue ignoreFire;
   public final BooleanValue cancelDamageSoundsFromOtherPlayers;
   private final SettingGroup lag;
   private final DoubleValue lagDuration;
   private final DoubleValue lagDurationExplosion;
   private final MultiOptionSetting lagTimings;
   private final SettingGroup packetCancelingGroup;
   private final MultiOptionSetting packetToCancel;
   private final TimeHelper velocityLagTimer;
   private final TimeHelper explosionLagTimer;
   public int attackSlowdownCount;
   public boolean movingBackward;

   public Velocity() {
       super("Velocity", "Rückstoß", new Color(83, 102, 109, 255), Categorys.COMBAT);
      BiFunction[] biFunctions = new BiFunction[]{
         BasicVelocityMode.factory(),
         LegitVelocityMode.factory(),
         PushGroundVelocityMode.factory(),
         PushVelocityMode.factory(),
         IntavePolarFlagVelocityMode.factory(),
         IntaveVelocityMode.factory(),
         Intave13VelocityMode.factory(),
         WaterVelocityMode.factory(),
         LadderVelocityMode.factory(),
         ReverseVelocityMode.factory(),
         SpoofVelocityMode.factory(),
         SafeWalkVelocityMode.factory(),
         OldMinemenVelocityMode.factory(),
         KarhuVelocityMode.factory(),
         CustomMotionVelocityMode.factory(),
         BoundingBoxVelocityMode.factory(),
         Grim117VelocityMode.factory(),
         HypixelTestVelocityMode.factory(),
         PolarBlockVelocityMode.factory(),
         FenceVelocityMode.factory(),
         gale.engine.modules.modes.velocity.OpenB4VelocityMode.factory()
      };
      // Gale: Basic (cancel by percentage) is on from the start, so Velocity works once switched on
      this.mode = new MultiModeSetting(this, "Mode", biFunctions).enabledByDefault(0);
      this.notWhileSPressed = (BooleanValue)(new BooleanValue(this, "NotWhileSPressed", false)).markVisualOnly();
      this.notWhileLongJump = (BooleanValue)(new BooleanValue(this, "NotWhileLongJump", false)).markVisualOnly();
      this.ignoreFire = new BooleanValue(this, "IgnoreFire", true);
      this.cancelDamageSoundsFromOtherPlayers = (BooleanValue)(new BooleanValue(this, "CancelDamageSoundsFromOtherPlayers", false)).markVisualOnly();
      this.lag = new SettingGroup(this, "Lag");
      this.lagDuration = new DoubleValue(this, "LagDuration", 0.0, 0.0, 400.0, 0, this.lag);
      this.lagDurationExplosion = new DoubleValue(this, "LagDurationExplosion", 0.0, 0.0, 400.0, 0, this.lag);
      this.lagTimings = new MultiOptionSetting(this, "LagTimings", VelocityLagTimingOption.values(), this.lag);
      this.packetCancelingGroup = (SettingGroup)new SettingGroup(this, "PacketCancelingGroup", true).withDisplayName("PacketCanceling");
      this.packetToCancel = new MultiOptionSetting(this, "PacketToCancel", VelocityCancelPacketOption.values(), this.packetCancelingGroup).named("PacketsToCancel");
      this.velocityLagTimer = new TimeHelper();
      this.explosionLagTimer = new TimeHelper();
      this.attackSlowdownCount = 0;
      this.movingBackward = false;

      for (VelocityCancelPacketOption option : VelocityCancelPacketOption.values()) {
         SettingGroup doubleValue3 = new SettingGroup(this, option.getName(), this.packetCancelingGroup).visibleWhen(option::isSelected);
         VelocityCancelPacketOption.setCancelTypeSetting(option, (StringValue)new StringValue(
            this, option.getName() + "CancelType", "None", new String[]{"None", "OnlyOnGround", "OnlyInAir", "Always"}, doubleValue3
         ).withDisplayName("CancelType"));
         VelocityCancelPacketOption.setPacketCountSetting(option, new DoubleValue(this, option.getName() + "PacketCount", 6.0, 1.0, 10.0, 0, doubleValue3).named("PacketCount").visibleWhen(() -> isPacketCountVisible(option)));
      }
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)21);
      this.toggleEventSubscription((byte)26);
      this.toggleEventSubscription((byte)40);
      this.toggleEventSubscription((byte)25);
   }

   private boolean canProcessVelocity(EntityPlayerSP player) {
      return player == null
         ? false
         : (!this.notWhileSPressed.getValue() || !this.movingBackward)
            && (!player.isBurning() || !this.ignoreFire.getValue())
            && (!ClientManagers.moduleManager.longJump.isToggled() || !this.notWhileLongJump.getValue());
   }

   @Override
   public void onTick2() {
      this.attackSlowdownCount = 0;
   }

   @Override
   public void onPacketDelay2(EventPacketDelay event) {
      EntityPlayerSP thePlayer = mc.thePlayer;
      if (this.canProcessVelocity(thePlayer)) {
         Packet packet = event.getPacket();
         if (this.lagDuration.getValue() > 0.0 && packet instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity)packet).getEntityID() == thePlayer.getEntityId()) {
            this.velocityLagTimer.reset();
         }

         if (this.lagDurationExplosion.getValue() > 0.0 && packet instanceof S27PacketExplosion) {
            this.explosionLagTimer.reset();
         }

         if (thePlayer.onGround && VelocityLagTimingOption.isOptionSelected(VelocityLagTimingOption.ON_GROUND) || !thePlayer.onGround && VelocityLagTimingOption.isOptionSelected(VelocityLagTimingOption.IN_AIR)) {
            TimeHelper velocityLagTimer2 = this.velocityLagTimer;
            event.setDelayed(!velocityLagTimer2.reached(this.lagDuration.getValue()) && thePlayer.ticksExisted > 20);
            velocityLagTimer2 = this.explosionLagTimer;
            event.setDelayed(!velocityLagTimer2.reached(this.lagDurationExplosion.getValue()) && thePlayer.ticksExisted > 20);
         }
      }
   }

   @Override
   public void onPacket(EventPacket event) {
      if (this.canProcessVelocity(mc.thePlayer)) {
         Packet packet = event.getPacket();
         if (mc.thePlayer != null && mc.thePlayer.ticksExisted > 20) {
            this.handlePacketCanceling(event);
         }

         if (packet instanceof S29PacketSoundEffect && this.cancelDamageSoundsFromOtherPlayers.getValue()) {
            S29PacketSoundEffect packet2 = (S29PacketSoundEffect)packet;
            if (packet2.getSoundName().equalsIgnoreCase("game.player.hurt") || packet2.getSoundName().equalsIgnoreCase("game.player.die")) {
               event.cancel();
            }
         }
      }
   }

   @Override
   public void onMoveInput3(EventMoveInput event) {
      this.movingBackward = event.getMoveForward() < 0.0F;
   }

   public void handlePacketCanceling(EventPacket event) {
      Packet packet = event.getPacket();
      if (packet instanceof S12PacketEntityVelocity) {
         S12PacketEntityVelocity packet2 = (S12PacketEntityVelocity)packet;
         if (packet2.getEntityID() == mc.thePlayer.getEntityId() && packet2.getMotionX() != 0 && packet2.getMotionZ() != 0) {
            for (VelocityCancelPacketOption option : VelocityCancelPacketOption.values()) {
               if (this.shouldCancelPacketOption(option)) {
                  VelocityCancelPacketOption.setRemainingCancelCount(option, (int)VelocityCancelPacketOption.getPacketCountSetting(option).getValue());
               }
            }

            return;
         }
      } else if (packet instanceof S08PacketPlayerPosLook) {
         for (VelocityCancelPacketOption option2 : VelocityCancelPacketOption.values()) {
            VelocityCancelPacketOption.setRemainingCancelCount(option2, (byte)0);
         }

         return;
      }

      for (VelocityCancelPacketOption option3 : VelocityCancelPacketOption.values()) {
         if (packet.getClass().equals(VelocityCancelPacketOption.getPacketClass(option3))) {
            if (this.shouldCancelPacketOption(option3) && VelocityCancelPacketOption.getRemainingCancelCount(option3) > 0) {
               event.cancel();
               VelocityCancelPacketOption.decrementRemainingCancelCount(option3);
            }

            return;
         }
      }
   }

   private boolean shouldCancelPacketOption(VelocityCancelPacketOption option) {
      return this.isLicenseTimestampValid()
         && option.isSelected()
         && (
            VelocityCancelPacketOption.getCancelTypeSetting(option).getSelectedValue().equals("Always")
               || VelocityCancelPacketOption.getCancelTypeSetting(option).getSelectedValue().equals("OnlyInAir") && !mc.thePlayer.onGround
               || VelocityCancelPacketOption.getCancelTypeSetting(option).getSelectedValue().equals("OnlyOnGround") && mc.thePlayer.onGround
         );
   }

   private static boolean isPacketCountVisible(VelocityCancelPacketOption option) {
      return !VelocityCancelPacketOption.getCancelTypeSetting(option).getSelectedValue().equals("None");
   }

   private boolean isLicenseTimestampValid() {
      byte[] timestampBytes = LicenseTimestampStore.timestampBytes;
      boolean flag = false;
      if (timestampBytes != null) {
         long l = 0L;

         for (int i = 0; i < 8; i++) {
            l <<= 8;
            l |= (long)(timestampBytes[i] & 255);
         }

         long l2 = System.currentTimeMillis() - l;
         String str = "518400000";
         long l3 = 0L;
         int n = 0;
         int length = str.length();

         while (n < length) {
            int n2 = Character.digit(str.charAt(n++), 10);
            l3 *= 10L;
            l3 -= (long)n2;
         }

         l3 = -l3;
         flag = l2 <= l3;
      }

      return flag;
   }

}
