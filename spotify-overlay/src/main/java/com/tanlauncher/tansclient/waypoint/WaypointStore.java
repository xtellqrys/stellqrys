package com.tanlauncher.tansclient.waypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class WaypointStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final List<Waypoint> waypoints = new ArrayList<>();

    public static WaypointStore load(Path path, Logger logger) {
        WaypointStore store = new WaypointStore();
        if (!Files.isRegularFile(path)) {
            return store;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonArray()) {
                logger.warn("Ignoring malformed HTR Client Mod waypoint configuration.");
                return store;
            }
            for (JsonElement element : parsed.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    logger.warn("Ignoring invalid waypoint entry.");
                    continue;
                }
                try {
                    store.add(parseWaypoint(element.getAsJsonObject()));
                } catch (IllegalArgumentException error) {
                    logger.warn("Ignoring invalid waypoint entry.", error);
                }
            }
        } catch (IOException | JsonParseException error) {
            logger.warn("Could not read HTR Client Mod waypoints; starting with an empty list.", error);
        }
        return store;
    }

    public static Optional<Context> currentContext(Minecraft client) {
        if (client.level == null) {
            return Optional.empty();
        }
        String worldId;
        String worldLabel;
        if (client.getCurrentServer() != null) {
            worldId = "server:" + client.getCurrentServer().ip;
            worldLabel = client.getCurrentServer().name;
        } else if (client.getSingleplayerServer() != null) {
            String worldName = client.getSingleplayerServer().getWorldData().getLevelName();
            worldId = "world:" + worldName;
            worldLabel = worldName;
        } else {
            return Optional.empty();
        }
        ResourceKey<Level> dimension = client.level.dimension();
        return Optional.of(new Context(worldId, worldLabel, dimension.identifier().toString()));
    }

    public Waypoint addCurrent(Minecraft client, String name) {
        if (client.player == null) {
            throw new IllegalStateException("A player is not available in the current world.");
        }
        return addAt(client, name, client.player.blockPosition(), UiTheme.ACCENT, "star")
                .orElseThrow(() -> new IllegalStateException("Join a world before adding a waypoint."));
    }

    public Optional<Waypoint> addAt(Minecraft client, String name, BlockPos position, int color, String icon) {
        Optional<Context> currentContext = currentContext(client);
        if (currentContext.isEmpty()) {
            return Optional.empty();
        }
        Context context = currentContext.get();
        Waypoint waypoint = new Waypoint(
                UUID.randomUUID().toString(),
                name,
                context.worldId(),
                context.dimensionId(),
                position.getX(),
                position.getY(),
                position.getZ(),
                color,
                icon
        );
        add(waypoint);
        return Optional.of(waypoint);
    }

    public void add(Waypoint waypoint) {
        if (waypoints.stream().anyMatch(existing -> existing.id().equals(waypoint.id()))) {
            throw new IllegalArgumentException("Waypoint id already exists: " + waypoint.id());
        }
        waypoints.add(waypoint);
    }

    public void update(Waypoint waypoint) {
        for (int index = 0; index < waypoints.size(); index++) {
            if (waypoints.get(index).id().equals(waypoint.id())) {
                waypoints.set(index, waypoint);
                return;
            }
        }
        throw new IllegalArgumentException("Unknown waypoint id: " + waypoint.id());
    }

    public boolean remove(String id) {
        return waypoints.removeIf(waypoint -> waypoint.id().equals(id));
    }

    public List<Waypoint> all() {
        return waypoints.stream()
                .sorted(Comparator.comparing(Waypoint::worldId)
                        .thenComparing(Waypoint::dimensionId)
                        .thenComparing(Waypoint::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public void save(Path path) throws IOException {
        Path absolutePath = path.toAbsolutePath();
        Path parent = absolutePath.getParent();
        if (parent == null) {
            throw new IOException("Waypoint configuration path has no parent directory.");
        }
        Files.createDirectories(parent);

        JsonArray array = new JsonArray();
        for (Waypoint waypoint : waypoints) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", waypoint.id());
            entry.addProperty("name", waypoint.name());
            entry.addProperty("worldId", waypoint.worldId());
            entry.addProperty("dimensionId", waypoint.dimensionId());
            entry.addProperty("x", waypoint.x());
            entry.addProperty("y", waypoint.y());
            entry.addProperty("z", waypoint.z());
            entry.addProperty("color", String.format("#%08X", waypoint.color()));
            entry.addProperty("icon", waypoint.icon());
            array.add(entry);
        }

        Path temporaryPath = parent.resolve(absolutePath.getFileName() + ".tmp");
        try {
            Files.writeString(temporaryPath, GSON.toJson(array), StandardCharsets.UTF_8);
            try {
                Files.move(temporaryPath, absolutePath,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporaryPath, absolutePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    private static Waypoint parseWaypoint(JsonObject entry) {
        return new Waypoint(
                string(entry, "id"),
                string(entry, "name"),
                string(entry, "worldId"),
                string(entry, "dimensionId"),
                integer(entry, "x"),
                integer(entry, "y"),
                integer(entry, "z"),
                parseColor(string(entry, "color")),
                string(entry, "icon")
        );
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Waypoint field '" + key + "' must be a string.");
        }
        return element.getAsString();
    }

    private static int integer(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Waypoint field '" + key + "' must be an integer.");
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value != Math.rint(value)
                || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Waypoint field '" + key + "' is outside the integer range.");
        }
        return (int) value;
    }

    private static int parseColor(String value) {
        if (!value.matches("#[0-9A-Fa-f]{8}")) {
            throw new IllegalArgumentException("Waypoint color must use #AARRGGBB format.");
        }
        return (int) Long.parseLong(value.substring(1), 16);
    }

    public record Context(String worldId, String worldLabel, String dimensionId) {}
}
