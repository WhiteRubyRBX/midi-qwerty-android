#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <string.h>
#include <unistd.h>
#include <sys/time.h>
#include <sys/ioctl.h>

/* Translate Android KeyEvent codes into Linux evdev codes. */
static int android_to_linux_key(int code) {
    static const int letters[26] = {
        KEY_A, KEY_B, KEY_C, KEY_D, KEY_E, KEY_F, KEY_G, KEY_H, KEY_I,
        KEY_J, KEY_K, KEY_L, KEY_M, KEY_N, KEY_O, KEY_P, KEY_Q, KEY_R,
        KEY_S, KEY_T, KEY_U, KEY_V, KEY_W, KEY_X, KEY_Y, KEY_Z
    };
    static const int digits[10] = {
        KEY_0, KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9
    };
    if (code >= 29 && code <= 54) return letters[code - 29];
    if (code >= 7 && code <= 16) return digits[code - 7];
    switch (code) {
        case 57: return KEY_LEFTALT;
        case 59: return KEY_LEFTSHIFT;
        case 62: return KEY_SPACE;
        case 113: return KEY_LEFTCTRL;
        default: return -EINVAL;
    }
}

/* Some Android kernels expose uinput at /dev/input/uinput instead. */
static int open_uinput_device(void) {
    const char *paths[] = { "/dev/uinput", "/dev/input/uinput" };
    int last_error = ENOENT;
    for (size_t i = 0; i < sizeof(paths) / sizeof(paths[0]); ++i) {
        int fd = open(paths[i], O_WRONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd >= 0) return fd;
        last_error = errno;
        if (last_error != ENOENT && last_error != ENODEV) break;
    }
    return -last_error;
}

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
    int fd = open_uinput_device();
    if (fd < 0) return fd;

    if (ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0) { int e = errno; close(fd); return -e; }
    if (ioctl(fd, UI_SET_EVBIT, EV_SYN) < 0) { int e = errno; close(fd); return -e; }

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
    if (fd < 0) return -EINVAL;
    int linux_key = android_to_linux_key(key_code);
    if (linux_key <= 0 || linux_key > KEY_MAX) return -EINVAL;
    int result = write_event(fd, EV_KEY, (unsigned short)linux_key, down ? 1 : 0);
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
