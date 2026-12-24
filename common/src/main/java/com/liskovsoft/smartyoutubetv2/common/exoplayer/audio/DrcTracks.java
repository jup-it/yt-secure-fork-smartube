package com.liskovsoft.smartyoutubetv2.common.exoplayer.audio;

import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorUtil;
import java.util.Objects;

/** DASH may use an ID suffix, while SABR can expose a flag on the same itag. */
public final class DrcTracks {
    private DrcTracks() {}

    public static boolean processed(Format format) {
        return TrackSelectorUtil.isDrc(format) || TrackSelectorUtil.isVb(format);
    }

    // Lower is better. A saved variant wins, otherwise prefer plain over DRC, then VB.
    public static int preference(Format requested, Format candidate) {
        boolean vb = TrackSelectorUtil.isVb(candidate);
        boolean drc = TrackSelectorUtil.isDrc(candidate);
        return (vb == TrackSelectorUtil.isVb(requested) ? 0 : 2)
                + (drc == TrackSelectorUtil.isDrc(requested) ? 0 : 1);
    }

    public static boolean isCompanion(Format original, Format candidate) {
        if (original == null || original.id == null || candidate == null ||
                processed(original) || TrackSelectorUtil.isVb(candidate) || !TrackSelectorUtil.isDrc(candidate)) {
            return false;
        }
        return (original.id.equals(candidate.id) || (original.id + "-drc").equals(candidate.id))
                && Objects.equals(original.language, candidate.language)
                && Objects.equals(original.label, candidate.label)
                && Objects.equals(original.codecs, candidate.codecs)
                && Objects.equals(original.sampleMimeType, candidate.sampleMimeType)
                && original.channelCount == candidate.channelCount
                && original.sampleRate == candidate.sampleRate
                && original.roleFlags == candidate.roleFlags
                && original.selectionFlags == candidate.selectionFlags;
    }
}
