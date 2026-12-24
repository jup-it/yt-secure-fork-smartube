package com.liskovsoft.smartyoutubetv2.common.exoplayer.selector;

import java.util.Arrays;

final class FormatFields {
    private FormatFields() {}

    static String[] parse(String spec) {
        String[] fields = spec.split(",", -1);
        if (fields.length < 9 || fields.length > 12) return null;
        String[] result = Arrays.copyOf(fields, 12);
        if (fields.length < 10) result[9] = "-1";
        if (fields.length < 11) result[10] = "false";
        if (fields.length < 12) result[11] = "false";
        return result;
    }
}
