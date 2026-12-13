package gale.devtest;

import gale.engine.events.ClickButtonType;
import gale.engine.events.EventClick;
import gale.engine.utils.math.StatisticalSampleBuffer;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

/**
 * No-window tests of EventClick's public attack-execution plan and the 19-tick budget container.
 * Does not instantiate Minecraft or exercise EngineHooks.processClicks, native key presses, packets,
 * force-break dispatch or a server. Those integration boundaries are deliberately not claimed here.
 */
public final class AutoBlockInputRegressionTest {
   private static int passed;

   public static void main(String[] args) throws Exception {
      ClassLoader application = AutoBlockInputRegressionTest.class.getClassLoader();
      if (!(application instanceof URLClassLoader)) throw new IllegalStateException("Run with the project's Java 8 launcher");
      URL[] urls = ((URLClassLoader)application).getURLs();
      ClassLoader oldContext = Thread.currentThread().getContextClassLoader();
      LaunchClassLoader oldLaunchLoader = Launch.classLoader;
      Map<String, Object> oldBlackboard = Launch.blackboard;
      try (NoDisplayLoader loader = new NoDisplayLoader(urls)) {
         loader.addClassLoaderExclusion("net.minecraft.launchwrapper.");
         boolean displayRejected = false;
         try { loader.loadClass("org.lwjgl.opengl.Display"); }
         catch (ClassNotFoundException expected) { displayRejected = true; }
         if (!displayRejected) throw new AssertionError("Display loading must be rejected before running checks");
         Launch.classLoader = loader;
         Launch.blackboard = new HashMap<String, Object>();
         Launch.blackboard.put("fml.deobfuscatedEnvironment", true);
         Thread.currentThread().setContextClassLoader(loader);
         try {
            Class.forName(AutoBlockInputRegressionTest.class.getName(), true, loader)
               .getMethod("runChecks").invoke(null);
         } catch (InvocationTargetException invocation) {
            Throwable cause = invocation.getCause();
            if (cause instanceof Exception) throw (Exception)cause;
            if (cause instanceof Error) throw (Error)cause;
            throw new IllegalStateException(cause);
         }
         if (loader.rejectedDisplayLoads != 1) {
            throw new AssertionError("Checks attempted to load a display backend; rejected requests=" + loader.rejectedDisplayLoads);
         }
         System.out.println("Display guard: active; no display/backend load was attempted by the input checks");
      } finally {
         Thread.currentThread().setContextClassLoader(oldContext);
         Launch.classLoader = oldLaunchLoader;
         Launch.blackboard = oldBlackboard;
      }
   }

   /** Invoked only through the classloader above; no --launched bypass or Minecraft bootstrap. */
   public static void runChecks() {
      if (!AutoBlockInputRegressionTest.class.getClassLoader().getClass().getName().endsWith("$NoDisplayLoader")) {
         throw new IllegalStateException("Input checks require the display-denying classloader");
      }
      passed = 0;
      AtomicInteger leftCalls = new AtomicInteger(), rightCalls = new AtomicInteger();
      Runnable left = leftCalls::incrementAndGet, right = rightCalls::incrementAndGet;
      EventClick event = event(left, right);
      event.addLeftClicks(2);
      require(!event.areAttackActionsSuppressed(), "a fresh event allows attacks");
      require(event.getExecutableLeftClicks(3) == 5, "module and physical attack presses merge normally");
      event.setIgnoreVanillaClicks(true);
      require(event.getExecutableLeftClicks(3) == 2, "ignoring vanilla clicks retains module clicks");
      event.setIgnoreVanillaClicks(false);
      require(event.getExecutableLeftClicks(3) == 5, "physical presses remain available when not ignored");

      event.setRightMouseDown(true);
      event.addRightClicks(2);
      event.setAllowRightClick(true);
      event.setAllowMultiRightClick(true);
      event.suppressAttackActions();
      require(event.areAttackActionsSuppressed(), "item-use suppression is explicit");
      require(event.getLeftClicks() == 0 && !event.isLeftMouseDown(), "suppression clears the current module clicks and held-left request");
      require(event.getExecutableLeftClicks(3) == 0, "raw physical presses cannot bypass suppression");
      require(event.getLeftClickAction() == left, "suppression does not disguise the request with an empty callback");
      require(event.getRightClickAction() == right && event.getRightClicks() == 2, "right-click callback and scheduled count survive suppression");
      require(event.isRightMouseDown() && event.isAllowRightClick() && event.isAllowMultiRightClick(),
         "right-click hold and permission semantics survive suppression");
      require(!event.isIgnoreVanillaClicks() && !event.isBlockAllClicks(),
         "attack suppression does not use the global flags that also affect use or pick requests");
      require(leftCalls.get() == 0 && rightCalls.get() == 0, "planning and suppression do not execute any callback");

      event.addLeftClicks(7);
      event.setLeftMouseDown(true);
      event.setLeftClickAction(leftCalls::incrementAndGet);
      event.setIgnoreVanillaClicks(false);
      event.setBlockAllClicks(false);
      event.setCancelled(false);
      require(event.areAttackActionsSuppressed() && event.getExecutableLeftClicks(9) == 0,
         "later producers and setters cannot re-arm the event's attack plan");
      event.setIgnoreVanillaClicks(true);
      require(event.getExecutableLeftClicks(9) == 0, "suppression also wins when raw presses are ignored");
      event.suppressAttackActions();
      require(event.areAttackActionsSuppressed() && event.getLeftClicks() == 0 && !event.isLeftMouseDown(),
         "reapplying the one-way suppression is idempotent");

      EventClick nextTick = event(left, right);
      nextTick.addLeftClicks(2);
      require(!nextTick.areAttackActionsSuppressed() && nextTick.getExecutableLeftClicks(1) == 3,
         "a new event restores only the next tick's new requests");
      require(nextTick.isLeftMouseDown(), "suppression does not leak into the next held-left input");
      require(nextTick.getRightClickAction() == right && nextTick.isAllowRightClick(),
         "a fresh event retains ordinary use-click defaults");

      EventClick rightDenied = event(left, right);
      rightDenied.setRightMouseDown(false);
      rightDenied.addRightClicks(1);
      rightDenied.setAllowRightClick(false);
      rightDenied.suppressAttackActions();
      require(!rightDenied.isRightMouseDown() && !rightDenied.isAllowRightClick() && rightDenied.getRightClicks() == 1,
         "attack suppression neither grants nor revokes an existing use-click decision");

      StatisticalSampleBuffer budget = new StatisticalSampleBuffer(19);
      budget.add(5.0);
      for (int tick = 1; tick <= 18; tick++) {
         EventClick blocked = event(left, right);
         blocked.addLeftClicks(4);
         blocked.suppressAttackActions();
         // The handler must append this zero each tick, not omit the tick from its rolling history.
         budget.add((double)blocked.getExecutableLeftClicks(3));
      }
      require(budget.size() == 19 && budget.sum() == 5.0,
         "suppressed ticks count as elapsed zero samples while the old click remains in range");
      budget.add((double)event.getExecutableLeftClicks(100));
      require(budget.size() == 19 && budget.sum() == 0.0,
         "the nineteenth suppressed tick expires the old CPS contribution");
      budget.add((double)nextTick.getExecutableLeftClicks(1));
      require(budget.size() == 19 && budget.sum() == 3.0,
         "after release the budget includes only genuinely executable new requests, without catch-up debt");
      require(leftCalls.get() == 0 && rightCalls.get() == 0, "budget accounting itself cannot emit clicks");
      System.out.println("AutoBlock input plan regression: " + passed + " passed, 0 failed");
      System.out.println("Scope: EventClick planning and rolling budget only; not a Minecraft/EngineHooks integration test");
   }

   private static EventClick event(Runnable left, Runnable right) {
      return new EventClick(ClickButtonType.LEFT, false, true, left, right);
   }

   private static void require(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
      passed++;
   }

   private static final class NoDisplayLoader extends LaunchClassLoader {
      int rejectedDisplayLoads;
      NoDisplayLoader(URL[] urls) { super(urls); }

      private void rejectDisplay(String name) throws ClassNotFoundException {
         if (name.equals("org.lwjgl.opengl.Display") || name.startsWith("org.lwjgl.opengl.Display$")
               || name.equals("org.lwjgl.opengl.DisplayImplementation") || name.equals("org.lwjgl.opengl.WindowsDisplay")
               || name.equals("org.lwjgl.opengl.LinuxDisplay") || name.equals("org.lwjgl.opengl.MacOSXDisplay")) {
            this.rejectedDisplayLoads++;
            throw new ClassNotFoundException("Display/backend loading forbidden in no-window input test: " + name);
         }
      }

      @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
         this.rejectDisplay(name);
         return super.loadClass(name, resolve);
      }

      @Override public Class<?> findClass(String name) throws ClassNotFoundException {
         this.rejectDisplay(name);
         return super.findClass(name);
      }
   }
}
