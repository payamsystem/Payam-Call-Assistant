# Android 8/9 Legacy Architecture Plan
# طرح معماری سازگاری واقعی با Android 8 و 9

Status: design / investigation only. No runtime behavior or minimum SDK has been changed.
وضعیت: صرفاً بررسی و طراحی؛ هیچ رفتار اجرایی یا حداقل نسخه اندروید تغییر نکرده است.

## 1. Executive finding / نتیجه اصلی

The merged API-31 isolation change only removes two API-31 runtime references from the call-monitor service path. It does not make the application installable below API 31 and does not provide a legacy recorder transport.

ادغام PR شماره ۲ فقط دو وابستگی زمان اجرای API 31 را از مسیر سرویس پایش تماس جدا کرد. این تغییر برنامه را روی نسخه‌های پایین‌تر قابل نصب نمی‌کند و مسیر ارتباطی ضبط‌کننده برای اندروید قدیمی ایجاد نمی‌کند.

Verified constraints on `main`:
- `app/build.gradle.kts`: `minSdk = 31`.
- `libadb/build.gradle.kts`: `minSdk = 31`.
- `shellserver/build.sh`: daemon is dexed with `d8 --min-api 31`.
- The current transport is built around the phone's local `adbd`, ADB TLS/Wireless debugging discovery, and a shell-side daemon.
- `AdbTransport` documents a classic ADB TCP port (5555) as a fallback, but this is not equivalent to a universally available Android 8/9 transport. The port must actually be enabled/listening and the current code's port-discovery/authorization assumptions must be validated on target devices.
- **Useful discovery:** vendored `libadb` implements both classic ADB RSA `AUTH` challenge handling and the `STLS` transition. Its `PairingConnectionCtx` uses SPAKE2/TLS 1.3 for Wireless debugging pairing and explicitly notes TLS 1.3 is unavailable before Android 9 without a custom Conscrypt provider. Classic RSA authentication and Wireless-debugging SPAKE2 pairing are different flows; the latter must not be treated as a requirement for an Android 8 legacy connection.
- This is promising for a legacy classic-TCP proof, not proof that the app can enable or reach that port on an ordinary unconfigured phone. The existing `AdbTransport` connection, protocol negotiation, key acceptance, and shell proof must be tested end-to-end on API 26 and 28.
- The daemon runs after startup and exchanges data over loopback. ADB is used to launch/maintain it; call audio is not streamed over ADB for every call.

موارد تأییدشده در شاخه اصلی:
- حداقل نسخه اپ و ماژول libadb برابر API 31 است.
- دیمون ضبط با حداقل API 31 به DEX تبدیل می‌شود.
- ارتباط فعلی بر مبنای adbd محلی، ADB و کشف سرویس Wireless debugging طراحی شده است.
- کد یک مسیر TCP کلاسیک ADB (از جمله پورت ۵۵۵۵) را می‌شناسد؛ اما این مسیر روی همه گوشی‌های Android 8/9 به‌صورت پیش‌فرض فعال نیست.
- **کشف امیدوارکننده:** کتابخانه vendored پروژه هم احراز هویت کلاسیک RSA از نوع `AUTH` و هم گذار `STLS` را پیاده‌سازی کرده است. در مقابل، Pairing مربوط به Wireless debugging از SPAKE2 و TLS 1.3 استفاده می‌کند و مستندات خود کتابخانه محدودیت TLS 1.3 پیش از Android 9 را ذکر می‌کنند. این دو مسیر یکی نیستند؛ برای Android 8 نباید Pairing جدید را شرط مسیر قدیمی بدانیم.
- این موضوع امکان آزمایش مسیر کلاسیک را امیدوارکننده می‌کند، اما ثابت نمی‌کند پورت روی گوشی عادی فعال یا قابل دسترسی است. اتصال واقعی، مذاکره پروتکل، پذیرش کلید و اثبات shell باید روی API 26 و 28 آزمایش شود.
- پس از راه‌اندازی دیمون، داده از طریق سوکت loopback منتقل می‌شود و قرار نیست برای هر تماس، صدا از مسیر ADB عبور کند.

## 2. What must not be done / کارهایی که نباید انجام شوند

1. Do not change only `minSdk` to 26. That would create an APK whose declared floor disagrees with its library and daemon runtime requirements.
2. Do not assume Wireless debugging or ADB pairing exists on Android 8/9.
3. Do not claim two-way SIM-call recording or answering-machine support merely because the APK installs. Capture sources such as `VOICE_CALL` depend on privileged shell execution, OEM audio routing, firmware, and device policy.
4. Do not replace the current Android 12+ transport with a legacy transport globally. Keep the existing backend intact and select a backend by capability.
5. Do not silently enable an ADB TCP listener, weaken device security, or leave debugging enabled without a clear, user-controlled setup and teardown path.
6. Do not change production audio behavior until the transport and daemon have passed automated compatibility checks and physical-device tests.

## 3. Required architecture / معماری موردنیاز

Introduce a narrow transport boundary between app lifecycle and the ADB implementation. The boundary should express only what the lifecycle needs: discover/connect, authenticated shell execution, session health, disconnect, and capability reporting.

A future implementation can then provide:
- **Modern backend (API 31+)**: preserve current Wireless debugging / TLS / mDNS behavior unchanged.
- **Legacy backend (API 26–30)**: investigate classic ADB-over-TCP with RSA authentication and explicit setup prerequisites. It must not pretend the port exists if the user/device has not enabled it. If no safe supported transport can be established, report unsupported/setup-required rather than looping or silently changing system settings.

The daemon artifact must be treated separately from the app transport. Before producing an API-26 daemon, audit every Java source and generated stub for:
- framework methods/classes introduced after API 26;
- hidden APIs whose signatures or behavior differ by release;
- verifier/linkage failures caused by newer framework references;
- `d8` minimum API and desugaring assumptions;
- permissions and shell commands that differ across Android releases.

Only after that audit should we decide whether one API-26-compatible daemon can be built, or whether separate daemon variants are required.

مرز ارتباطی باید از منطق چرخه عمر ضبط‌کننده جدا شود. دو مسیر مستقل لازم است:
- مسیر فعلی Android 12 به بالا بدون تغییر حفظ شود.
- مسیر قدیمی API 26 تا 30 فقط پس از اثبات امکان ADB TCP کلاسیک، احراز هویت RSA و پیش‌نیازهای راه‌اندازی پیاده‌سازی شود. اگر شرایط دستگاه فراهم نبود، برنامه باید شفاف اعلام کند که راه‌اندازی ممکن نیست؛ نه اینکه بی‌وقفه تلاش کند یا تنظیمات امنیتی را پنهانی تغییر دهد.

فایل دیمون نیز باید جداگانه ممیزی شود. پیش از ساخت نسخه API 26 باید تمام کلاس‌ها و متدهای Android، APIهای مخفی، سازگاری verifier، تنظیمات D8 و تفاوت مجوزها و فرمان‌های shell بررسی شوند. پس از این ممیزی مشخص می‌شود یک دیمون مشترک کافی است یا باید چند نسخه ساخته شود.

## 4. Work sequence / ترتیب اجرا

### Phase A — Compatibility inventory (next)
- Inventory all Android modules, dependency manifests, merged permissions, and AAR metadata for minimum SDK requirements.
- Search app and daemon sources for API 27+ / 28+ / 29+ / 30+ / 31+ references, including reflection and shell commands.
- Trace the full current ADB connection path: port discovery, classic TCP fallback, protocol negotiation, RSA/TLS authentication, shell session, daemon launch, and cleanup.
- Identify which parts are app-only and which require shell privilege.
- Record a capability matrix for API 26, 28, 29, 30, and 31+.

### Phase B — Isolated transport proof
- Add pure JVM tests for backend selection and unsupported/setup-required states.
- Add protocol tests for classic ADB authentication and shell startup without changing production selection.
- Validate on emulator/API 26 and 28 where practical; emulator success is not a substitute for OEM phone tests.
- Do not modify the modern backend's behavior.

### Phase C — Daemon compatibility proof
- Audit and compile a minimal daemon compatibility target.
- Run static API checks and install/start/stop tests on API 26 and 28.
- Verify loopback socket protocol, daemon survival after ADB disconnect, and clean replacement/shutdown.

### Phase D — Device validation and capability claims
- Test at least one real Android 8 device and one real Android 9 device, preferably from different OEMs.
- Test call detection, SIM call capture, VoIP capture, message recording, playback, reboot recovery, Wi-Fi off/on, and battery/background restrictions separately.
- Publish a capability matrix by Android version and OEM. Mark unsupported cases explicitly.

## 5. Acceptance criteria / معیار پذیرش

No legacy release is ready until all are true:
- APK installs and launches on API 26 and API 28 without verifier/linkage crashes.
- All declared dependencies support the selected minimum SDK.
- The app can establish only an authenticated, verified shell session; wrong services/ports are rejected.
- The daemon starts, survives transport disconnection, answers health checks, and shuts down/replaces safely.
- Existing API 31+ setup, recording, answering-machine, and recovery tests remain green.
- No debugging listener is enabled or left open without explicit user consent.
- Physical-device test results support every published recording/answering-machine claim.

## 6. Current scope / محدوده فعلی

This document makes no claim that Android 8/9 call recording is already possible. It records the prerequisites and the safe order of work. The next code change should be a compatibility inventory or an isolated transport proof, not a global `minSdk` edit.

این سند ادعایی درباره امکان قطعی ضبط تماس در Android 8/9 ندارد. قدم بعدی باید ممیزی سازگاری و اثبات مستقل مسیر ارتباطی باشد، نه تغییر سراسری `minSdk`.
