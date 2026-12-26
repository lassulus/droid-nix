package us.lassul.droidnix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.nio.file.Files;

/**
 * Starts the services of the active generation (environment.loginHook:
 * sshd, the wake lock, ...) without a session, at boot and after an app
 * update, which stops them. Before the first start has switched to a
 * generation there is nothing to start.
 */
public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        if (!hasGeneration(context)) return;
        context.startForegroundService(new Intent(TerminalService.ACTION_BOOT).setClass(context, TerminalService.class));
    }

    static boolean hasGeneration(Context context) {
        // The link to the active generation (modules/build/activation.nix); its target is in the launcher's /nix.
        return Files.isSymbolicLink(new File(Shell.usr(context), "nix/var/nix/profiles/droid-nix").toPath());
    }

}
