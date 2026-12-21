package com.liskovsoft.youtubeapi.formatbuilders.utils;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.sharedutils.helpers.Helpers;


public class MediaFormatUtils {
    public static final String MIME_WEBM_AUDIO = "audio/webm";
    public static final String MIME_WEBM_VIDEO = "video/webm";
    public static final String MIME_MP4_AUDIO = "audio/mp4";
    public static final String MIME_MP4_VIDEO = "video/mp4";

    public static boolean isDash(MediaFormat format) {
        if (format.getITag() == null) {
            return false;
        }

        if (format.getGlobalSegmentList() != null) {
            return true;
        }

        String id = format.getITag();

        return Helpers.isDash(id);
    }

    public static boolean checkMediaUrl(MediaFormat format) {
        return format != null && format.getUrl() != null;
    }

    public static String extractMimeType(MediaFormat format) {
        if (format.getGlobalSegmentList() != null) {
            return format.getMimeType();
        }

        String codecs = extractCodecs(format);

        if (codecs.startsWith("vorbis") ||
                codecs.startsWith("opus")) {
            return MIME_WEBM_AUDIO;
        }

        if (codecs.startsWith("vp9") ||
                codecs.startsWith("vp09")) {
            return MIME_WEBM_VIDEO;
        }

        if (codecs.startsWith("mp4a") ||
                codecs.startsWith("ec-3") ||
                codecs.startsWith("ac-3")) {
            return MIME_MP4_AUDIO;
        }

        if (codecs.startsWith("avc") ||
                codecs.startsWith("av01")) {
            return MIME_MP4_VIDEO;
        }

        return null;
    }

    public static String extractCodecs(MediaFormat format) {
        // input example: video/mp4;+codecs="avc1.640033"
        String mimeType = format.getMimeType();
        if (mimeType == null) return "";
        String prefix = "codecs=\"";
        int start = mimeType.lastIndexOf(prefix);
        if (start < 0) return "";
        start += prefix.length();
        int end = mimeType.indexOf('"', start);
        return end < start ? "" : mimeType.substring(start, end);
    }

    public static boolean isLiveMedia(MediaFormat format) {
        return isLiveMedia(format.getUrl());
    }

    public static boolean isLiveMedia(String url) {
        return url.contains("live=1") || url.contains("yt_live_broadcast");
    }

    public static boolean isAudio(String mimeType) {
        return Helpers.startsWith(mimeType, "audio");
    }

    public static boolean isVideo(String mimeType) {
        return Helpers.startsWith(mimeType, "video");
    }
}
