package com.liskovsoft.smartyoutubetv2.common.utils;

final class PasswordMatcher {
    private PasswordMatcher() {
    }

    static boolean matches(String configured, String typed) {
        return configured == null || configured.equals(typed);
    }
}
