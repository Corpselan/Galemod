package gale.engine.modules.combat;

import java.awt.Color;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;
import gale.core.NetHook;
import gale.engine.ClientManagers;
import gale.engine.events.EventClick;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.ClickListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.TickListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.StringValue;
import gale.engine.settings.TargetSelectionSettings;
import gale.engine.settings.options.EntityTargetFilterOption;
import gale.engine.utils.combat.EntityTargetFilter;
import gale.engine.utils.combat.AdaptiveBlockCycle;
import gale.engine.utils.combat.BlockLatencyTiming;
import gale.engine.utils.combat.GuardThreatGeometry;
import gale.engine.utils.combat.SlinkyBlockCycle;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import gale.engine.utils.target.TargetFilterPreset;
import gale.engine.vanilla.VanillaExt;
import io.netty.channel.Channel;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/** Adaptive threat windows with ordinary input stages, plus the original Slinky cycle for comparison. */
public final class AutoBlock extends Module implements ClickListener, TickListener, UpdateListener, PacketListener {
   private static final int LAST_PRIORITY = 1000001;
   private final StringValue mode;
   private final DoubleValue range, maximumHoldTicks, maximumHurtTime;
   private final DoubleValue minimumReleaseTicks, preblockTicks, predictionLeadTicks;
   private final BooleanValue autoLatency, predict, rhythmTiming, restartPrediction;
   private final AdaptiveBlockCycle adaptive = new AdaptiveBlockCycle();
   private final BlockLatencyTiming latency = new BlockLatencyTiming();
   private String trackedMode = "";
   private boolean transitionPending;
   private final DoubleValue lagChance, lagDurationTicks;
   private final BooleanValue requireLeftMouse, requireRightMouse, requireDamage;
   private final BooleanValue fakeBlockAnimation, animationOnlyInRange, preventDelayingAttacks, blockAgainImmediately;
   private final TargetSelectionSettings targetSelection;
   private final SlinkyBlockCycle cycle = new SlinkyBlockCycle();
   private AutoBlockPacketBuffer packets;
   private Channel packetChannel;
   private net.minecraft.world.World trackedWorld;
   private int trackedPlayerId = -1, lastTick = Integer.MIN_VALUE;
   private boolean ownsInput, fakeApplied, forceFake;
   private int fakeUseCount = 72000;
   private EntityPlayer target;
   private String paused = "";

   public AutoBlock() {
      super("AutoBlock", "AutoBlock", new Color(255, 170, 60), Categorys.COMBAT);
      SettingGroup main = new SettingGroup(this, "Main", true);
      this.mode = new StringValue(this, "Mode", "Adaptive", new String[]{"Adaptive", "Slinky"}, main);
      this.range = new DoubleValue(this, "Range", 3.1, 2.0, 6.0, 1, main);
      this.maximumHoldTicks = new DoubleValue(this, "MaximumHoldTicks", 5.0, 1.0, 10.0, 1, main);
      this.maximumHurtTime = new DoubleValue(this, "MaxHurtTime", 6.0, 1.0, 10.0, 1, main);
      this.maximumHurtTime.addVisibilityCondition(() -> !this.isAdaptive());
      SettingGroup adaptiveSettings = new SettingGroup(this, "AdaptiveTiming", true);
      adaptiveSettings.addVisibilityCondition(this::isAdaptive);
      this.minimumReleaseTicks = new DoubleValue(this, "MinimumReleaseTicks", 1.0, 1.0, 3.0, 0, adaptiveSettings);
      this.preblockTicks = new DoubleValue(this, "PreblockTicks", 2.0, 0.0, 4.0, 0, adaptiveSettings);
      this.predict = new BooleanValue(this, "Predict", true, adaptiveSettings);
      this.rhythmTiming = new BooleanValue(this, "RhythmTiming", true, adaptiveSettings);
      this.restartPrediction = (BooleanValue)new BooleanValue(this, "RestartPrediction", true, adaptiveSettings).withVisibility(() -> this.rhythmTiming.getValue());
      this.restartPrediction.setDescription("学习反复出现的短暂停手后，只预防下一次连击重启；预测落空后不会自行连续推算。");
      this.rhythmTiming.setDescription("分别学习挥剑与受伤节奏，将危险窗口按完整 RTT 换算到发包时刻；节奏不足时保留短预防与实时挥剑判断。");
      this.autoLatency = new BooleanValue(this, "AutoLatency", true, adaptiveSettings);
      this.predictionLeadTicks = new DoubleValue(this, "PredictTicks", 1.0, 0.0, 3.0, 1, adaptiveSettings);
      this.minimumReleaseTicks.setDescription("真实释放阶段的最短刻数；延迟补偿不会将它压到零。");
      this.preblockTicks.setDescription("每次新接近危险目标时的一次短预防窗口；没有挥手不会反复续挡，0 为关闭。");
      this.maximumHoldTicks.setDescription("基础格挡上限，单位 tick（1 tick = 50ms）；自适应模式按延迟最多增加 3 tick，仍保留释放与攻击阶段。");
      SettingGroup animation = new SettingGroup(this, "Animation", true);
      animation.addVisibilityCondition(() -> !this.isAdaptive());
      this.fakeBlockAnimation = new BooleanValue(this, "FakeBlockAnimation", false, animation);
      this.animationOnlyInRange = (BooleanValue)new BooleanValue(this, "AnimationOnlyInRange", false, animation)
         .withVisibility(() -> this.fakeBlockAnimation.getValue());
      SettingGroup lag = new SettingGroup(this, "Lag", true);
      lag.addVisibilityCondition(() -> !this.isAdaptive());
      this.lagChance = new DoubleValue(this, "LagChance", 0.0, 0.0, 100.0, 0, lag);
      this.lagDurationTicks = new DoubleValue(this, "LagDurationTicks", 2.0, 1.0, 10.0, 1, lag);
      this.preventDelayingAttacks = new BooleanValue(this, "PreventDelayingAttacks", true, lag);
      this.blockAgainImmediately = new BooleanValue(this, "BlockAgainImmediately", false, lag);
      this.lagChance.setDescription("释放格挡后暂存出站数据包的概率，默认 0（关闭）。");
      this.lagDurationTicks.setDescription("暂存时长，单位 tick（1 tick = 50ms）。");
      SettingGroup conditions = new SettingGroup(this, "Conditions", true);
      this.requireLeftMouse = new BooleanValue(this, "RequireLeftMouse", true, conditions);
      this.requireRightMouse = new BooleanValue(this, "RequireRightMouse", false, conditions);
      this.requireDamage = new BooleanValue(this, "RequireDamage", false, conditions);
      this.requireDamage.addVisibilityCondition(() -> !this.isAdaptive());
      this.requireRightMouse.setDescription("开启后需按右键触发自动格挡；关闭时，实际右键优先交给手动操作。");
      this.targetSelection = new TargetSelectionSettings(this, new EntityTargetFilter(new EntityTargetFilterOption[]{
         TargetFilterPreset.PLAYER.createOption(true), TargetFilterPreset.TEAMMATE.createOption(false),
         TargetFilterPreset.FRIEND.createOption(false), TargetFilterPreset.ANTI_BOT.createOption(false),
         TargetFilterPreset.INVISIBLE.createOption(true), TargetFilterPreset.SLEEPING.createOption(false),
         TargetFilterPreset.DEAD.createOption(false)
      }));
   }

   @Override public void updateEventSubscriptions() {
      this.toggleEventSubscription(7, LAST_PRIORITY);
      this.toggleEventSubscription(40, LAST_PRIORITY);
      this.toggleEventSubscription(43);
      this.toggleEventSubscription(26);
   }

   @Override public void onEnable() {
      this.reset(false, false);
      SmartBlock smart = ClientManagers.moduleManager.smartBlock;
      if (smart != null && smart.isToggled()) smart.setToggled(false);
      this.trackedWorld = mc.theWorld;
      this.trackedPlayerId = mc.thePlayer == null ? -1 : mc.thePlayer.getEntityId();
      this.lastTick = Integer.MIN_VALUE;
      this.paused = "";
      this.trackedMode = this.mode.getSelectedValue();
      this.transitionPending = false;
   }

   @Override public void onDisable() {
      this.reset(true, this.trackedWorld == mc.theWorld);
      this.trackedWorld = null; this.trackedPlayerId = -1;
   }

   private boolean sword() {
      return mc.thePlayer != null && mc.thePlayer.getHeldItem() != null
         && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword;
   }

   private boolean auraBlocks() {
      KillAura aura = ClientManagers.moduleManager.killAura;
      return aura != null && aura.isToggled() && !aura.blockMode.getSelectedValue().equals("None");
   }

   private String unavailable() {
      if (mc.thePlayer == null || mc.theWorld == null) return "world";
      if (mc.currentScreen != null || !mc.inGameHasFocus) return "focus";
      if (mc.thePlayer.isDead || !this.sword()) return "sword";
      if (this.auraBlocks()) return "KillAura AutoBlock";
      if (ClientManagers.moduleManager.smartBlock.isToggled()) return "LagBlock";
      if (ClientManagers.moduleManager.clutch.isClutching()) return "Clutch";
      if (mc.playerController.getIsHittingBlock()) return "mining";
      if (ClientManagers.moduleManager.fixes.shouldApplyIntaveBlockingFix()) return "item-use cooldown";
      return "";
   }

   private void clearFake() {
      if (this.fakeApplied && mc.thePlayer != null && !mc.thePlayer.isUsingItem()) {
         VanillaExt.setItemInUseCount(mc.thePlayer, 0);
      }
      this.fakeApplied = this.forceFake = false;
   }

   private void reset(boolean releaseUse, boolean flushPackets) {
      this.transitionPending = false;
      if (releaseUse && this.ownsInput && this.sword() && mc.thePlayer.isBlocking() && !this.auraBlocks()) {
         mc.playerController.onStoppedUsingItem(mc.thePlayer);
      }
      if (this.packets != null) this.packets.detach(flushPackets);
      this.packets = null; this.packetChannel = null;
      this.clearFake(); this.fakeUseCount = 72000;
      this.cycle.reset(); this.adaptive.reset(); this.latency.reset();
      this.ownsInput = false; this.target = null;
   }

   /** LATE is once per game tick, including screens that suppress the click hook. */
   @Override public void onTick5() {
      boolean sameWorld = this.trackedWorld == mc.theWorld
         && mc.thePlayer != null && this.trackedPlayerId == mc.thePlayer.getEntityId();
      if (!sameWorld || mc.thePlayer != null && mc.thePlayer.ticksExisted < this.lastTick) {
         this.reset(false, false);
         this.trackedWorld = mc.theWorld;
         this.trackedPlayerId = mc.thePlayer == null ? -1 : mc.thePlayer.getEntityId();
         this.lastTick = Integer.MIN_VALUE;
      }
      this.paused = this.unavailable();
      if (!this.paused.isEmpty()) this.reset(true, sameWorld);
      else if (!this.isAdaptive() && this.lagChance.getValue() > 0) this.preparePackets();
   }

   @Override public void onClick(EventClick event) {
      this.paused = this.unavailable();
      if (!this.paused.isEmpty() || event.isBreakingBlock() || event.isOverrideBlockBreak() && event.isLeftMouseDown()) {
         this.reset(true, this.trackedWorld == mc.theWorld);
         return;
      }
      this.synchronizeContext();
      if (this.transitionPending) {
         this.transitionPending = false;
         event.setRightMouseDown(false);
         event.setAllowRightClick(false);
         event.suppressAttackActions();
         return;
      }
      this.clearFake();
      if (!this.isAdaptive() && this.lagChance.getValue() > 0) this.preparePackets();
      boolean left = GameSettings.isKeyDown(mc.gameSettings.keyBindAttack);
      boolean right = GameSettings.isKeyDown(mc.gameSettings.keyBindUseItem);
      boolean attackIntent = event.getExecutableLeftClicks(
         ((gale.engine.mixin.accessor.KeyBindingAccessor)mc.gameSettings.keyBindAttack).gale$getPressTime()) > 0;
      // Manual RMB retains ownership too: vanilla consumes attacks on every item-use tick, not only the handoff tick.
      if (mc.thePlayer.isUsingItem()) event.suppressAttackActions();
      if (this.isAdaptive()) this.applyAdaptiveInputs(event, left, right, attackIntent);
      else this.applyInputs(event, left, right);
   }

   private void applyInputs(EventClick event, boolean left, boolean right) {
      boolean inputOk = (!this.requireLeftMouse.getValue() || left) && this.requireRightMouse.getValue() == right;
      boolean hurtOk = (!this.requireDamage.getValue() || mc.thePlayer.hurtTime != 0)
         && mc.thePlayer.hurtTime <= sample(this.maximumHurtTime.getValue());
      boolean eligible = inputOk && hurtOk;
      this.target = this.findTarget();
      boolean inRange = this.target != null && this.distanceSq(this.target) < this.range.getValue() * this.range.getValue();
      this.forceFake = inputOk && this.fakeBlockAnimation.getValue()
         && (!this.animationOnlyInRange.getValue() || inRange);
      boolean wasUsing = mc.thePlayer.isUsingItem();
      boolean controlledBefore = this.ownsInput;
      int tick = mc.thePlayer.ticksExisted;
      if (tick != this.lastTick) {
         int oldLag = this.cycle.getLagTicks();
         this.cycle.step(eligible, inRange, this.target == null ? 0 : this.target.getEntityId(), mc.thePlayer.hurtTime,
            tick, mc.thePlayer.getLastAttackerTime(), sample(this.maximumHoldTicks.getValue()),
            sample(this.lagDurationTicks.getValue()), ThreadLocalRandom.current().nextDouble(100) < this.lagChance.getValue(),
            this.preventDelayingAttacks.getValue(), this.blockAgainImmediately.getValue());
         this.lastTick = tick;
         if (oldLag > 0 && this.cycle.getLagTicks() == 0 && this.packets != null) this.packets.release();
         if (oldLag == 0 && this.cycle.getLagTicks() > 0) this.beginLag();
      }
      boolean suppressManual = this.requireRightMouse.getValue() && inputOk;
      this.ownsInput = eligible || this.cycle.isBlocking();
      if (this.ownsInput || controlledBefore || suppressManual) {
         event.addRightClicks(-event.getRightClicks());
         boolean use = this.cycle.isBlocking() || !suppressManual && right;
         event.setRightMouseDown(use);
         event.setAllowRightClick(use && !wasUsing);
         if (use && !wasUsing) event.addRightClicks(1);
         // Vanilla consumes attack presses in its item-use branch, even on the release tick.
         // Gale's combined click hook must retain that boundary instead of bypassing it.
         if (wasUsing) {
            event.suppressAttackActions();
         }
      }
   }

   private boolean isAdaptive() { return this.mode.getSelectedValue().equals("Adaptive"); }

   private void synchronizeContext() {
      boolean changedWorld = this.trackedWorld != mc.theWorld || this.trackedPlayerId != mc.thePlayer.getEntityId()
         || mc.thePlayer.ticksExisted < this.lastTick;
      boolean changedMode = !this.trackedMode.equals(this.mode.getSelectedValue());
      if (!changedWorld && !changedMode) return;
      this.reset(!changedWorld && changedMode, !changedWorld);
      this.trackedWorld = mc.theWorld;
      this.trackedPlayerId = mc.thePlayer.getEntityId();
      this.lastTick = Integer.MIN_VALUE;
      this.trackedMode = this.mode.getSelectedValue();
      this.transitionPending = changedMode && !changedWorld;
   }

   private void sampleLatency() {
      net.minecraft.client.network.NetworkPlayerInfo info = mc.getNetHandler() == null ? null
         : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
      this.latency.sample(mc.thePlayer.ticksExisted, info == null ? -1 : info.getResponseTime());
   }

   private double lead() {
      return this.autoLatency.getValue() ? this.latency.predictionLeadTicks(this.predictionLeadTicks.getValue())
         : this.predictionLeadTicks.getValue();
   }

   private double padding() { return this.autoLatency.getValue() ? this.latency.paddingTicks() : 0.0; }

   private boolean threat(EntityPlayer attacker) {
      return this.valid(attacker) && GuardThreatGeometry.threatens(mc.thePlayer, attacker, this.range.getValue(), this.padding());
   }

   @Override public void onPacket(EventPacket event) {
      if (!this.isAdaptive() || event.isCancelled() || !this.unavailable().isEmpty()) return;
      this.synchronizeContext();
      boolean left = GameSettings.isKeyDown(mc.gameSettings.keyBindAttack);
      boolean right = GameSettings.isKeyDown(mc.gameSettings.keyBindUseItem);
      if ((this.requireLeftMouse.getValue() && !left) || this.requireRightMouse.getValue() != right) return;
      if (event.getPacket() instanceof S0BPacketAnimation) {
         S0BPacketAnimation packet = (S0BPacketAnimation)event.getPacket();
         if (packet.getAnimationType() != 0) return;
         Entity entity = mc.theWorld.getEntityByID(packet.getEntityID());
         if (entity instanceof EntityPlayer && this.threat((EntityPlayer)entity)) {
            this.adaptive.recordSwing(entity.getEntityId(), mc.thePlayer.ticksExisted);
         }
      } else if (event.getPacket() instanceof S19PacketEntityStatus) {
         S19PacketEntityStatus status = (S19PacketEntityStatus)event.getPacket();
         if (status.getOpCode() == 2 && status.getEntity(mc.theWorld) == mc.thePlayer) {
            this.adaptive.recordDamage(mc.thePlayer.ticksExisted);
         }
      }
   }

   private void applyAdaptiveInputs(EventClick event, boolean left, boolean right, boolean attack) {
      this.sampleLatency();
      boolean inputOk = (!this.requireLeftMouse.getValue() || left) && this.requireRightMouse.getValue() == right;
      boolean wasUsing = mc.thePlayer.isUsingItem();
      boolean controlledBefore = this.ownsInput;
      ArrayList<Integer> ids = new ArrayList<>();
      this.target = null;
      double nearest = Double.MAX_VALUE;
      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (!this.threat(player)) continue;
         ids.add(player.getEntityId());
         double distance = this.distanceSq(player);
         if (distance < nearest) { this.target = player; nearest = distance; }
      }
      int[] danger = new int[ids.size()];
      for (int i = 0; i < danger.length; i++) danger[i] = ids.get(i);
      this.adaptive.configureRestartPrediction(this.restartPrediction.getValue());
      this.adaptive.configureTiming(this.rhythmTiming.getValue() && (!this.autoLatency.getValue() || this.latency.hasSamples()), this.autoLatency.getValue() ? this.latency.getPingMs() / 50.0 : 0,
         this.autoLatency.getValue() ? this.latency.getVariationMs() / 50.0 : 0);
      this.adaptive.step(mc.thePlayer.ticksExisted, danger, inputOk, attack,
         (int)this.maximumHoldTicks.getValue(), (int)this.minimumReleaseTicks.getValue(), (int)this.preblockTicks.getValue(),
         this.lead(), this.padding(), this.predict.getValue());
      this.lastTick = mc.thePlayer.ticksExisted;
      this.ownsInput = inputOk && (this.adaptive.isBlocking() || wasUsing || danger.length > 0 || !this.adaptive.allowsAttack());
      boolean suppressManual = inputOk && this.requireRightMouse.getValue();
      if (this.ownsInput || controlledBefore || suppressManual) {
         event.addRightClicks(-event.getRightClicks());
         boolean use = inputOk && this.adaptive.isBlocking() || !suppressManual && right;
         event.setRightMouseDown(use);
         event.setAllowRightClick(use && !wasUsing);
         if (use && !wasUsing) event.addRightClicks(1);
         if (wasUsing || inputOk && !this.adaptive.allowsAttack()) event.suppressAttackActions();
      }
   }

   private boolean preparePackets() {
      if (mc.getNetHandler() == null || NetHook.OUT.isActive() || gale.b4port.util.PacketQueue.active) return false;
      Channel channel = mc.getNetHandler().getNetworkManager().channel();
      if (channel == null || !channel.isActive() || channel.pipeline().get(NetHook.NAME) == null) return false;
      if (this.packetChannel != channel) {
         if (this.packets != null) this.packets.detach(false);
         this.packets = new AutoBlockPacketBuffer(channel); this.packetChannel = channel;
      }
      this.packets.setFlushOnAttack(this.preventDelayingAttacks.getValue());
      return this.packets.isAttached();
   }

   private void beginLag() {
      // A first release cannot arm a handler that has not reached the pipeline yet.
      if (this.preparePackets()) this.packets.begin(this.cycle.getLagTicks());
   }

   private boolean valid(Entity entity) {
      return entity instanceof EntityPlayer && entity != mc.thePlayer && !entity.isDead
         && ((EntityPlayer)entity).isEntityAlive() && !((EntityPlayer)entity).isSpectator()
         && this.targetSelection.getTargetFilter().matches(entity);
   }

   private EntityPlayer findTarget() {
      if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
            && this.valid(mc.objectMouseOver.entityHit)) return (EntityPlayer)mc.objectMouseOver.entityHit;
      KillAura aura = ClientManagers.moduleManager.killAura;
      if (aura.isToggled() && this.valid(aura.target)) return (EntityPlayer)aura.target;
      EntityPlayer best = null;
      double bestDistance = 225.0;
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (!this.valid(player)) continue;
         double distance = this.distanceSq(player);
         if (distance > bestDistance) continue;
         double dx = player.posX - eye.xCoord, dz = player.posZ - eye.zCoord;
         double dy = player.posY + player.getEyeHeight() - eye.yCoord;
         double yaw = MathHelper.wrapAngleTo180_double(Math.toDegrees(Math.atan2(dz, dx)) - 90 - mc.thePlayer.rotationYaw);
         double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))) - mc.thePlayer.rotationPitch;
         if (yaw * yaw + pitch * pitch > 4900.0) continue;
         best = player; bestDistance = distance;
      }
      return best;
   }

   private double distanceSq(Entity entity) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      AxisAlignedBB box = entity.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      return eye.squareDistanceTo(new Vec3(MathHelper.clamp_double(eye.xCoord, box.minX, box.maxX),
         MathHelper.clamp_double(eye.yCoord, box.minY, box.maxY), MathHelper.clamp_double(eye.zCoord, box.minZ, box.maxZ)));
   }

   private static int sample(double ticks) {
      int base = (int)ticks;
      return base + (ThreadLocalRandom.current().nextDouble() < ticks - base ? 1 : 0);
   }

   @Override public void onUpdate2(EventUpdate event) {
      if (this.forceFake && mc.thePlayer != null && !mc.thePlayer.isUsingItem()) {
         VanillaExt.setItemInUseCount(mc.thePlayer, --this.fakeUseCount);
         this.fakeApplied = true;
      } else this.fakeUseCount = 72000;
   }

   @Override public String getDebugStatus() {
      if (!this.paused.isEmpty()) return "paused: " + this.paused;
      if (this.isAdaptive()) return this.adaptive.getDebugStatus()
         + String.format(java.util.Locale.ROOT, " | ping %.0fms lead %.1ft pad %.1ft", this.latency.getPingMs(), this.lead(), this.padding())
         + (this.target == null ? "" : " | " + this.target.getName());
      return (this.cycle.isBlocking() ? "blocking " + this.cycle.getHeldTicks() + "t" : "idle")
         + " | cooldown " + this.cycle.getCooldownTicks() + "t | lag " + this.cycle.getLagTicks()
         + "t queued " + (this.packets == null ? 0 : this.packets.size())
         + (this.target == null ? "" : " | " + this.target.getName());
   }
}
