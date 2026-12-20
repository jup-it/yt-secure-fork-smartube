package com.liskovsoft.sharedutils.security;

import okhttp3.OkHttpClient;
import org.junit.Before;
import org.junit.Test;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSession;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class OkHttpSecurityTest {
    private final HostnameVerifier verifier = new OkHttpClient().hostnameVerifier();
    private SSLSession session;

    @Before
    public void loadCertificate() throws Exception {
        // Public test certificate with the DNS subject alternative name k.example.test.
        Certificate certificate;
        try (InputStream in = getClass().getResourceAsStream("/security/okhttp-hostname.cer")) {
            assertNotNull(in);
            certificate = CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
        session = (SSLSession) Proxy.newProxyInstance(SSLSession.class.getClassLoader(),
                new Class<?>[]{SSLSession.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getPeerCertificates")) {
                        return new Certificate[]{certificate};
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    public void unicodeKelvinSignCannotMatchAsciiCertificate() {
        assertFalse(verifier.verify("\u212A.example.test", session));
    }

    @Test
    public void asciiHostnamesAreMatchedCaseInsensitively() {
        assertTrue(verifier.verify("k.example.test", session));
        assertTrue(verifier.verify("K.EXAMPLE.TEST", session));
    }

    @Test
    public void wrongDomainIsRejected() {
        assertFalse(verifier.verify("other.example.test", session));
    }
}
