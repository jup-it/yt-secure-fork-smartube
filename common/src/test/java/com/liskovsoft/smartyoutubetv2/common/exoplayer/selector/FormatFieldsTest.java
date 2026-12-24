package com.liskovsoft.smartyoutubetv2.common.exoplayer.selector;
import org.junit.Test;
import static org.junit.Assert.*;
public class FormatFieldsTest {
    @Test public void oldPreferences() {
        String base = "1,1,140,mp4a,0,0,0,es,false";
        assertEquals("-1", FormatFields.parse(base)[9]);
        assertEquals("false", FormatFields.parse(base)[11]);
        assertEquals("false", FormatFields.parse(base + ",128000")[10]);
        assertEquals("true", FormatFields.parse(base + ",128000,true")[10]);
        assertEquals("false", FormatFields.parse(base + ",128000,true")[11]);
        assertEquals("true", FormatFields.parse(base + ",128000,false,true")[11]);
        assertNull(FormatFields.parse(base + ",1,false,true,extra"));
        assertNull(FormatFields.parse("broken"));
    }
}
