package com.liskovsoft.smartyoutubetv2.common.misc;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** One explicit local action authorizes one new DIAL pairing for a limited time. */
public final class DialPairingWindow {
    private static final long WINDOW_NANOS = TimeUnit.MINUTES.toNanos(2);
    private final LongSupplier mClock;
    private long mDeadline;
    private boolean mOpen;

    public DialPairingWindow() {
        this(System::nanoTime);
    }

    DialPairingWindow(LongSupplier clock) {
        mClock = clock;
    }

    public synchronized void open() {
        mDeadline = mClock.getAsLong() + WINDOW_NANOS;
        mOpen = true;
    }

    public synchronized boolean consume() {
        boolean allowed = mOpen && mClock.getAsLong() - mDeadline < 0;
        mOpen = false;
        return allowed;
    }

    public synchronized void close() {
        mOpen = false;
    }
}
