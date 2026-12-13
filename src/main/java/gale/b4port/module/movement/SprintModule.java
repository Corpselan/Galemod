package gale.b4port.module.movement;

import gale.b4port.client.Chat;
import gale.b4port.client.Overlay;
import gale.b4port.module.Category;
import gale.b4port.module.Module;
import gale.b4port.module.ModuleManager;
import gale.b4port.module.player.ScaffoldModule;
import gale.b4port.module.player.TowerModule;
import gale.b4port.module.setting.ButtonSetting;
import gale.b4port.util.PlayerUtils;
import gale.b4port.util.RenderUtils;
import gale.event.impl.MotionEvent;
import gale.module.setting.BoolSetting;
import gale.module.setting.NumberSetting;
import gale.module.setting.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * OpenB4's Sprint: holds the sprint key (so you sprint whenever you can), stops for Scaffold when its mode can't sprint,
 * for a sprint reset (Gale's SprintReset, as B4's WTap) and, with "Disable backwards", when moving backwards relative to
 * the rotation sent. "Display text" draws its text (B4's ".sprint [text]" is the Text setting here) where "Edit text
 * position" puts it.
 */
public class SprintModule extends Module {
    public static SprintModule instance;
    public static ButtonSetting disableBackwards, displayText, rainbow;
    private static TextSetting textSetting;
    private static NumberSetting textX, textY;
    private static boolean stopBackwards;
    public static boolean sprinting;

    public SprintModule(int key) {
        super("Sprint", Category.movement, key);
        instance = this;
        // B4's button and its ".sprint [text]" command, as Gale settings
        BoolSetting edit = bool("Edit text position", false).describe("拖动 Sprint 文字的位置");
        edit.onChange(v -> {
            if (!v) return;
            edit.parse("false");
            gale.core.Scheduler.main(() -> mc().displayGuiScreen(new TextEditor()));
        });
        textSetting = text("Text", "[Sprint (Toggled)]").describe("Display text 显示的文字，& 加颜色代码（B4 的 .sprint [text]）");
        textX = number("Text X", 5, -10000, 10000, 1);
        textY = number("Text Y", 5, -10000, 10000, 1);
        textX.visibleWhen(() -> false);
        textY.visibleWhen(() -> false);
    }

    @Override
    public void link() {
        disableBackwards = (ButtonSetting) ModuleManager.setting(this, "Disable backwards");
        displayText = (ButtonSetting) ModuleManager.setting(this, "Display text");
        rainbow = (ButtonSetting) ModuleManager.setting(this, "Rainbow");
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    public static String text() {
        return Chat.color(textSetting == null ? "[Sprint (Toggled)]" : textSetting.get());
    }

    private static void setSprintKey(boolean down) {
        KeyBinding.setKeyBindState(mc().gameSettings.keyBindSprint.getKeyCode(), down);
    }

    private static void stop() {
        setSprintKey(false);
        PlayerUtils.resetSprintToggleTimer();
        mc().thePlayer.setSprinting(false);
    }

    /** Gale's SprintReset (B4's WTap) is holding the sprint off this tick. */
    private static boolean sprintReset() {
        gale.engine.modules.combat.SprintReset reset = gale.engine.Engine.getInstance().getModuleManager().sprintReset;
        return reset != null && reset.isToggled() && reset.holdsSprint();
    }

    @Override
    public void onPreUpdate() {
        boolean sprint = true;
        if (stopBackwards) {
            stopBackwards = false;
            sprint = false;
        } else if (sprintReset()) {
            sprint = false;
        } else if (ScaffoldModule.active && !TowerModule.vanillaTowering() && !ScaffoldModule.fastScaffold.canSprint()) {
            sprint = false;
        }
        // (B4's NoSlow and InvMove are not in Gale: as in B4 with them off)
        if (sprint) {
            setSprintKey(true);
        } else {
            stop();
        }
        sprinting = sprint;
    }

    @Override
    public void onPreMotion(MotionEvent e) {
        if (disableBackwards.isToggled() && (mc().thePlayer.rotationYaw != e.yaw || mc().thePlayer.movementInput.moveForward > 0.0f)
                && !ScaffoldModule.active && PlayerUtils.direction(e).backward) {
            stopBackwards = true;
        }
    }

    @Override
    public void b4Disable() {
        stopBackwards = false;
        if (!GameSettings.isKeyDown(mc().gameSettings.keyBindSprint)) {
            setSprintKey(false);
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !displayText.isToggled() || !Overlay.canRender()) {
            return;
        }
        mc().fontRendererObj.drawStringWithShadow(text(), (float) textX.get(), (float) textY.get(), rainbow.isToggled() ? RenderUtils.rainbow(2L, 0L) : -1);
    }

    /** B4's SprintTextEditor: drag the text, "Reset position" puts it back at 5, 5. */
    private static final class TextEditor extends GuiScreen {
        private int x, y, x2, y2;
        private boolean dragging;
        private int dragStartX, dragStartY, dragFromX, dragFromY;
        private GuiButton resetButton;

        @Override
        public void initGui() {
            this.resetButton = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position");
            this.buttonList.add(this.resetButton);
        }

        @Override
        public void drawScreen(int mx, int my, float p) {
            this.drawDefaultBackground();
            this.x = (int) textX.get();
            this.y = (int) textY.get();
            this.x2 = this.x + this.fontRendererObj.getStringWidth(text());
            this.y2 = this.y + this.fontRendererObj.FONT_HEIGHT;
            this.fontRendererObj.drawStringWithShadow(text(), (float) this.x, (float) this.y, -1);
            ScaledResolution sr = new ScaledResolution(this.mc);
            this.drawCenteredString(this.fontRendererObj, "Edit the HUD position by dragging.", sr.getScaledWidth() / 2, sr.getScaledHeight() / 2 - 20, 0xFFFFFF);
            super.drawScreen(mx, my, p);
        }

        @Override
        protected void actionPerformed(GuiButton b) {
            if (b == this.resetButton) {
                textX.set(5);
                textY.set(5);
            }
        }

        @Override
        protected void mouseReleased(int mx, int my, int button) {
            super.mouseReleased(mx, my, button);
            if (button == 0) this.dragging = false;
        }

        @Override
        protected void mouseClickMove(int mx, int my, int button, long time) {
            super.mouseClickMove(mx, my, button, time);
            if (button != 0) return;
            if (this.dragging) {
                textX.set(this.dragFromX + (mx - this.dragStartX));
                textY.set(this.dragFromY + (my - this.dragStartY));
            } else if (mx > this.x && mx < this.x2 && my > this.y && my < this.y2) {
                this.dragging = true;
                this.dragStartX = mx;
                this.dragStartY = my;
                this.dragFromX = this.x;
                this.dragFromY = this.y;
            }
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
