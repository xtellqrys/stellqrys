package com.tanlauncher.tansclient.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BlockOverlayModule extends Module {
    private static BlockOverlayModule instance;
    private final ColorSetting outlineColor = addSetting(
            new ColorSetting("outline-color", "Outline color", "", 0xFF72C99B), OptionSection.COLORS);
    private final ColorSetting fillColor = addSetting(
            new ColorSetting("fill-color", "Fill color", "", 0x3372C99B), OptionSection.COLORS);
    private final BooleanSetting fill = addSetting(
            new BooleanSetting("fill", "Fill block", "", true), OptionSection.DISPLAY);

    public BlockOverlayModule() {
        super("block-overlay", "Block Overlay", "Outlines the block currently under your crosshair.",
                ModuleCategory.COMBAT, false, true, false);
        instance = this;
    }

    public static BlockOverlayModule instance() {
        return instance;
    }

    public static void render(WorldRenderContext context) {
        BlockOverlayModule module = instance;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || client.player == null || client.hitResult == null
                || client.hitResult.getType() != HitResult.Type.BLOCK
                || !(client.hitResult instanceof BlockHitResult blockHit)) {
            return;
        }
        BlockPos pos = blockHit.getBlockPos();
        AABB box = client.level.getBlockState(pos).getShape(client.level, pos).bounds()
                .move(pos);
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 cameraPosition = camera.position();
        AABB relative = box.move(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
        PoseStack matrices = context.matrices();
        MultiBufferSource consumers = context.consumers();
        if (module.fill.value()) {
            drawFilledBox(matrices, consumers.getBuffer(RenderTypes.debugFilledBox()), relative,
                    module.fillColor.value());
        }
        VertexConsumer lines = consumers.getBuffer(RenderTypes.lines());
        drawBox(matrices, lines, relative, module.outlineColor.value());
    }

    private static void drawFilledBox(PoseStack matrices, VertexConsumer buffer, AABB box, int color) {
        float minX = (float) box.minX, minY = (float) box.minY, minZ = (float) box.minZ;
        float maxX = (float) box.maxX, maxY = (float) box.maxY, maxZ = (float) box.maxZ;
        drawQuad(matrices, buffer, color, minX, minY, minZ, maxX, minY, minZ,
                maxX, minY, maxZ, minX, minY, maxZ);
        drawQuad(matrices, buffer, color, minX, maxY, minZ, minX, maxY, maxZ,
                maxX, maxY, maxZ, maxX, maxY, minZ);
        drawQuad(matrices, buffer, color, minX, minY, minZ, minX, maxY, minZ,
                maxX, maxY, minZ, maxX, minY, minZ);
        drawQuad(matrices, buffer, color, maxX, minY, minZ, maxX, maxY, minZ,
                maxX, maxY, maxZ, maxX, minY, maxZ);
        drawQuad(matrices, buffer, color, maxX, minY, maxZ, maxX, maxY, maxZ,
                minX, maxY, maxZ, minX, minY, maxZ);
        drawQuad(matrices, buffer, color, minX, minY, maxZ, minX, maxY, maxZ,
                minX, maxY, minZ, minX, minY, minZ);
    }

    private static void drawQuad(
            PoseStack matrices, VertexConsumer buffer, int color,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4
    ) {
        PoseStack.Pose pose = matrices.last();
        buffer.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose, x2, y2, z2).setColor(color).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose, x3, y3, z3).setColor(color).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose, x4, y4, z4).setColor(color).setNormal(pose, 0, 1, 0);
    }

    private static void drawBox(PoseStack matrices, VertexConsumer buffer, AABB box, int color) {
        float minX = (float) box.minX, minY = (float) box.minY, minZ = (float) box.minZ;
        float maxX = (float) box.maxX, maxY = (float) box.maxY, maxZ = (float) box.maxZ;
        drawLine(matrices, buffer, minX, minY, minZ, maxX, minY, minZ, color);
        drawLine(matrices, buffer, maxX, minY, minZ, maxX, minY, maxZ, color);
        drawLine(matrices, buffer, maxX, minY, maxZ, minX, minY, maxZ, color);
        drawLine(matrices, buffer, minX, minY, maxZ, minX, minY, minZ, color);
        drawLine(matrices, buffer, minX, maxY, minZ, maxX, maxY, minZ, color);
        drawLine(matrices, buffer, maxX, maxY, minZ, maxX, maxY, maxZ, color);
        drawLine(matrices, buffer, maxX, maxY, maxZ, minX, maxY, maxZ, color);
        drawLine(matrices, buffer, minX, maxY, maxZ, minX, maxY, minZ, color);
        drawLine(matrices, buffer, minX, minY, minZ, minX, maxY, minZ, color);
        drawLine(matrices, buffer, maxX, minY, minZ, maxX, maxY, minZ, color);
        drawLine(matrices, buffer, maxX, minY, maxZ, maxX, maxY, maxZ, color);
        drawLine(matrices, buffer, minX, minY, maxZ, minX, maxY, maxZ, color);
    }

    private static void drawLine(PoseStack matrices, VertexConsumer buffer,
                                 float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        PoseStack.Pose pose = matrices.last();
        buffer.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose, x2, y2, z2).setColor(color).setNormal(pose, 0, 1, 0);
    }
}
