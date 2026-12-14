package com.jemcik.jemrec.shell;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.os.Build;
import android.telephony.PhoneNumberUtils;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Optional Android APIs used by the daemon without linking their newer
 * framework types into classes that must load on Android 8 (API 26).
 *
 * Newer methods are resolved only when present. A missing observation API
 * returns an explicit conservative value; it must never be mistaken for
 * proof that a device or recording route is available.
 */
final class AndroidCompat {

    private AndroidCompat() {
    }

    /**
     * Registers AudioManager's API-31 mode callback reflectively. Returns null
     * on Android releases where the callback does not exist; callers must keep
     * their bounded polling fallback in that case.
     */
    static @Nullable AutoCloseable listenForAudioMode(AudioManager audio, Executor executor,
            Consumer<Integer> onModeChanged) {
        try {
            Class<?> listenerType = Class.forName("android.media.AudioManager$OnModeChangedListener");
            Object listener = Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[]{listenerType},
                    (proxy, method, args) -> {
                        if ("onModeChanged".equals(method.getName()) && args != null && args.length == 1
                                && args[0] instanceof Integer) {
                            onModeChanged.accept((Integer) args[0]);
                        } else if ("toString".equals(method.getName())) {
                            return "JemRecAudioModeListener";
                        } else if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        } else if ("equals".equals(method.getName())) {
                            return proxy == (args == null ? null : args[0]);
                        }
                        return null;
                    });
            Method add = AudioManager.class.getMethod("addOnModeChangedListener", Executor.class, listenerType);
            add.invoke(audio, executor, listener);
            return () -> {
                try {
                    AudioManager.class.getMethod("removeOnModeChangedListener", listenerType).invoke(audio, listener);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Could not remove audio mode listener", e);
                }
            };
        } catch (Throwable unavailable) {
            return null;
        }
    }

    /** Applies the API-31 Builder context when that method exists. */
    static void setAudioRecordContext(AudioRecord.Builder builder, Context context) {
        invokeOptional(builder, "setContext", new Class<?>[]{Context.class}, new Object[]{context});
    }

    /** Applies the API-30 privacy flag when available; older releases use the platform default. */
    static void setPrivacySensitive(AudioRecord.Builder builder, boolean sensitive) {
        if (Build.VERSION.SDK_INT >= 30) {
            invokeOptional(builder, "setPrivacySensitive", new Class<?>[]{boolean.class},
                    new Object[]{sensitive});
        }
    }

    static int allowedCapturePolicy(AudioAttributes attributes) {
        Object value = Build.VERSION.SDK_INT >= 29
                ? invokeOptional(attributes, "getAllowedCapturePolicy", new Class<?>[0], new Object[0])
                : null;
        return value instanceof Integer ? (Integer) value : 1; // ALLOW_CAPTURE_BY_ALL
    }

    static boolean isClientSilenced(AudioRecordingConfiguration configuration) {
        Object value = Build.VERSION.SDK_INT >= 29
                ? invokeOptional(configuration, "isClientSilenced", new Class<?>[0], new Object[0])
                : null;
        return Boolean.TRUE.equals(value);
    }

    static @Nullable AudioRecordingConfiguration activeRecordingConfiguration(AudioRecord record) {
        Object value = Build.VERSION.SDK_INT >= 29
                ? invokeOptional(record, "getActiveRecordingConfiguration", new Class<?>[0], new Object[0])
                : null;
        return value instanceof AudioRecordingConfiguration ? (AudioRecordingConfiguration) value : null;
    }

    /** Returns -1 when API 31's selected communication route cannot be queried. */
    static int communicationDeviceType(AudioManager audio) {
        if (Build.VERSION.SDK_INT < 31) {
            return -1;
        }
        Object value = invokeOptional(audio, "getCommunicationDevice", new Class<?>[0], new Object[0]);
        return value instanceof AudioDeviceInfo ? ((AudioDeviceInfo) value).getType() : -1;
    }

    static boolean isEmergencyNumber(TelephonyManager telephony, String number) {
        if (Build.VERSION.SDK_INT >= 29) {
            Object value = invokeOptional(telephony, "isEmergencyNumber", new Class<?>[]{String.class},
                    new Object[]{number});
            if (value instanceof Boolean) {
                return (Boolean) value;
            }
            // If the newer check cannot be made, fail closed.
            return true;
        }
        return PhoneNumberUtils.isEmergencyNumber(number);
    }

    static boolean endCall(TelecomManager telecom, TelephonyManager phone) {
        if (Build.VERSION.SDK_INT >= 28) {
            return telecom != null && telecom.endCall();
        }
        if (phone == null) {
            return false;
        }
        // TelephonyManager.endCall() existed on older releases but is hidden
        // from the public SDK stubs. The daemon runs as shell; invoke it only
        // on the pre-API-28 fallback path.
        try {
            Method endCall = TelephonyManager.class.getDeclaredMethod("endCall");
            endCall.setAccessible(true);
            return Boolean.TRUE.equals(endCall.invoke(phone));
        } catch (Throwable unavailable) {
            return false;
        }
    }

    private static @Nullable Object invokeOptional(Object receiver, String name, Class<?>[] parameterTypes,
            Object[] arguments) {
        try {
            Method method = receiver.getClass().getMethod(name, parameterTypes);
            return method.invoke(receiver, arguments);
        } catch (Throwable unavailable) {
            return null;
        }
    }
}
