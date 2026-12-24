package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;

import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Minimal DIAL server (http://www.dial-multiscreen.org) that makes the app show up in the cast dialog of
 * YouTube senders on the same network, the way smart TVs do.
 *
 * <p>The sender finds us with an SSDP M-SEARCH for {@link #DIAL_ST}, reads the device description
 * (which carries the {@code Application-URL} header) and the state of the "YouTube" app, and launches it with
 * {@code POST /apps/YouTube} and a body of {@code pairingCode=...&theme=cl&dialLaunch=watch|browse}.
 * We register that pairing code for our lounge screen, after which the sender controls us through the lounge
 * session the app already listens to for "Link with TV code".
 */
public class DialServer {
    private static final String TAG = DialServer.class.getSimpleName();
    private static final String SSDP_ADDRESS = "239.255.255.250";
    private static final int SSDP_PORT = 1900;
    private static final String DIAL_ST = "urn:dial-multiscreen-org:service:dial:1";
    private static final String APP_NAME = "YouTube";
    private static final int HTTP_PORT = 8090;
    private static final int MAX_BODY_SIZE = 16 * 1024;
    private static final int MAX_HEADER_SIZE = 16 * 1024;
    private static final int MAX_PAIRING_CODE_SIZE = 256;
    private static final int REQUEST_TIMEOUT_MS = 10_000;
    private static DialServer sInstance;

    private final Context mContext;
    private final String mUdn;
    private final String mFriendlyName;
    private final RemoteControlService mRemoteControlService;
    private final BooleanSupplier mConsumePairingPermission;
    private final Runnable mOnLaunch;
    private final Semaphore mClientSlots = new Semaphore(4);
    private final Semaphore mPairingSlot = new Semaphore(1);
    private WifiManager.MulticastLock mMulticastLock;
    private volatile MulticastSocket mSsdpSocket;
    private volatile ServerSocket mHttpSocket;
    private volatile boolean mRunning;
    private volatile boolean mAppRunning;

    public interface Factory {
        DialServer create();
    }

    public DialServer(Context context, String udn, String friendlyName, RemoteControlService remoteControlService,
                      BooleanSupplier consumePairingPermission, Runnable onLaunch) {
        mContext = context.getApplicationContext();
        mUdn = udn;
        mFriendlyName = friendlyName;
        mRemoteControlService = remoteControlService;
        mConsumePairingPermission = consumePairingPermission;
        mOnLaunch = onLaunch;
    }

    public static synchronized void startStop(boolean enable, Factory factory) {
        if (enable && sInstance == null) {
            sInstance = factory.create();
            sInstance.start();
        } else if (!enable && sInstance != null) {
            sInstance.stop();
            sInstance = null;
        }
    }

    private void start() {
        mRunning = true;

        WifiManager wifiManager = (WifiManager) mContext.getSystemService(Context.WIFI_SERVICE);
        if (wifiManager != null) {
            mMulticastLock = wifiManager.createMulticastLock(TAG);
            mMulticastLock.setReferenceCounted(false);
            mMulticastLock.acquire();
        }

        Thread httpThread = new Thread(this::runHttp, "DialHttp");
        httpThread.setDaemon(true);
        httpThread.start();

        Thread ssdpThread = new Thread(this::runSsdp, "DialSsdp");
        ssdpThread.setDaemon(true);
        ssdpThread.start();
    }

    private void stop() {
        mRunning = false;
        closeQuietly(mSsdpSocket);
        ServerSocket http = mHttpSocket;
        if (http != null) {
            try {
                http.close();
            } catch (IOException ignored) {
            }
        }
        if (mMulticastLock != null && mMulticastLock.isHeld()) {
            mMulticastLock.release();
        }
    }

    // SSDP

    private void runSsdp() {
        while (mRunning) {
            ServerSocket http = mHttpSocket;
            if (isListening(http)) {
                try {
                    listenForSearches(http);
                } catch (IOException e) {
                    if (mRunning) Log.e(TAG, "SSDP listener unavailable");
                }
            }
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    static boolean isListening(ServerSocket http) {
        return http != null && http.isBound() && !http.isClosed();
    }

    private void listenForSearches(ServerSocket http) throws IOException {
        InetAddress localAddress = http.getInetAddress();
        if (localAddress == null) return;
        // The system default multicast route can differ from the selected HTTP LAN.
        NetworkInterface lan = NetworkInterface.getByInetAddress(localAddress);
        if (lan == null) return;
        try (MulticastSocket socket = new MulticastSocket(null)) {
            mSsdpSocket = socket;
            if (!mRunning) return;
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(SSDP_PORT));
            socket.joinGroup(new InetSocketAddress(InetAddress.getByName(SSDP_ADDRESS), SSDP_PORT), lan);
            socket.setSoTimeout(1_000);
            Log.d(TAG, "SSDP listening");

            byte[] buffer = new byte[2048];
            while (mRunning && isListening(http)) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException ignored) {
                    continue; // Rejoin when HTTP rebinds after a network change.
                }
                if (!mRunning || !isListening(http)) return;
                if (findLocalAddress(packet.getAddress(), localAddress) == null) continue;
                String request = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                if (!request.startsWith("M-SEARCH")) {
                    continue;
                }
                String st = getHeader(request, "ST");
                if (!DIAL_ST.equals(st) && !"ssdp:all".equals(st)) {
                    continue;
                }
                answerSearch(packet.getAddress(), packet.getPort(), localAddress);
            }
        } finally {
            mSsdpSocket = null;
        }
    }

    private void answerSearch(InetAddress address, int port, InetAddress localAddress) throws UnsupportedEncodingException {
        String ip = localAddress.getHostAddress();
        String response = "HTTP/1.1 200 OK\r\n" +
                "CACHE-CONTROL: max-age=1800\r\n" +
                "EXT:\r\n" +
                "LOCATION: http://" + ip + ":" + HTTP_PORT + "/dd.xml\r\n" +
                "SERVER: Linux/" + Build.VERSION.RELEASE + " UPnP/1.0 SmartTube/1.0\r\n" +
                "ST: " + DIAL_ST + "\r\n" +
                "USN: uuid:" + mUdn + "::" + DIAL_ST + "\r\n" +
                "BOOTID.UPNP.ORG: 1\r\n" +
                "\r\n";
        byte[] data = response.getBytes("UTF-8");
        try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress(localAddress, 0))) {
            socket.send(new DatagramPacket(data, data.length, address, port));
        } catch (IOException e) {
            Log.e(TAG, "SSDP reply failed: %s", e.getMessage());
        }
    }

    // HTTP

    private void runHttp() {
        while (mRunning) {
            InetAddress address = findLocalAddress(null, null);
            if (address != null) {
                try (ServerSocket server = new ServerSocket()) {
                    mHttpSocket = server;
                    if (!mRunning) return;
                    server.setReuseAddress(true);
                    server.bind(new InetSocketAddress(address, HTTP_PORT));
                    server.setSoTimeout(1_000);
                    Log.d(TAG, "DIAL HTTP listening on local interface");
                    while (mRunning && address.equals(findLocalAddress(null, null))) {
                        try {
                            acceptLocalClient(server);
                        } catch (SocketTimeoutException ignored) {
                            // Recheck the selected interface after a network change.
                        }
                    }
                } catch (IOException e) {
                    if (mRunning) Log.e(TAG, "DIAL HTTP listener unavailable");
                } finally {
                    mHttpSocket = null;
                }
            }
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void acceptLocalClient(ServerSocket server) throws IOException {
        Socket client = server.accept();
        InetAddress localAddress = findLocalAddress(client.getInetAddress(), client.getLocalAddress());
        if (localAddress == null || !mClientSlots.tryAcquire()) {
            client.close();
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                handle(client, localAddress);
            } finally {
                mClientSlots.release();
            }
        }, "DialClient");
        thread.setDaemon(true);
        thread.start();
    }

    private void handle(Socket client, InetAddress localAddress) {
        try (Socket socket = client) {
            socket.setSoTimeout(REQUEST_TIMEOUT_MS);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REQUEST_TIMEOUT_MS);
            String requestLine = readRequestLine(in, MAX_HEADER_SIZE, deadline);
            String[] parts = requestLine.split(" ");
            if (!mRunning || parts.length != 3 || !("HTTP/1.1".equals(parts[2]) || "HTTP/1.0".equals(parts[2]))) {
                return;
            }
            String method = parts[0];
            String path = parts[1];
            int contentLength = 0;
            boolean hasContentLength = false;
            String host = null;
            String origin = null;
            int remainingHeaders = MAX_HEADER_SIZE - requestLine.length() - 2;
            String line;
            while (!(line = readRequestLine(in, remainingHeaders, deadline)).isEmpty()) {
                remainingHeaders -= line.length() + 2;
                int colon = line.indexOf(':');
                if (colon <= 0) throw new IOException("Invalid DIAL header");
                String name = line.substring(0, colon).trim();
                if (name.equalsIgnoreCase("Host")) {
                    if (host != null) throw new IOException("Duplicate Host");
                    host = line.substring(colon + 1).trim();
                }
                if (name.equalsIgnoreCase("Origin")) {
                    if (origin != null) throw new IOException("Duplicate Origin");
                    origin = line.substring(colon + 1).trim();
                }
                if (name.equalsIgnoreCase("Transfer-Encoding")) throw new IOException("Unsupported transfer encoding");
                if (name.equalsIgnoreCase("Content-Length")) {
                    if (hasContentLength) throw new IOException("Duplicate Content-Length");
                    hasContentLength = true;
                    try {
                        contentLength = Integer.parseInt(line.substring(colon + 1).trim());
                    } catch (NumberFormatException e) {
                        throw new IOException("Invalid Content-Length");
                    }
                    if (contentLength < 0 || contentLength > MAX_BODY_SIZE) throw new IOException("Invalid body size");
                }
            }
            // Reject foreign authorities before reading the body or consuming pairing permission.
            if (!acceptsAuthority(localAddress, parts[2], host) ||
                    ("POST".equals(method) && !acceptsLaunchOrigin(origin))) {
                respond(socket.getOutputStream(), "403 Forbidden", null, null, null);
                return;
            }
            byte[] body = new byte[contentLength];
            for (int read = 0; read < body.length;) {
                if (System.nanoTime() - deadline >= 0) throw new IOException("Request timed out");
                int count = in.read(body, read, body.length - read);
                if (count < 0) throw new IOException("Incomplete body");
                read += count;
            }

            if (!mRunning) return;
            OutputStream out = socket.getOutputStream();
            String ip = localAddress.getHostAddress();
            String base = "http://" + ip + ":" + HTTP_PORT;
            String appPath = "/apps/" + APP_NAME;

            if ("GET".equals(method) && stripSlash(path).equals("/dd.xml")) {
                respond(out, "200 OK", "text/xml; charset=utf-8", deviceDescription(),
                        Collections.singletonMap("Application-URL", base + "/apps/"));
            } else if ("GET".equals(method) && stripSlash(path).equals(appPath)) {
                respond(out, "200 OK", "text/xml; charset=utf-8", appStatus(), null);
            } else if ("POST".equals(method) && stripSlash(path).equals(appPath)) {
                String pairingCode = parseForm(new String(body, StandardCharsets.UTF_8)).get("pairingCode");
                if (!isValidPairingCode(pairingCode)) {
                    respond(out, "400 Bad Request", null, null, null);
                } else if (!mPairingSlot.tryAcquire()) {
                    respond(out, "503 Service Unavailable", null, null, null);
                } else {
                    try {
                        if (mConsumePairingPermission.getAsBoolean()) {
                            respond(out, "201 Created", null, null, Collections.singletonMap("Location", base + appPath + "/run"));
                            socket.close();
                            onLaunch(pairingCode);
                        } else {
                            respond(out, "403 Forbidden", null, null, null);
                        }
                    } finally {
                        mPairingSlot.release();
                    }
                }
            } else if ("DELETE".equals(method) && stripSlash(path).equals(appPath + "/run")) {
                respond(out, "405 Method Not Allowed", null, null, null);
            } else {
                respond(out, "404 Not Found", null, null, null);
            }
        } catch (IOException | RuntimeException e) {
            Log.d(TAG, "DIAL request failed");
        }
    }

    static boolean acceptsAuthority(InetAddress address, String version, String host) {
        if (host == null) return "HTTP/1.0".equals(version);
        return (address.getHostAddress() + ":" + HTTP_PORT).equals(host);
    }

    static boolean acceptsLaunchOrigin(String origin) {
        // Legacy native senders omit Origin. Package origins do not authenticate the sender.
        return origin == null || origin.matches("package:[A-Za-z0-9._-]{1,255}") ||
                "https://www.youtube.com".equalsIgnoreCase(origin) ||
                "https://m.youtube.com".equalsIgnoreCase(origin) ||
                "https://music.youtube.com".equalsIgnoreCase(origin);
    }

    private void onLaunch(String pairingCode) {
        if (!mRunning) return;
        boolean paired = mRemoteControlService.registerPairingCode(pairingCode);
        if (paired && mRunning) {
            mAppRunning = true;
            if (mOnLaunch != null) {
                mOnLaunch.run();
            }
        }
    }

    static boolean isValidPairingCode(String code) {
        if (code == null || code.isEmpty() || code.length() > MAX_PAIRING_CODE_SIZE) return false;
        for (int i = 0; i < code.length(); i++) {
            char ch = code.charAt(i);
            if (ch <= ' ' || ch >= 127) return false;
        }
        return true;
    }

    static String readRequestLine(InputStream in, int limit, long deadline) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (line.size() < limit) {
            if (System.nanoTime() - deadline >= 0) throw new IOException("Request timed out");
            int ch = in.read();
            if (ch < 0) throw new IOException("Incomplete request");
            if (ch == '\n') return new String(line.toByteArray(), StandardCharsets.US_ASCII);
            if (ch == '\r') {
                if (in.read() == '\n') return new String(line.toByteArray(), StandardCharsets.US_ASCII);
                throw new IOException("Invalid request line ending");
            }
            if (ch < 32 && ch != '\t' || ch >= 127) throw new IOException("Invalid request character");
            line.write(ch);
        }
        throw new IOException("Request headers too large");
    }

    private String deviceDescription() {
        return "<?xml version=\"1.0\"?>\n" +
                "<root xmlns=\"urn:schemas-upnp-org:device-1-0\">\n" +
                "  <specVersion><major>1</major><minor>0</minor></specVersion>\n" +
                "  <device>\n" +
                "    <deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType>\n" +
                "    <friendlyName>" + escapeXml(mFriendlyName) + "</friendlyName>\n" +
                "    <manufacturer>SmartTube</manufacturer>\n" +
                "    <modelName>" + escapeXml(Build.MODEL) + "</modelName>\n" +
                "    <UDN>uuid:" + mUdn + "</UDN>\n" +
                "  </device>\n" +
                "</root>";
    }

    private String appStatus() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<service xmlns=\"urn:dial-multiscreen-org:schemas:dial\" dialVer=\"1.7\">\n" +
                "  <name>" + APP_NAME + "</name>\n" +
                "  <options allowStop=\"false\"/>\n" +
                "  <state>" + (mAppRunning ? "running" : "stopped") + "</state>\n" +
                "</service>";
    }

    private static void respond(OutputStream out, String status, String contentType, String body, Map<String, String> headers) throws IOException {
        byte[] data = body != null ? body.getBytes("UTF-8") : new byte[0];
        StringBuilder head = new StringBuilder("HTTP/1.1 ").append(status).append("\r\n");
        if (headers != null) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                head.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
            }
        }
        if (contentType != null) {
            head.append("Content-Type: ").append(contentType).append("\r\n");
        }
        head.append("Content-Length: ").append(data.length).append("\r\n");
        head.append("Connection: close\r\n\r\n");
        out.write(head.toString().getBytes("UTF-8"));
        out.write(data);
        out.flush();
    }

    // Helpers

    private static String getHeader(String message, String name) {
        for (String line : message.split("\r\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase(name)) {
                return line.substring(colon + 1).trim();
            }
        }
        return null;
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> result = new HashMap<>();
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            try {
                result.put(URLDecoder.decode(pair.substring(0, eq), "UTF-8"), URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private static String stripSlash(String path) {
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        return path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    private static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static InetAddress findLocalAddress(InetAddress peer, InetAddress localAddress) {
        try {
            for (NetworkInterface networkInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isVirtual()) {
                    continue;
                }
                String name = networkInterface.getName().toLowerCase(Locale.ROOT);
                if (!name.startsWith("wlan") && !name.startsWith("eth")) {
                    continue;
                }
                for (InterfaceAddress interfaceAddress : networkInterface.getInterfaceAddresses()) {
                    InetAddress address = interfaceAddress.getAddress();
                    boolean privateAddress = address instanceof Inet4Address &&
                            (address.isSiteLocalAddress() || address.isLinkLocalAddress());
                    if (matchesInterface(localAddress, address) && privateAddress &&
                            (peer == null || isLocalPeer(peer, address, interfaceAddress.getNetworkPrefixLength()))) {
                        return address;
                    }
                }
            }
        } catch (SocketException e) {
            Log.e(TAG, "Can't get local address: %s", e.getMessage());
        }
        return null;
    }

    static boolean matchesInterface(InetAddress bound, InetAddress candidate) {
        return bound == null || bound.equals(candidate);
    }

    static boolean isLocalPeer(InetAddress peer, InetAddress localAddress, int prefixLength) {
        if (!(peer instanceof Inet4Address) || !(localAddress instanceof Inet4Address) ||
                prefixLength <= 0 || prefixLength >= 32 || peer.equals(localAddress) ||
                !(peer.isSiteLocalAddress() && localAddress.isSiteLocalAddress() ||
                        peer.isLinkLocalAddress() && localAddress.isLinkLocalAddress())) {
            return false;
        }
        byte[] peerBytes = peer.getAddress();
        byte[] localBytes = localAddress.getAddress();
        for (int i = 0; i < prefixLength; i += 8) {
            int mask = 0xff << Math.max(0, 8 - (prefixLength - i)) & 0xff;
            if ((peerBytes[i / 8] & mask) != (localBytes[i / 8] & mask)) return false;
        }
        return true;
    }

    private static void closeQuietly(DatagramSocket socket) {
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }
}
