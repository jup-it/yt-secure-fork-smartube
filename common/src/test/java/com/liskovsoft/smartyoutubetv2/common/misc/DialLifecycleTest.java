package com.liskovsoft.smartyoutubetv2.common.misc;
import org.junit.Test;
import static org.junit.Assert.*;
public class DialLifecycleTest {
    @Test public void switchWhileLoungeStaysActive() {
        RemoteControlService.DialLifecycle state = new RemoteControlService.DialLifecycle();
        assertFalse(state.shouldListen(true));
        state.started = true;
        assertFalse(state.shouldListen(false));
        assertTrue(state.shouldListen(true));
        assertFalse(state.shouldListen(false));
        state.started = false;
        assertFalse(state.shouldListen(true));
    }
}
