package com.liskovsoft.smartyoutubetv2.common.exoplayer.audio;

import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorUtil;
import java.util.Objects;

/** DASH may use an ID suffix, while SABR can expose a flag on the same itag. */
public final class DrcTracks {
    private DrcTracks() {}

    public static boolean isCompanion(Format original, Format candidate) {
        if (original == null || original.id == null || candidate == null ||
                TrackSelectorUtil.isDrc(original) || !TrackSelectorUtil.isDrc(candidate)) {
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
