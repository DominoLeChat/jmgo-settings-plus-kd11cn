package org.settingsplus.region;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.util.Log;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.feature.Notifications;

/**
 * Region Guard: lets the Chinese-market projector run outside mainland China without contacting the JMGO
 * cloud. A local VPN (no outside VPN server) that only routes three addresses: its own DNS server, a
 * local stand-in for the JMGO servers, and the firmware's direct region-check address. DNS questions
 * for sorstek.com (JMGO cloud) get the local stand-in; every other DNS question is passed to the normal
 * DNS servers unchanged. The stand-in answers the region checks with "allowed" and refuses everything
 * else. All other traffic never enters the VPN. Off by default; Android asks for consent once.
 */
public final class RegionGuard extends VpnService implements Runnable {
    static final String TAG = "SettingsPlus.region";
    static final String PREFS = "region_guard", KEY_ON = "enabled";
    static final AtomicLong DNS_LOCAL = new AtomicLong(), DNS_FORWARDED = new AtomicLong(), REGION_OK = new AtomicLong(), FILTERED = new AtomicLong();
    static volatile boolean running;
    static volatile String lastError;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ON, false); }

    /** Another app is set as Android's always-on VPN: Region Guard cannot run next to it. */
    static String otherAlwaysOn(Context c) {
        String app = Settings.Secure.getString(c.getContentResolver(), "always_on_vpn_app");
        return app != null && !app.isEmpty() && !app.equals(c.getPackageName()) ? app : null;
    }

    /** After boot / update: starts if enabled and consent was given. */
    public static void restore(Context c) {
        if (isEnabled(c) && VpnService.prepare(c) == null) Notifications.startForeground(c.getApplicationContext(), new Intent(c, RegionGuard.class));
    }

    static void stop(Context c) {
        c.startService(new Intent(c, RegionGuard.class).setAction("stop"));
    }

    // ---- settings page ----------------------------------------------------------------------------

    public static Page page() {
        Page p = new Page("region_guard", "Region Guard");
        p.intro("For projectors sold for mainland China and used elsewhere. Runs a local VPN on the projector (no outside VPN "
            + "server): the projector's region checks are answered \"allowed\" locally, and nothing else is sent to the JMGO "
            + "cloud (sorstek.com) while it runs. All other traffic is untouched. Off by default; Android asks you once to "
            + "allow the VPN. JMGO cloud features (online updates of the original apps, account) do not work while it is on.");
        Item t = new Item("region_guard", Item.Type.TOGGLE, "Region Guard");
        t.backend = new Item.Backend() {
            public int read(Context c) { return isEnabled(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                prefs(c).edit().putBoolean(KEY_ON, v != 0).apply();
                if (v == 0) { stop(c); return true; }
                if (VpnService.prepare(c) != null) {
                    c.startActivity(new Intent(c, Consent.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return true;
                }
                restore(c);
                return true;
            }
        };
        t.noVerify();
        t.guard = new Item.Guard() {
            public String check(Context c, int v) {
                String other = v != 0 ? otherAlwaysOn(c) : null;
                return other == null ? null : "Another VPN app (" + other + ") is set as always-on in Android settings. Turn that off first.";
            }
        };
        p.add(t);
        p.add(Catalog.info("region_guard_state", "Status", new Item.Info() {
            public String text(Context c) {
                StringBuilder b = new StringBuilder(running ? "Running" : isEnabled(c) ? "Not running (allow the VPN, or check Android VPN settings)" : "Off");
                b.append(" · region checks answered: ").append(REGION_OK.get())
                 .append(" · JMGO requests refused: ").append(FILTERED.get())
                 .append(" · DNS answered locally: ").append(DNS_LOCAL.get());
                if (lastError != null) b.append(" · last error: ").append(lastError);
                return b.toString();
            }
        }));
        p.add(Catalog.action("region_guard_vpn_settings", "Android VPN settings", new Item.Action() {
            public String run(Context c) {
                c.startActivity(new Intent("android.settings.VPN_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return null;
            }
        }));
        return p;
    }

    /** Shows Android's VPN consent dialog, then starts Region Guard if allowed. */
    public static final class Consent extends Activity {
        @Override protected void onCreate(Bundle b) {
            super.onCreate(b);
            Intent i = VpnService.prepare(this);
            if (i == null) { restore(this); finish(); return; }
            try { startActivityForResult(i, 1); } catch (RuntimeException e) { lastError = "VPN consent unavailable"; finish(); }
        }
        @Override protected void onActivityResult(int request, int result, Intent data) {
            if (result == RESULT_OK) restore(this);
            else { prefs(this).edit().putBoolean(KEY_ON, false).apply(); lastError = "VPN not allowed"; }
            finish();
        }
    }

    // ---- service ----------------------------------------------------------------------------------

    private ParcelFileDescriptor tun;
    private Thread thread;
    private ExecutorService dns;
    private FileOutputStream out;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) { shutdown(); stopSelf(); return START_NOT_STICKY; }
        startForeground(0x5247, Notifications.ongoing(this, "region_guard", "Region Guard", "Region Guard is on (local VPN)"));
        if (thread == null) {
            try {
                tun = new Builder().setSession("Settings+ Region Guard").setMtu(1500)
                    .addAddress(addr(Rules.SELF), 32).addDnsServer(addr(Rules.DNS))
                    .addRoute(addr(Rules.DNS), 32).addRoute(addr(Rules.SERVER), 32).addRoute(addr(Rules.DIRECT), 32)
                    .allowFamily(android.system.OsConstants.AF_INET6)
                    .setBlocking(true).establish();
            } catch (RuntimeException e) {
                tun = null; lastError = "VPN: " + e.getMessage();
            }
            if (tun == null) {
                if (lastError == null) lastError = "VPN not allowed or disabled";
                stopSelf();
                return START_NOT_STICKY;
            }
            lastError = null;
            out = new FileOutputStream(tun.getFileDescriptor());
            dns = new ThreadPoolExecutor(1, 4, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(64), new ThreadPoolExecutor.DiscardPolicy());
            thread = new Thread(this, "region-guard");
            thread.start();
        }
        return START_STICKY;
    }

    @Override public void onRevoke() { prefs(this).edit().putBoolean(KEY_ON, false).apply(); shutdown(); stopSelf(); }
    @Override public void onDestroy() { shutdown(); super.onDestroy(); }

    private synchronized void shutdown() {
        running = false;
        if (thread != null) thread.interrupt();
        thread = null;
        if (dns != null) dns.shutdownNow();
        dns = null;
        if (tun != null) { try { tun.close(); } catch (IOException ignored) { } }
        tun = null;
        stopForeground(true);
    }

    static String addr(byte[] a) { return (a[0] & 0xff) + "." + (a[1] & 0xff) + "." + (a[2] & 0xff) + "." + (a[3] & 0xff); }

    private void write(byte[] packet) {
        FileOutputStream o = out;
        if (o == null) return;
        synchronized (this) { try { o.write(packet); } catch (IOException e) { lastError = "TUN write: " + e.getMessage(); } }
    }

    @Override public void run() {
        running = true;
        ParcelFileDescriptor t = tun;
        Tcp tcp = new Tcp(new Tcp.Sink() {
            public void send(byte[] p) { write(p); }
            public void answered(Rules.Kind k) { (k == Rules.Kind.REGION_OK ? REGION_OK : FILTERED).incrementAndGet(); }
        });
        byte[] buf = new byte[32767];
        long lastTick = System.nanoTime();
        try (FileInputStream in = new FileInputStream(t.getFileDescriptor())) {
            while (!Thread.currentThread().isInterrupted()) {
                int n = in.read(buf);
                if (n <= 0) continue;
                int ihl = Packets.ipHeader(buf, n);
                if (ihl < 0) continue;
                int proto = Packets.protocol(buf);
                byte[] dst = Packets.slice(buf, 16, 20);
                if (proto == Packets.PROTO_UDP && Arrays.equals(dst, Rules.DNS)) {
                    final Packets.Query q = Packets.dnsQuery(buf, n);
                    if (q == null) continue;
                    if (Rules.blocked(q.name)) { DNS_LOCAL.incrementAndGet(); write(Packets.dnsAnswer(q, Rules.SERVER)); }
                    else {
                        ExecutorService d = dns;
                        if (d != null) d.execute(new Runnable() { public void run() { forward(q); } });
                    }
                } else if (proto == Packets.PROTO_TCP && (Arrays.equals(dst, Rules.SERVER) || Arrays.equals(dst, Rules.DIRECT))) {
                    tcp.accept(buf, n, System.nanoTime());
                }
                // anything else routed here (UDP to the stand-in, ICMP...) is dropped
                long now = System.nanoTime();
                if (now - lastTick > 5_000_000_000L) { tcp.tick(now); lastTick = now; }
            }
        } catch (IOException e) {
            if (running) lastError = "TUN read: " + e.getMessage();
        } finally {
            running = false;
        }
    }

    /** Passes a DNS question to the network's normal DNS servers (outside the VPN). */
    private void forward(Packets.Query q) {
        byte[] reply = new byte[4096];
        for (InetAddress server : upstreams()) {
            try (DatagramSocket s = new DatagramSocket()) {
                if (!protect(s)) { lastError = "cannot bypass the VPN for DNS"; return; }
                s.setSoTimeout(2500);
                s.connect(server, 53);
                s.send(new DatagramPacket(q.payload, q.payload.length));
                DatagramPacket r = new DatagramPacket(reply, reply.length);
                s.receive(r);
                byte[] p = Packets.dnsRelay(q, reply, r.getLength());
                if (p != null) { DNS_FORWARDED.incrementAndGet(); write(p); return; }
            } catch (IOException e) {
                Log.i(TAG, "dns " + server.getHostAddress() + ": " + e.getMessage());
            }
        }
        write(Packets.dnsFailure(q));
    }

    /** DNS servers of the non-VPN networks, then two public resolvers as a fallback. */
    List<InetAddress> upstreams() {
        List<InetAddress> list = new ArrayList<>();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                LinkProperties lp = cm.getLinkProperties(n);
                if (nc == null || lp == null || nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                for (InetAddress a : lp.getDnsServers()) if (a instanceof Inet4Address && !list.contains(a)) list.add(a);
            }
        }
        try {
            list.add(InetAddress.getByAddress(new byte[] {1, 1, 1, 1}));
            list.add(InetAddress.getByAddress(new byte[] {8, 8, 8, 8}));
        } catch (IOException ignored) { }
        return list.size() > 4 ? list.subList(0, 4) : list;
    }
}
