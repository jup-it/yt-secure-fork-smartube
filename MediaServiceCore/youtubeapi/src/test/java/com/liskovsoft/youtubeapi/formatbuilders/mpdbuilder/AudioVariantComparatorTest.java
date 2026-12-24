package com.liskovsoft.youtubeapi.formatbuilders.mpdbuilder;
import org.junit.Test;
import static org.junit.Assert.*;
public class AudioVariantComparatorTest {
    private com.liskovsoft.mediaserviceinterfaces.data.MediaFormat variant(boolean vb, boolean drc) {
        Class<com.liskovsoft.mediaserviceinterfaces.data.MediaFormat> type =
                com.liskovsoft.mediaserviceinterfaces.data.MediaFormat.class;
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getHeight": return 0;
                        case "isVb": return vb;
                        case "isDrc": return drc;
                        default: return null;
                    }
                }));
    }
    @Test public void tiedBitratesKeepAllVariants() {
        java.util.TreeSet<com.liskovsoft.mediaserviceinterfaces.data.MediaFormat> tracks =
                new java.util.TreeSet<>(new MediaFormatComparator());
        tracks.add(variant(true, false));
        tracks.add(variant(false, true));
        tracks.add(variant(false, false));
        assertEquals(3, tracks.size());
    }
}
