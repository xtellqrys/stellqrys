package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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

    public static void render(LevelRenderContext context) {
        BlockOverlayModule module = instance;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || client.player == null || client.hitResult == null
                || client.hitResult.getType() != HitResult.Type.BLOCK
                || !(client.hitResult instanceof BlockHitResult blockHit)) {
            return;
        }
        BlockPos pos = blockHit.getBlockPos();
        AABB box = client.level.getBlockState(pos).getShape(client.level, pos).bounds().move(pos);
        DrawableGizmoPrimitives gizmos = new DrawableGizmoPrimitives();
        if (module.fill.value()) {
            drawFilledBox(gizmos, box, module.fillColor.value());
        }
        drawBox(gizmos, box, module.outlineColor.value());
        gizmos.submit(context.submitNodeCollector(), context.levelState().cameraRenderState, false);
    }

    private static void drawFilledBox(DrawableGizmoPrimitives gizmos, AABB box, int color) {
        Vec3 a = new Vec3(box.minX, box.minY, box.minZ);
        Vec3 b = new Vec3(box.maxX, box.minY, box.minZ);
        Vec3 c = new Vec3(box.maxX, box.minY, box.maxZ);
        Vec3 d = new Vec3(box.minX, box.minY, box.maxZ);
        Vec3 e = new Vec3(box.minX, box.maxY, box.minZ);
        Vec3 f = new Vec3(box.maxX, box.maxY, box.minZ);
        Vec3 g = new Vec3(box.maxX, box.maxY, box.maxZ);
        Vec3 h = new Vec3(box.minX, box.maxY, box.maxZ);
        gizmos.addQuad(a, b, c, d, color);
        gizmos.addQuad(e, h, g, f, color);
        gizmos.addQuad(a, e, f, b, color);
        gizmos.addQuad(b, f, g, c, color);
        gizmos.addQuad(c, g, h, d, color);
        gizmos.addQuad(d, h, e, a, color);
    }

    private static void drawBox(DrawableGizmoPrimitives gizmos, AABB box, int color) {
        Vec3 a = new Vec3(box.minX, box.minY, box.minZ);
        Vec3 b = new Vec3(box.maxX, box.minY, box.minZ);
        Vec3 c = new Vec3(box.maxX, box.minY, box.maxZ);
        Vec3 d = new Vec3(box.minX, box.minY, box.maxZ);
        Vec3 e = new Vec3(box.minX, box.maxY, box.minZ);
        Vec3 f = new Vec3(box.maxX, box.maxY, box.minZ);
        Vec3 g = new Vec3(box.maxX, box.maxY, box.maxZ);
        Vec3 h = new Vec3(box.minX, box.maxY, box.maxZ);
        gizmos.addLine(a, b, color, 1.0f); gizmos.addLine(b, c, color, 1.0f);
        gizmos.addLine(c, d, color, 1.0f); gizmos.addLine(d, a, color, 1.0f);
        gizmos.addLine(e, f, color, 1.0f); gizmos.addLine(f, g, color, 1.0f);
        gizmos.addLine(g, h, color, 1.0f); gizmos.addLine(h, e, color, 1.0f);
        gizmos.addLine(a, e, color, 1.0f); gizmos.addLine(b, f, color, 1.0f);
        gizmos.addLine(c, g, color, 1.0f); gizmos.addLine(d, h, color, 1.0f);
    }
}
