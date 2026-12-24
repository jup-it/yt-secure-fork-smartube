package com.google.android.exoplayer2.source.sabr.manifest;

import java.util.AbstractList;
import java.util.RandomAccess;
import com.google.android.exoplayer2.source.sabr.manifest.SegmentBase.SegmentTimelineElement;

/** Uniform live window, including the last segment. Adapted from SmartTube 03e17e3. */
final class LiveSegmentTimeline extends AbstractList<SegmentTimelineElement> implements RandomAccess {
    private final long start;
    private final long duration;
    private final int size;

    LiveSegmentTimeline(long start, long duration, int lastIndex) {
        this.start = start;
        this.duration = duration;
        size = duration <= 0 || lastIndex < 0 || lastIndex == Integer.MAX_VALUE
                || (lastIndex > 0 && duration > Long.MAX_VALUE / lastIndex)
                || start > Long.MAX_VALUE - duration * lastIndex ? 0 : lastIndex + 1;
    }

    @Override public int size() { return size; }

    @Override public SegmentTimelineElement get(int index) {
        if (index < 0 || index >= size) throw new IndexOutOfBoundsException(String.valueOf(index));
        return new SegmentTimelineElement(start + index * duration, duration);
    }
}
