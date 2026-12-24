package com.google.android.exoplayer2.source.sabr.manifest;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveSegmentTimelineTest {
    @Test public void longWindow() {
        LiveSegmentTimeline t = new LiveSegmentTimeline(7000000000L, 2000000, 86400);
        assertEquals(86401, t.size());
        for (int i : new int[]{0, 1, 43200, 86400}) {
            assertEquals(7000000000L + i * 2000000L, t.get(i).startTime);
            assertEquals(2000000L, t.get(i).duration);
            assertNotSame(t.get(i), t.get(i));
        }
    }
    @Test public void malformed() {
        assertTrue(new LiveSegmentTimeline(0, 0, 1).isEmpty());
        assertTrue(new LiveSegmentTimeline(0, 1, -1).isEmpty());
        assertTrue(new LiveSegmentTimeline(0, 1, Integer.MAX_VALUE).isEmpty());
        assertTrue(new LiveSegmentTimeline(Long.MAX_VALUE, 1, 1).isEmpty());
    }
    @Test(expected=IndexOutOfBoundsException.class) public void boundary() {
        new LiveSegmentTimeline(0, 1, 0).get(1);
    }
}
