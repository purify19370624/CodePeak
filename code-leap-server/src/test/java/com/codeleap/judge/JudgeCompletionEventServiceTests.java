package com.codeleap.judge;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JudgeCompletionEventServiceTests {

    @Test
    void notifiesOnlyTheWaiterForTheCompletedSubmission() throws Exception {
        JudgeCompletionEventService events = new JudgeCompletionEventService(null, false);
        CompletableFuture<Void> matching = events.register(7L, 42L);
        CompletableFuture<Void> otherUser = events.register(8L, 42L);
        CompletableFuture<Void> otherSubmission = events.register(7L, 43L);

        events.publish(7L, 42L);

        assertTrue(matching.get(1, TimeUnit.SECONDS) == null);
        assertFalse(otherUser.isDone());
        assertFalse(otherSubmission.isDone());
        otherUser.cancel(false);
        otherSubmission.cancel(false);
    }
}
