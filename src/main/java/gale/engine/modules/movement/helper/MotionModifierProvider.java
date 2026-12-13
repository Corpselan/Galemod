package gale.engine.modules.movement.helper;

import gale.engine.modules.modes.motion.MotionModifierEngine;
import gale.engine.modules.misc.Dummy;

public interface MotionModifierProvider {
   Dummy getDummy();

   MotionModifierEngine getMotionModifierEngine();
}
