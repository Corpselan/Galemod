package gale.b4port.module.player;

import gale.b4port.client.Overlay;
import gale.b4port.module.setting.ButtonSetting;
import gale.b4port.module.setting.SliderSetting;
import gale.b4port.util.ItemUtils;
import gale.b4port.util.PlayerUtils;
import gale.b4port.util.SwapSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * B4's AutoSwap, as Scaffold's "Auto swap" uses it. B4's AutoSwap module only holds these settings; in Gale they are
 * shown (and saved) with the Scaffold module's Sprint mode, with B4's defaults.
 */
public final class AutoSwapModule {
    public static SliderSetting switchAt = new SliderSetting("Switch at",
        new gale.module.setting.NumberSetting("Switch at", 1, 0, 5, 1).suffix(" blocks"), "", " blocks", oneBlock());
    public static ButtonSetting onlySameType = new ButtonSetting("Only same type", new gale.module.setting.BoolSetting("Only same type", false));
    /** B4 has it; like B4's, nothing reads it (AutoTool's own "Spoof item" is the one that spoofs) */
    public static ButtonSetting spoofItem = new ButtonSetting("Spoof item", new gale.module.setting.BoolSetting("Spoof item", false));
    public static ButtonSetting swapToGreater = new ButtonSetting("Swap to greater stack", new gale.module.setting.BoolSetting("Swap to greater stack", false));

    private static java.util.HashMap<Double, String> oneBlock() {
        java.util.HashMap<Double, String> m = new java.util.HashMap<>();
        m.put(1.0, "§b1 block");
        return m;
    }

    /** The settings as Gale shows them (in the Scaffold module, while Sprint is chosen). */
    public static java.util.List<gale.module.setting.Setting<?>> galeSettings() {
        return java.util.Arrays.asList(switchAt.gale(), onlySameType.gale(), spoofItem.gale(), swapToGreater.gale());
    }
    public static boolean swapped;

    private AutoSwapModule() {
    }

    public static void swap(SwapSlot origin) {
        Minecraft mc = Minecraft.getMinecraft();
        swapped = false;
        if (Overlay.screenOpen()) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        boolean isBlock = ItemUtils.isScaffoldBlock(held);
        if (!swapToGreater.isToggled() && isBlock && (double) held.stackSize > switchAt.getInput()) {
            return;
        }
        PlayerUtils.clearEmptyStacks();
        int best = -1;
        int slot = -1;
        for (int i = InventoryPlayer.getHotbarSize() - 1; i >= 0; --i) {
            if (i == mc.thePlayer.inventory.currentItem) continue;
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (s == null || !(s.getItem() instanceof ItemBlock)) continue;
            if (best >= s.stackSize) continue;
            if (isBlock) {
                if (held.stackSize >= s.stackSize) continue;
                if (onlySameType.isToggled() && held.getItem() != s.getItem()) continue;
            }
            if (!ItemUtils.isScaffoldBlock(s)) continue;
            best = s.stackSize;
            slot = i;
        }
        if (slot != -1 && mc.thePlayer.inventory.currentItem != slot) {
            PlayerUtils.setSlot(slot, false);
            swapped = true;
        }
    }

    public static void restore(SwapSlot origin, boolean swapBack) {
        swapped = false;
        if (origin.slot == -1) {
            return;
        }
        int n = origin.slot;
        origin.slot = -1;
        if (!swapBack || Overlay.screenOpen()) {
            return;
        }
        Minecraft.getMinecraft().thePlayer.inventory.currentItem = n;
    }

    public static int countBlocks() {
        int n = 0;
        for (int i = 0; i < InventoryPlayer.getHotbarSize(); ++i) {
            ItemStack s = Minecraft.getMinecraft().thePlayer.inventory.getStackInSlot(i);
            if (!ItemUtils.isScaffoldBlock(s)) continue;
            n += s.stackSize;
        }
        return n;
    }

    public static void remember(SwapSlot origin) {
        origin.slot = Minecraft.getMinecraft().thePlayer.inventory.currentItem;
    }
}
