package com.adshield.browser;

import android.content.SharedPreferences;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Shared counters between the VPN service and the dashboard. */
final class Stats {
    static final AtomicInteger total = new AtomicInteger(), blocked = new AtomicInteger();
    static final Set<String> allow = ConcurrentHashMap.newKeySet();
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static boolean loaded;

    static synchronized void load(SharedPreferences p) {
        if (loaded) return;
        loaded = true;
        total.set(p.getInt("dns_total", 0));
        blocked.set(p.getInt("dns_blocked", 0));
        allow.addAll(p.getStringSet("dns_allow", new HashSet<>()));
    }

    static void save(SharedPreferences p) {
        p.edit().putInt("dns_total", total.get()).putInt("dns_blocked", blocked.get())
                .putStringSet("dns_allow", new HashSet<>(allow)).apply();
    }

    static synchronized void addRecent(String host) {
        recent.remove(host);
        recent.addFirst(host);
        while (recent.size() > 40) recent.removeLast();
    }

    static synchronized String[] recent(int n) {
        return recent.stream().limit(n).toArray(String[]::new);
    }

    static synchronized void reset() { total.set(0); blocked.set(0); recent.clear(); }
}
