package com.liskovsoft.smartyoutubetv2.common.misc;

import org.junit.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DialPairingWindowTest {
    @Test
    public void requiresAuthorizationAndConsumesItOnce() {
        AtomicLong clock = new AtomicLong();
        DialPairingWindow window = new DialPairingWindow(clock::get);
        assertFalse(window.consume());
        window.open();
        assertTrue(window.consume());
        assertFalse(window.consume());
    }

    @Test
    public void expiresAndCanBeRevoked() {
        AtomicLong clock = new AtomicLong();
        DialPairingWindow window = new DialPairingWindow(clock::get);
        window.open();
        clock.addAndGet(TimeUnit.MINUTES.toNanos(2));
        assertFalse(window.consume());
        window.open();
        window.close();
        assertFalse(window.consume());
        window.open();
        clock.addAndGet(TimeUnit.SECONDS.toNanos(119));
        assertTrue(window.consume());
    }
}
