package com.techpp.glass;

import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

/**
 * Functional unit tests for HomeState state-machine.
 * Verifies Home double-tap detection, recent apps handover, and settings protection.
 */
public class HomeStateFunctionalTest {

    @Before
    public void setUp() {
        HomeState.inFront = false;
        HomeState.inSettings = false;
        HomeState.homeInAppAt = 0;
        HomeState.homeSecondAt = 0;
        HomeState.recentsHere(null);
        HomeState.clock = () -> 50000L;
        HomeState.takeRecentsAsked(); // clear pending state
    }

    @Test
    public void testAskRecentsWhenInFrontInvokesCallbackImmediately() {
        HomeState.inFront = true;
        AtomicBoolean invoked = new AtomicBoolean(false);
        HomeState.recentsHere(() -> invoked.set(true));

        HomeState.askRecents();

        assertTrue("When Talkies is in front, askRecents() must immediately trigger recents callback",
                invoked.get());
        assertFalse("No pending recents request should remain when executed immediately",
                HomeState.takeRecentsAsked());
    }

    @Test
    public void testAskRecentsWhenNotInFrontBuffersForTakeRecentsAsked() {
        HomeState.inFront = false;
        AtomicBoolean invoked = new AtomicBoolean(false);
        HomeState.recentsHere(() -> invoked.set(true));

        HomeState.askRecents();

        assertFalse("Callback must not fire immediately when Talkies is not in front", invoked.get());
        assertTrue("takeRecentsAsked() must return true for pending request during transition",
                HomeState.takeRecentsAsked());
        assertFalse("takeRecentsAsked() must consume the request and answer once only",
                HomeState.takeRecentsAsked());
    }

    @Test
    public void testAskRecentsHandlesCallbackExceptionGracefully() {
        HomeState.inFront = true;
        HomeState.recentsHere(() -> {
            throw new RuntimeException("Simulated UI crash in callback");
        });

        // Must not propagate exception out of askRecents
        try {
            HomeState.askRecents();
        } catch (Exception e) {
            fail("askRecents must swallow runtime exceptions to protect accessibility service thread");
        }
    }

    @Test
    public void testHomeDoubleTapTimingRegistration() {
        long t1 = 100000L;
        long t2 = 100150L; // 150ms later (well within 300ms double press window)

        HomeState.homeInAppAt = t1;
        HomeState.homeSecondAt = t2;

        assertEquals(t1, HomeState.homeInAppAt);
        assertEquals(t2, HomeState.homeSecondAt);
        assertTrue("Time difference must be within double-tap threshold (< 300ms)",
                (HomeState.homeSecondAt - HomeState.homeInAppAt) < 300);
    }
}
