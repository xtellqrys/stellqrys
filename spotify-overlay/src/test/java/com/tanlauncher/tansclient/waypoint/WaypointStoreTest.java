package com.tanlauncher.tansclient.waypoint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaypointStoreTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsWaypointIdentityAndPresentation() throws IOException {
        Path path = temporaryDirectory.resolve("waypoints.json");
        WaypointStore store = new WaypointStore();
        store.add(new Waypoint(
                "test-id",
                "Home",
                "world:Local",
                "minecraft:overworld",
                12,
                64,
                -8,
                0xFF123456,
                "star"
        ));
        store.save(path);

        Waypoint restored = WaypointStore.load(path, LoggerFactory.getLogger("waypoint-test")).all().get(0);
        assertEquals("Home", restored.name());
        assertEquals("world:Local", restored.worldId());
        assertEquals("minecraft:overworld", restored.dimensionId());
        assertEquals(12, restored.x());
        assertEquals(0xFF123456, restored.color());
        assertEquals("star", restored.icon());
    }
}
