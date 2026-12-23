package com.liskovsoft.smartyoutubetv2.common.exoplayer.audio;

import com.google.android.exoplayer2.C;
import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static org.junit.Assert.*;

public class CinemaAudioProcessorTest {
    private CinemaAudioProcessor processor(int mode, int channels, int rate) {
        CinemaAudioProcessor p = new CinemaAudioProcessor(mode);
        p.configure(rate, channels, C.ENCODING_PCM_16BIT);
        p.setLocalProcessing(true);
        return p;
    }

    private ByteBuffer feed(CinemaAudioProcessor p, int count, int... samples) {
        ByteBuffer b = ByteBuffer.allocateDirect(count * samples.length * 2).order(ByteOrder.nativeOrder());
        for (int i = 0; i < count; i++) {
            for (int s : samples) b.putShort((short) s);
        }
        b.flip();
        p.queueInput(b);
        assertFalse(b.hasRemaining());
        ByteBuffer output = p.getOutput();
        assertEquals(b.limit(), output.remaining());
        return output;
    }

    @Test public void reducesSustainedActionWithoutBoostingQuietPassages() {
        for (int rate : new int[]{44100, 48000}) {
            CinemaAudioProcessor cinema = processor(1, 1, rate);
            CinemaAudioProcessor night = processor(2, 1, rate);
            assertEquals(900, feed(night, rate, 900).getShort(2 * rate - 2));
            int a = feed(cinema, rate, 16384).getShort(2 * rate - 2);
            int b = feed(night, rate, 16384).getShort(2 * rate - 2);
            assertEquals(8221, a, 10);
            assertEquals(4125, b, 10);
            assertEquals(0, feed(night, rate * 4, 0).getShort());
            assertEquals(900, feed(night, 1, 900).getShort(), 1);
        }
    }

    @Test public void limitsNegativeFullScaleWithoutShiftingStereoImage() {
        ByteBuffer samples = feed(processor(1, 2, 48000), 1, -32768, 16384);
        assertEquals(-29204, samples.getShort());
        assertEquals(14602, samples.getShort());
    }

    @Test public void bypassesDrcAndUnsupportedFormats() {
        CinemaAudioProcessor p = processor(2, 2, 48000);
        p.setLocalProcessing(false);
        ByteBuffer samples = feed(p, 1, -32768, 32767);
        assertEquals(-32768, samples.getShort());
        assertEquals(32767, samples.getShort());
        p.configure(48000, 6, C.ENCODING_PCM_16BIT);
        assertFalse(p.isActive());
        p.configure(48000, 2, C.ENCODING_PCM_FLOAT);
        assertFalse(p.isActive());
        assertFalse(processor(0, 2, 48000).isActive());
        assertFalse(processor(99, 1, 48000).isActive());
    }

    @Test public void noFrameLossOrStateLeakOnFlushAndSeek() {
        CinemaAudioProcessor p = processor(2, 1, 48000);
        feed(p, 48000, 24000);
        p.queueEndOfStream();
        assertTrue(p.isEnded());
        p.flush();
        assertEquals(1500, feed(p, 1, 1500).getShort());
        p.reset();
        assertFalse(p.isActive());
    }

    @Test public void gainIsIndependentOfBufferSize() {
        CinemaAudioProcessor p = processor(1, 2, 44100);
        ByteBuffer whole = feed(processor(1, 2, 44100), 1700, 24000, -3000);
        for (int i = 0; i < 100; i++) {
            ByteBuffer part = feed(p, 17, 24000, -3000);
            while (part.hasRemaining()) assertEquals(whole.getShort(), part.getShort());
        }
        assertFalse(whole.hasRemaining());
    }
}
