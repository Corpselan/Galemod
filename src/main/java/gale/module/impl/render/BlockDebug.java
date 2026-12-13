package gale.module.impl.render;

import gale.engine.ClientManagers;
import gale.engine.utils.combat.BlockHitCounter;
import gale.event.impl.Render2DEvent;
import gale.event.impl.WorldEvent;
import gale.module.Category;
import gale.module.Module;
import gale.module.setting.BoolSetting;
import gale.module.setting.NumberSetting;

/**
 * Read-only status for both blocking modules and separate local / outbound-state observations.
 */
public final class BlockDebug extends Module {
    private final BoolSetting counter = bool("Counter", true).describe("关联挥剑、攻击几何和实际掉血；来源或时序不明的样本单列，百分比显示估计范围");
    private final BoolSetting status = bool("Status", true).describe("显示 AutoBlock 或 LagBlock 的阶段、延迟与队列状态");
    private final BoolSetting resetOnWorld = bool("ResetOnWorld", true).describe("换世界时把计数清零");
    private final NumberSetting offset = number("OffsetY", 14, -120, 120, 1).describe("距离屏幕中心往下多少像素");

    public BlockDebug() {
        super("BlockDebug", Category.RENDER, "格挡调试：显示 AutoBlock / LagBlock 状态和格挡观测计数");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new FallObservation());
        on(Render2DEvent.class, this::render);
        on(WorldEvent.Load.class, e -> { if (resetOnWorld.get()) BlockHitCounter.reset(); });
    }

    public static final class FallObservation {
        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void onFall(net.minecraftforge.event.entity.living.LivingFallEvent e) {
            if (e.entity == net.minecraft.client.Minecraft.getMinecraft().thePlayer && e.distance > 2.5f)
                BlockHitCounter.onFall();
        }
    }

    @Override protected void onEnable() { BlockHitCounter.reset(); }

    private void render(Render2DEvent e) {
        if (mc.thePlayer == null || mc.fontRendererObj == null) return;
        int y = e.height() / 2 + (int) offset.get();
        if (counter.get()) {
            for (String line : BlockHitCounter.getSummaryLines()) {
                for (String wrapped : mc.fontRendererObj.listFormattedStringToWidth(line, Math.max(80, e.width() - 16))) {
                    draw(e, wrapped, y); y += 11;
                }
            }
        }
        if (status.get()) {
            for (String line : mc.fontRendererObj.listFormattedStringToWidth(getStatusLine(), Math.max(80, e.width() - 16))) {
                draw(e, line, y);
                y += 11;
            }
        }
    }

    /** Getter only: rendering must never advance a cycle or flush a packet queue. */
    public static String getStatusLine() {
        try {
            if (ClientManagers.moduleManager == null) return "§7AutoBlock / LagBlock 未加载";
            gale.engine.modules.combat.SmartBlock lag = ClientManagers.moduleManager.lagBlock;
            gale.engine.modules.combat.AutoBlock ab = ClientManagers.moduleManager.autoBlock;
            if (lag != null && lag.isToggled()) return "§7LagBlock §f" + lag.getDebugStatus();
            if (ab != null && ab.isToggled()) return "§7AutoBlock §f" + ab.getDebugStatus();
            return "§7AutoBlock / LagBlock 关闭";
        } catch (Throwable t) {
            return "§c格挡状态读取失败";
        }
    }

    private void draw(Render2DEvent e, String text, int y) {
        int x = e.width() / 2 - mc.fontRendererObj.getStringWidth(text) / 2;
        mc.fontRendererObj.drawStringWithShadow(text, x, y, 0xFFFFFF);
    }
}
