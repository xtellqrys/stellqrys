package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.waypoint.Waypoint;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.Optional;

public final class WaypointModule extends Module {
    private static WaypointModule instance;

    private final BooleanSetting autoWaypointOnDeath =
            addSetting(new BooleanSetting("auto-waypoint-on-death", "Auto waypoint on death", "", false));
    private final NumberSetting maximumRenderDistance =
            addSetting(new NumberSetting("maximum-render-distance", "Maximum render distance", "", 512, 16, 4096, 16));
    private final BooleanSetting renderBeam =
            addSetting(new BooleanSetting("render-beam", "Render beam", "", true));
    private final BooleanSetting renderLabel =
            addSetting(new BooleanSetting("render-label", "Render label and distance", "", true));

    private UUID trackedPlayer;
    private boolean wasAlive;
    private int deathWaypointNumber;

    public WaypointModule() {
        super("waypoints", "Waypoints", "Shows saved waypoints and can mark the last death location.", ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static WaypointModule instance() {
        return instance;
    }

    public static void tick(Minecraft client) {
        WaypointModule module = instance;
        if (module != null && module.isEnabled()) {
            module.tickPlayer(client);
        }
    }

    public static void render(WorldRenderContext context) {
        WaypointModule module = instance;
        if (module == null || !module.isEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return;
        }
        Optional<WaypointStore.Context> currentContext = WaypointStore.currentContext(client);
        if (currentContext.isEmpty()) {
            return;
        }

        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 cameraPosition = camera.position();
        double maximumDistance = module.maximumRenderDistance();
        double maximumDistanceSquared = maximumDistance * maximumDistance;
        PoseStack matrices = context.matrices();
        MultiBufferSource consumers = context.consumers();
        VertexConsumer beamBuffer = module.renderBeam()
                ? consumers.getBuffer(RenderTypes.lines())
                : null;

        for (Waypoint waypoint : TansClient.waypoints().all()) {
            if (!waypoint.worldId().equals(currentContext.get().worldId())
                    || !waypoint.dimensionId().equals(currentContext.get().dimensionId())) {
                continue;
            }

            double x = waypoint.x() + 0.5;
            double y = waypoint.y();
            double z = waypoint.z() + 0.5;
            double dx = x - cameraPosition.x;
            double dy = y - cameraPosition.y;
            double dz = z - cameraPosition.z;
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared > maximumDistanceSquared) {
                continue;
            }

            if (beamBuffer != null) {
                renderBeam(matrices, beamBuffer, (float) dx, (float) dy, (float) dz, waypoint.color());
            }
            if (module.renderLabel()) {
                renderLabel(client, camera, matrices, consumers, waypoint, dx, dy, dz, Math.sqrt(distanceSquared));
            }
        }
    }

    public double maximumRenderDistance() {
        return maximumRenderDistance.value();
    }

    public boolean renderBeam() {
        return renderBeam.value();
    }

    public boolean renderLabel() {
        return renderLabel.value();
    }

    private void tickPlayer(Minecraft client) {
        if (client.player == null || client.level == null) {
            trackedPlayer = null;
            wasAlive = false;
            return;
        }

        UUID playerId = client.player.getUUID();
        boolean alive = !client.player.isDeadOrDying();
        if (!playerId.equals(trackedPlayer)) {
            trackedPlayer = playerId;
            wasAlive = alive;
            return;
        }

        if (isEnabled() && autoWaypointOnDeath.value() && wasAlive && !alive) {
            BlockPos deathPosition = client.player.blockPosition();
            Waypoint waypoint = TansClient.waypoints()
                    .addAt(client, "Death " + (++deathWaypointNumber), deathPosition, 0xFFEA6A6A, "skull")
                    .orElse(null);
            if (waypoint != null) {
                TansClient.saveWaypoints();
            }
        }
        wasAlive = alive;
    }

    private static void renderBeam(
            PoseStack matrices,
            VertexConsumer buffer,
            float x,
            float y,
            float z,
            int color
    ) {
        PoseStack.Pose pose = matrices.last();
        buffer.addVertex(pose, x, y, z)
                .setColor(color)
                .setNormal(pose, 0.0f, 1.0f, 0.0f);
        buffer.addVertex(pose, x, y + 24.0f, z)
                .setColor(color)
                .setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    private static void renderLabel(
            Minecraft client,
            Camera camera,
            PoseStack matrices,
            MultiBufferSource consumers,
            Waypoint waypoint,
            double x,
            double y,
            double z,
            double distance
    ) {
        matrices.pushPose();
        try {
            matrices.translate(x, y + 2.5, z);
            matrices.mulPose(camera.rotation());
            matrices.scale(-0.025f, -0.025f, 0.025f);
            String text = waypoint.icon().substring(0, 1).toUpperCase()
                    + "  " + waypoint.name() + " - " + Math.round(distance) + "m";
            int width = client.font.width(text);
            client.font.drawInBatch(
                    Component.literal(text),
                    -width / 2.0f,
                    0.0f,
                    waypoint.color(),
                    false,
                    matrices.last().pose(),
                    consumers,
                    net.minecraft.client.gui.Font.DisplayMode.NORMAL,
                    0x90000000,
                    LightTexture.FULL_BRIGHT
            );
        } finally {
            matrices.popPose();
        }
    }
}
