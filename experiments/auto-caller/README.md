# Payam Auto Caller (experimental)

A deliberately small Android app for a manually initiated outgoing SIM call and one user-selected audio message.

## Scope

- Minimum Android version: Android 8.0 (API 26).
- Choose an audio file through Android's document picker (MP3/WAV and other formats supported by the device).
- Enter a phone number and place a call using the handset's SIM via `ACTION_CALL`.
- After the other person answers, the user manually taps **Play message**.
- The app temporarily turns on speakerphone while playing, then restores its previous speakerphone state.

## Important audio limitation

This prototype does **not** inject PCM into the cellular call's uplink. It uses the public Android speakerphone control and plays the file as voice-communication audio. The handset microphone may pick up the speaker and transmit it to the other party, but echo cancellation, routing, volume and OEM firmware can prevent this. Success must be tested on each actual phone and carrier. It is not a guaranteed call-audio injection method.

There is no automatic answer detection in this first prototype. Android's public call-state callback reports an outgoing call as off-hook while it is still dialing, so automatically starting playback on that event could play the message before the recipient answers. Manual playback avoids that failure.

## Build

Open this directory as a standalone project in Android Studio (JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.6.1 / Gradle 8.7), then build the debug APK:

```bash
gradle assembleDebug
```

The APK output is:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Test safely

1. Install on a test phone running Android 8 or 9.
2. Select a short message file and enter a test number that has agreed to receive the call.
3. Tap **Call with SIM** and grant the call permission.
4. Once the recipient answers and confirms they can hear you, tap **Play message**.
5. Ask the recipient whether the complete message is audible. Repeat at a normal call volume and with speakerphone enabled.
6. Stop playback or end the call. The app restores the speakerphone state it found before playback.

The app never starts a call without a tap, never places repeated calls, and never plays a message automatically.
