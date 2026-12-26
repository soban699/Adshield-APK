package com.adshield.browser;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * System-wide ad & tracker blocking. A local VPN captures only DNS lookups (one fake DNS server address is
 * routed into the tunnel); ad/tracker domains get "not found", everything else is forwarded to a real resolver.
 * No traffic content is read or sent anywhere.
 */
public class AdVpnService extends VpnService {
    static final String STOP = "com.adshield.browser.STOP";
    static volatile boolean running;
    
    private static final String[] UPSTREAM = {"1.1.1.1", "8.8.8.8"};

    private volatile boolean alive;
    private ParcelFileDescriptor tun;
    private Thread thread;
    private ExecutorService pool;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) { stopVpn(); stopSelf(); return START_NOT_STICKY; }
        if (thread == null) {
            alive = true;
            thread = new Thread(this::run, "adshield-dns");
            thread.start();
        }
        return START_STICKY;
    }

    private void run() {
        SharedPreferences prefs = getSharedPreferences("adshield", MODE_PRIVATE);
        Stats.load(prefs);
        AdBlocker blocker = new AdBlocker(this);
        try {
            Builder b = new Builder().setSession("AdShield").setBlocking(true).setMtu(1500)
                    .addAddress("10.111.222.1", 32).addDnsServer("10.111.222.2").addRoute("10.111.222.2", 32);
            try { b.addDisallowedApplication(getPackageName()); } catch (Exception ignored) { }
            tun = b.establish();
            if (tun == null) return;
            running = true;
            pool = Executors.newFixedThreadPool(8);
            FileInputStream in = new FileInputStream(tun.getFileDescriptor());
            FileOutputStream out = new FileOutputStream(tun.getFileDescriptor());
            byte[] buf = new byte[32767];
            int sinceSave = 0;
            while (alive) {
                int n = in.read(buf);
                if (n <= 0) continue;
                byte[] pkt = Arrays.copyOf(buf, n);
                handle(pkt, blocker, out);
                if (++sinceSave >= 25) { sinceSave = 0; Stats.save(prefs); }
            }
        } catch (Exception ignored) {
        } finally {
            Stats.save(prefs);
            stopVpn();
        }
    }

    private void handle(byte[] p, AdBlocker blocker, FileOutputStream out) {
        if (p.length < 28 || (p[0] >> 4) != 4 || p[9] != 17) return;
        int ihl = (p[0] & 0xF) * 4;
        if (p.length < ihl + 8 + 12) return;
        int dstPort = ((p[ihl + 2] & 0xFF) << 8) | (p[ihl + 3] & 0xFF);
        if (dstPort != 53) return;
        int off = ihl + 8;
        byte[] dns = Arrays.copyOfRange(p, off, p.length);
        // question name
        StringBuilder name = new StringBuilder();
        int q = 12;
        while (q < dns.length) {
            int len = dns[q] & 0xFF;
            if (len == 0) break;
            if (len >= 0xC0 || q + 1 + len > dns.length) return;
            if (name.length() > 0) name.append('.');
            name.append(new String(dns, q + 1, len));
            q += 1 + len;
        }
        int qEnd = q + 1 + 4;
        if (qEnd > dns.length) return;
        String host = name.toString();
        Stats.total.incrementAndGet();
        byte[] srcIp = Arrays.copyOfRange(p, 12, 16), dstIp = Arrays.copyOfRange(p, 16, 20);
        byte[] sport = {p[ihl], p[ihl + 1]};
        if (!host.isEmpty() && blocker.blockHost(host)) {
            Stats.blocked.incrementAndGet();
            Stats.addRecent(host.toLowerCase());
            byte[] r = Arrays.copyOf(dns, qEnd);
            r[2] = (byte) 0x81; r[3] = (byte) 0x83;           // response, recursion, NXDOMAIN
            r[4] = 0; r[5] = 1; r[6] = r[7] = r[8] = r[9] = r[10] = r[11] = 0;
            reply(out, dstIp, srcIp, sport, r);
            return;
        }
        pool.execute(() -> {
            try (DatagramSocket s = new DatagramSocket()) {
                protect(s);
                s.setSoTimeout(3000);
                for (String up : UPSTREAM) {
                    try {
                        s.send(new DatagramPacket(dns, dns.length, InetAddress.getByName(up), 53));
                        byte[] rb = new byte[4096];
                        DatagramPacket rp = new DatagramPacket(rb, rb.length);
                        s.receive(rp);
                        reply(out, dstIp, srcIp, sport, Arrays.copyOf(rb, rp.getLength()));
                        return;
                    } catch (SocketTimeoutException ignored) { }
                }
            } catch (Exception ignored) { }
        });
    }

    /** Wrap a DNS payload in UDP/IPv4 and write it back into the tunnel. */
    private void reply(FileOutputStream out, byte[] src, byte[] dst, byte[] dport, byte[] dns) {
        int total = 20 + 8 + dns.length;
        byte[] r = new byte[total];
        r[0] = 0x45; r[2] = (byte) (total >> 8); r[3] = (byte) total; r[6] = 0x40; r[8] = 64; r[9] = 17;
        System.arraycopy(src, 0, r, 12, 4);
        System.arraycopy(dst, 0, r, 16, 4);
        int sum = 0;
        for (int i = 0; i < 20; i += 2) sum += ((r[i] & 0xFF) << 8) | (r[i + 1] & 0xFF);
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        sum = ~sum & 0xFFFF;
        r[10] = (byte) (sum >> 8); r[11] = (byte) sum;
        r[20] = 0; r[21] = 53; r[22] = dport[0]; r[23] = dport[1];
        int ul = 8 + dns.length;
        r[24] = (byte) (ul >> 8); r[25] = (byte) ul;
        System.arraycopy(dns, 0, r, 28, dns.length);
        try { synchronized (out) { out.write(r); } } catch (Exception ignored) { }
    }

    private void stopVpn() {
        alive = false;
        running = false;
        try { if (pool != null) pool.shutdownNow(); } catch (Exception ignored) { }
        try { if (tun != null) tun.close(); } catch (Exception ignored) { }
        tun = null;
        thread = null;
    }

    @Override public void onRevoke() { stopVpn(); stopSelf(); }
    @Override public void onDestroy() { stopVpn(); super.onDestroy(); }
}
