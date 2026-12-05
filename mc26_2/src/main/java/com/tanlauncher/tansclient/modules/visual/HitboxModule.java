package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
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

    public static void render(LevelRenderContext context) {
        HitboxModule module = instance;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || client.player == null || client.level == null) {
            return;
        }
        Vec3 cameraPosition = client.gameRenderer.mainCamera().position();
        DrawableGizmoPrimitives gizmos = new DrawableGizmoPrimitives();
        double limit = module.renderDistance.value();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player && module.hideOwn.value()
                    && client.options.getCameraType().isFirstPerson()) {
                continue;
            }
            if (entity.distanceToSqr(client.player) > limit * limit) {
                continue;
            }
            AABB box = entity.getBoundingBox();
            int color = module.chroma.value()
                    ? chromaColor(System.nanoTime(), module.chromaSpeed.value())
                    : module.categoryColor(entity);
            Vec3 min = new Vec3(box.minX, box.minY, box.minZ);
            Vec3 max = new Vec3(box.maxX, box.maxY, box.maxZ);
            renderBox(gizmos, min, max, color);
            if (module.fill.value() && module.fillOpacity.value() > 0) {
                renderFilledBox(gizmos, min, max, withOpacity(color, module.fillOpacity.value()));
            }
            if (module.eyeLine.value()) {
                Vec3 eye = new Vec3(entity.getX(), entity.getEyeY(), entity.getZ());
                gizmos.addLine(eye, eye.add(0, 0.25, 0), module.eyeLineColor.value(), 1.0f);
            }
            if (module.lookLine.value()) {
                Vec3 look = entity.getLookAngle();
                Vec3 origin = entity.position();
                gizmos.addLine(origin, origin.add(look.scale(2.0)), module.lookLineColor.value(), 1.0f);
            }
        }
        gizmos.submit(context.submitNodeCollector(), context.levelState().cameraRenderState, false);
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

    private static void renderFilledBox(DrawableGizmoPrimitives gizmos, Vec3 min, Vec3 max, int color) {
        Vec3 a = new Vec3(min.x, min.y, min.z);
        Vec3 b = new Vec3(max.x, min.y, min.z);
        Vec3 c = new Vec3(max.x, min.y, max.z);
        Vec3 d = new Vec3(min.x, min.y, max.z);
        Vec3 e = new Vec3(min.x, max.y, min.z);
        Vec3 f = new Vec3(max.x, max.y, min.z);
        Vec3 g = new Vec3(max.x, max.y, max.z);
        Vec3 h = new Vec3(min.x, max.y, max.z);
        gizmos.addQuad(a, b, c, d, color);
        gizmos.addQuad(e, h, g, f, color);
        gizmos.addQuad(a, e, f, b, color);
        gizmos.addQuad(b, f, g, c, color);
        gizmos.addQuad(c, g, h, d, color);
        gizmos.addQuad(d, h, e, a, color);
    }

    private static void renderBox(DrawableGizmoPrimitives gizmos, Vec3 min, Vec3 max, int color) {
        Vec3 a = new Vec3(min.x, min.y, min.z);
        Vec3 b = new Vec3(max.x, min.y, min.z);
        Vec3 c = new Vec3(max.x, min.y, max.z);
        Vec3 d = new Vec3(min.x, min.y, max.z);
        Vec3 e = new Vec3(min.x, max.y, min.z);
        Vec3 f = new Vec3(max.x, max.y, min.z);
        Vec3 g = new Vec3(max.x, max.y, max.z);
        Vec3 h = new Vec3(min.x, max.y, max.z);
        gizmos.addLine(a, b, color, 1.0f); gizmos.addLine(b, c, color, 1.0f);
        gizmos.addLine(c, d, color, 1.0f); gizmos.addLine(d, a, color, 1.0f);
        gizmos.addLine(e, f, color, 1.0f); gizmos.addLine(f, g, color, 1.0f);
        gizmos.addLine(g, h, color, 1.0f); gizmos.addLine(h, e, color, 1.0f);
        gizmos.addLine(a, e, color, 1.0f); gizmos.addLine(b, f, color, 1.0f);
        gizmos.addLine(c, g, color, 1.0f); gizmos.addLine(d, h, color, 1.0f);
    }
}
