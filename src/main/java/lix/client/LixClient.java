package lix.client;

import java.io.IOException;
import java.util.ArrayDeque;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

@Mod(modid = "lixclient", name = "Lix Client", version = "1.0", clientSideOnly = true)
public class LixClient {
    private static final String[] NAMES = {"Toggle Sprint", "No Hurt Cam", "Block Overlay",
            "TNT Timer", "FPS", "CPS", "Ping", "Meu Nome (F5)"};
    private static final int SPRINT = 0, HURT = 1, OVERLAY = 2, TNT = 3, FPS = 4, CPS = 5, PING = 6, NAME = 7;
    private static final String[] TIMES = {"Normal", "Dia", "Por do sol", "Noite", "Amanhecer"};
    private static final long[] TICKS = {0, 6000, 12500, 18000, 23000};
    private static final String[] SCALES = {"Auto", "Pequeno", "Normal", "Grande"};

    private final Minecraft mc = Minecraft.getMinecraft();
    private final boolean[] on = new boolean[NAMES.length];
    private int time = 0;
    private Configuration config;
    private final KeyBinding menuKey = new KeyBinding("Abrir menu", Keyboard.KEY_RSHIFT, "Lix Client");
    private final ArrayDeque<Long> left = new ArrayDeque<Long>();
    private final ArrayDeque<Long> right = new ArrayDeque<Long>();
    private boolean sprinting = false;
    private int savedHurt = -1;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        config = new Configuration(e.getSuggestedConfigurationFile());
        config.load();
        for (int i = 0; i < NAMES.length; i++) on[i] = config.get("mods", NAMES[i], true).getBoolean();
        time = config.get("mods", "time", 0).getInt();
        if (time < 0 || time >= TIMES.length) time = 0;
        config.save();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        ClientRegistry.registerKeyBinding(menuKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void save() {
        for (int i = 0; i < NAMES.length; i++) config.get("mods", NAMES[i], true).set(on[i]);
        config.get("mods", "time", 0).set(time);
        config.save();
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent e) {
        if (menuKey.isPressed()) mc.displayGuiScreen(new Menu());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START || mc.thePlayer == null) return;
        int code = mc.gameSettings.keyBindSprint.getKeyCode();
        if (on[SPRINT]) {
            KeyBinding.setKeyBindState(code, true);
            sprinting = true;
        } else if (sprinting) {
            KeyBinding.setKeyBindState(code, false);
            sprinting = false;
        }
    }

    // No Hurt Cam e Time Changer (somente visual)
    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (e.phase == TickEvent.Phase.START) {
            if (on[HURT]) {
                savedHurt = mc.thePlayer.hurtTime;
                mc.thePlayer.hurtTime = 0;
            }
            if (time > 0) mc.theWorld.setWorldTime(TICKS[time]);
        } else if (savedHurt >= 0) {
            mc.thePlayer.hurtTime = savedHurt;
            savedHurt = -1;
        }
    }

    @SubscribeEvent
    public void onClick(MouseEvent e) {
        if (!e.buttonstate) return;
        if (e.button == 0) left.add(System.currentTimeMillis());
        if (e.button == 1) right.add(System.currentTimeMillis());
    }

    private int count(ArrayDeque<Long> clicks) {
        long limit = System.currentTimeMillis() - 1000;
        while (!clicks.isEmpty() && clicks.peek() < limit) clicks.poll();
        return clicks.size();
    }

    @SubscribeEvent
    public void onHud(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.TEXT || mc.gameSettings.showDebugInfo) return;
        int y = 4;
        if (on[FPS]) y = line("FPS: " + Minecraft.getDebugFPS(), y);
        if (on[CPS]) y = line("CPS: " + count(left) + " | " + count(right), y);
        if (on[PING] && mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            if (info != null) line("Ping: " + info.getResponseTime() + " ms", y);
        }
    }

    private int line(String text, int y) {
        mc.fontRendererObj.drawStringWithShadow(text, 4, y, 0xFFFFFF);
        return y + 11;
    }

    @SubscribeEvent
    public void onBlock(DrawBlockHighlightEvent e) {
        if (!on[OVERLAY] || e.target == null
                || e.target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;
        BlockPos pos = e.target.getBlockPos();
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        if (block.getMaterial() == Material.air) return;
        e.setCanceled(true);

        Entity p = e.player;
        float pt = e.partialTicks;
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);
        AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, pos)
                .expand(0.002, 0.002, 0.002)
                .offset(-lerp(p.lastTickPosX, p.posX, pt), -lerp(p.lastTickPosY, p.posY, pt),
                        -lerp(p.lastTickPosZ, p.posZ, pt));

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.color(0.2F, 0.6F, 1.0F, 0.3F);
        fill(box);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GL11.glLineWidth(2F);
        RenderGlobal.drawSelectionBoundingBox(box);
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    private void fill(AxisAlignedBB b) {
        double[] x = {b.minX, b.maxX}, y = {b.minY, b.maxY}, z = {b.minZ, b.maxZ};
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        for (int[] f : faces)
            for (int i : f) w.pos(x[i & 1], y[(i >> 1) & 1], z[(i >> 2) & 1]).endVertex();
        t.draw();
    }

    @SubscribeEvent
    public void onWorld(RenderWorldLastEvent e) {
        float pt = e.partialTicks;
        if (on[TNT]) {
            for (Entity en : mc.theWorld.loadedEntityList) {
                if (!(en instanceof EntityTNTPrimed)) continue;
                int fuse = ((EntityTNTPrimed) en).fuse;
                if (fuse <= 0) continue;
                label(String.format("%.1fs", Math.max(0, fuse - pt) / 20F), en, 1.5, pt);
            }
        }
        if (on[NAME] && mc.gameSettings.thirdPersonView != 0 && !mc.gameSettings.hideGUI
                && !mc.thePlayer.isSneaking() && !mc.thePlayer.isInvisible()) {
            label(mc.thePlayer.getDisplayName().getFormattedText(), mc.thePlayer,
                    mc.thePlayer.height + 0.5, pt);
        }
    }

    private void label(String text, Entity en, double height, float pt) {
        Entity view = mc.getRenderViewEntity();
        RenderManager rm = mc.getRenderManager();
        FontRenderer font = mc.fontRendererObj;
        GlStateManager.pushMatrix();
        GlStateManager.translate(
                lerp(en.lastTickPosX, en.posX, pt) - lerp(view.lastTickPosX, view.posX, pt),
                lerp(en.lastTickPosY, en.posY, pt) - lerp(view.lastTickPosY, view.posY, pt) + height,
                lerp(en.lastTickPosZ, en.posZ, pt) - lerp(view.lastTickPosZ, view.posZ, pt));
        GlStateManager.rotate(-rm.playerViewY, 0F, 1F, 0F);
        GlStateManager.rotate(mc.gameSettings.thirdPersonView == 2 ? -rm.playerViewX : rm.playerViewX, 1F, 0F, 0F);
        GlStateManager.scale(-0.027F, -0.027F, 0.027F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        font.drawStringWithShadow(text, -font.getStringWidth(text) / 2F, 0, 0xFFFFFF);
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.popMatrix();
    }

    private static double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }

    private class Menu extends GuiScreen {
        @Override
        public void initGui() {
            buttonList.clear();
            for (int i = 0; i < NAMES.length + 2; i++) {
                int x = width / 2 - 152 + (i % 2) * 154;
                int y = height / 2 - 58 + (i / 2) * 24;
                buttonList.add(new GuiButton(i, x, y, 150, 20, text(i)));
            }
        }

        private String text(int i) {
            if (i < NAMES.length) return NAMES[i] + ": " + (on[i] ? "\u00a7aON" : "\u00a7cOFF");
            if (i == NAMES.length) return "Time: " + TIMES[time];
            return "GUI Scale: " + SCALES[mc.gameSettings.guiScale & 3];
        }

        @Override
        protected void actionPerformed(GuiButton b) throws IOException {
            if (b.id < NAMES.length) {
                on[b.id] = !on[b.id];
            } else if (b.id == NAMES.length) {
                time = (time + 1) % TIMES.length;
            } else {
                mc.gameSettings.guiScale = (mc.gameSettings.guiScale + 1) & 3;
                mc.gameSettings.saveOptions();
                ScaledResolution res = new ScaledResolution(mc);
                setWorldAndResolution(mc, res.getScaledWidth(), res.getScaledHeight());
                return;
            }
            save();
            b.displayString = text(b.id);
        }

        @Override
        protected void keyTyped(char c, int key) throws IOException {
            if (key == menuKey.getKeyCode()) mc.displayGuiScreen(null);
            else super.keyTyped(c, key);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            drawDefaultBackground();
            drawCenteredString(fontRendererObj, "\u00a7b\u00a7lLIX CLIENT", width / 2, height / 2 - 76, 0xFFFFFF);
            super.drawScreen(mx, my, pt);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
