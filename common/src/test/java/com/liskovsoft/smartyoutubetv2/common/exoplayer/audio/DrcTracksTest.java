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

    @Test public void preservesTrackIdentityAndChannelLayout() {
        Format plain = audio("140", false, "es", 2, "mp4a");
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "en", 2, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "es", 6, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140", true, "es", 2, "opus")));
        assertFalse(DrcTracks.isCompanion(plain, audio("140-vb-drc", true, "es", 2, "mp4a")));
        assertFalse(DrcTracks.isCompanion(plain, null));
    }
}
