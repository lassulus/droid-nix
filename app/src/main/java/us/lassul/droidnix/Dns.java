package us.lassul.droidnix;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * files/resolv.conf, which /etc/resolv.conf links to
 * (modules/environment/networking.nix): the DNS servers and search domains
 * of Android's default network for this app, a VPN that applies to it
 * included. Replaced atomically on every change, so glibc sees a new file;
 * kept as it is while there is no network or a network without DNS servers.
 */
final class Dns {

    static void start(Application app) {
        File file = new File(app.getFilesDir(), "resolv.conf");
        File tmp = new File(app.getFilesDir(), "resolv.conf.tmp");
        // Callbacks come one after another on ConnectivityManager's thread.
        app.getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onLinkPropertiesChanged(Network network, LinkProperties properties) {
                    StringBuilder text = new StringBuilder();
                    for (InetAddress server : properties.getDnsServers()) {
                        String address = server.getHostAddress();
                        int percent = address.indexOf('%');
                        if (percent >= 0) address = address.substring(0, percent);
                        if (server instanceof Inet6Address && server.isLinkLocalAddress()) {
                            // glibc takes an IPv6 link-local server's scope as "%index"; without one it cannot reach it.
                            int scope = ((Inet6Address) server).getScopeId();
                            if (scope == 0) continue;
                            address += "%" + scope;
                        }
                        text.append("nameserver ").append(address).append('\n');
                    }
                    if (text.length() == 0) return;
                    String domains = properties.getDomains();
                    // Space separated, as Android's own resolver reads it (DnsManager).
                    if (domains != null && !domains.trim().isEmpty())
                        text.append("search ").append(domains.trim()).append('\n');
                    try {
                        Files.write(tmp.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
                        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
                    } catch (IOException e) {
                        Log.e("droid-nix", "resolv.conf", e);
                    }
                }
            });
    }

}
