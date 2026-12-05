package com.tanlauncher.tansclient.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ObsReplayBufferClientTest {
    @Test
    void authenticationUsesObsWebSocketChallengeAndSalt() {
        String result = ObsReplayBufferClient.authentication(
                "password", "salt", "challenge");

        assertEquals(44, result.length());
        assertNotEquals(ObsReplayBufferClient.authentication(
                "different", "salt", "challenge"), result);
    }
}
