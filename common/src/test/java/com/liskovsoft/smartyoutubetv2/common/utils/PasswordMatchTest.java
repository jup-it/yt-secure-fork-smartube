package com.liskovsoft.smartyoutubetv2.common.utils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class PasswordMatchTest {
    @Test
    public void configuredPasswordCannotBeBypassed() {
        assertTrue(Utils.passwordMatch("test-passphrase", "test-passphrase"));
        assertFalse(Utils.passwordMatch("test-passphrase", "smarttube"));
        assertFalse(Utils.passwordMatch("test-passphrase", "SMARTTUBE"));
        assertFalse(Utils.passwordMatch("test-passphrase", null));
    }

    @Test
    public void unconfiguredPasswordDoesNotBlockAccess() {
        assertTrue(Utils.passwordMatch(null, null));
    }
}
