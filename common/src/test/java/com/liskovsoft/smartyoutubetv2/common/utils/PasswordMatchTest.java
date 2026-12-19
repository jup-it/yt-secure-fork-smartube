package com.liskovsoft.smartyoutubetv2.common.utils;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PasswordMatchTest {
    @Test
    public void configuredPasswordCannotBeBypassed() {
        assertTrue(PasswordMatcher.matches("test-passphrase", "test-passphrase"));
        assertFalse(PasswordMatcher.matches("test-passphrase", "smarttube"));
        assertFalse(PasswordMatcher.matches("test-passphrase", "SMARTTUBE"));
        assertFalse(PasswordMatcher.matches("test-passphrase", null));
    }

    @Test
    public void unconfiguredPasswordDoesNotBlockAccess() {
        assertTrue(PasswordMatcher.matches(null, null));
    }
}
