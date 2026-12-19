package com.liskovsoft.youtubeapi.security;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.InvalidJsonException;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.spi.json.JsonSmartJsonProvider;

import net.minidev.json.parser.ParseException;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class JsonSmartSecurityTest {
    private static final Configuration CONFIGURATION = Configuration.builder()
            .jsonProvider(new JsonSmartJsonProvider())
            .build();

    @Test
    public void rejectsExcessiveArrayNesting() {
        assertDepthRejected(nested("[", "]"));
    }

    @Test
    public void rejectsExcessiveObjectNesting() {
        assertDepthRejected(nested("{\"item\":", "}"));
    }

    @Test
    public void normalJsonPathQueriesStillWork() {
        String title = JsonPath.using(CONFIGURATION)
                .parse("{\"items\":[{\"title\":\"YT Secure\"}]}")
                .read("$.items[0].title");
        assertEquals("YT Secure", title);
    }

    private static String nested(String open, String close) {
        StringBuilder input = new StringBuilder();
        for (int i = 0; i < 512; i++) input.append(open);
        input.append("null");
        for (int i = 0; i < 512; i++) input.append(close);
        return input.toString();
    }

    private static void assertDepthRejected(String input) {
        try {
            JsonPath.using(CONFIGURATION).parse(input);
            fail("Excessive JSON nesting must be rejected");
        } catch (InvalidJsonException expected) {
            assertTrue(expected.getCause() instanceof ParseException);
            ParseException cause = (ParseException) expected.getCause();
            assertEquals(ParseException.ERROR_UNEXPECTED_JSON_DEPTH, cause.getErrorType());
        }
    }
}
