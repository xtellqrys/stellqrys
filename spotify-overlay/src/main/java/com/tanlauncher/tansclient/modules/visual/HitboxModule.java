package com.tanlauncher.tansclient.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HitboxModule extends Module {
    private static HitboxModule instance;
    private final BooleanSetting chroma = addSetting(
            new BooleanSetting("chroma", "Rainbow / chroma", "", false), OptionSection.COLORS);
    private final NumberSetting chromaSpeed = addSetting(
            new NumberSetting("chroma-speed", "Chroma speed", "", 1.0, 0.1, 3.0, 0.1, "x"),
            OptionSection.COLORS);
    private final NumberSetting renderDistance = addSetting(
            new NumberSetting("render-distance", "Render distance", "", 64, 8, 256, 8, " m"),
            OptionSection.BEHAVIOR);
    private final NumberSetting fillOpacity = addSetting(
            new NumberSetting("fill-opacity", "Fill opacity", "", 0.0, 0.0, 1.0, 0.05),
            OptionSection.COLORS);
    private final BooleanSetting fill = addSetting(
            new BooleanSetting("fill", "Show filled hitboxes", "", false), OptionSection.DISPLAY);
    private final BooleanSetting eyeLine = addSetting(
            new BooleanSetting("eye-line", "Show eye-height line", "", true), OptionSection.DISPLAY);
    private final BooleanSetting lookLine = addSetting(
            new BooleanSetting("look-line", "Show look-direction line", "", true), OptionSection.DISPLAY);
    private final BooleanSetting hideOwn = addSetting(
            new BooleanSetting("hide-own-first-person", "Hide own hitbox in first person", "", true),
            OptionSection.DISPLAY);
    private final ColorSetting playerColor = addSetting(
            new ColorSetting("player-color", "Players", "", 0x80FFFFFF), OptionSection.COLORS);
    private final ColorSetting eyeLineColor = addSetting(
            new ColorSetting("eye-line-color", "Eye-height line color", "", 0xFFFF55FF), OptionSection.COLORS);
    private final ColorSetting lookLineColor = addSetting(
            new ColorSetting("look-line-color", "Look-direction line color", "", 0xFFFFFF55), OptionSection.COLORS);
    private final ColorSetting hostileColor = addSetting(
            new ColorSetting("hostile-color", "Hostile mobs", "", 0x80FF5555), OptionSection.COLORS);
    private final ColorSetting passiveColor = addSetting(
            new ColorSetting("passive-color", "Passive mobs", "", 0x8055FF55), OptionSection.COLORS);
    private final ColorSetting itemColor = addSetting(
            new ColorSetting("item-color", "Items", "", 0x80FFFF55), OptionSection.COLORS);
    private final ColorSetting projectileColor = addSetting(
            new ColorSetting("projectile-color", "Projectiles", "", 0x805555FF), OptionSection.COLORS);
    private final ColorSetting otherColor = addSetting(
            new ColorSetting("other-color", "Other", "", 0x80FFFFFF), OptionSection.COLORS);

    public HitboxModule() {
        super("hitbox", "Hitbox", "Renders entity hitboxes independently of F3 + B.",
                ModuleCategory.COMBAT, false, true, false);
        instance = this;
    }

    public static HitboxModule instance() {
        return instance;
    }

    public static void render(WorldRenderContext context) {
        HitboxModule module = instance;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || client.player == null || client.level == null) {
            return;
        }
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 cameraPosition = camera.position();
        PoseStack matrices = context.matrices();
        MultiBufferSource consumers = context.consumers();
        VertexConsumer lines = consumers.getBuffer(RenderTypes.lines());
        double limit = module.renderDistance.value();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player && module.hideOwn.value()
                    && client.options.getCameraType().isFirstPerson()) {
                continue;
            }
            double distance = entity.distanceToSqr(client.player);
            if (distance > limit * limit) {
                continue;
            }
            AABB box = entity.getBoundingBox();
            AABB relative = box.move(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
            int color = module.chroma.value()
                    ? chromaColor(System.nanoTime(), module.chromaSpeed.value())
                    : module.categoryColor(entity);
            if (module.fill.value() && module.fillOpacity.value() > 0) {
                VertexConsumer fillBuffer = consumers.getBuffer(RenderTypes.debugFilledBox());
                renderFilledBox(matrices, fillBuffer, relative,
                        withOpacity(color, module.fillOpacity.value()));
            }
            renderBox(matrices, lines, relative, color);
            if (module.eyeLine.value()) {
                float eye = (float) (entity.getEyeY() - cameraPosition.y);
                float eyeX = (float) (entity.getX() - cameraPosition.x);
                float eyeZ = (float) (entity.getZ() - cameraPosition.z);
                renderLine(matrices, lines, eyeX, eye, eyeZ, eyeX, eye + 0.25f, eyeZ,
                        module.eyeLineColor.value());
            }
            if (module.lookLine.value()) {
                Vec3 view = entity.getLookAngle();
                Vec3 origin = entity.position().subtract(cameraPosition);
                Vec3 end = origin.add(view.scale(2.0));
                renderLine(matrices, lines, (float) origin.x, (float) origin.y, (float) origin.z,
                        (float) end.x, (float) end.y, (float) end.z, module.lookLineColor.value());
            }
        }
    }

    private int categoryColor(Entity entity) {
        if (entity instanceof Player) {
            return playerColor.value();
        }
        if (entity instanceof Mob mob) {
            return mob.getType().getCategory().isFriendly() ? passiveColor.value() : hostileColor.value();
        }
        if (entity instanceof ItemEntity) {
            return itemColor.value();
        }
        if (entity instanceof Projectile || entity instanceof ExperienceOrb) {
            return projectileColor.value();
        }
        return otherColor.value();
    }

    private static int chromaColor(long nanoTime, double speed) {
        float hue = (float) ((nanoTime / 20_000_000.0 * speed) % 360.0);
        int rgb = java.awt.Color.HSBtoRGB(hue / 360.0f, 0.85f, 1.0f);
        return 0xFF000000 | rgb;
    }

    private static int withOpacity(int color, double opacity) {
        int alpha = Math.max(0, Math.min(255, (int) Math.round(opacity * 255)));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static void renderFilledBox(PoseStack matrices, VertexConsumer buffer, AABB box, int color) {
        float minX = (float) box.minX, minY = (float) box.minY, minZ = (float) box.minZ;
        float maxX = (float) box.maxX, maxY = (float) box.maxY, maxZ = (float) box.maxZ;
        renderQuad(matrices, buffer, color, minX, minY, minZ, maxX, minY, minZ,
                maxX, minY, maxZ, minX, minY, maxZ);
        renderQuad(matrices, buffer, color, minX, maxY, minZ, minX, maxY, maxZ,
                maxX, maxY, maxZ, maxX, maxY, minZ);
        renderQuad(matrices, buffer, color, minX, minY, minZ, minX, maxY, minZ,
                maxX, maxY, minZ, maxX, minY, minZ);
        renderQuad(matrices, buffer, color, maxX, minY, minZ, maxX, maxY, minZ,
                maxX, maxY, maxZ, maxX, minY, maxZ);
        renderQuad(matrices, buffer, color, maxX, minY, maxZ, maxX, maxY, maxZ,
                minX, maxY, maxZ, minX, minY, maxZ);
        renderQuad(matrices, buffer, color, minX, minY, maxZ, minX, maxY, maxZ,
                minX, maxY, minZ, minX, minY, minZ);
    }

    private static void renderQuad(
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

    private static void renderLine(PoseStack matrices, VertexConsumer buffer,
                                   float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        PoseStack.Pose pose = matrices.last();
        buffer.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose, x2, y2, z2).setColor(color).setNormal(pose, 0, 1, 0);
    }

    private static void renderBox(PoseStack matrices, VertexConsumer buffer, AABB box, int color) {
        float minX = (float) box.minX;
        float minY = (float) box.minY;
        float minZ = (float) box.minZ;
        float maxX = (float) box.maxX;
        float maxY = (float) box.maxY;
        float maxZ = (float) box.maxZ;
        renderLine(matrices, buffer, minX, minY, minZ, maxX, minY, minZ, color);
        renderLine(matrices, buffer, maxX, minY, minZ, maxX, minY, maxZ, color);
        renderLine(matrices, buffer, maxX, minY, maxZ, minX, minY, maxZ, color);
        renderLine(matrices, buffer, minX, minY, maxZ, minX, minY, minZ, color);
        renderLine(matrices, buffer, minX, maxY, minZ, maxX, maxY, minZ, color);
        renderLine(matrices, buffer, maxX, maxY, minZ, maxX, maxY, maxZ, color);
        renderLine(matrices, buffer, maxX, maxY, maxZ, minX, maxY, maxZ, color);
        renderLine(matrices, buffer, minX, maxY, maxZ, minX, maxY, minZ, color);
        renderLine(matrices, buffer, minX, minY, minZ, minX, maxY, minZ, color);
        renderLine(matrices, buffer, maxX, minY, minZ, maxX, maxY, minZ, color);
        renderLine(matrices, buffer, maxX, minY, maxZ, maxX, maxY, maxZ, color);
        renderLine(matrices, buffer, minX, minY, maxZ, minX, maxY, maxZ, color);
    }
}
