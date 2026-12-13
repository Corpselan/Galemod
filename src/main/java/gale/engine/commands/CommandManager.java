package gale.engine.commands;

import gale.engine.commands.impl.AlertCommand;

/** Augustus's commands, cut down to the one the ported code reads (.alert names, used by the target filters). */
public class CommandManager {
   public final AlertCommand alertCommand = new AlertCommand();
}
