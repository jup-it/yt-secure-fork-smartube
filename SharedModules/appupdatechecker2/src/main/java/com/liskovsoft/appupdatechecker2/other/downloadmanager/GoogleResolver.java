package com.liskovsoft.appupdatechecker2.other.downloadmanager;

import android.util.Log;

import com.liskovsoft.sharedutils.okhttp.PublicDnsResolver;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Dns;

/** Resolves IPv4 addresses through Google's authenticated HTTPS DNS endpoint. */
public class GoogleResolver {
    private static final String TAG = GoogleResolver.class.getSimpleName();
    private final Dns resolver = PublicDnsResolver.google(false);

    public List<InetAddress> resolve(String host) {
        List<InetAddress> addresses = new ArrayList<>();
        try {
            for (InetAddress address : resolver.lookup(host)) {
                if (address instanceof Inet4Address) {
                    addresses.add(address);
                }
            }
        } catch (UnknownHostException error) {
            Log.e(TAG, "DNS lookup failed", error);
        }
        return addresses;
    }
}
