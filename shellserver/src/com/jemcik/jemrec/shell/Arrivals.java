package com.jemcik.jemrec.shell;

import java.util.concurrent.Executor;
import java.util.function.IntSupplier;

/**
 * The executor used by the call watcher (CallWatch): Telecom is queried on the
 * dedicated telephony callback thread as each state arrives, then the state
 * is handled on the main looper with that arrival-time look (CallStates.appsCall).
 *
 * Handled there, a state waits behind whatever that thread is doing - and
 * that can wait on Android's audio service: on the Android 13 AVD,
 * 2026-11-30, the answering machine's mute took 1.7 s, the caller hung up
 * meanwhile, and the off-hook, handled after the call had ended, found no
 * phone call in Telecom and was taken for another app's call. Plain Java,
 * so that the look's time is tested off the phone (review round 1 of
 * 1.13.3).
 */
final class Arrivals implements Executor {

    private final IntSupplier look;
    private final Executor handler;
    /** The look the state being handled arrived with; touched only on
     *  [handler]'s thread. */
    private int current = CallStates.TELECOM_UNKNOWN;

    /** [look]: one look at Telecom (CallStates.telecomLook); [handler]: where
     *  the states are handled. */
    Arrivals(IntSupplier look, Executor handler) {
        this.look = look;
        this.handler = handler;
    }

    @Override
    public void execute(Runnable state) {
        int seen = look.getAsInt();
        handler.execute(() -> {
            current = seen;
            try {
                state.run();
            } finally {
                current = CallStates.TELECOM_UNKNOWN;
            }
        });
    }

    /** The look the state being handled arrived with; TELECOM_UNKNOWN
     *  outside one. */
    int current() {
        return current;
    }
}
