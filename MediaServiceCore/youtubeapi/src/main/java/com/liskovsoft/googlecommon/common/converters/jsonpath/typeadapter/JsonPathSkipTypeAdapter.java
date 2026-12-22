package com.liskovsoft.googlecommon.common.converters.jsonpath.typeadapter;

import com.jayway.jsonpath.ParseContext;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Type;

public class JsonPathSkipTypeAdapter<T> extends JsonPathTypeAdapter<T> {
    public JsonPathSkipTypeAdapter(ParseContext parser, Class<?> type) {
        super(parser, type);
    }

    public JsonPathSkipTypeAdapter(ParseContext parser, Type type) {
        super(parser, type);
    }

    @Override
    protected InputStream process(InputStream is) {
        // Skip the prefix without allocating a string or re-encoding the JSON body.
        BufferedInputStream input = new BufferedInputStream(is);
        try {
            int next;
            while ((next = input.read()) != -1) {
                if (next == '\n') break;
                if (next == '\r') {
                    input.mark(1);
                    if (input.read() != '\n') input.reset();
                    break;
                }
            }
            return input;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
