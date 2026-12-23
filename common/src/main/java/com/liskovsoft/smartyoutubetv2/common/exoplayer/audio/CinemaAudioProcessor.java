package com.liskovsoft.smartyoutubetv2.common.exoplayer.audio;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;

/** Linked PCM compressor with no lookahead or change to the number of frames. */
public final class CinemaAudioProcessor extends BaseAudioProcessor {
    public static final int OFF = 0;
    public static final int CINEMA = 1;
    public static final int NIGHT = 2;
    private static final double PEAK_LIMIT = 29204; // -1 dBFS, sample peak

    private final int mode;
    private final double threshold;
    private final double exponent;
    private volatile boolean localProcessing;
    private double attack;
    private double release;
    private double gain;
    private double power;
    private double target;
    private int window;
    private int frames;

    public CinemaAudioProcessor(int mode) {
        this.mode = validMode(mode);
        boolean night = mode == NIGHT;
        threshold = 32768 * Math.pow(10, (night ? -24 : -18) / 20.0);
        exponent = 1.0 - 1.0 / (night ? 3 : 2);
        onFlush();
    }

    public static int validMode(int value) {
        return value == CINEMA || value == NIGHT ? value : OFF;
    }

    /** Called on the player thread. State and PCM buffers belong to the audio thread. */
    public void setLocalProcessing(boolean enabled) {
        localProcessing = enabled;
    }

    @Override
    public boolean configure(int rate, int channels, int pcmEncoding) {
        boolean changed = setInputFormat(rate, channels, pcmEncoding);
        if (changed && isActive()) {
            window = Math.max(1, rate / 1000);
            attack = -Math.expm1(-1000.0 / rate / (mode == NIGHT ? 8 : 15));
            release = -Math.expm1(-1000.0 / rate / (mode == NIGHT ? 500 : 350));
            onFlush();
        }
        return changed;
    }

    @Override
    public boolean isActive() {
        return mode != OFF && sampleRateHz > 0 && encoding == C.ENCODING_PCM_16BIT
                && (channelCount == 1 || channelCount == 2);
    }

    @Override
    protected void onFlush() {
        gain = target = 1;
        frames = 0;
        power = 0;
    }

    @Override
    public void queueInput(ByteBuffer input) {
        ByteBuffer out = replaceOutputBuffer(input.remaining());
        if (!localProcessing || !isActive() || input.remaining() % (2 * channelCount) != 0) {
            onFlush();
            out.put(input);
        } else {
            while (input.hasRemaining()) {
                int left = input.getShort();
                int right = channelCount == 2 ? input.getShort() : left;
                int peak = Math.max(Math.abs(left), Math.abs(right));
                updateGain(peak);
                out.putShort((short) Math.round(left * gain));
                if (channelCount == 2) out.putShort((short) Math.round(right * gain));
            }
        }
        out.flip();
    }

    private void updateGain(int peak) {
        // One RMS estimate per millisecond, independent of decoder buffer boundaries.
        power += (double) peak * peak;
        if (++frames == window) {
            double rms = Math.sqrt(power / frames);
            target = rms > threshold ? Math.pow(threshold / rms, exponent) : 1;
            power = 0;
            frames = 0;
        }
        gain += (target - gain) * (target < gain ? attack : release);
        if (peak * gain > PEAK_LIMIT) gain = PEAK_LIMIT / peak;
    }
}
