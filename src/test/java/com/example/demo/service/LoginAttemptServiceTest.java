package com.example.demo.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptServiceTest {

    @Test
    void blocksAfterFiveFailuresAndClearsAfterSuccessfulPassword() {
        LoginAttemptService service = new LoginAttemptService();

        for (int attempt = 0; attempt < 4; attempt++) {
            service.recordFailure("127.0.0.1:sam");
        }
        assertFalse(service.isBlocked("127.0.0.1:sam"));

        service.recordFailure("127.0.0.1:sam");
        assertTrue(service.isBlocked("127.0.0.1:sam"));

        service.recordSuccess("127.0.0.1:sam");
        assertFalse(service.isBlocked("127.0.0.1:sam"));
    }
}
