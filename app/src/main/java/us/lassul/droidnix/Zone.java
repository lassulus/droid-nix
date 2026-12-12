package us.lassul.droidnix;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.TimeZone;

/**
 * files/localtime, which /etc/localtime links to when time.timeZone is null
 * (modules/time.nix): a symlink to /etc/zoneinfo/ZONE, ZONE being Android's
 * time zone. The target is a path in the session's view, which the launcher
 * resolves to the current generation's tzdata; the app never follows it.
 * Replaced atomically at every start and on every zone change, so glibc
 * sees the new zone at its next tzset, also in running programs.
 */
final class Zone {

    static void start(Application app) {
        Path link = new File(app.getFilesDir(), "localtime").toPath();
        Path tmp = new File(app.getFilesDir(), "localtime.tmp").toPath();
        write(link, tmp, TimeZone.getDefault().getID());
        // Runs on the main thread, as onCreate does.
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                // The zone the system switched to; this process' default may be updated after the broadcast.
                String zone = intent.getStringExtra(Intent.EXTRA_TIMEZONE);
                if (zone != null) write(link, tmp, zone);
            }
        }, new IntentFilter(Intent.ACTION_TIMEZONE_CHANGED));
    }

    private static void write(Path link, Path tmp, String zone) {
        try {
            Files.deleteIfExists(tmp);
            Files.createSymbolicLink(tmp, Paths.get("/etc/zoneinfo", zone));
            Files.move(tmp, link, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Log.e("droid-nix", "localtime", e);
        }
    }

}
