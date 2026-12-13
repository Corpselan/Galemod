package gale.engine.modules;

import gale.engine.Engine;
import gale.engine.modules.combat.AntiBot;
import gale.engine.modules.combat.AutoGapple;
import gale.engine.modules.combat.Criticals;
import gale.engine.modules.combat.GommeMode;
import gale.engine.modules.combat.KillAura;
import gale.engine.modules.combat.MoveHelper;
import gale.engine.modules.combat.SmartBlock;
import gale.engine.modules.combat.TargetArea;
import gale.engine.modules.combat.Teams;
import gale.engine.modules.combat.Test;
import gale.engine.modules.latency.Blink;
import gale.engine.modules.latency.TimerRange;
import gale.engine.modules.latency.TimerRangeV2;
import gale.engine.modules.legit.AimAssist;
import gale.engine.modules.legit.AimBot;
import gale.engine.modules.legit.AutoClicker;
import gale.engine.modules.legit.AutoRod;
import gale.engine.modules.legit.HitBox;
import gale.engine.modules.legit.SmartClicking;
import gale.engine.modules.misc.ServerOptions;
import gale.engine.modules.misc.Debug;
import gale.engine.modules.misc.ExploitFixer;
import gale.engine.modules.misc.Fixes;
import gale.engine.modules.misc.MidClick;
import gale.engine.modules.misc.RotationHandler;
import gale.engine.modules.movement.Fly;
import gale.engine.modules.movement.Speed;
import gale.engine.modules.movement.TargetStrafe;
import gale.engine.modules.movement.Timer;
import gale.engine.modules.player.AutoEnderPearl;
import gale.engine.modules.player.GuiMove;
import gale.engine.modules.render.Blur;
import gale.engine.modules.render.Child;
import gale.engine.modules.render.ClickGui;
import gale.engine.modules.render.CustomClientColor;
import gale.engine.modules.render.Line;
import gale.engine.modules.render.NameTags;
import gale.engine.modules.render.Scoreboard;
import gale.engine.modules.render.Shadow;
import gale.engine.modules.render.Tracers;
import gale.engine.modules.world.Scaffold;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Augustus's module manager for the port: the ported modules (KillAura, SmartBlock, with RotationHandler and Fixes), plus stand-ins for the Augustus modules they read but
 * that are not ported (off, or backed by Gale's equivalent: Teams, AntiBot, MidClick friends). The stand-ins are built
 * first, so the ported modules' constructors can already look at them.
 */
public class ModuleManager {
   // stand-ins
   public final AimAssist aimAssist;
   public final AimBot aimBot;
   public final AntiBot antiBot;
   public final ServerOptions serverOptions;
   public final AutoRod autoRod;
   public final Blink blink;
   public final Blur blur;
   public final Child child;
   public final ClickGui clickGui;
   public final Criticals criticals;
   public final Debug debug;
   public final ExploitFixer exploitFixer;
   public final Fly fly;
   public final GommeMode gommeMode;
   public final GuiMove guiMove;
   public final HitBox hitBox;
   public final Line line;
   public final MidClick midClick;
   public final MoveHelper moveHelper;
   public final Shadow shadow;
   public final SmartClicking smartClicking;
   public final TargetArea targetArea;
   public final TargetStrafe targetStrafe;
   public final Teams teams;
   public final Timer timer;
   public final TimerRange timerRange;
   public final TimerRangeV2 timerRangeV2;
   public final Tracers tracers;
   public final Test test;
   public final Speed speed;
   public final AutoEnderPearl autoEnderPearl;
   public final NameTags nameTags;
   public final Scoreboard scoreboard;
   public final CustomClientColor customClientColor;
   public final AutoClicker autoClicker;
   public final Scaffold scaffold;
   public final AutoGapple autoGapple;
   // ported
   public final RotationHandler rotationHandler;
   public final Fixes fixes;
   public final KillAura killAura;
   public final SmartBlock smartBlock; // Internal compatibility name; the module is registered once as LagBlock.
   public final SmartBlock lagBlock;
   public final gale.engine.modules.combat.AutoBlock autoBlock;
   public final gale.engine.modules.render.TargetHud targetHud;
   public final gale.engine.modules.misc.FlagDetector flagDetector;
   public final gale.engine.modules.world.Clutch clutch;
   public final gale.engine.modules.player.AutoTool autoTool;
   public final gale.engine.modules.combat.Velocity velocity;
   public final gale.engine.modules.movement.LongJump longJump;
   public final gale.engine.modules.world.Fucker fucker;
   public final gale.engine.modules.player.AirStuck airStuck;
   public final gale.engine.modules.combat.BowAimbot bowAimbot;
   public final gale.engine.modules.legit.AutoRodNew autoRodNew;
   public final gale.engine.modules.combat.SprintReset sprintReset;
   public final gale.engine.modules.combat.WTap wTap;
   private final List<Module> ported = new ArrayList<>();

   public ModuleManager() {
      Engine.getInstance().setModuleManager(this);
      this.aimAssist = new AimAssist();
      this.aimBot = new AimBot();
      this.antiBot = new AntiBot();
      this.serverOptions = new ServerOptions();
      this.autoRod = new AutoRod();
      this.blink = new Blink();
      this.blur = new Blur();
      this.child = new Child();
      this.clickGui = new ClickGui();
      this.criticals = new Criticals();
      this.debug = new Debug();
      this.exploitFixer = new ExploitFixer();
      this.fly = new Fly();
      this.gommeMode = new GommeMode();
      this.guiMove = new GuiMove();
      this.hitBox = new HitBox();
      this.line = new Line();
      this.midClick = new MidClick();
      this.moveHelper = new MoveHelper();
      this.shadow = new Shadow();
      this.smartClicking = new SmartClicking();
      this.targetArea = new TargetArea();
      this.targetStrafe = new TargetStrafe();
      this.teams = new Teams();
      this.timer = new Timer();
      this.timerRange = new TimerRange();
      this.timerRangeV2 = new TimerRangeV2();
      this.tracers = new Tracers();
      this.test = new Test();
      this.speed = new Speed();
      this.autoEnderPearl = new AutoEnderPearl();
      this.nameTags = new NameTags();
      this.scoreboard = new Scoreboard();
      this.customClientColor = new CustomClientColor();
      this.longJump = new gale.engine.modules.movement.LongJump();
      this.fucker = new gale.engine.modules.world.Fucker();
      this.rotationHandler = this.add(new RotationHandler());
      this.fixes = this.add(new Fixes());
      this.killAura = this.add(new KillAura());
      this.smartBlock = this.add(new SmartBlock());
      this.lagBlock = this.smartBlock;
      this.autoBlock = this.add(new gale.engine.modules.combat.AutoBlock());
      this.targetHud = this.add(new gale.engine.modules.render.TargetHud());
      this.flagDetector = this.add(new gale.engine.modules.misc.FlagDetector());
      // Scaffold is in Gale as "Telly" (its telly bridging; see EngineGaleModule)
      this.scaffold = this.add(new Scaffold());
      this.clutch = this.add(new gale.engine.modules.world.Clutch());
      this.autoTool = this.add(new gale.engine.modules.player.AutoTool());
      this.velocity = this.add(new gale.engine.modules.combat.Velocity());
      this.airStuck = this.add(new gale.engine.modules.player.AirStuck());
      this.autoGapple = this.add(new AutoGapple());
      this.bowAimbot = this.add(new gale.engine.modules.combat.BowAimbot());
      this.autoRodNew = this.add(new gale.engine.modules.legit.AutoRodNew());
      this.sprintReset = this.add(new gale.engine.modules.combat.SprintReset());
      this.wTap = this.add(new gale.engine.modules.combat.WTap());
      this.autoClicker = this.add(new AutoClicker());
   }

   private <M extends Module> M add(M module) {
      this.ported.add(module);
      return module;
   }

   /** The ported modules, in registration order. */
   public List<Module> getPortedModules() {
      return Collections.unmodifiableList(this.ported);
   }

   public void sortModules() {
   }
}
