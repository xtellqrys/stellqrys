package com.tanlauncher.tansclient.waypoint;

import java.util.Objects;

public record Waypoint(
        String id,
        String name,
        String worldId,
        String dimensionId,
        int x,
        int y,
        int z,
        int color,
        String icon
) {
    public Waypoint {
        id = requireText(id, "id");
        name = requireText(name, "name");
        worldId = requireText(worldId, "worldId");
        dimensionId = requireText(dimensionId, "dimensionId");
        icon = requireText(icon, "icon");
    }

    public Waypoint withName(String name) {
        return new Waypoint(id, name, worldId, dimensionId, x, y, z, color, icon);
    }

    public Waypoint withColor(int color) {
        return new Waypoint(id, name, worldId, dimensionId, x, y, z, color, icon);
    }

    public Waypoint withIcon(String icon) {
        return new Waypoint(id, name, worldId, dimensionId, x, y, z, color, icon);
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return trimmed;
    }
}
