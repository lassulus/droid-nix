package us.lassul.droidnix;

import android.Manifest;
import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Build;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;

import com.termux.api.activities.TermuxApiPermissionActivity;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server of droid-nix-bluetooth-serial
 * (pkgs/android-integration/bluetooth-serial.c): on the Unix socket
 * files/bluetooth.sock, a client sends the address of a paired device and a
 * newline. The answer is a line with an error, or an empty line and then the
 * bytes of the device's serial port, in both directions. Only the app's own
 * processes may connect.
 */
final class BluetoothSerial {

    private static final UUID SERIAL_PORT = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    /** The bound socket; LocalServerSocket only has its fd, which closes when this is collected. */
    private static LocalSocket socket;

    /** One lock per device, which takes one connection at a time. */
    private static final Map<String, Object> locks = new ConcurrentHashMap<>();

    static void start(Application app) {
        File path = new File(app.getFilesDir(), "bluetooth.sock");
        new Thread(() -> {
            try {
                path.delete();
                socket = new LocalSocket(LocalSocket.SOCKET_STREAM);
                socket.bind(new LocalSocketAddress(path.getPath(), LocalSocketAddress.Namespace.FILESYSTEM));
                LocalServerSocket server = new LocalServerSocket(socket.getFileDescriptor());
                while (true) {
                    LocalSocket client = server.accept();
                    new Thread(() -> serve(app, client), "bluetooth client").start();
                }
            } catch (IOException e) {
                Log.e("droid-nix", "bluetooth server", e);
            }
        }, "bluetooth server").start();
    }

    private static void serve(Application app, LocalSocket client) {
        try (LocalSocket socket = client) {
            if (socket.getPeerCredentials().getUid() != Process.myUid()) return;
            StringBuilder line = new StringBuilder();
            int c;
            while ((c = socket.getInputStream().read()) != '\n') {
                if (c == -1 || line.length() == 64) return;
                line.append((char) c);
            }
            String address = line.toString().toUpperCase();
            String error = check(app, address);
            if (error != null) {
                answer(socket, error);
                return;
            }
            synchronized (locks.computeIfAbsent(address, a -> new Object())) {
                // It may have gone while it waited.
                if (!hungUp(socket, 0)) connect(app, address, socket);
            }
        } catch (IOException | ErrnoException e) {
            Log.w("droid-nix", "bluetooth client", e);
        }
    }

    /** Why the device cannot be used, or null. */
    private static String check(Application app, String address) {
        if (!BluetoothAdapter.checkBluetoothAddress(address)) return "not a Bluetooth address: " + address;
        BluetoothManager manager = app.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null) return "this device has no Bluetooth";
        if (Build.VERSION.SDK_INT >= 31
            && app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            app.startActivity(new Intent(app, TermuxApiPermissionActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putStringArrayListExtra(TermuxApiPermissionActivity.PERMISSIONS_EXTRA,
                    new ArrayList<>(Collections.singletonList(Manifest.permission.BLUETOOTH_CONNECT))));
            return "allow droid-nix the permission \"Nearby devices\" and try again";
        }
        if (!adapter.isEnabled()) return "Bluetooth is off";
        if (adapter.getRemoteDevice(address).getBondState() != BluetoothDevice.BOND_BONDED)
            return address + " is not paired, pair it in Android's Bluetooth settings";
        return null;
    }

    private static void connect(Application app, String address, LocalSocket socket) throws IOException, ErrnoException {
        BluetoothDevice device = app.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address);
        try (BluetoothSocket serial = device.createRfcommSocketToServiceRecord(SERIAL_PORT)) {
            try {
                serial.connect();
            } catch (IOException e) {
                answer(socket, "cannot connect to " + address + ": " + e.getMessage());
                return;
            }
            answer(socket, "");
            Thread output = new Thread(() -> {
                try {
                    copy(serial.getInputStream(), socket.getOutputStream());
                } catch (IOException e) {
                    // The device or the client is gone.
                }
                try {
                    socket.shutdownInput();
                    socket.shutdownOutput();
                } catch (IOException e) {
                    // Already closed.
                }
            }, "bluetooth output");
            output.start();
            copy(socket.getInputStream(), serial.getOutputStream());
            // The end of the input is not the end: the device may still work on it and answer.
            hungUp(socket, -1);
        }
    }

    private static void answer(LocalSocket socket, String line) throws IOException {
        socket.getOutputStream().write((line.replace('\n', ' ') + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** Whether both directions of the socket are closed, waiting for it up to timeoutMs (-1: forever). */
    private static boolean hungUp(LocalSocket socket, int timeoutMs) throws ErrnoException {
        StructPollfd poll = new StructPollfd();
        poll.fd = socket.getFileDescriptor();
        return Os.poll(new StructPollfd[]{poll}, timeoutMs) > 0
            && (poll.revents & (OsConstants.POLLHUP | OsConstants.POLLERR)) != 0;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
    }

}
