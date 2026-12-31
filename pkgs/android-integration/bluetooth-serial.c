/* droid-nix-bluetooth-serial ADDRESS: stdin and stdout are the serial port
 * of a paired Bluetooth device, through the app's socket
 * (app/src/main/java/us/lassul/droidnix/BluetoothSerial.java). */

#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

/* Copies what is there to read; returns 0 at the end or on an error. */
static int copy(int from, int to)
{
    char buffer[4096];
    ssize_t n = read(from, buffer, sizeof buffer), done = 0, w;

    while (done < n) {
        w = write(to, buffer + done, n - done);
        if (w < 0)
            return 0;
        done += w;
    }
    return n > 0;
}

int main(int argc, char **argv)
{
    struct sockaddr_un a = { .sun_family = AF_UNIX, .sun_path = SOCKET_PATH };
    char error[512];
    size_t len = 0;
    int s;

    if (argc != 2) {
        fprintf(stderr, "usage: droid-nix-bluetooth-serial ADDRESS\n");
        return 2;
    }
    s = socket(AF_UNIX, SOCK_STREAM, 0);
    if (s < 0 || connect(s, (struct sockaddr *)&a, sizeof a)) {
        perror("droid-nix-bluetooth-serial: " SOCKET_PATH);
        return 1;
    }
    dprintf(s, "%s\n", argv[1]);

    /* The answer: an error, or an empty line before the device's bytes. */
    while (len < sizeof error - 1 && read(s, error + len, 1) == 1 && error[len] != '\n')
        len++;
    if (len || error[0] != '\n') {
        fprintf(stderr, "droid-nix-bluetooth-serial: %.*s\n", (int)len, len ? error : "");
        return 1;
    }

    /* stdout is only watched for its reader to go away. */
    struct pollfd p[] = { { 0, POLLIN, 0 }, { s, POLLIN, 0 }, { 1, 0, 0 } };
    while (poll(p, 3, -1) > 0) {
        if (p[1].revents && !copy(s, 1)) {
            if (p[0].fd < 0)
                return 0;
            fprintf(stderr, "droid-nix-bluetooth-serial: disconnected\n");
            return 1;
        }
        if (p[2].revents)
            return 0;
        if (p[0].revents && !copy(0, s)) {
            shutdown(s, SHUT_WR);
            p[0].fd = -1;
        }
    }
    return 1;
}
