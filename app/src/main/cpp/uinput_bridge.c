#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <string.h>
#include <unistd.h>
#include <sys/time.h>
#include <sys/ioctl.h>

static int write_event(int fd, unsigned short type, unsigned short code, int value) {
    struct input_event ev;
    memset(&ev, 0, sizeof(ev));
    gettimeofday(&ev.time, NULL);
    ev.type = type;
    ev.code = code;
    ev.value = value;
    ssize_t written = write(fd, &ev, sizeof(ev));
    if (written < 0) return -errno;
    if ((size_t)written != sizeof(ev)) return -EIO;
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_whiteruby_midiqwerty_midi_KeyboardInjectionUserService_00024NativeUInput_nativeCreateKeyboard(
        JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) return -errno;

    if (ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0) { int e = errno; close(fd); return -e; }
    if (ioctl(fd, UI_SET_EVBIT, EV_SYN) < 0) { int e = errno; close(fd); return -e; }

    /* Advertise the Linux key range. Android will classify this as a keyboard
       and the app's MIDI mapping only emits the subset it actually uses. */
    for (int key = 1; key <= KEY_MAX; ++key) {
        if (ioctl(fd, UI_SET_KEYBIT, key) < 0) { int e = errno; close(fd); return -e; }
    }

    struct uinput_setup setup;
    memset(&setup, 0, sizeof(setup));
    setup.id.bustype = BUS_USB;
    setup.id.vendor = 0x18D1;
    setup.id.product = 0x4EE7;
    setup.id.version = 1;
    strncpy(setup.name, "midi-qwerty Virtual Keyboard", UINPUT_MAX_NAME_SIZE - 1);

    if (ioctl(fd, UI_DEV_SETUP, &setup) < 0) { int e = errno; close(fd); return -e; }
    if (ioctl(fd, UI_DEV_CREATE) < 0) { int e = errno; close(fd); return -e; }
    usleep(150000);
    return fd;
}

JNIEXPORT jint JNICALL
Java_com_whiteruby_midiqwerty_midi_KeyboardInjectionUserService_00024NativeUInput_nativeSendKey(
        JNIEnv *env, jobject thiz, jint fd, jint key_code, jboolean down) {
    (void)env; (void)thiz;
    if (fd < 0 || key_code <= 0 || key_code > KEY_MAX) return -EINVAL;
    int result = write_event(fd, EV_KEY, (unsigned short)key_code, down ? 1 : 0);
    if (result != 0) return result;
    return write_event(fd, EV_SYN, SYN_REPORT, 0);
}

JNIEXPORT jint JNICALL
Java_com_whiteruby_midiqwerty_midi_KeyboardInjectionUserService_00024NativeUInput_nativeDestroyKeyboard(
        JNIEnv *env, jobject thiz, jint fd) {
    (void)env; (void)thiz;
    if (fd < 0) return -EINVAL;
    int result = 0;
    if (ioctl(fd, UI_DEV_DESTROY) < 0) result = -errno;
    if (close(fd) < 0 && result == 0) result = -errno;
    return result;
}
