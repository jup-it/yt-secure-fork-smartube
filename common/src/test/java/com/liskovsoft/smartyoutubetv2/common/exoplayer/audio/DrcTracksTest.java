package com.liskovsoft.smartyoutubetv2.common.exoplayer.audio;

import com.google.android.exoplayer2.Format;
import org.junit.Test;
import static org.junit.Assert.*;

public class DrcTracksTest {
    private Format audio(String id, boolean drc, String language, int channels, String codec) {
        return Format.createAudioSampleFormat(id, "audio/mp4", codec, 128000, -1, channels,
                48000, null, null, 0, language, drc);
    }

    @Test public void acceptsFlagOrSuffixForSameRepresentation() {
        Format plain = audio("140", false, "es", 2, "mp4a");
        assertTrue(DrcTracks.isCompanion(plain, audio("140", true, "es", 2, "mp4a")));
        assertTrue(DrcTracks.isCompanion(plain, audio("140-drc", false, "es", 2, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, plain));
    }

    @Test public void voiceBoostIsOptInAndBypassesLocalCompression() {
        Format plain = audio("140", false, "es", 2, "mp4a");
        Format vb = Format.createAudioSampleFormat("140", "audio/mp4", "mp4a", 128000, -1, 2,
                48000, null, null, 0, "es", false, true);
        Format drc = audio("140", true, "es", 2, "mp4a");
        assertTrue(DrcTracks.preference(plain, plain) < DrcTracks.preference(plain, drc));
        assertTrue(DrcTracks.preference(plain, drc) < DrcTracks.preference(plain, vb));
        assertEquals(0, DrcTracks.preference(vb, vb));
        assertEquals(0, DrcTracks.preference(drc, drc));
        assertFalse(DrcTracks.isCompanion(vb, drc));
        assertTrue(DrcTracks.processed(vb));
        assertTrue(DrcTracks.processed(audio("140-vb", false, "es", 2, "mp4a")));
        assertFalse(DrcTracks.processed(plain));
        assertNotEquals(plain, vb);
        assertTrue(vb.copyWithBitrate(96000).isVb);
    }

    @Test public void preservesTrackIdentityAndChannelLayout() {
        Format plain = audio("140", false, "es", 2, "mp4a");
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "en", 2, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "es", 6, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "es", 2, "opus")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140-vb-drc", true, "es", 2, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, null));
    }
}
