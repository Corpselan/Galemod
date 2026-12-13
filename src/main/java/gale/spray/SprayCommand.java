package gale.spray;

import gale.core.Scheduler;
import gale.util.ChatUtil;
import gale.util.KeyUtil;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /spray: the photos screen, importing, and taking sprays away. Runs here only; nothing goes to the server. */
public final class SprayCommand extends CommandBase {
    @Override
    public String getCommandName() { return "spray"; }

    @Override
    public String getCommandUsage(ICommandSender sender) { return "/spray help"; }

    @Override
    public int getRequiredPermissionLevel() { return 0; }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos pos) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, "gui", "import", "paste", "undo", "clear", "folder", "help") : null;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        SprayModule m = SprayModule.instance;
        if (m == null) return;
        switch (args.length == 0 ? "gui" : args[0].toLowerCase(Locale.ROOT)) {
            // later: the chat screen closes after the command
            case "gui": Scheduler.main(m::open); break;
            case "import": Scheduler.main(() -> SprayImages.choose(r -> imported(m, r))); break;
            case "paste": SprayImages.paste(r -> imported(m, r)); break;
            case "undo":
                if (m.undo()) ChatUtil.print("去掉了最后一个喷漆");
                else ChatUtil.info("还没有喷漆");
                break;
            case "clear":
                m.clear();
                ChatUtil.print("喷漆都清掉了");
                break;
            case "folder": SprayImages.openFolder(); break;
            default: help(m);
        }
    }

    private static void imported(SprayModule m, SprayImages.Result r) {
        if (r.name != null) m.image.set(r.name);
        if (r.ok) ChatUtil.print("&a" + r.message);
        else ChatUtil.error(r.message);
    }

    private static void help(SprayModule m) {
        ChatUtil.print("&b喷漆&7：对着方块按 &f" + KeyUtil.name(m.getKey()) + "&7 喷（只有自己看得到）");
        for (String[] l : Arrays.asList(new String[]{ "", "打开喷漆界面：上传、选照片、调大小" }, new String[]{ " import", "从电脑里选照片" },
            new String[]{ " paste", "粘贴复制好的图片" }, new String[]{ " undo", "去掉最后一个" }, new String[]{ " clear", "全部清掉" },
            new String[]{ " folder", "打开照片文件夹" })) ChatUtil.raw("  &f/spray" + l[0] + " &8- &7" + l[1]);
    }
}
