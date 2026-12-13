package gale.spray;

import gale.core.Notifications;
import gale.core.Scheduler;
import gale.event.Priority;
import gale.event.impl.KeyEvent;
import gale.event.impl.Render3DEvent;
import gale.event.impl.TickEvent;
import gale.module.Category;
import gale.module.Module;
import gale.module.setting.BoolSetting;
import gale.module.setting.NumberSetting;
import gale.module.setting.TextSetting;
import gale.render.GlState;
import gale.ui.SprayScreen;
import gale.util.KeyUtil;
import gale.util.Render3D;
import gale.util.RotationUtil;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Sprays your own photos on blocks. Its key sprays where you aim; the photos are picked and imported in
 * {@link SprayScreen} (/spray). Only drawn on this computer: no block changes and nothing is sent to the server.
 */
public final class SprayModule extends Module {
    public static SprayModule instance;

    public final TextSetting image = text("Image", "").describe("现在喷哪张照片（文件名，在喷漆界面里点一下就选好）");
    public final NumberSetting size = number("Size", 2, 0.5, 8, 0.5).suffix(" 格").describe("照片最长的一边有几格");
    public final NumberSetting distance = number("Distance", 6, 3, 32, 1).suffix(" 格").describe("最远能喷到多远的方块");
    public final BoolSetting grid = bool("Snap to grid", false).describe("对齐方块：照片的位置和方向跟方块对齐");
    public final NumberSetting steps = number("Step height", 2, 0, 4, 1).suffix(" 格").describe("地面或墙高低不平时，高处和低处差多少格以内还能接着喷上；0 是只喷在同一个平面");
    public final NumberSetting opacity = number("Opacity", 100, 10, 100, 5).suffix("%");
    public final BoolSetting fullBright = bool("Full bright", false).describe("不受光照影响，黑的地方也看得清");
    public final NumberSetting max = number("Max sprays", 16, 1, 64, 1).describe("最多同时有几个，再喷就去掉最早的");
    public final NumberSetting duration = number("Duration", 0, 0, 600, 10).suffix("s").describe("多久后消失，0 是一直留到离开这个世界");
    public final BoolSetting sound = bool("Sound", true).describe("喷的时候有喷漆声（只有自己听得到）");
    public final TextSetting menuKey = text("Menu key", "NONE").describe("打开喷漆界面的按键（键名，如 N、F8、MOUSE4；NONE 不绑）");
    public final BoolSetting openMenu = bool("Open menu", false).describe("打开喷漆界面：上传和选择照片（点一下就打开）");

    private final List<Spray> sprays = new ArrayList<>();
    private WeakReference<WorldClient> world = new WeakReference<>(null);
    private int tick;
    private boolean wanted;

    public SprayModule() {
        super("Spray", Category.RENDER, "喷漆：把自己的照片喷到方块上。按键喷，/spray 上传和选照片（只有自己看得到）");
        instance = this;
        setKey(Keyboard.KEY_B);
        openMenu.onChange(on -> {
            if (!on) return;
            openMenu.set(false);
            Scheduler.main(this::open);
        });
        on(TickEvent.Post.class, e -> update());
        on(Render3DEvent.class, e -> render(e.partialTicks));
        // also while the module is off, so the menu can be opened to switch it on
        gale.Gale.BUS.listen(KeyEvent.class, Priority.NORMAL, e -> {
            if (!e.pressed || mc.thePlayer == null) return;
            int code = KeyUtil.code(menuKey.get());
            if (code != 0 && code == e.key) open();
        }, "Spray");
        SprayImages.refresh(null);
    }

    public void open() { mc.displayGuiScreen(new SprayScreen(this)); }

    /** The key sprays (switching the module on when it is off); the settings screen switches it off. */
    @Override
    protected void onKeyPressed() {
        if (mc.thePlayer == null) return;
        if (!isEnabled()) setEnabled(true);
        wanted = true;
    }

    @Override
    protected void onDisable() { wanted = false; }

    @Override
    public String getInfo() { return sprays.isEmpty() ? null : "喷了 " + sprays.size() + " 个"; }

    public List<Spray> sprays() { return Collections.unmodifiableList(sprays); }

    // ------------------------------------------------------------------ spraying

    /** The photo to spray: the chosen one, else the first that can be; null when there is none. */
    public SprayImages.Photo chosen() {
        SprayImages.Photo p = SprayImages.get(image.get());
        if (p != null && p.error == null) return p;
        for (SprayImages.Photo o : SprayImages.all()) if (o.error == null) return o;
        return null;
    }

    /**
     * Sprays the chosen photo where you aim; false when there is nothing to spray or to spray on. Only while the world
     * is drawn: between frames the player may hold a silent rotation (KillAura, Clutch...) instead of the camera's.
     */
    private boolean spray(float partialTicks) {
        SprayImages.Photo photo = chosen();
        if (photo == null) {
            if (SprayImages.loaded()) {
                Notifications.info("还没有照片，先上传一张");
                open();
            }
            return false;
        }
        Entity you = mc.getRenderViewEntity();
        if (you == null || mc.theWorld == null) return false;
        // not Entity.getLook: for players that is the head, which follows the camera a tick later
        Vec3 eyes = you.getPositionEyes(partialTicks), look = RotationUtil.look(you.rotationYaw, you.rotationPitch);
        double d = distance.get();
        MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eyes, eyes.addVector(look.xCoord * d, look.yCoord * d, look.zCoord * d), false, true, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            Notifications.info("准星对着 " + distance.getInt() + " 格以内的方块再喷");
            return false;
        }
        checkWorld();
        Spray s = new Spray(photo, hit.getBlockPos(), hit.sideHit, hit.hitVec, you.rotationYaw, size.get(), grid.get(), steps.get());
        if (!s.update(mc.theWorld)) return false;
        sprays.add(s);
        trim();
        if (sound.get()) mc.getSoundHandler().playSound(new PositionedSoundRecord(new ResourceLocation("random.fizz"), 0.25f, 1.8f,
            (float) hit.hitVec.xCoord, (float) hit.hitVec.yCoord, (float) hit.hitVec.zCoord));
        return true;
    }

    public void clear() { sprays.clear(); }

    /** Takes the newest spray away; false when there is none. */
    public boolean undo() {
        if (sprays.isEmpty()) return false;
        sprays.remove(sprays.size() - 1);
        return true;
    }

    private void trim() {
        while (sprays.size() > max.getInt()) sprays.remove(0);
    }

    /** Sprays belong to the world they were made in: another world or dimension starts empty. */
    private void checkWorld() {
        if (world.get() == mc.theWorld) return;
        sprays.clear();
        world = new WeakReference<>(mc.theWorld);
    }

    private void update() {
        checkWorld();
        if (sprays.isEmpty()) return;
        trim();
        tick++;
        long life = (long) (duration.get() * 1000), now = System.currentTimeMillis();
        for (int i = sprays.size() - 1; i >= 0; i--) {
            Spray s = sprays.get(i);
            // the blocks behind it and the light are looked at twice a second, not all sprays in the same tick
            if (s.photo.gone() || life > 0 && now - s.born >= life || (tick + i) % 10 == 0 && !s.update(mc.theWorld)) sprays.remove(i);
        }
    }

    // ------------------------------------------------------------------ drawing

    private void render(float partialTicks) {
        if (wanted) {
            wanted = false;
            spray(partialTicks);
        }
        if (sprays.isEmpty() || world.get() != mc.theWorld) return;
        Vec3 camera = Render3D.camera();
        double far = mc.gameSettings.renderDistanceChunks * 16 + 16;
        long life = (long) (duration.get() * 1000), now = System.currentTimeMillis();
        GlState before = GlState.save();
        mc.entityRenderer.enableLightmap();
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableFog();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004f);
        GlStateManager.color(1f, 1f, 1f, 1f);
        // in front of the blocks at any distance, as the game does for the cracks of a block being broken
        GlStateManager.doPolygonOffset(-3f, -3f);
        GlStateManager.enablePolygonOffset();
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        for (Spray s : sprays) {
            if (s.center.squareDistanceTo(camera) > far * far || !s.photo.bind()) continue;
            float alpha = opacity.getFloat() / 100f * Math.min(1f, (now - s.born) / 150f);
            if (life > 0) alpha *= Math.max(0f, Math.min(1f, (s.born + life - now) / 1000f));
            w.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
            s.draw(w, camera, alpha, fullBright.get());
            t.draw();
        }
        GlStateManager.doPolygonOffset(0f, 0f);
        GlStateManager.disablePolygonOffset();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        mc.entityRenderer.disableLightmap();
        before.restore();
    }
}
