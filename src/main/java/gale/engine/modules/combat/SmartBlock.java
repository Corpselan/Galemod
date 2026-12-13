package gale.engine.modules.combat;

import java.awt.Color;
import gale.core.NetHook;
import io.netty.channel.Channel;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import gale.engine.ClientManagers;
import gale.engine.events.EventClick;
import gale.engine.events.EventMoveInput;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.ClickListener;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.events.listeners.TickListener;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.StringValue;
import gale.engine.settings.TargetSelectionSettings;
import gale.engine.utils.combat.TargetFilterPresets;
import gale.engine.utils.combat.SwingTiming;
import gale.engine.utils.combat.CombatGuardWindow;
import gale.engine.utils.combat.BlockLatencyTiming;
import gale.engine.vanilla.VanillaExt;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MathHelper;

/**
 * Registered as LagBlock. The Lag mode uses a finite local hold followed by a connection-owned outgoing delay.
 * Legacy Hold/Reactive modes remain for existing scripts and comparison.
 * Attack-triggered sword blocking. Hold opens a bounded session only after a qualified enemy swing,
 * then maintains the block through that attacker's observed combat cadence without artificial gaps.
 * AirPlus/EDNeko inspire facing checks, finite windows and timing history; Adjust supplies sustained
 * combat blocking, and Slinky/Leader inspire release/re-block lifecycle and input ownership.
 * Damage only calibrates a known attacker; it never starts a session. Expired sessions cannot restart
 * themselves. Reactive retains the narrower swing/prediction windows for existing configurations.
 */
public class SmartBlock extends Module implements ClickListener, PacketListener, UpdateListener, MoveInputListener, TickListener {
   private static final int LAST_PRIORITY = 1000000;
   private final gale.engine.utils.combat.LagBlockCycle lagCycle = new gale.engine.utils.combat.LagBlockCycle();
   private final DoubleValue lagHoldTicks, lagDurationMs, lagCooldownTicks;
   private final BooleanValue autoAdjustLag, preventDelayingAttacks, rhythmTiming, restartPrediction;
   private final BooleanValue conservative;
   private boolean trackedConservative;
   private final gale.engine.utils.combat.AdaptiveBlockCycle lagPrevention = new gale.engine.utils.combat.AdaptiveBlockCycle();
   private AutoBlockPacketBuffer lagPackets;
   private Channel lagChannel;
   private String trackedMode = "";
   private final SettingGroup main;
   private final StringValue mode;
   private final DoubleValue range;
   private final DoubleValue combatTimeout;
   private final DoubleValue stopGrace;
   private final BooleanValue reblockAfterAttack;
   private final BooleanValue noSlow;
   private final DoubleValue attackerFov;
   private final DoubleValue swingWindow;
   private final DoubleValue blockTicks;
   private final DoubleValue unblockTicks;
   private final DoubleValue maxHurtTime;
   private final SettingGroup prediction;
   private final BooleanValue predict;
   private final BooleanValue autoLatency;
   private final DoubleValue predictTicks;
   private final TargetSelectionSettings targetSelection;
   private final SettingGroup conditions;
   private final BooleanValue requireLeftMouse;
   private final BooleanValue requireRightMouse;
   private final SettingGroup animation;
   private final BooleanValue fakeBlockAnimation;
   private final StringValue animationStyle;
   private final BooleanValue blockDebug;
   private final Map<Integer, SwingTiming> swings = new HashMap<>();
   private final Map<Integer, CombatGuardWindow> guards = new HashMap<>();
   private final BlockLatencyTiming latency = new BlockLatencyTiming();
   private int tick;
   private int trackedPlayerId;
   private boolean blocking;
   private int holdTicks;
   private int holdTarget;
   private int gapTicks;
   private EntityLivingBase threat;
   private String threatReason = "";
   private boolean forceFakeAnim;
   private boolean fakeAnimApplied;
   private int fakeUseCount = 72000;
   private int reblocks;
   private boolean needsReblock;
   private net.minecraft.world.World trackedWorld;

   public SmartBlock() {
      super("LagBlock", "LagBlock", new Color(255, 170, 60), Categorys.COMBAT);
      this.main = new SettingGroup(this, "Main", true);
      this.mode = new StringValue(this, "Mode", "Lag", new String[]{"Lag", "Hold", "Reactive"}, this.main);
      SettingGroup lag = new SettingGroup(this, "LagTiming", true);
      lag.addVisibilityCondition(this::isLag);
      this.conservative = new BooleanValue(this, "Conservative", true, lag);
      this.conservative.setDescription("保守周期：启动间隔至少10 tick，持剑最多3 tick，额外延迟最多100ms，松剑冷却至少4 tick；受伤或位置修正后退让，关闭节奏延长和重启预测，范围最多3.4格。");
      this.lagHoldTicks = new DoubleValue(this, "LagHoldTicks", 3.0, 1.0, 8.0, 0, lag);
      this.lagDurationMs = new DoubleValue(this, "LagDurationMs", 100.0, 50.0, 250.0, 0, lag);
      this.lagCooldownTicks = new DoubleValue(this, "LagCooldownTicks", 1.0, 1.0, 8.0, 0, lag);
      this.lagHoldTicks.setDescription("本地持剑时长；Conservative 开启时最多3 tick。");
      this.lagCooldownTicks.setDescription("松剑后的周期冷却；Conservative 开启时至少4 tick，且两次启动至少相隔10 tick。");
      this.autoAdjustLag = new BooleanValue(this, "AutoAdjustLag", true, lag);
      this.rhythmTiming = new BooleanValue(this, "RhythmTiming", true, lag);
      this.restartPrediction = (BooleanValue)new BooleanValue(this, "RestartPrediction", true, lag).withVisibility(() -> this.rhythmTiming.getValue());
      this.restartPrediction.setDescription("学习反复出现的短暂停手后，只预防下一次连击重启；预测落空后不会自行连续推算。");
      this.rhythmTiming.setDescription("新接近的危险敌人短预防格挡；学到稳定受伤节奏后动态调整举剑时长，最长 8 tick。多人来源不明时回退保守周期。");
      this.preventDelayingAttacks = new BooleanValue(this, "PreventDelayingAttacks", true, lag);
      this.lagDurationMs.setDescription("本地释放后暂存出站包的目标时长（毫秒），窗口固定且不会由新挥手续长；Conservative 开启时最多100ms。");
      this.autoAdjustLag.setDescription("按当前 Ping 缩短额外暂存时间，避免高延迟时继续叠加过长延迟，最低 50ms。");
      this.preventDelayingAttacks.setDescription("实际攻击包到达自己的暂存队列时，先发送旧包，再发送本次攻击。");
      this.range = new DoubleValue(this, "Range", 5.0, 2.0, 8.0, 2, this.main);
      this.combatTimeout = (DoubleValue)new DoubleValue(this, "CombatTimeout", 16.0, 4.0, 20.0, 0, this.main).visibleWhen(() -> this.isHold() || this.isLag());
      this.stopGrace = (DoubleValue)new DoubleValue(this, "StopGrace", 2.0, 0.0, 5.0, 0, this.main).visibleWhen(() -> this.isHold() || this.isLag());
      this.reblockAfterAttack = new BooleanValue(this, "ReblockAfterAttack", true, this.main);
      this.reblockAfterAttack.addVisibilityCondition(() -> !this.isLag());
      this.noSlow = (BooleanValue)new BooleanValue(this, "NoSlow", false, this.main).withVisibility(() -> this.isHold());
      this.attackerFov = new DoubleValue(this, "AttackerFOV", 90.0, 20.0, 360.0, 0, this.main);
      this.swingWindow = (DoubleValue)new DoubleValue(this, "SwingWindow", 2.0, 0.0, 6.0, 0, this.main).visibleWhen(() -> this.isReactive());
      this.blockTicks = (DoubleValue)new DoubleValue(this, "BlockTicks", 2.0, 1.0, 6.0, 2, this.main).visibleWhen(() -> this.isReactive());
      this.unblockTicks = (DoubleValue)new DoubleValue(this, "UnblockTicks", 2.0, 0.0, 6.0, 2, this.main).visibleWhen(() -> this.isReactive());
      this.maxHurtTime = (DoubleValue)new DoubleValue(this, "MaxHurtTime", 10.0, 0.0, 10.0, 0, this.main).visibleWhen(() -> this.isReactive());
      this.blockDebug = new BooleanValue(this, "BlockDebug", false, this.main);
      this.prediction = new SettingGroup(this, "Prediction", true);
      this.predict = new BooleanValue(this, "Predict", true, this.prediction);
      this.autoLatency = new BooleanValue(this, "AutoLatency", true, this.prediction);
      this.predictTicks = new DoubleValue(this, "PredictTicks", 1.0, 0.0, 3.0, 1, this.prediction);
      this.targetSelection = new TargetSelectionSettings(this, TargetFilterPresets.createCombatFilter());
      this.conditions = new SettingGroup(this, "Conditions", true);
      this.requireLeftMouse = new BooleanValue(this, "RequireLeftMouse", false, this.conditions);
      this.requireRightMouse = new BooleanValue(this, "RequireRightMouse", false, this.conditions);
      this.animation = new SettingGroup(this, "Animation", true);
      this.fakeBlockAnimation = new BooleanValue(this, "FakeBlockAnimation", false, this.animation);
      this.animationStyle = new StringValue(this, "AnimationStyle", "BlockHit", new String[]{"BlockHit", "Static"}, this.animation);
   }

   private boolean isLag() { return this.mode.getSelectedValue().equals("Lag"); }
   private boolean isReactive() { return this.mode.getSelectedValue().equals("Reactive"); }

   private boolean isHold() {
      return this.mode.getSelectedValue().equals("Hold");
   }

   /** Show how many hits you blocked (gale.engine.utils.combat.BlockHitCounter). */
   public boolean wantsBlockDebug() {
      return this.isToggled() && this.blockDebug.getValue();
   }

   @Override
   public void onEnable() {
      this.clearLag(false);
      this.lagPrevention.reset();
      AutoBlock auto = ClientManagers.moduleManager.autoBlock;
      if (auto != null && auto.isToggled()) auto.setToggled(false);
      this.latency.reset();
      this.swings.clear();
      this.guards.clear();
      this.tick = mc.thePlayer == null ? 0 : mc.thePlayer.ticksExisted;
      this.trackedPlayerId = mc.thePlayer == null ? -1 : mc.thePlayer.getEntityId();
      this.needsReblock = false;
      this.trackedWorld = mc.theWorld;
      this.reblocks = 0;
      this.blocking = false;
      this.holdTicks = 0;
      this.gapTicks = 0;
      this.threat = null;
      this.fakeUseCount = 72000;
      this.trackedMode = this.mode.getSelectedValue();
      this.trackedConservative = this.conservative.getValue();
      this.lagCycle.configureConservative(this.trackedConservative);
      if (this.isLag()) this.prepareLagBuffer();
   }

   @Override
   public void onDisable() {
      this.lagPrevention.reset();
      this.clearLag(this.trackedWorld == mc.theWorld);
      this.latency.reset();
      if (this.blocking && mc.thePlayer != null && mc.thePlayer.isBlocking() && !this.killAuraBlocks()) {
         mc.playerController.onStoppedUsingItem(mc.thePlayer);
      }

      this.blocking = false;
      this.needsReblock = false;
      this.holdTicks = 0;
      this.gapTicks = 0;
      this.swings.clear();
      this.guards.clear();
      this.trackedWorld = null;
      this.threat = null;
      this.forceFakeAnim = false;
      if (this.fakeAnimApplied && mc.thePlayer != null && !mc.thePlayer.isUsingItem()) {
         VanillaExt.setItemInUseCount(mc.thePlayer, 0);
      }

      this.fakeAnimApplied = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)7, LAST_PRIORITY); // Click: decide the use key after everyone else
      this.toggleEventSubscription((byte)26); // Packet: enemy swings
      this.toggleEventSubscription((byte)43); // Update: fake block pose
      this.toggleEventSubscription((byte)21); // Move input: NoSlow while blocking
      this.toggleEventSubscription((byte)40, LAST_PRIORITY); // Cleanup even when a GUI suppresses click events
   }

   @Override
   public void onTick() {
      if (mc.thePlayer == null || mc.theWorld == null) {
         this.clearLag(false);
         this.guards.clear();
         this.swings.clear();
         this.blocking = false;
         this.threat = null;
         this.trackedWorld = null;
         this.latency.reset();
         return;
      }
      this.syncWorldClock();
      if (this.isLag()) this.prepareLagBuffer();
      if (mc.currentScreen != null || !mc.inGameHasFocus || mc.thePlayer.isDead || !this.isHoldingSword()
            || this.killAuraBlocks() || ClientManagers.moduleManager.clutch.isClutching()) {
         if (this.blocking && mc.thePlayer.isBlocking() && !this.killAuraBlocks()) {
            mc.playerController.onStoppedUsingItem(mc.thePlayer);
         }
         this.clearLag(this.trackedWorld == mc.theWorld);
         this.blocking = false;
         this.needsReblock = false;
         this.forceFakeAnim = false;
         this.threat = null;
         this.guards.clear();
         this.swings.clear();
      }
   }

   private static int sampleTicks(double value) {
      int base = (int)value;
      return base + (ThreadLocalRandom.current().nextDouble() < value - (double)base ? 1 : 0);
   }

   private boolean isHoldingSword() {
      ItemStack held = mc.thePlayer.getHeldItem();
      return held != null && held.getItem() instanceof ItemSword;
   }

   /** KillAura's own AutoBlock is set: it blocks, SmartBlock stays out. */
   private boolean killAuraBlocks() {
      KillAura aura = ClientManagers.moduleManager.killAura;
      return aura != null && aura.isToggled() && !aura.blockMode.getSelectedValue().equals("None");
   }

   @Override
   public void onPacket(EventPacket event) {
      if (event.isCancelled() || mc.thePlayer == null || mc.theWorld == null) return;
      this.syncWorldClock();
      if (event.getPacket() instanceof S19PacketEntityStatus) {
         S19PacketEntityStatus status = (S19PacketEntityStatus)event.getPacket();
         if (status.getOpCode() == 2 && status.getEntity(mc.theWorld) == mc.thePlayer) {
            if (this.isLag() && this.conservative.getValue()) this.retreatLag();
            else this.calibrateDamage();
         }
         return;
      }
      if (this.isLag() && this.conservative.getValue()
            && (event.getPacket() instanceof net.minecraft.network.play.server.S08PacketPlayerPosLook
               || event.getPacket() instanceof net.minecraft.network.play.server.S12PacketEntityVelocity
                  && ((net.minecraft.network.play.server.S12PacketEntityVelocity)event.getPacket()).getEntityID() == mc.thePlayer.getEntityId())) {
         this.retreatLag();
         return;
      }
      if (!(event.getPacket() instanceof S0BPacketAnimation)) return;
      S0BPacketAnimation packet = (S0BPacketAnimation)event.getPacket();
      if (packet.getAnimationType() != 0 || packet.getEntityID() == mc.thePlayer.getEntityId()) return;
      Entity entity = mc.theWorld.getEntityByID(packet.getEntityID());
      if (mc.currentScreen != null || !mc.inGameHasFocus || !this.isHoldingSword()
            || this.killAuraBlocks() || ClientManagers.moduleManager.clutch.isClutching()
            || !this.isEnemy(entity) || !this.isThreatening((EntityLivingBase)entity)) return;
      this.swings.computeIfAbsent(entity.getEntityId(), id -> new SwingTiming()).record(this.tick);
      this.guards.computeIfAbsent(entity.getEntityId(), id -> new CombatGuardWindow()).recordSwing(this.tick);
      if (this.isLag() && !this.conservative.getValue()) this.lagCycle.recordSwing(entity.getEntityId(), this.tick);
   }

   private void retreatLag() {
      this.lagCycle.configureConservative(true);
      this.lagCycle.retreat(this.tick);
      if (this.lagPackets != null) this.lagPackets.release();
      this.guards.clear(); this.swings.clear(); this.lagPrevention.reset();
      this.blocking = this.needsReblock = false;
      if (mc.thePlayer.isBlocking()) mc.playerController.onStoppedUsingItem(mc.thePlayer);
   }

   private double effectiveRange() {
      return this.isLag() && this.conservative.getValue() ? Math.min(3.4, this.range.getValue()) : this.range.getValue();
   }

   private void syncWorldClock() {
      if (this.trackedWorld != mc.theWorld || this.trackedPlayerId != mc.thePlayer.getEntityId()
            || mc.thePlayer.ticksExisted < this.tick) this.onEnable();
      this.tick = mc.thePlayer.ticksExisted;
      net.minecraft.client.network.NetworkPlayerInfo info = mc.getNetHandler() == null ? null
         : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
      this.latency.sample(this.tick, info == null ? -1 : info.getResponseTime());
   }

   private void calibrateDamage() {
      CombatGuardWindow candidate = null;
      int candidateId = 0;
      for (Map.Entry<Integer, CombatGuardWindow> entry : this.guards.entrySet()) {
         CombatGuardWindow guard = entry.getValue();
         Entity entity = mc.theWorld.getEntityByID(entry.getKey());
         if (guard.age(this.tick) < 0 || guard.age(this.tick) > 3 || !this.isEnemy(entity)
               || !this.isThreatening((EntityLivingBase)entity)) continue;
         // With multiple plausible attackers the status packet cannot identify who dealt the damage.
         if (candidate != null) return;
         candidate = guard; candidateId = entry.getKey();
      }
      if (candidate != null) {
         candidate.recordDamage(this.tick);
         if (this.isLag()) this.lagCycle.recordDamage(candidateId, this.tick);
      }
   }

   @Override
   public void onPacket2(EventPacket event) {
      if (this.blocking && event.getPacket() instanceof net.minecraft.network.play.client.C09PacketHeldItemChange) {
         // A server-side slot change cancels use even if the local sword animation still says blocking.
         this.needsReblock = true;
      }
   }

   private boolean isLookingAtMe(EntityLivingBase attacker) {
      double dx = mc.thePlayer.posX - attacker.posX;
      double dz = mc.thePlayer.posZ - attacker.posZ;
      float yawToMe = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      return Math.abs(MathHelper.wrapAngleTo180_float(yawToMe - attacker.rotationYawHead)) <= (float)(this.attackerFov.getValue() / 2.0);
   }

   private boolean isEnemy(Entity entity) {
      return entity instanceof EntityLivingBase && entity != mc.thePlayer && !entity.isDead && ((EntityLivingBase)entity).deathTime <= 0
         && this.targetSelection.getTargetFilter().matches(entity);
   }

   /** Reciprocal eye ray: facing us, in reach, with no wall or other living target in front. */
   private boolean isThreatening(EntityLivingBase attacker) {
      if (!this.isLookingAtMe(attacker)
            || VanillaExt.getDistanceToEntityBox(attacker, mc.thePlayer) > this.effectiveRange()) return false;
      Vec3 eye = attacker.getPositionEyes(1.0F);
      Vec3 look = attacker.getLook(1.0F);
      double reach = this.effectiveRange();
      Vec3 end = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().expand(0.15, 0.15, 0.15);
      if (this.predict.getValue()) {
         // A remote look update can describe where we stood one tick earlier while strafing.
         double lookBack = Math.min(2.0, this.timingUncertainty());
         box = box.addCoord(MathHelper.clamp_double((mc.thePlayer.prevPosX - mc.thePlayer.posX) * lookBack, -0.35, 0.35),
            MathHelper.clamp_double((mc.thePlayer.prevPosY - mc.thePlayer.posY) * lookBack, -0.35, 0.35),
            MathHelper.clamp_double((mc.thePlayer.prevPosZ - mc.thePlayer.posZ) * lookBack, -0.35, 0.35));
      }
      MovingObjectPosition hit = box.calculateIntercept(eye, end);
      if (hit == null && !box.isVecInside(eye)) return false;
      Vec3 intercept = hit == null ? eye : hit.hitVec;
      double distance = eye.squareDistanceTo(intercept);
      MovingObjectPosition wall = mc.theWorld.rayTraceBlocks(eye, intercept, false, true, false);
      if (wall != null && wall.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && eye.squareDistanceTo(wall.hitVec) < distance) return false;
      for (Entity other : mc.theWorld.getEntitiesWithinAABBExcludingEntity(attacker,
            attacker.getEntityBoundingBox().addCoord(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach).expand(0.2, 0.2, 0.2))) {
         if (other == mc.thePlayer || !(other instanceof EntityLivingBase) || other.isDead || !other.canBeCollidedWith()) continue;
         MovingObjectPosition obstruction = other.getEntityBoundingBox().expand(0.1, 0.1, 0.1).calculateIntercept(eye, end);
         if (obstruction != null && eye.squareDistanceTo(obstruction.hitVec) + 0.01 < distance) return false;
      }
      return true;
   }

   private double timingUncertainty() {
      double manual = this.predictTicks.getValue();
      return this.autoLatency.getValue() ? this.latency.uncertaintyTicks(manual) : manual;
   }

   private double predictionLead() {
      double manual = this.predictTicks.getValue();
      return this.autoLatency.getValue() ? this.latency.predictionLeadTicks(manual) : manual;
   }

   private int reactiveSwingWindow() {
      int manual = (int)this.swingWindow.getValue();
      return this.autoLatency.getValue() ? this.latency.swingWindowTicks(manual) : manual;
   }

   private double reactiveBlockTicks() {
      double manual = this.blockTicks.getValue();
      return this.autoLatency.getValue() ? this.latency.blockTicks(manual) : manual;
   }

   private double reactiveGapTicks() {
      double manual = this.unblockTicks.getValue();
      return this.autoLatency.getValue() ? this.latency.gapTicks(manual) : manual;
   }

   private EntityLivingBase findCombatEnemy() {
      EntityLivingBase best = null;
      double bestDistance = Double.MAX_VALUE;
      boolean safe = this.isLag() && this.conservative.getValue();
      int timeout = safe ? Math.min(4, (int)this.combatTimeout.getValue()) : (int)this.combatTimeout.getValue();
      int grace = safe ? 0 : (int)this.stopGrace.getValue();
      double uncertainty = safe ? 0 : this.timingUncertainty();
      boolean prediction = !safe && this.predict.getValue();
      this.threatReason = "";
      Iterator<Map.Entry<Integer, CombatGuardWindow>> it = this.guards.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<Integer, CombatGuardWindow> entry = it.next();
         Entity entity = mc.theWorld.getEntityByID(entry.getKey());
         CombatGuardWindow guard = entry.getValue();
         if (!this.isEnemy(entity) || !this.isThreatening((EntityLivingBase)entity)
               || !guard.isActive(this.tick, timeout, grace, uncertainty, prediction)) {
            // Removing an expired session also prevents a later setting change from resurrecting it.
            it.remove();
            continue;
         }
         double distance = VanillaExt.getDistanceToEntityBox(mc.thePlayer, entity);
         if (distance < bestDistance) {
            best = (EntityLivingBase)entity;
            bestDistance = distance;
            this.threatReason = "swing " + guard.age(this.tick) + "/"
               + guard.duration(timeout, grace, uncertainty, prediction) + "t";
         }
      }
      return best;
   }

   /** Reactive: an enemy facing you that swung just now, or whose rhythm says the next swing is due. */
   private EntityLivingBase findSwingingEnemy() {
      EntityLivingBase best = null;
      double bestDistance = Double.MAX_VALUE;
      this.threatReason = "";
      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (!this.isEnemy(entity)) {
            continue;
         }

         EntityLivingBase attacker = (EntityLivingBase)entity;
         double distance = (double)VanillaExt.getDistanceToEntityBox(mc.thePlayer, attacker);
         if (distance > this.range.getValue() || distance >= bestDistance || !this.isThreatening(attacker)) {
            continue;
         }

         SwingTiming track = this.swings.get(attacker.getEntityId());
         if (track == null) {
            continue;
         }

         int since = track.age(this.tick);
         String reason = null;
         if (since >= 0 && since <= this.reactiveSwingWindow()) {
            reason = "swung " + since + "t ago";
         } else if (this.predict.getValue() && track.isDue(this.tick, this.predictionLead())) {
            reason = String.format("next swing in %.1ft (%.1f CPS)", Math.max(0.0, track.untilNext(this.tick)),
               20.0 / Math.max(1.0, track.getInterval()));
         }

         if (reason != null) {
            best = attacker;
            bestDistance = distance;
            this.threatReason = reason;
         }
      }

      return best;
   }

   private void pruneSwings() {
      if (this.tick % 100 == 0) {
         Iterator<Map.Entry<Integer, SwingTiming>> it = this.swings.entrySet().iterator();
         while (it.hasNext()) {
            if (it.next().getValue().age(this.tick) > 200) {
               it.remove();
            }
         }
      }
   }

   @Override
   public void onClick(EventClick event) {
      this.forceFakeAnim = false;
      if (mc.thePlayer == null || mc.theWorld == null) {
         this.clearLag(false);
         this.blocking = false;
         this.threat = null;
         this.swings.clear();
         this.guards.clear();
         this.trackedWorld = null;
         this.latency.reset();
         return;
      }

      if (this.fakeAnimApplied) {
         if (!mc.thePlayer.isUsingItem()) {
            VanillaExt.setItemInUseCount(mc.thePlayer, 0);
         }

         this.fakeAnimApplied = false;
      }

      this.syncWorldClock();
      if (!this.trackedMode.equals(this.mode.getSelectedValue())) {
         this.clearLag(true);
         this.trackedMode = this.mode.getSelectedValue();
         if (this.blocking && mc.thePlayer.isBlocking() && !this.killAuraBlocks()) mc.playerController.onStoppedUsingItem(mc.thePlayer);
         this.blocking = false;
         this.needsReblock = false;
         event.setRightMouseDown(false);
         event.setAllowRightClick(false);
         event.suppressAttackActions();
         return;
      }
      this.pruneSwings();
      if (mc.currentScreen != null || !mc.inGameHasFocus || !this.isHoldingSword() || this.killAuraBlocks()
            || ClientManagers.moduleManager.clutch.isClutching() || mc.playerController.getIsHittingBlock() || event.isBreakingBlock()
            || event.isOverrideBlockBreak() && event.isLeftMouseDown()) {
         if (this.blocking && !this.killAuraBlocks() && !ClientManagers.moduleManager.clutch.isClutching()) {
            event.setRightMouseDown(GameSettings.isKeyDown(mc.gameSettings.keyBindUseItem));
         }

         this.clearLag(this.trackedWorld == mc.theWorld);
         this.blocking = false;
         this.needsReblock = false;
         this.guards.clear();
         this.swings.clear();
         this.gapTicks = 0;
         this.holdTicks = 0;
         this.threat = null;
         return;
      }

      boolean leftDown = GameSettings.isKeyDown(mc.gameSettings.keyBindAttack);
      boolean rightDown = GameSettings.isKeyDown(mc.gameSettings.keyBindUseItem);
      boolean inputOk = (!this.requireLeftMouse.getValue() || leftDown) && (!this.requireRightMouse.getValue() || rightDown);
      if (this.isLag()) {
         this.lagClick(event, inputOk, rightDown);
      } else if (this.isHold()) {
         this.holdClick(event, inputOk);
      } else {
         this.reactiveClick(event, inputOk, rightDown);
      }
   }

   /** Preinstalled, inactive queue: outgoing C07 must resolve through this handler before it is armed. */
   private boolean prepareLagBuffer() {
      if (mc.getNetHandler() == null || !NetHook.isInstalled()) return false;
      Channel channel = mc.getNetHandler().getNetworkManager().channel();
      if (channel == null || !channel.isActive()) return false;
      if (this.lagChannel != channel) {
         // Creating the queue after a policy change must not erase its retreat/start deadline.
         if (this.lagPackets != null) this.lagPackets.detach(false);
         if (this.lagChannel != null) this.lagCycle.reset();
         this.lagPackets = new AutoBlockPacketBuffer(channel, "gale_lagblock");
         this.lagChannel = channel;
      }
      this.lagPackets.setFlushOnAttack(this.conservative.getValue() || this.preventDelayingAttacks.getValue());
      this.lagPackets.setConservative(this.conservative.getValue());
      return this.lagPackets.isAttached();
   }

   private void clearLag(boolean flush) {
      if (this.lagPackets != null) this.lagPackets.detach(flush);
      this.lagPackets = null;
      this.lagChannel = null;
      this.lagCycle.reset();
   }

   private int effectiveLagMs() {
      int delay = this.latency.lagWindowMillis((int)this.lagDurationMs.getValue(), this.autoAdjustLag.getValue());
      return this.conservative.getValue() ? Math.min(100, delay) : delay;
   }

   private void lagClick(EventClick event, boolean inputOk, boolean rightDown) {
      boolean safe = this.conservative.getValue();
      boolean changed = this.trackedConservative != safe;
      if (changed) {
         this.clearLag(true); this.lagPrevention.reset(); this.guards.clear(); this.swings.clear();
         if (mc.thePlayer.isBlocking()) mc.playerController.onStoppedUsingItem(mc.thePlayer);
         this.blocking = this.needsReblock = false;
         this.trackedConservative = safe;
      }
      this.prepareLagBuffer();
      this.lagCycle.configureConservative(safe);
      if (changed && safe) this.lagCycle.retreat(this.tick);
      if (safe && (NetHook.OUT.isActive() || gale.b4port.util.PacketQueue.active)) inputOk = false;
      boolean wasUsing = mc.thePlayer.isUsingItem();
      java.util.ArrayList<EntityLivingBase> approaching = new java.util.ArrayList<>();
      java.util.ArrayList<EntityLivingBase> observed = new java.util.ArrayList<>();
      if (inputOk && this.rhythmTiming.getValue()) for (Entity entity : mc.theWorld.loadedEntityList) {
         if (this.isEnemy(entity) && VanillaExt.getDistanceToEntityBox(mc.thePlayer, entity) <= this.effectiveRange() && this.isThreatening((EntityLivingBase)entity)) {
            observed.add((EntityLivingBase)entity);
            if (VanillaExt.getDistanceToEntityBox(mc.thePlayer, entity) <= Math.min(3.4, this.effectiveRange())) approaching.add((EntityLivingBase)entity);
         }
      }
      int[] preventionIds = new int[approaching.size()];
      for (int i = 0; i < preventionIds.length; i++) preventionIds[i] = approaching.get(i).getEntityId();
      this.lagPrevention.step(this.tick, preventionIds, inputOk, false, safe ? 3 : 5, 1,
         this.rhythmTiming.getValue() ? 2 : 0, 0, !safe && this.autoLatency.getValue() ? this.latency.paddingTicks() : 0, false);
      this.threat = inputOk ? this.findCombatEnemy() : null;
      if (this.threat == null && this.lagPrevention.isBlocking() && !approaching.isEmpty()) {
         this.threat = approaching.get(0);
         this.threatReason = "brief prevention";
      }
      int[] activeIds = new int[this.guards.size()]; int activeIndex = 0;
      for (int id : this.guards.keySet()) activeIds[activeIndex++] = id;
      int[] observedIds = new int[observed.size()];
      for (int i = 0; i < observedIds.length; i++) observedIds[i] = observed.get(i).getEntityId();
      // Guards expire during a pause; qualified nearby geometry alone retains observation history.
      if (this.rhythmTiming.getValue()) this.lagCycle.setNearbyIds(this.tick, observedIds);
      this.lagCycle.setDangerIds(this.tick, activeIds);
      this.lagCycle.configureRestartPrediction(!safe && this.restartPrediction.getValue());
      this.lagCycle.configureTiming(!safe && this.rhythmTiming.getValue() && this.predict.getValue() && (!this.autoLatency.getValue() || this.latency.hasSamples()),
         this.autoLatency.getValue() ? this.latency.getPingMs() / 50.0 : 0,
         this.autoLatency.getValue() ? this.latency.getVariationMs() / 50.0 : 0);
      if (this.threat == null && this.lagCycle.hasEpisodeRisk(this.tick)) {
         for (EntityLivingBase entity : observed) if (this.lagCycle.episodeRisk(entity.getEntityId(), this.tick)) {
            this.threat = entity; this.threatReason = "restart prevention"; break;
         }
      }
      this.lagCycle.setAttackRequested(event.getExecutableLeftClicks(
         ((gale.engine.mixin.accessor.KeyBindingAccessor)mc.gameSettings.keyBindAttack).gale$getPressTime()) > 0);

      if (!inputOk || this.threat == null) {
         if (this.lagPackets != null) this.lagPackets.release();
         if (safe || inputOk && !observed.isEmpty()) this.lagCycle.pauseCycle(); else this.lagCycle.reset();
         if (this.blocking || wasUsing && !rightDown) event.setRightMouseDown(rightDown);
         this.blocking = false;
         this.needsReblock = false;
         if (wasUsing) event.suppressAttackActions();
         return;
      }
      event.addRightClicks(-event.getRightClicks());
      event.setRightMouseDown(false);
      event.setAllowRightClick(false);
      if (wasUsing) event.suppressAttackActions();
      boolean ready = this.prepareLagBuffer() && !NetHook.OUT.isActive() && !gale.b4port.util.PacketQueue.active;
      gale.engine.utils.combat.LagBlockCycle.Action action = this.lagCycle.step(this.tick, System.nanoTime(), true,
         mc.thePlayer.isBlocking(), this.needsReblock, ready, this.lagPackets != null && this.lagPackets.isHolding(),
         (int)this.lagHoldTicks.getValue(), this.effectiveLagMs(), (int)this.lagCooldownTicks.getValue());
      if (action == gale.engine.utils.combat.LagBlockCycle.Action.START_LAG) {
         this.lagPackets.beginMillis(this.effectiveLagMs());
         this.blocking = false;
         return; // processClicks generates C07 after the queue arm, on the same event loop.
      }
      if (action == gale.engine.utils.combat.LagBlockCycle.Action.RELEASE) {
         if (this.lagCycle.getPhase() != gale.engine.utils.combat.LagBlockCycle.Phase.LAG && this.lagPackets != null)
            this.lagPackets.release();
         this.blocking = this.needsReblock = false;
         return;
      }
      this.blocking = true;
      event.setRightMouseDown(true);
      event.setAllowRightClick(true);
      event.setRightClickAction(this::ensureSwordBlock);
      if (!mc.thePlayer.isBlocking() || this.needsReblock) event.addRightClicks(1);
      if (this.fakeBlockAnimation.getValue()) this.forceFakeAnim = true;
   }

   private void holdClick(EventClick event, boolean inputOk) {
      if (!inputOk) {
         this.guards.clear();
         this.swings.clear();
      }
      this.threat = inputOk ? this.findCombatEnemy() : null;
      if (this.threat == null) {
         if (this.blocking) {
            event.setRightMouseDown(GameSettings.isKeyDown(mc.gameSettings.keyBindUseItem));
         }

         this.blocking = false;
         this.needsReblock = false;
         return;
      }

      this.blocking = true;
      this.applyBlockClick(event);

      if (this.fakeBlockAnimation.getValue()) {
         this.forceFakeAnim = true;
      }
   }

   private void applyBlockClick(EventClick event) {
      event.setAllowRightClick(true);
      event.setRightMouseDown(true);
      // Use the sword directly; the vanilla right-click path may interact with a chest/entity instead.
      event.setRightClickAction(() -> this.ensureSwordBlock());
      if (!mc.thePlayer.isBlocking() || this.needsReblock) {
         event.addRightClicks(1);
      }
      if (this.reblockAfterAttack.getValue()) {
         final Runnable attack = event.getLeftClickAction();
         event.setLeftClickAction(() -> {
            EntityPlayerSP player = mc.thePlayer;
            if (player == null || !this.isHoldingSword()) {
               attack.run();
               return;
            }
            if (player.isBlocking()) {
               mc.playerController.onStoppedUsingItem(player);
            }
            try {
               attack.run();
            } finally {
               // Also block after the first attack of a new engagement, when no prior block existed.
               if (this.blocking && player == mc.thePlayer && mc.theWorld != null && this.isHoldingSword()) {
                  this.ensureSwordBlock();
                  this.reblocks++;
               }
            }
         });
      }
   }

   private void ensureSwordBlock() {
      if (mc.thePlayer != null && mc.theWorld != null && this.isHoldingSword()
            && !ClientManagers.moduleManager.fixes.shouldApplyIntaveBlockingFix()
            && (!mc.thePlayer.isBlocking() || this.needsReblock)) {
         // C09 from sendUseItem's slot sync must not leave needsReblock set after a successful C08.
         if (mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem())) {
            this.needsReblock = false;
         }
      }
   }

   private void reactiveClick(EventClick event, boolean inputOk, boolean rightDown) {
      this.threat = inputOk ? this.findSwingingEnemy() : null;
      if (this.requireRightMouse.getValue() && rightDown && !this.blocking) {
         event.setRightMouseDown(false);
         event.setAllowRightClick(false);
      }
      if (this.fakeBlockAnimation.getValue() && this.threat != null) {
         this.forceFakeAnim = true;
      }
      if (this.blocking) {
         this.holdTicks++;
         if (this.holdTicks >= this.holdTarget || !inputOk) {
            this.blocking = false;
            this.gapTicks = sampleTicks(this.reactiveGapTicks());
            event.setRightMouseDown(this.requireRightMouse.getValue() ? false : rightDown);
         }
      } else if (this.gapTicks > 0) {
         this.gapTicks--;
      }
      if (!this.blocking && this.gapTicks == 0 && this.threat != null
            && (double)mc.thePlayer.hurtTime <= this.maxHurtTime.getValue()) {
         this.blocking = true;
         this.holdTicks = 0;
         this.holdTarget = Math.max(1, sampleTicks(this.reactiveBlockTicks()));
      }
      if (this.blocking) {
         this.applyBlockClick(event);
      }
   }

   /** Move input after vanilla's item-use slowdown: NoSlow gives the speed back while this blocks. */
   @Override
   public void onMoveInput(EventMoveInput event) {
      if (this.noSlow.getValue() && this.isHold() && this.blocking && mc.thePlayer != null && mc.thePlayer.isBlocking() && !this.killAuraBlocks() && !mc.thePlayer.isRiding()) {
         event.setMoveForward(event.getMoveForward() / 0.2F);
         event.setMoveStrafe(event.getMoveStrafe() / 0.2F);
      }
   }

   @Override
   public void onMoveInput3(EventMoveInput event) {
   }

   @Override
   public void onUpdate2(EventUpdate event) {
      if (this.forceFakeAnim && mc.thePlayer != null) {
         this.fakeAnimApplied = true;
         VanillaExt.setItemInUseCount(mc.thePlayer, --this.fakeUseCount);
      } else {
         this.fakeUseCount = 72000;
      }
   }

   /** ItemRenderer: draw the attack swing on top of the block pose (1.7 block-hit look). */
   public boolean swingWhileBlocking() {
      return this.isToggled() && this.animationStyle.getSelectedValue().equals("BlockHit");
   }

   /** An active combat session with ReblockAfterAttack is blocking: attacks may go ahead, each is sent as release, attack, block again. */
   public boolean managesBlockHit() {
      return this.isToggled() && !this.isLag() && this.reblockAfterAttack.getValue() && this.blocking;
   }

   public int getReblocks() {
      return this.reblocks;
   }

   @Override
   public String getDebugStatus() {
      String who = this.threat == null ? "" : " | " + this.threat.getName() + " " + this.threatReason;
      if (this.autoLatency.getValue()) {
         who += String.format(java.util.Locale.ROOT, " | ping %.0fms var %.0f", this.latency.getPingMs(), this.latency.getVariationMs());
         if (!this.isLag() || !this.conservative.getValue()) who += String.format(java.util.Locale.ROOT,
            " lead %.1ft pad %.1ft", this.predictionLead(), this.latency.paddingTicks());
      }
      if (this.isLag()) {
         long remaining = this.lagCycle.remainingMillis(System.nanoTime());
         return this.lagCycle.getPhase().name() + " | holding " + (this.lagPackets != null && this.lagPackets.isHolding())
            + " queued " + (this.lagPackets == null ? 0 : this.lagPackets.size()) + " remaining " + remaining + "ms | " + this.lagCycle.getTimingStatus() + who;
      } else if (this.isHold()) {
         return (this.blocking ? "holding" : "idle") + who;
      } else if (this.blocking) {
         return "blocking " + this.holdTicks + "/" + this.holdTarget + who;
      } else if (this.gapTicks > 0) {
         return "gap " + this.gapTicks + who;
      } else {
         return (this.threat == null ? "idle" : "ready") + who;
      }
   }
}
