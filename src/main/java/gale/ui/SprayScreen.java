package gale.ui;

import gale.Gale;
import gale.module.impl.client.ClickGuiModule;
import gale.module.setting.BoolSetting;
import gale.module.setting.NumberSetting;
import gale.module.setting.Setting;
import gale.spray.SprayImages;
import gale.spray.SprayModule;
import gale.util.ColorUtil;
import gale.util.KeyUtil;
import gale.util.MathUtil;
import gale.util.RenderUtil;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The photos to spray, built like the settings screen ({@link ClickGui}): an oak frame with glass panes ({@link Skin}).
 * On the left what can be done (import, paste, the folder, undo, clear), on the right the photos: click one to use it,
 * right click twice to delete it. Below them the settings used most. It draws at the settings screen's scale.
 */
public final class SprayScreen extends GuiScreen {
    private static final int MAX_W = 512, MAX_H = 320, MIN_W = 384, MIN_H = 240, SIDE = 112, TAB = 22, TAB_GAP = 4, CELL = 20;
    private static final int PHOTO = 84, GAP = 6, NAME = 13, BAD = 0xFFFF9999;

    private final SprayModule module;
    private final ItemStack importIcon = new ItemStack(Items.painting), pasteIcon = new ItemStack(Items.paper), folderIcon = new ItemStack(Blocks.chest),
        undoIcon = new ItemStack(Items.arrow), clearIcon = new ItemStack(Items.water_bucket);
    private final List<Hit> hits = new ArrayList<>();
    private final Map<Object, Float> anims = new HashMap<>();

    private int scale = 1, ticks;
    private float mouseX, mouseY, dt;
    private long lastFrame, openedAt;
    private float scroll, scrollTarget, contentHeight, listX, listW, listTop, listHeight, scrollGrab;
    private boolean scrollDrag, binding;
    private Hit sliding;
    private String message = "", deleting, tooltip, tipKey;
    private boolean messageOk;
    private long messageAt, deletingAt, tipSince;

    /** Something clickable as it was drawn last frame. */
    private static final class Hit {
        final String id;
        final float x, y, w, h;
        final Runnable left, right;
        /** for a slider: what it sets, and where its track is */
        NumberSetting slider;
        float trackX, trackW;

        Hit(String id, float x, float y, float w, float h, Runnable left, Runnable right) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.left = left;
            this.right = right;
        }

        boolean contains(float mx, float my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    public SprayScreen(SprayModule module) { this.module = module; }

    @Override
    public void initGui() {
        if (openedAt == 0) openedAt = System.nanoTime();
        SprayImages.refresh(null);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void updateScreen() {
        // photos put into the folder by hand show up while the screen is open
        if (++ticks % 40 == 0) SprayImages.refresh(null);
    }

    private void say(String text, boolean ok) {
        message = text;
        messageOk = ok;
        messageAt = System.currentTimeMillis();
    }

    private void imported(SprayImages.Result r) {
        if (r.name != null) module.image.set(r.name);
        say(r.message, r.ok);
    }

    /** The settings screen's scale: its Scale setting, or by the window height; smaller when the panel would not fit. */
    private int pickScale(ClickGuiModule m) {
        String mode = m == null ? "Auto" : m.scale.get();
        int s = Math.max(1, mode.equals("Auto") ? Math.round(mc.displayHeight / 540f) : Integer.parseInt(mode));
        while (s > 1 && (mc.displayWidth / s < MIN_W + 16 || mc.displayHeight / s < MIN_H + 16)) s--;
        return s;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int unusedX, int unusedY, float partialTicks) {
        long now = System.nanoTime();
        dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        ClickGuiModule settings = Gale.modules().get(ClickGuiModule.class);
        scale = pickScale(settings);
        Skin.tiledGlass = settings != null && settings.glass.is("Tiled");
        mouseX = Mouse.getX() / (float) scale;
        mouseY = (mc.displayHeight - Mouse.getY() - 1) / (float) scale;
        drag();
        hits.clear();
        String tipBefore = tipKey;
        tipKey = tooltip = null;

        float open = ease(Math.min(1, (now - openedAt) / 180e6f));
        int sw = mc.displayWidth / scale, sh = mc.displayHeight / scale;
        float game = new ScaledResolution(mc).getScaleFactor();
        GlStateManager.pushMatrix();
        GlStateManager.scale(scale / game, scale / game, 1);
        GlStateManager.disableDepth();
        RenderUtil.rect(0, 0, sw, sh, ColorUtil.withAlpha(0, (int) (0x78 * open)));
        int w = Math.max(16, Math.min(MAX_W, sw - 32) / 16 * 16), h = Math.max(16, Math.min(MAX_H, sh - 32) / 16 * 16);
        int x = (sw - w) / 2, y = (sh - h) / 2 + Math.round(12 * (1 - open));
        panel(x, y, w, h);

        float bx = sw - 64, by = sh - 25;
        Skin.box(bx, by, 60, 20, false, over(bx, by, 60, 20));
        Skin.text("设置", bx + (60 - Skin.width("设置")) / 2f, by + 6, Skin.TEXT);
        hits.add(new Hit("settings", bx, by, 60, 20, ClickGuiModule::open, null));

        // a tooltip once the mouse has stayed on the same thing for a moment
        if (tipKey != null) {
            if (!tipKey.equals(tipBefore)) tipSince = System.currentTimeMillis();
            else if (System.currentTimeMillis() - tipSince >= 400) tooltip(sw, sh);
        }
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    private void panel(int x, int y, int w, int h) {
        // only the wooden frame is opaque, as in the settings screen
        RenderUtil.rect(x + 3, y + h + 1, x + w + 3, y + h + 3, 0x50000000);
        RenderUtil.rect(x + w + 1, y + 3, x + w + 3, y + h + 1, 0x50000000);
        RenderUtil.outline(x - 1, y - 1, x + w + 1, y + h + 1, 1, 0xFF33240F);
        Skin.planks(x, y, w, 8, x, y);
        Skin.planks(x, y + h - 8, w, 8, x, y);
        Skin.planks(x, y + 8, 8, h - 16, x, y);
        Skin.planks(x + w - 8, y + 8, 8, h - 16, x, y);
        Skin.planks(x + 8 + SIDE, y + 8, 8, h - 16, x, y);
        sidebar(x + 8, y + 8, h - 16);
        int cx = x + 8 + SIDE + 8;
        content(cx, y + 8, x + w - 8 - cx, h - 16);
    }

    private void sidebar(int x, int y, int height) {
        boolean any = !module.sprays().isEmpty();
        tab(0, x, y, height, "import", "上传照片", "", importIcon, true, () -> SprayImages.choose(this::imported));
        tab(1, x, y, height, "paste", "粘贴照片", "Ctrl+V", pasteIcon, true, () -> SprayImages.paste(this::imported));
        tab(2, x, y, height, "folder", "打开文件夹", "", folderIcon, true, SprayImages::openFolder);
        tab(3, x, y, height, "undo", "撤销一个", "", undoIcon, any, module::undo);
        tab(4, x, y, height, "clear", "清除喷漆", any ? String.valueOf(module.sprays().size()) : "", clearIcon, any, module::clear);
        // the name, on the wood
        int by = y + height - 26;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 2, by, 0);
        GlStateManager.scale(2, 2, 1);
        Skin.shadowText(Gale.NAME, 0, 0, 0xFFFFFFFF);
        GlStateManager.popMatrix();
        Skin.shadowText("v" + Gale.VERSION + "  喷漆", x + 3, by + 19, 0xFFE9DFC9);
    }

    private void tab(int i, int x, int y, int height, String id, String label, String note, ItemStack icon, boolean usable, Runnable action) {
        int ty = y + i * (TAB + TAB_GAP), bottom = ty + TAB;
        Skin.planks(x, bottom, SIDE, i == 4 ? y + height - bottom : TAB_GAP, x - 8, y - 8);
        boolean hover = usable && over(x, ty, SIDE, TAB);
        Skin.shade(x, ty, SIDE, TAB);
        Skin.glass(x, ty, SIDE, TAB, hover ? Skin.GLASS_HOVER : Skin.GLASS_FILL);
        if (hover) RenderUtil.rect(x + 1, ty + 5, x + 3, ty + TAB - 5, Skin.ACCENT);
        GlStateManager.enableDepth();
        RenderUtil.item(icon, x + 5, ty + 3);
        GlStateManager.disableDepth();
        Skin.text(label, x + 26, ty + 7, !usable ? Skin.TEXT_3 : hover ? Skin.TEXT : Skin.TEXT_2);
        Skin.text(note, x + SIDE - 7 - Skin.width(note), ty + 7, Skin.TEXT_3);
        if (usable) hits.add(new Hit(id, x, ty, SIDE, TAB, action, null));
    }

    private void content(int x, int y, int w, int h) {
        Skin.shade(x, y, w, h);
        Skin.glass(x, y, w, h, Skin.GLASS_FILL);
        // the heading: how many photos, or what just happened, and the key that sprays
        String title = "§l喷漆";
        Skin.text(title, x + 10, y + 10, Skin.TEXT);
        String key = binding ? "按一个键" : module.getKey() == 0 ? "无" : KeyUtil.name(module.getKey());
        int kw = Math.max(24, Skin.width(key) + 10);
        float kx = x + w - 10 - kw, ky = y + 8, tx = x + 10 + Skin.width(title) + 8;
        boolean keyHover = over(kx, ky, kw, 12);
        Skin.box(kx, ky, kw, 12, binding, keyHover);
        Skin.text(key, kx + (kw - Skin.width(key)) / 2f, ky + 2, binding ? Skin.ACCENT_DARK : Skin.TEXT_2);
        hits.add(new Hit("key", kx, ky, kw, 12, () -> binding = true, () -> module.setKey(0)));
        if (keyHover && !binding) tip("key", "对着方块按这个键喷\n左键换键（键盘或鼠标侧键），右键清除");
        String label = "喷漆键";
        kx -= Skin.width(label) + 5;
        Skin.text(label, kx, y + 10, Skin.TEXT_3);
        List<SprayImages.Photo> all = SprayImages.all();
        boolean news = !message.isEmpty() && System.currentTimeMillis() - messageAt < 6000;
        String sub = news ? message : all.size() + " 张照片 ∙ 喷了 " + module.sprays().size() + " 个";
        String shown = Skin.fit(sub, kx - 8 - tx);
        Skin.text(shown, tx, y + 10, !news ? Skin.TEXT_3 : messageOk ? Skin.ACCENT_DARK : BAD);
        if (!shown.equals(sub) && over(tx, y + 6, kx - 8 - tx, 16)) tip("message", sub);
        RenderUtil.rect(x + 6, y + 27, x + w - 6, y + 28, Skin.LINE);

        int foot = y + h - 3 * CELL - 6;
        listX = x + 6;
        listW = w - 12 - 5;
        listTop = y + 32;
        listHeight = foot - 4 - listTop;
        photos(all);

        RenderUtil.rect(x + 6, foot, x + w - 6, foot + 1, Skin.LINE);
        float col = (w - 12 - 10) / 2f, right = x + 6 + col + 10;
        slider(module.size, x + 6, foot + 3, col);
        slider(module.distance, right, foot + 3, col);
        slider(module.steps, x + 6, foot + 3 + CELL, col);
        slider(module.opacity, right, foot + 3 + CELL, col);
        toggle(module.grid, x + 6, foot + 3 + 2 * CELL, col);
        toggle(module.fullBright, right, foot + 3 + 2 * CELL, col);
    }

    private void photos(List<SprayImages.Photo> all) {
        if (all.isEmpty()) {
            contentHeight = 0;
            String a = SprayImages.loaded() ? "还没有照片" : "正在读照片...", b = "点左边的「上传照片」，或者复制一张图后按 Ctrl+V";
            Skin.text(a, listX + (listW - Skin.width(a)) / 2, listTop + listHeight / 2 - 12, Skin.TEXT);
            if (SprayImages.loaded()) Skin.text(b, listX + (listW - Skin.width(b)) / 2, listTop + listHeight / 2 + 2, Skin.TEXT_3);
            return;
        }
        int columns = Math.max(1, Math.round((listW + GAP) / (PHOTO + GAP)));
        float side = (float) Math.floor((listW - (columns - 1) * GAP) / columns), step = side + NAME + GAP;
        contentHeight = (all.size() + columns - 1) / columns * step - GAP;
        scrollTarget = MathUtil.clamp(scrollTarget, 0, Math.max(0, contentHeight - listHeight));
        scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
        if (Math.abs(scrollTarget - scroll) < 0.3f) scroll = scrollTarget;
        float offset = Math.round(scroll * scale) / (float) scale;
        SprayImages.Photo chosen = module.chosen();

        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.round(listX * scale), Math.round(mc.displayHeight - (listTop + listHeight) * scale), Math.round(listW * scale), Math.round(listHeight * scale));
        for (int i = 0; i < all.size(); i++) {
            float y = listTop + i / columns * step - offset;
            if (y + step > listTop && y < listTop + listHeight) photo(all.get(i), listX + i % columns * (side + GAP), y, side, all.get(i) == chosen);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        if (contentHeight > listHeight) {
            float bx = listX + listW + 2, thumb = thumb(), ty = listTop + (listHeight - thumb) * (scroll / (contentHeight - listHeight));
            RenderUtil.rect(bx, listTop, bx + 2, listTop + listHeight, Skin.LINE);
            RenderUtil.rect(bx, ty, bx + 2, ty + thumb, scrollDrag || over(bx - 1, listTop, 4, listHeight) ? Skin.ACCENT : Skin.CONTROL_HOVER);
            hits.add(new Hit("scroll", bx - 1, listTop, 4, listHeight, () -> {
                scrollGrab = mouseY >= ty && mouseY < ty + thumb ? mouseY - ty : thumb / 2;
                scrollDrag = true;
            }, null));
        }
    }

    private void photo(SprayImages.Photo p, float x, float y, float side, boolean chosen) {
        float from = Math.max(y, listTop), to = Math.min(y + side + NAME, listTop + listHeight);
        boolean hover = to > from && over(x, from, side, to - from), sure = p.name.equals(deleting) && System.currentTimeMillis() - deletingAt < 3000;
        Skin.glass(x, y, side, side, chosen ? Skin.GLASS_SELECTED : hover ? Skin.GLASS_HOVER : Skin.GLASS_INSET);
        if (p.error == null) picture(p, x + 4, y + 4, side - 8);
        else middle("读不了", x, y + side / 2 - 4, side, BAD);
        if (sure) {
            RenderUtil.rect(x + 1, y + 1, x + side - 1, y + side - 1, 0xC00C2029);
            middle("再按一次右键", x, y + side / 2 - 10, side, Skin.TEXT);
            middle("删除", x, y + side / 2 + 2, side, BAD);
        }
        if (chosen) RenderUtil.outline(x, y, x + side, y + side, 1, Skin.ACCENT_DARK);
        middle(Skin.fit(p.name, side), x, y + side + 3, side, chosen ? Skin.TEXT : Skin.TEXT_2);
        if (to <= from) return;
        hits.add(new Hit("photo:" + p.name, x, from, side, to - from, () -> choose(p), () -> delete(p)));
        if (hover && !sure) tip("photo:" + p.name, p.name + "\n" + (p.error != null ? p.error : "左键选中") + "\n右键两次删除");
    }

    private static void middle(String s, float x, float y, float w, int color) { Skin.text(s, x + (w - Skin.width(s)) / 2, y, color); }

    private static void picture(SprayImages.Photo p, float x, float y, float side) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f);
        if (!p.bind()) return;
        float w = p.aspect() >= 1 ? side : side * p.aspect(), h = p.aspect() >= 1 ? side / p.aspect() : side;
        x += (side - w) / 2f;
        y += (side - h) / 2f;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0).tex(0, 1).endVertex();
        wr.pos(x + w, y + h, 0).tex(1, 1).endVertex();
        wr.pos(x + w, y, 0).tex(1, 0).endVertex();
        wr.pos(x, y, 0).tex(0, 0).endVertex();
        t.draw();
        GlStateManager.disableBlend();
    }

    private void slider(NumberSetting s, float x, float y, float w) {
        if (over(x, y, w, CELL)) RenderUtil.rect(x, y, x + w, y + CELL, 0x18FFFFFF);
        boolean active = sliding != null && sliding.slider == s;
        String v = s.display();
        Skin.text(Skin.fit(Lang.t(s.getName()), w - 16 - Skin.width(v)), x + 5, y + 3, Skin.TEXT);
        Skin.text(v, x + w - 5 - Skin.width(v), y + 3, active ? Skin.ACCENT_DARK : Skin.TEXT_2);
        Skin.slider(x + 6, y + 14, w - 12, 0, (float) s.fraction(), false, active);
        Hit h = new Hit(s.getName(), x, y, w, CELL, null, s::reset);
        h.slider = s;
        h.trackX = x + 6;
        h.trackW = w - 12;
        hits.add(h);
        tip(s, x, y, w);
    }

    private void toggle(BoolSetting s, float x, float y, float w) {
        if (over(x, y, w, CELL)) RenderUtil.rect(x, y, x + w, y + CELL, 0x18FFFFFF);
        Skin.text(Skin.fit(Lang.t(s.getName()), w - 30), x + 5, y + 6, Skin.TEXT);
        Float was = anims.get(s);
        float target = s.get() ? 1 : 0, on = was == null ? target : was + (target - was) * (float) (1.0 - Math.exp(-dt * 18));
        if (Math.abs(target - on) < 0.004f) on = target;
        anims.put(s, on);
        Skin.toggle(x + w - 25, y + 5, on);
        hits.add(new Hit(s.getName(), x, y, w, CELL, s::toggle, s::reset));
        tip(s, x, y, w);
    }

    private void tip(Setting<?> s, float x, float y, float w) {
        if (sliding == null && over(x, y, w, CELL) && s.getDescription() != null && !s.getDescription().isEmpty()) tip("set:" + s.getName(), s.getDescription());
    }

    private void tip(String key, String text) {
        tipKey = key;
        tooltip = text;
    }

    private void tooltip(int sw, int sh) {
        List<String> lines = new ArrayList<>();
        for (String part : tooltip.split("\n")) lines.addAll(mc.fontRendererObj.listFormattedStringToWidth(part, 220));
        int w = 0;
        for (String l : lines) w = Math.max(w, Skin.width(l));
        float bw = w + 12, bh = lines.size() * 10 + 8, x = Math.round(Math.min(mouseX + 10, sw - bw - 4)), y = mouseY + 14;
        if (y + bh > sh - 4) y = mouseY - bh - 6;
        y = Math.round(y);
        Skin.shade(x, y, bw, bh);
        Skin.glass(x, y, bw, bh, 0xE00C2029);
        for (int i = 0; i < lines.size(); i++) Skin.text(lines.get(i), x + 6, y + 5 + i * 10, Skin.TEXT);
    }

    private boolean over(float x, float y, float w, float h) { return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h; }

    private static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }

    private float thumb() { return Math.max(16, listHeight * listHeight / contentHeight); }

    // ------------------------------------------------------------------ input

    private void choose(SprayImages.Photo p) {
        deleting = null;
        if (p.error != null) say(p.error, false);
        else module.image.set(p.name);
    }

    private void delete(SprayImages.Photo p) {
        long now = System.currentTimeMillis();
        if (p.name.equals(deleting) && now - deletingAt < 3000) {
            deleting = null;
            SprayImages.delete(p);
        } else {
            deleting = p.name;
            deletingAt = now;
        }
    }

    @Override
    public void handleMouseInput() {
        float mx = Mouse.getEventX() / (float) scale, my = (mc.displayHeight - Mouse.getEventY() - 1) / (float) scale;
        int button = Mouse.getEventButton();
        if (button >= 0) {
            if (Mouse.getEventButtonState()) press(mx, my, button);
            else if (button == 0) {
                sliding = null;
                scrollDrag = false;
            }
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mx >= listX && mx < listX + listW + 5 && my >= listTop && my < listTop + listHeight) scrollTarget -= wheel / 120f * 40;
    }

    private void press(float mx, float my, int button) {
        if (binding) {
            // a left click cancels, as in the settings screen
            if (button != 0) module.setKey(button - 100);
            binding = false;
            return;
        }
        mouseX = mx;
        mouseY = my;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.contains(mx, my)) continue;
            press(h, button);
            return;
        }
    }

    private void press(Hit h, int button) {
        if (button == 0 && h.slider != null) {
            sliding = h;
            slide();
        } else if (button == 0) h.left.run();
        else if (button == 1 && h.right != null) h.right.run();
    }

    private void slide() { sliding.slider.setFraction((mouseX - sliding.trackX) / sliding.trackW); }

    /** Follows the mouse while a slider or the scroll bar is held. */
    private void drag() {
        boolean down = Mouse.isButtonDown(0);
        if (sliding != null) {
            if (down) slide();
            else sliding = null;
        }
        if (!scrollDrag) return;
        if (!down) scrollDrag = false;
        else if (contentHeight > listHeight)
            scrollTarget = scroll = MathUtil.clamp((mouseY - scrollGrab - listTop) / (listHeight - thumb()), 0f, 1f) * (contentHeight - listHeight);
    }

    /** Clicks the middle of what has this id, as drawn last frame (for the tests); false when it is not there. */
    public boolean click(String id, int button) {
        for (Hit h : hits) {
            if (!h.id.equals(id)) continue;
            press(h.x + h.w / 2, h.y + h.h / 2, button);
            return true;
        }
        return false;
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (binding) {
            module.setKey(key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_DELETE || key == Keyboard.KEY_BACK ? 0 : key);
            binding = false;
        } else if (isKeyComboCtrlV(key)) SprayImages.paste(this::imported);
        else if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(null);
    }
}
