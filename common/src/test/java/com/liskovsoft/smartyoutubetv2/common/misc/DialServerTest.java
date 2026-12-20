package com.liskovsoft.smartyoutubetv2.common.misc;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DialServerTest {
    @Test
    public void permitsOnlyPeersOnTheSamePrivateOrLinkLocalSubnet() throws Exception {
        assertTrue(DialServer.isLocalPeer(ip("192.168.5.20"), ip("192.168.5.10"), 24));
        assertTrue(DialServer.isLocalPeer(ip("10.0.1.20"), ip("10.0.0.10"), 23));
        assertTrue(DialServer.isLocalPeer(ip("169.254.2.20"), ip("169.254.1.10"), 16));
        assertFalse(DialServer.isLocalPeer(ip("192.168.6.20"), ip("192.168.5.10"), 24));
        assertFalse(DialServer.isLocalPeer(ip("10.0.2.20"), ip("10.0.0.10"), 23));
        assertFalse(DialServer.isLocalPeer(ip("192.168.5.10"), ip("192.168.5.10"), 24));
        assertFalse(DialServer.isLocalPeer(ip("192.168.5.20"), ip("192.168.5.10"), 0));
        assertFalse(DialServer.isLocalPeer(ip("203.0.113.11"), ip("203.0.113.10"), 24));
        assertFalse(DialServer.isLocalPeer(ip("127.0.0.2"), ip("127.0.0.1"), 8));
        assertFalse(DialServer.isLocalPeer(ip("::1"), ip("192.168.5.10"), 24));
    }

    @Test
    public void readsRequestLineAndRejectsOversizeOrIncompleteHeaders() throws Exception {
        assertEquals("GET /dd.xml HTTP/1.1", readLine("GET /dd.xml HTTP/1.1\r\n", 80));
        assertEquals("", readLine("\r\n", 2));
        expectInvalidLine("Too long\r\n", 4);
        expectInvalidLine("Incomplete", 80);
        expectInvalidLine("Invalid\rfollowing", 80);
    }

    @Test
    public void rejectsMissingAndMalformedPairingCodes() {
        assertTrue(DialServer.isValidPairingCode("abc-123_DEF"));
        assertFalse(DialServer.isValidPairingCode(null));
        assertFalse(DialServer.isValidPairingCode(""));
        assertFalse(DialServer.isValidPairingCode("abc\n123"));
        assertFalse(DialServer.isValidPairingCode("abc 123"));
        assertFalse(DialServer.isValidPairingCode(new String(new char[257]).replace('\0', 'x')));
    }

    private static InetAddress ip(String address) throws Exception {
        return InetAddress.getByName(address);
    }

    private static String readLine(String value, int limit) throws IOException {
        return DialServer.readRequestLine(new ByteArrayInputStream(value.getBytes(StandardCharsets.US_ASCII)),
                limit, System.nanoTime() + TimeUnit.SECONDS.toNanos(1));
    }

    private static void expectInvalidLine(String value, int limit) throws IOException {
        try {
            readLine(value, limit);
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Expected request rejection");
    }
}
