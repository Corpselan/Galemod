package gale.engine.modules.legit;

import java.awt.Color;
import java.util.function.BiFunction;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.events.EventPacket;
import gale.engine.events.listeners.ClickListener;
import gale.engine.settings.WeaponFilterSettings;
import gale.engine.settings.RandomizedRangeSettings;
import gale.engine.events.listeners.MouseMoveListener;
import gale.engine.utils.simulation.EntityMovementPredictor;
import gale.rotation.RotationUtil;
import gale.engine.ClientManagers;
import gale.engine.events.EventClick;
import gale.engine.settings.ModeSetting;
import gale.engine.modules.combat.helper.ClickModuleContext;
import gale.engine.settings.options.MoveHelperModeOption;
import gale.engine.events.listeners.LoadWorldListener;
import gale.engine.events.EventLoadWorld;
import gale.engine.modules.modes.clicking.SimpleClickPatternMode;
import gale.engine.modules.modes.clicking.DistributionClickPatternMode;
import gale.engine.modules.modes.clicking.SimpleV2ClickPatternMode;
import gale.engine.modules.modes.clicking.SmartClickPatternMode;
import gale.engine.modules.modes.clicking.DeviationClickPatternMode;
import gale.engine.modules.modes.clicking.RecordedClickPatternMode;
import gale.engine.modules.modes.clicking.AbstractClickPatternMode;
import gale.engine.modules.modes.clicking.AdvancedClickPatternMode;
import gale.engine.modules.modes.clicking.DragClickPatternMode;
import gale.rotation.RayTraceUtil;
import gale.engine.events.EventMouseMove;
import gale.engine.modules.combat.helper.ClickSpeedMonitor;
import gale.engine.utils.player.PlayerUtil;
import gale.engine.events.listeners.TickListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.settings.SettingVisibilityCondition;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.StringValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.DoubleValue;
import gale.engine.utils.TimeHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/** Augustus's AutoClicker. RotationHandler feeds clickSpeedMonitor every packet, as there. */
public class AutoClicker extends Module implements ClickModuleContext, LoadWorldListener, ClickListener, MouseMoveListener, TickListener, PacketListener {
   public final ModeSetting mode;
   private final DoubleValue cpsLimiter;
   private final BooleanValue cpsLimiterIntave;
   private final StringValue timing;
   private final SettingGroup timingValues;
   private final RandomizedRangeSettings prediction;
   private final RandomizedRangeSettings loseDelay;
   private final RandomizedRangeSettings endurance;
   private final RandomizedRangeSettings enduranceReduction;
   private final RandomizedRangeSettings delayClicksAfterClosingGuiScreen;
   private final BooleanValue reduceCPSIfYouCanNotHitATargett;
   public final BooleanValue critFix;
   public final BooleanValue critFixPacketCheck;
   private final BooleanValue onlyOnTarget;
   public final BooleanValue perfectHit;
   private final BooleanValue noLoopHit;
   private final BooleanValue attackFriends;
   private final BooleanValue longClick;
   private final BooleanValue breakBlocks;
   private final DoubleValue breakTickDelay;
   public final BooleanValue onlyOnClick;
   private final WeaponFilterSettings weaponFilterSettings;
   public boolean ignoreClickDelay;
   public EntityLivingBase currentTarget;
   private EntityLivingBase lastTarget;
   private final TimeHelper timeHelper;
   public final ClickSpeedMonitor clickSpeedMonitor;
   private int ticksSinceEntityHover;
   public boolean critConfirmed;
   private boolean firstClickPending;
   private boolean wasAttackKeyDown;
   private long lastTickTimeMs;
   private int enduranceTicks;
   private boolean enduranceExhausted;

   public AutoClicker() {
       super("AutoClicker", "SelbstständigerClicker", new Color(82, 186, 74), Categorys.LEGIT);
      BiFunction[] biFunctions = new BiFunction[]{
         (obj, obj2) -> new DeviationClickPatternMode((Module)obj, (SettingGroup)obj2),
         (obj3, obj4) -> new DragClickPatternMode((Module)obj3, (SettingGroup)obj4),
         (obj5, obj6) -> new SimpleClickPatternMode((Module)obj5, (SettingGroup)obj6),
         (obj7, obj8) -> new SimpleV2ClickPatternMode((Module)obj7, (SettingGroup)obj8),
         (obj9, obj10) -> new AdvancedClickPatternMode((Module)obj9, (SettingGroup)obj10),
         (obj11, obj12) -> new RecordedClickPatternMode((Module)obj11, (SettingGroup)obj12),
         (obj13, obj14) -> new SmartClickPatternMode((Module)obj13, (SettingGroup)obj14),
         (obj15, obj16) -> new DistributionClickPatternMode((Module)obj15, (SettingGroup)obj16)
      };
      this.mode = new ModeSetting(this, "Mode", "Smart", biFunctions);
      this.cpsLimiter = new DoubleValue(this, "CPSLimiter", 20.0, 5.0, 40.0, 0);
      this.cpsLimiterIntave = new BooleanValue(this, "CPSLimiterIntave", false);
      this.timing = new StringValue(this, "Timing", "Always", new String[]{"Always", "Other"});
      this.timingValues = new SettingGroup(this, "TimingValues", true).visibleWhen(() -> this.isTimingValuesVisible());
      this.prediction = (RandomizedRangeSettings)(new RandomizedRangeSettings(this, "Prediction", 3.0, 5.0, 1.0, 10.0, 0, this.timingValues)).withoutNotInARow().withVisibility(() -> this.isPredictionVisible());
      this.loseDelay = (RandomizedRangeSettings)(new RandomizedRangeSettings(this, "LoseDelay", 3.0, 5.0, 1.0, 10.0, 0, this.timingValues)).withoutNotInARow().withVisibility(() -> this.isLoseDelayVisible());
      RandomizedRangeSettings randomizedRangeSettings3 = (new RandomizedRangeSettings(this, "Endurance", 90.0, 110.0, 1.0, 400.0, 0, this.timingValues)).withoutNotInARow();
      SettingVisibilityCondition condition4 = () -> {
         return this.timing.getSelectedValue().equals("Other");
      };
      this.endurance = (RandomizedRangeSettings)randomizedRangeSettings3.withVisibility(condition4);
      this.enduranceReduction = (RandomizedRangeSettings)(new RandomizedRangeSettings(this, "EnduranceReduction", 5.0, 10.0, 1.0, 20.0, 0, this.timingValues)).withoutNotInARow().withVisibility(() -> this.isEnduranceReductionVisible());
      this.delayClicksAfterClosingGuiScreen = (new RandomizedRangeSettings(this, "DelayClicksAfterClosingGuiScreen", 3.0, 5.0, 1.0, 20.0, 0)).withoutNotInARow();
      this.reduceCPSIfYouCanNotHitATargett = (BooleanValue)new BooleanValue(this, "ReduceCPSIfYouCanNotHitATargett", false).withDisplayName("ReduceCPSIfYouCanNotHitATarget");
      this.critFix = new BooleanValue(this, "CritFix", true);
      BooleanValue booleanValue2 = new BooleanValue(this, "CritFixPacketCheck", true);
      BooleanValue critFix2 = this.critFix;
      this.critFix.getClass();
      BooleanValue booleanValue3 = critFix2;
      this.critFixPacketCheck = (BooleanValue)booleanValue2.withVisibility(() -> booleanValue3.getValue());
      this.onlyOnTarget = new BooleanValue(this, "OnlyOnTarget", false);
      this.perfectHit = new BooleanValue(this, "PerfectHit", false);
      this.noLoopHit = new BooleanValue(this, "NoLoopHit", false);
      this.attackFriends = new BooleanValue(this, "AttackFriends", false);
      this.longClick = (BooleanValue)new BooleanValue(this, "LongClick", false).withVisibility(() -> this.isLongClickVisible());
      this.breakBlocks = (BooleanValue)(new BooleanValue(this, "BreakBlocks", false)).markVisualOnly();
      DoubleValue stringValue = new DoubleValue(this, "BreakTickDelay", 5.0, 0.0, 20.0, 0);
      critFix2 = this.breakBlocks;
      this.breakBlocks.getClass();
      BooleanValue booleanValue5 = critFix2;
      this.breakTickDelay = (DoubleValue)stringValue.visibleWhen(() -> booleanValue5.getValue()).markVisualOnly();
      this.onlyOnClick = (BooleanValue)(new BooleanValue(this, "OnlyOnClick", true)).markVisualOnly();
      this.weaponFilterSettings = new WeaponFilterSettings(this);
      this.ignoreClickDelay = false;
      this.currentTarget = null;
      this.lastTarget = null;
      this.timeHelper = new TimeHelper();
      this.clickSpeedMonitor = new ClickSpeedMonitor(60);
      this.ticksSinceEntityHover = 0;
      this.critConfirmed = false;
      this.firstClickPending = false;
      this.wasAttackKeyDown = false;
      this.lastTickTimeMs = 0L;
      this.enduranceTicks = 0;
      this.enduranceExhausted = false;
   }

   @Override
   public void onEnable() {
      this.ticksSinceEntityHover = 0;
      this.critConfirmed = false;
      this.firstClickPending = true;
      this.lastTickTimeMs = System.currentTimeMillis();
      this.delayClicksAfterClosingGuiScreen.nextValue();
   }

   @Override
   public void onDisable() {
      this.currentTarget = null;
      this.lastTarget = null;
      this.enduranceTicks = 0;
      this.enduranceExhausted = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)7);
      this.toggleEventSubscription((byte)17);
      this.toggleEventSubscription((byte)19);
      this.toggleEventSubscription((byte)40);
      this.toggleEventSubscription((byte)26);
   }

   @Override
   public void onPacket(EventPacket event) {
      if (this.critFix.getValue() && this.critFixPacketCheck.getValue()) {
         Packet packet = event.getPacket();
         if (packet instanceof S0BPacketAnimation && mc.theWorld != null) {
            S0BPacketAnimation packet2 = (S0BPacketAnimation)packet;
            if (packet2.getAnimationType() != 4) {
               return;
            }

            Entity entityByID = mc.theWorld.getEntityByID(packet2.getEntityID());
            if (this.lastTarget != null && entityByID != null && entityByID.getEntityId() == this.lastTarget.getEntityId()) {
               this.critConfirmed = true;
            }
         }
      }
   }

   @Override
   public void onTick3() {
      int n = (int)Math.abs(this.lastTickTimeMs - System.currentTimeMillis());
      this.lastTickTimeMs = System.currentTimeMillis();
      AbstractClickPatternMode abstractSubMode = (AbstractClickPatternMode)this.mode.getAbstractSubMode();
      if (abstractSubMode instanceof RecordedClickPatternMode) {
         ((RecordedClickPatternMode)abstractSubMode).setTickDurationMs(n);
      }
   }

   @Override
   public void onMouseMove(EventMouseMove event) {
      AbstractClickPatternMode abstractSubMode = (AbstractClickPatternMode)this.mode.getAbstractSubMode();
      if (abstractSubMode instanceof RecordedClickPatternMode) {
         ((RecordedClickPatternMode)abstractSubMode).onMouseMove(event);
      }
   }

   @Override
   public void onClick(EventClick event) {
      this.currentTarget = this.resolveCurrentTarget();
      if (this.currentTarget != null) {
         this.lastTarget = this.currentTarget;
         this.timeHelper.reset();
      }

      if (this.timeHelper.reached2(2000L)) {
         this.lastTarget = null;
      }

      if (this.onlyOnClick.getValue() && (mc.gameSettings.keyBindAttack.isKeyDown() || ((gale.engine.mixin.accessor.KeyBindingAccessor)mc.gameSettings.keyBindAttack).gale$getPressTime() > 0) && !this.wasAttackKeyDown) {
         this.firstClickPending = true;
      }

      exitBlock: {
         this.wasAttackKeyDown = mc.gameSettings.keyBindAttack.isKeyDown() || ((gale.engine.mixin.accessor.KeyBindingAccessor)mc.gameSettings.keyBindAttack).gale$getPressTime() > 0;
         if (this.canClick()) {
            int lastIntValue = this.prediction.getLastIntValue();
            if (this.checkTimingAndEndurance(3.0, lastIntValue)) {
               if (!this.shouldBreakBlock()) {
                  this.enduranceTicks++;
                  if (!mc.thePlayer.isUsingItem()) {
                     this.applyClicks(event, this.computeClickCount());
                  }

                  event.setDelayBlockBreak(this.longClick.getValue());
                  if (!this.longClick.getValue()) {
                     event.setLeftMouseDown(false);
                  }

                  if (this.isInstantClickMode()) {
                     event.setOverrideBlockBreak(true);
                     event.setBreakingBlock(this.ignoreClickDelay);
                  }
               } else {
                  AbstractClickPatternMode abstractSubMode = (AbstractClickPatternMode)this.mode.getAbstractSubMode();
                  if (abstractSubMode instanceof DeviationClickPatternMode) {
                     ((DeviationClickPatternMode)abstractSubMode).resetNextClickTime();
                  } else if (abstractSubMode instanceof RecordedClickPatternMode) {
                     ((RecordedClickPatternMode)abstractSubMode).resetTiming();
                  }

                  event.setLeftMouseDown(true);
               }
               break exitBlock;
            }
         }

         this.recoverEndurance();
         AbstractClickPatternMode abstractSubMode2 = (AbstractClickPatternMode)this.mode.getAbstractSubMode();
         if (abstractSubMode2 instanceof DeviationClickPatternMode) {
            ((DeviationClickPatternMode)abstractSubMode2).resetNextClickTime();
         } else if (abstractSubMode2 instanceof RecordedClickPatternMode) {
            ((RecordedClickPatternMode)abstractSubMode2).resetTiming();
         }

         if (mc.currentScreen != null && gale.engine.vanilla.McState.previousScreen != null) {
            this.delayClicksAfterClosingGuiScreen.nextValue();
         }
      }

      this.ticksSinceEntityHover++;
      if (this.mode.getAbstractSubMode() != null) {
         ((AbstractClickPatternMode)this.mode.getAbstractSubMode()).onTick2();
      }
   }

   @Override
   public void onLoadWorld(EventLoadWorld event) {
      this.currentTarget = null;
      this.lastTarget = null;
   }

   private void recoverEndurance() {
      this.enduranceTicks = Math.max(this.enduranceTicks - this.enduranceReduction.nextInt(true), 0);
      if (this.enduranceTicks == 0) {
         this.enduranceExhausted = false;
      }
   }

   private int computeClickCount() {
      if (this.currentTarget != null && this.currentTarget.hurtTime == 10) {
         this.critConfirmed = false;
      }

      int modeClickCount = this.getModeClickCount();
      if (this.firstClickPending) {
         if (modeClickCount <= 0 && !this.onlyOnClick.getValue()) {
            modeClickCount = 1;
         }

         this.firstClickPending = false;
      }

      if (this.noLoopHit.getValue() && gale.engine.hook.EngineHooks.remainingTicksInFrame() != 0 && modeClickCount > 0) {
         modeClickCount = 0;
      }

      if (this.perfectHit.getValue()
         && mc.objectMouseOver != null
         && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
         && mc.objectMouseOver.entityHit instanceof EntityLivingBase
         && !this.shouldReduceCpsForTarget()) {
         EntityLivingBase entityHit = (EntityLivingBase)mc.objectMouseOver.entityHit;
         if (entityHit.hurtTime == 0 || entityHit.hurtTime == 1) {
            modeClickCount = 1;
         }
      }

      if (ClientManagers.moduleManager.moveHelper.isToggled() && MoveHelperModeOption.HIT_SELECTION.isSelected() && ClientManagers.moduleManager.moveHelper.shouldHitSelect()) {
         modeClickCount = 0;
      } else if (modeClickCount == 0
         && ClientManagers.moduleManager.moveHelper.isToggled()
         && MoveHelperModeOption.HIT_SELECTION.isSelected()
         && !ClientManagers.moduleManager.moveHelper.shouldHitSelect()
         && ClientManagers.moduleManager.moveHelper.isPreviousShouldHitSelect()) {
         modeClickCount = 1;
      } else if (modeClickCount == 0 && this.critFix.getValue() && !this.critConfirmed && this.canCriticalHit()) {
         modeClickCount = 1;
      } else if (this.onlyOnTarget.getValue() && (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY)) {
         modeClickCount = 0;
      }

      if (this.isTargetingFriend()) {
         modeClickCount = 0;
      }

      int n = (int)((double)modeClickCount + EventClick.recentClicksBuffer.sum());
      if (this.cpsLimiterIntave.getValue() ? this.clickSpeedMonitor.isExceedsCpsLimit() : (double)n > this.cpsLimiter.getValue()) {
         modeClickCount = 0;
      }

      return modeClickCount;
   }

   private int getModeClickCount() {
      AbstractClickPatternMode abstractSubMode = (AbstractClickPatternMode)this.mode.getAbstractSubMode();
      if (abstractSubMode == null) {
         return 0;
      } else {
         return abstractSubMode.computeClicks((EventClick)null);
      }
   }

   private boolean isTargetingFriend() {
      if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
         Entity entityHit = mc.objectMouseOver.entityHit;
         if (ClientManagers.moduleManager.midClick.isFriend(entityHit) && !ClientManagers.moduleManager.midClick.autoUnfriendTriggered && !this.attackFriends.getValue()) {
            return true;
         }
      }

      return false;
   }

   private boolean canCriticalHit() {
      return mc.objectMouseOver != null
         && (
            ClientManagers.moduleManager.criticals.isToggled()
               || mc.thePlayer.fallDistance > 0.0F
                  && !mc.thePlayer.onGround
                  && !mc.thePlayer.isOnLadder()
                  && !mc.thePlayer.isInWater()
                  && !mc.thePlayer.isPotionActive(Potion.blindness)
                  && mc.thePlayer.ridingEntity == null
                  && mc.objectMouseOver.entityHit instanceof EntityLivingBase
         );
   }

   private boolean shouldBreakBlock() {
      return this.breakBlocks.getValue() && mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && (double)this.ticksSinceEntityHover > this.breakTickDelay.getValue();
   }

   private boolean shouldReduceCpsForTarget() {
      return this.reduceCPSIfYouCanNotHitATargett.getValue()
         && this.currentTarget != null
         && this.currentTarget.hurtTime == 0
         && System.currentTimeMillis() - gale.engine.vanilla.EntityData.of(this.currentTarget).lastDamageAttackTime > 75L
         && System.currentTimeMillis() - gale.engine.vanilla.EntityData.of(this.currentTarget).lastDamageAttackTime < 225L;
   }

   private void applyClicks(EventClick event, int n) {
      if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
         this.ticksSinceEntityHover = 0;
      }

      if (this.canCriticalHit() && n > 0) {
         this.critConfirmed = true;
         event.setCriticalHit(true);
      }

      ((gale.engine.mixin.accessor.KeyBindingAccessor)mc.gameSettings.keyBindAttack).gale$setPressTime(0);
      event.addLeftClicks(n);
   }

   private boolean canClick() {
      return this.weaponFilterSettings.isHeldItemAllowed()
         && (!this.onlyOnClick.getValue() || mc.gameSettings.keyBindAttack.isKeyDown() || mc.gameSettings.keyBindAttack.isPressed())
         && gale.engine.vanilla.McState.isNotInGui(mc)
         && gale.engine.vanilla.McState.getTicksWithoutScreen(mc) >= this.delayClicksAfterClosingGuiScreen.getLastIntValue();
   }

   private boolean checkTimingAndEndurance(double d, int n) {
      if (!this.timing.getSelectedValue().equals("Other")) {
         return true;
      } else if (this.enduranceTicks <= this.endurance.getLastIntValue() && !this.enduranceExhausted) {
         if (gale.engine.vanilla.McState.ticksLookingAtEntity == 1) {
            this.loseDelay.nextValue();
            this.prediction.nextValue();
         }

         if ((mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY) && gale.engine.vanilla.McState.ticksNotLookingAtEntity > this.loseDelay.getLastIntValue()) {
            if (this.enduranceTicks > this.endurance.getLastIntValue() / 2) {
               return false;
            } else {
               MovingObjectPosition hit = RayTraceUtil.rayTrace(
                  1.0F, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, 10.0, 6.0, 1.0
               );
               if (hit != null && hit.entityHit instanceof EntityLivingBase) {
                  EntityLivingBase entityHit = (EntityLivingBase)hit.entityHit;

                  for (int i = 1; i < n; i++) {
                     AxisAlignedBB box = RotationUtil.createEntityBoxAt(entityHit, EntityMovementPredictor.extrapolateLinearHorizontal((EntityLivingBase)hit.entityHit, i));
                     double[] doubles = PlayerUtil.predictPlayerPosition(i - 1, mc.thePlayer);
                     Vec3 vec2 = new Vec3(doubles[0], doubles[1] + (double)mc.thePlayer.getEyeHeight(), doubles[2]);
                     if (vec2.distanceTo(RotationUtil.clampPointToBox(vec2, box)) < d) {
                        return true;
                     }
                  }

                  return false;
               } else {
                  return false;
               }
            }
         } else {
            return true;
         }
      } else {
         if (!this.enduranceExhausted) {
            this.endurance.nextValue();
         }

         this.enduranceExhausted = true;
         return false;
      }
   }

   private EntityLivingBase resolveCurrentTarget() {
      if (ClientManagers.moduleManager.aimBot.isToggled() && ClientManagers.moduleManager.aimBot.target != null) {
         return ClientManagers.moduleManager.aimBot.target;
      } else {
         return mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && mc.objectMouseOver.entityHit instanceof EntityLivingBase
            ? (EntityLivingBase)mc.objectMouseOver.entityHit
            : null;
      }
   }

   private boolean isInstantClickMode() {
      return ((AbstractClickPatternMode)this.mode.getAbstractSubMode()).simulatesMousePress();
   }

   @Override
   public EntityLivingBase getTarget() {
      return this.currentTarget;
   }

   @Override
   public int applyHitReduction(int n) {
      if (!this.shouldReduceCpsForTarget()) {
         return n;
      } else {
         if (ClientManagers.moduleManager.debug.devToggleF != null && ClientManagers.moduleManager.debug.devToggleF.getValue() && ClientManagers.moduleManager.debug.isToggled()) {
            String str = "Reduce hits";
            ClientManagers.moduleManager.debug.sendChatMessage2(str);
         }

         return 0;
      }
   }

   @Override
   public void setHoldingAttack(boolean flag) {
      this.ignoreClickDelay = flag;
   }

   @Override
   public boolean hasLandedCrit() {
      return this.critConfirmed;
   }

   @Override
   public boolean isCritFixEnabled() {
      return this.critFix.getValue();
   }

   private boolean isLongClickVisible() {
      return !this.isInstantClickMode();
   }

   private boolean isEnduranceReductionVisible() {
      return this.timing.getSelectedValue().equals("Other");
   }

   private boolean isLoseDelayVisible() {
      return this.timing.getSelectedValue().equals("Other");
   }

   private boolean isPredictionVisible() {
      return this.timing.getSelectedValue().equals("Other");
   }

   private boolean isTimingValuesVisible() {
      return !this.timing.getSelectedValue().equals("Always");
   }

}
