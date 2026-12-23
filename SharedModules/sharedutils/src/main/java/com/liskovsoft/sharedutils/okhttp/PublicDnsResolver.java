package com.liskovsoft.sharedutils.okhttp;

import androidx.annotation.NonNull;

import com.liskovsoft.sharedutils.BuildConfig;

import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.dnsoverhttps.DnsOverHttps;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Resolves through HTTPS and prefers reachable IPv6, retaining system DNS as a fallback. */
public class PublicDnsResolver implements Dns {
    private final Dns resolver;
    private final boolean systemFallback;

    private PublicDnsResolver(String url, boolean systemFallback, String... bootstrapAddresses) {
        this.systemFallback = systemFallback;
        HttpUrl endpoint = HttpUrl.get(url);
        if (!endpoint.isHttps()) throw new IllegalArgumentException("DNS endpoint must use HTTPS");
        List<InetAddress> addresses = new ArrayList<>();
        try {
            for (String address : bootstrapAddresses) {
                addresses.add(InetAddress.getByName(address));
            }
        } catch (UnknownHostException e) {
            throw new IllegalStateException("Invalid DNS bootstrap address", e);
        }

        OkHttpClient bootstrapClient = new OkHttpClient.Builder()
                .callTimeout(5, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        resolver = new DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url(endpoint)
                .bootstrapDnsHosts(addresses)
                .includeIPv6(true)
                .build();
    }

    @NonNull
    @Override
    public List<InetAddress> lookup(@NonNull String hostname) throws UnknownHostException {
        List<InetAddress> addresses;
        try {
            addresses = resolver.lookup(hostname);
        } catch (UnknownHostException error) {
            if (systemFallback) {
                return Dns.SYSTEM.lookup(hostname);
            }
            throw error;
        }

        if (addresses.isEmpty() && systemFallback) {
            return Dns.SYSTEM.lookup(hostname);
        }
        List<InetAddress> ipv6 = new ArrayList<>();
        List<InetAddress> ipv4 = new ArrayList<>();
        for (InetAddress address : addresses) {
            if (address instanceof Inet6Address) {
                ipv6.add(address);
            } else if (address instanceof Inet4Address) {
                ipv4.add(address);
            }
        }

        List<InetAddress> result = new ArrayList<>();
        if (isReachable(ipv6)) {
            result.addAll(ipv6);
            result.addAll(ipv4);
        } else {
            result.addAll(ipv4);
            result.addAll(ipv6);
        }
        return result;
    }

    private boolean isReachable(List<InetAddress> addresses) {
        if (addresses.isEmpty()) {
            return false;
        }
        try {
            return addresses.get(0).isReachable(500);
        } catch (IOException ignored) {
            return false;
        }
    }

    public static Dns google() {
        return google(true);
    }

    public static Dns google(boolean systemFallback) {
        // Public bootstrap addresses avoid a DNS lookup of the DoH server itself.
        // TLS authenticates the dns.google hostname using Android's trust store.
        return new PublicDnsResolver("https://dns.google/dns-query", systemFallback,
                BuildConfig.GOOGLE_DOH_ADDRESSES.split(","));
    }

    public static Dns cloudflare() {
        // Public bootstrap addresses for cloudflare-dns.com, authenticated by TLS.
        return new PublicDnsResolver("https://cloudflare-dns.com/dns-query", true,
                BuildConfig.CLOUDFLARE_DOH_ADDRESSES.split(","));
    }
}
