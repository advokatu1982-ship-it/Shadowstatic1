package com.shadowstatic.mod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

public class ClientVoidEffects {
    private static final ResourceLocation VOID_EFFECTS_ID = new ResourceLocation(ShadowStaticMod.MODID, "tv_void");
    private static final ResourceLocation GROUND_FOG_TEX = new ResourceLocation(ShadowStaticMod.MODID, "textures/misc/ground_fog_layer.png");
    private static final ResourceLocation STATIC_OVERLAY_TEX = new ResourceLocation(ShadowStaticMod.MODID, "textures/misc/static_overlay.png");

    public static void onRegisterDimEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(VOID_EFFECTS_ID, new DimensionSpecialEffects(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, false, false) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 color, float sunHeight) {
                return new Vec3(0.02, 0.01, 0.03);
            }

            @Override
            public boolean isFoggyAt(int x, int y) {
                return true;
            }
        });
    }

    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("static_interference", (gui, guiGraphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            boolean inVoid = mc.player.level().dimension().equals(ShadowStaticMod.TV_VOID_DIM);
            boolean teleporting = mc.player.hasEffect(MobEffects.DARKNESS);
            if (!inVoid && !teleporting) return;

            float alpha = teleporting ? 0.38f : 0.09f;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
            int offset = (int) ((mc.player.tickCount * 7) % 128);
            guiGraphics.blit(STATIC_OVERLAY_TEX, 0, 0, offset, offset, width, height, 256, 256);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.disableBlend();
        });
    }

    @SubscribeEvent
    public void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension().equals(ShadowStaticMod.TV_VOID_DIM)) {
            event.setNearPlaneDistance(1.5f);
            event.setFarPlaneDistance(14.0f);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension().equals(ShadowStaticMod.TV_VOID_DIM)) {
            event.setRed(0.025f);
            event.setGreen(0.015f);
            event.setBlue(0.035f);
        }
    }

    @SubscribeEvent
    public void onRenderWorldStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !level.dimension().equals(ShadowStaticMod.TV_VOID_DIM)) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GROUND_FOG_TEX);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();

        float time = (level.getGameTime() + event.getPartialTick()) * 0.002f;
        double baseX = Math.floor(mc.player.getX() / 16.0) * 16.0;
        double baseZ = Math.floor(mc.player.getZ() / 16.0) * 16.0;

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = poseStack.last().pose();

        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int layer = 0; layer < 4; layer++) {
            float y = 6.08f + layer * 0.24f;
            float alpha = 0.22f - layer * 0.04f;
            float driftX = time * (layer % 2 == 0 ? 1.0f : -0.8f);
            float driftZ = time * (layer % 2 == 0 ? 0.6f : 1.1f);

            float minX = (float) (baseX - 24.0);
            float maxX = (float) (baseX + 40.0);
            float minZ = (float) (baseZ - 24.0);
            float maxZ = (float) (baseZ + 40.0);

            buffer.vertex(mat, minX, y, minZ).uv(0 + driftX, 0 + driftZ).color(0.45f, 0.40f, 0.52f, alpha).endVertex();
            buffer.vertex(mat, minX, y, maxZ).uv(0 + driftX, 4 + driftZ).color(0.45f, 0.40f, 0.52f, alpha).endVertex();
            buffer.vertex(mat, maxX, y, maxZ).uv(4 + driftX, 4 + driftZ).color(0.45f, 0.40f, 0.52f, alpha).endVertex();
            buffer.vertex(mat, maxX, y, minZ).uv(4 + driftX, 0 + driftZ).color(0.45f, 0.40f, 0.52f, alpha).endVertex();
        }
        tesselator.end();

        poseStack.popPose();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}
