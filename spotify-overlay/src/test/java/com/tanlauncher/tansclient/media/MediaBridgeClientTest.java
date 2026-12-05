package com.tanlauncher.tansclient.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaBridgeClientTest {
    @Test
    void parsesWindowsMediaSessionWireResponse() {
        MediaBridgeClient.MediaState state = MediaBridgeClient.parseState("""
                {
                  "active": true,
                  "title": "Night Drive",
                  "artist": "HTR Artist",
                  "album": "After Hours",
                  "durationMs": 240000,
                  "positionMs": 42000,
                  "isPlaying": true,
                  "artworkKey": "cover-key",
                  "artworkBase64": "encoded-cover"
                }
                """);

        assertTrue(state.active());
        assertTrue(state.isPlaying());
        assertEquals("Night Drive", state.title());
        assertEquals("HTR Artist", state.artist());
        assertEquals("After Hours", state.album());
        assertEquals(240_000, state.durationMs());
        assertEquals(42_000, state.positionMs());
        assertEquals("cover-key", state.artworkKey());
        assertEquals("encoded-cover", state.artworkBase64());
    }

    @Test
    void parsesIdleSessionWithoutArtwork() {
        MediaBridgeClient.MediaState state = MediaBridgeClient.parseState("""
                {
                  "active": false,
                  "title": "",
                  "artist": "",
                  "album": "",
                  "durationMs": 0,
                  "positionMs": 0,
                  "isPlaying": false,
                  "artworkKey": "",
                  "artworkBase64": null
                }
                """);

        assertFalse(state.active());
        assertFalse(state.isPlaying());
        assertEquals("", state.artworkKey());
        assertNull(state.artworkBase64());
    }
}
