# Android 8 and 9 compatibility inventory — Phase A

# ممیزی سازگاری اندروید ۸ و ۹ — فاز A

Status: source inventory plus a lint-only API-floor probe. The app minSdk, production daemon DEX floor, runtime behavior, and dependency versions are unchanged.

وضعیت: فهرست‌برداری اولیه تکمیل شده و اصلاحات سازگاری در دیمون در حال اعتبارسنجی متمرکز هستند. حداقل SDK برنامه و کتابخانه ADB همچنان 31 است؛ کف DEX تولیدی نیز به‌صورت پیش‌فرض 31 باقی می‌ماند.

## Executive finding / نتیجه اصلی

The current application cannot install on Android 8 or 9. This is not a single Gradle setting: the app module and the vendored ADB library both declare `minSdk = 31`; the shell daemon is dexed with `d8 --min-api 31`; while the daemon lint module now audits from API 26 in this follow-up branch; the production daemon DEX remains API 31+. Lowering only the app's `minSdk` would produce an APK whose library/daemon assumptions are still Android 12+.

برنامه فعلی روی اندروید ۸ و ۹ نصب نمی‌شود. مانع فقط یک تنظیم Gradle نیست: ماژول برنامه و کتابخانه ADB هر دو `minSdk = 31` دارند؛ دیمون با `d8 --min-api 31` ساخته می‌شود؛ و ماژول lint دیمون در این شاخه تکمیلی از API 26 ممیزی می‌کند؛ با این حال DEX تولیدی دیمون همچنان API 31 به بالا است. پایین‌آوردن صرفِ `minSdk` برنامه، APK سازگار تولید نمی‌کند.

## Confirmed inventory / موارد تأییدشده

| Area | Current source fact | Consequence for API 26/28 |
|---|---|---|
| App | `app/build.gradle.kts`: `minSdk = 31` | Install blocked before runtime. |
| ADB library | `libadb/build.gradle.kts`: `minSdk = 31` | App dependency floor remains 31 until a compatible library variant/build is made. |
| Daemon DEX | `shellserver/build.sh`: `d8 --min-api 31` | DEX output is explicitly built for API 31+, not API 26/28. |
| Daemon API lint | `shellserver/lint/build.gradle.kts`: lint-only `minSdk = 26` in this follow-up; production DEX remains `--min-api 31`. | NewApi/InlinedApi now checks daemon references against the Android 8 floor; this does not change the shipped daemon. |
| Audio recorder | `AudioRawRecorder.record()` disables audio below API 30; `AudioDirectCapture.checkCompatibility()` also rejects pre-30 | Even a successfully launched legacy daemon would not record through this path on Android 8/9. |
| Phone capture | `PhoneCapture.start()` registers `AudioManager.OnModeChangedListener` | API 31 reference must be isolated or replaced for a lower-floor daemon; current daemon floor hides this risk. |
| Workarounds | `Workarounds.apply()` already guards `ConfigurationController` setup at API 31; other framework internals are accessed reflectively | Some compatibility intent exists, but reflection names/signatures and hidden API access still need per-version verification. |
| Activity manager | `ActivityManager.create()` tries legacy `ActivityManagerNative.getDefault()` | A deliberate old-framework fallback exists, but it does not prove all wrapper signatures work on API 26/28. |
| Answering machine | `AnswerMachine` itself is plain Java; actual effects use shell Telecom/AudioManager calls and reflection | State-machine unit tests do not establish that the shell APIs, call answer, mute, audio route, or greeting injection work on API 26/28. |

## ADB transport findings / یافته‌های مسیر ADB

1. `AdbTransport.autoConnect()` tries the Wireless-debugging/mDNS connection first, then tries the classic TCP ports supplied by `PortChange.classicPorts()`.
2. The classic port list is deliberately limited to ports identified from adbd's own properties. The app does not silently turn on a TCP listener on an ordinary phone.
3. `AbsAdbConnectionManager.connect(host, port)` creates a direct TCP socket. The vendored `AdbConnection` contains ADB protocol handling, and `AdbProtocol` defines RSA `AUTH` token/signature/public-key messages dating back to Android 4.2.2.
4. `AdbProtocol.getProtocolVersion(api)` selects the pre-P protocol for API 26 and the checksum-skipping protocol for API 28. Its payload sizing also distinguishes Android 7+ and Android 9+.
5. The separate `PairingConnectionCtx` is the Wireless-debugging pairing flow. It uses TLS 1.3 and SPAKE2; its own source explicitly says platform TLS 1.3 is not available before Android 9 unless custom Conscrypt is used. This pairing flow must not be a prerequisite for the Android 8 classic RSA path.
6. These are source-level capabilities only. A stock phone generally does not expose a reachable classic ADB TCP listener by default. A physical-device proof is still required for socket reachability, RSA authorization prompt, key persistence, authenticated shell, and daemon launch.

۱. `AdbTransport.autoConnect()` ابتدا مسیر Wireless debugging/mDNS را امتحان می‌کند و سپس سراغ پورت‌های کلاسیک TCP می‌رود که `PortChange.classicPorts()` گزارش کرده است.
۲. فهرست پورت‌های کلاسیک عمداً فقط به پورت‌هایی محدود است که از propertyهای خود adbd شناسایی شده‌اند. برنامه روی گوشی معمولی بی‌اجازه و پنهانی listener مربوط به TCP را فعال نمی‌کند.
۳. `AbsAdbConnectionManager.connect(host, port)` سوکت TCP مستقیم می‌سازد. `AdbConnection` vendored منطق پروتکل ADB را دارد و `AdbProtocol` پیام‌های RSA از نوع `AUTH` شامل token، signature و public key را تعریف کرده است؛ این روش از Android 4.2.2 وجود داشته است.
۴. `AdbProtocol.getProtocolVersion(api)` برای API 26 پروتکل قدیمی‌تر و برای API 28 نسخه بدون checksum را انتخاب می‌کند. اندازه payload نیز بین Android 7+ و Android 9+ تفاوت دارد.
۵. `PairingConnectionCtx` مسیر جداگانه Pairing مربوط به Wireless debugging است. این مسیر از TLS 1.3 و SPAKE2 استفاده می‌کند؛ خود سورس می‌گوید TLS 1.3 پلتفرم پیش از Android 9 وجود ندارد، مگر Conscrypt سفارشی استفاده شود. این مسیر نباید پیش‌نیاز RSA کلاسیک در Android 8 باشد.
۶. این موارد فقط قابلیت‌های قابل مشاهده در سورس‌اند. روی گوشی عادی معمولاً listener مربوط به ADB TCP به‌صورت پیش‌فرض در دسترس نیست. برای اثبات، آزمایش واقعی روی گوشی لازم است: دسترسی سوکت، نمایش تأیید RSA، ماندگاری کلید، shell احراز هویت‌شده و اجرای دیمون.

## Dependencies: not yet cleared / وضعیت وابستگی‌ها

The app declares modern AndroidX/Compose/Media3/WorkManager dependencies, including Activity 1.13.0, Lifecycle 2.11.0, Core KTX 1.19.1, Media3 1.11.1, and WorkManager 2.12.0, plus Conscrypt 2.10.0 and BouncyCastle 1.87. The repository has Gradle dependency verification metadata, but that file records artifact checksums, not the Android minimum SDK of each resolved AAR.

No dependency is marked API-26-compatible in this inventory without checking the actual resolved AAR `META-INF/com/android/build/gradle/aar-metadata.properties` (or its published Gradle module metadata) and the final merged manifest. This is an explicit open item; do not infer compatibility from successful builds at API 31.

برنامه وابستگی‌های جدید AndroidX/Compose/Media3/WorkManager دارد؛ از جمله Activity 1.13.0، Lifecycle 2.11.0، Core KTX 1.19.1، Media3 1.11.1 و WorkManager 2.12.0، به‌علاوه Conscrypt 2.10.0 و BouncyCastle 1.87. مخزن فایل Gradle dependency verification دارد، اما آن فایل checksum آرتیفکت‌ها را ثبت می‌کند، نه حداقل SDK اندروید هر AAR را.

در این ممیزی هیچ وابستگی‌ای بدون بررسی AAR واقعی و فایل `META-INF/com/android/build/gradle/aar-metadata.properties` (یا Gradle module metadata منتشرشده) و Manifest نهایی، سازگار با API 26 اعلام نمی‌شود. این مورد باز است؛ از موفقیت build روی API 31 نمی‌توان سازگاری نسخه‌های پایین‌تر را نتیجه گرفت.

## Capability matrix / ماتریس قابلیت‌ها

| Platform | ADB protocol in source | Current app install | Current daemon audio path | Status |
|---|---|---|---|---|
| API 26 — Android 8 | Classic ADB AUTH/RSA path is represented; no Wireless-debugging pairing prerequisite should be used | Blocked by minSdk 31 | Explicitly disabled below API 30; DEX min API 31 | Not supported; proof-of-concept required |
| API 28 — Android 9 | Classic AUTH exists; STLS is introduced in this API; TLS 1.3 pairing depends on bundled Conscrypt | Blocked by minSdk 31 | Explicitly disabled below API 30; DEX min API 31 | Not supported; proof-of-concept required |
| API 29 — Android 10 | Classic path; TLS 1.3 available at platform level per pairing source | Blocked by minSdk 31 | Explicitly disabled below API 30 | Not supported |
| API 30 — Android 11 | Classic path; modern audio path's stated floor | Blocked by minSdk 31 | Audio recorder permits API 30+, but daemon DEX still requires 31 | Not supported |
| API 31+ — Android 12+ | Current Wireless debugging pairing path | Supported by declared floor | Current daemon DEX floor and audio path align | Existing target family |

## Next gates / گام‌های بعدی

- Resolve the exact runtime dependency graph and inspect each AAR's minCompileSdk/minSdk metadata and merged manifest.
- Audit every Android framework symbol in app and daemon against API 26/28, including method references in class signatures, not just guarded call sites.
- Separate a classic TCP/RSA transport proof from the current Wireless-debugging pairing flow; add protocol-level tests for API 26 and 28.
- Build a daemon compatibility experiment with an API-26-compatible DEX floor only after source/API inventory; do not change the production daemon yet.
- Test on physical API 26 and 28 devices: connect, accept RSA key, reconnect after app/process restart, prove shell UID, launch daemon, verify daemon health/recovery.
- Only after these pass, evaluate audio capture and answering-machine behavior independently. Installability, authenticated shell, call capture, and answering-machine audio are separate acceptance gates.

- گراف دقیق وابستگی‌های runtime را resolve و metadata حداقل SDK/minCompileSdk هر AAR و Manifest ادغام‌شده را بررسی کنیم.
- تمام نمادهای framework در برنامه و دیمون را برای API 26/28 ممیزی کنیم؛ از جمله ارجاع‌های متد در امضای کلاس‌ها، نه فقط محل فراخوانی‌های guardشده.
- اثبات مسیر TCP/RSA کلاسیک را از Pairing فعلی Wireless debugging جدا کنیم و تست پروتکل API 26 و 28 بنویسیم.
- پس از تکمیل ممیزی API، یک آزمایش مستقل ساخت DEX با حداقل API 26 انجام دهیم؛ فعلاً دیمون production را تغییر ندهیم.
- روی گوشی واقعی API 26 و 28 اتصال، تأیید RSA، اتصال مجدد پس از restart برنامه، اثبات UID مربوط به shell، اجرای دیمون و سلامت/بازیابی آن را آزمایش کنیم.
- فقط پس از موفقیت این مراحل، ضبط صدا و منشی تلفنی را جداگانه ارزیابی کنیم. نصب‌پذیری، shell احراز هویت‌شده، ضبط تماس و صدای منشی تلفنی چهار معیار پذیرش مستقل‌اند.

## Explicit non-claims / مواردی که ادعا نمی‌کنیم

This inventory does not claim that stock Android 8/9 phones expose ADB TCP, that the app can enable it without user/device setup, that shell APIs are stable across OEMs, or that two-way PSTN capture/answering-machine injection will work on those releases.

این سند ادعا نمی‌کند گوشی‌های معمولی Android 8/9 پورت ADB TCP را باز دارند، برنامه بدون setup کاربر/دستگاه می‌تواند آن را فعال کند، APIهای shell بین سازندگان ثابت‌اند یا ضبط دوطرفه تماس سیم‌کارتی و تزریق صدای منشی تلفنی در این نسخه‌ها کار خواهد کرد.


## Follow-up daemon source audit / تکمیل ممیزی سورس دیمون

This follow-up first records additional API-level blockers found after the Phase A inventory. A subsequent implementation pass now isolates newer framework APIs, adds legacy fallbacks where their semantics are safe, and validates the daemon separately. The app/library minimum SDK and production DEX default remain unchanged.

این بخش، موانع دیگری را ثبت می‌کند که با بررسی مستقیم سورس دیمون پس از فهرست‌برداری فاز A پیدا شدند. این تغییر همچنان فقط ممیزی است و هیچ کد اجرایی، حداقل DEX، حداقل SDK برنامه یا رفتار ضبط صدا را تغییر نمی‌دهد.

| File / class | Confirmed source reference | API 26/28 risk and required treatment |
|---|---|---|
| `PhoneCapture.java` | Stores `AudioManager.OnModeChangedListener` as a field and registers/removes it directly. | API 31 callback must not remain in a class loaded on API 26/28. Isolate registration behind a separately loaded API-31 helper or use the existing polling fallback on older releases. Keep the current settle/recheck and capture-swap logic intact. |
| `Voip.java` — `Watch` | Stores `AudioManager.OnModeChangedListener` and directly calls `addOnModeChangedListener` / `removeOnModeChangedListener`. | Same verifier/linkage risk as `PhoneCapture`. Its existing polling fallback is suitable as the legacy behavior, but the API-31 listener type and calls must be isolated, not merely wrapped in `try/catch`. |
| `Voip.java` — audio record construction | Uses `AudioRecord.Builder.setContext(...)` on the API-31+ path. | The API-31 method must be invoked only through an API-gated helper/reflection path. Preserve the existing legacy AudioRecord construction path; verify its behavior on API 26/28. |
| `Workarounds.java` | Imports and directly references `android.content.AttributionSource` in the API-31+ `native_setup` branch. | A direct framework type reference in this class may cause verifier/linkage trouble on older Android even though the branch is guarded. Move the API-31 implementation into a separately loaded helper or resolve the class and methods reflectively by name. Keep the pre-31 `native_setup` signature separate and test it on both releases. |
| `Platform.simCallState()` | Reflectively obtains `SubscriptionManager.getActiveSubscriptionIdList()`, then directly calls `TelephonyManager.getCallStateForSubscription()`. | The latter is API 31. The current catch-all converts failure to `SIM_UNKNOWN`, but does not prove class verification safety or preserve call detection. Add a pre-31 fallback based on the API available there (at minimum default `TelephonyManager.getCallState()`), document its multi-SIM limitations, and test single-/dual-SIM behavior. |
| `shellserver/build.sh` | D8 is explicitly invoked with `--min-api 31`. | Even after source references are isolated, the current daemon DEX remains unsuitable for API 26/28. Lowering this flag is a separate build experiment and must follow source audit plus API-26/28 lint/build checks; do not change the production artifact yet. |

### API references that are not themselves blockers / ارجاع‌هایی که به‌تنهایی مانع نیستند

- `AudioManager.AudioPlaybackCallback` is available from API 26 and `AudioManager.AudioRecordingCallback` from API 24. They can remain in the API-26 daemon after compile/lint and runtime verification.
- `AudioRecord.Builder` predates API 26; the identified concern is the newer `setContext` method, not the builder class itself.
- The API-31 listener fallback must not silently change the current Android 12+ callback-driven behavior. For API 26/28, polling should be bounded to the active recording/watch lifecycle and retain the existing settle/recheck semantics.

- `AudioManager.AudioPlaybackCallback` از API 26 و `AudioManager.AudioRecordingCallback` از API 24 در دسترس‌اند؛ پس از بررسی build/lint و اجرای واقعی می‌توانند در دیمون API 26 باقی بمانند.
- خود `AudioRecord.Builder` قدیمی‌تر از API 26 است؛ مانع شناسایی‌شده متد جدیدتر `setContext` است، نه کلاس Builder.
- fallback مربوط به listener نباید رفتار callbackمحور Android 12 به بالا را تغییر دهد. در API 26/28، polling باید فقط در طول عمر فعال ضبط/پایش اجرا شود و منطق فعلی settle/recheck را حفظ کند.

### Ordered implementation gates / ترتیب اجرای اصلاحات

1. Isolate the API-31 audio-mode listener references in both `PhoneCapture` and `Voip.Watch`, retaining a legacy polling path.
2. Isolate `AudioRecord.Builder.setContext` and `AttributionSource` references so API-26/28 class loading does not resolve API-31 symbols.
3. Add a pre-31 SIM call-state fallback and tests that explicitly report its multi-SIM limitation.
4. Run daemon lint against API 26 (not only API 31), compile and dex with a dedicated API-26 experiment, and inspect the resulting DEX for newer framework references.
5. Only after these pass, evaluate audio-source availability and call capture on physical API-26/API-28 devices. Do not equate daemon startup with successful two-way call recording.

۱. ارجاع‌های listener سطح ۳۱ در هر دو کلاس `PhoneCapture` و `Voip.Watch` جدا شوند و polling قدیمی حفظ شود.
۲. ارجاع‌های `AudioRecord.Builder.setContext` و `AttributionSource` ایزوله شوند تا بارگذاری کلاس در API 26/28 به نمادهای API 31 وابسته نباشد.
۳. fallback تشخیص وضعیت تماس سیم‌کارت برای نسخه‌های پیش از ۳۱ اضافه شود و محدودیت آن در گوشی‌های چندسیم‌کارته با تست روشن شود.
۴. lint دیمون با حداقل API 26 اجرا شود (نه فقط 31)، سپس build و DEX آزمایشی API 26 ساخته و ارجاع‌های جدیدتر framework در آن بررسی شوند.
۵. فقط پس از موفقیت این مراحل، منبع‌های صوتی و ضبط تماس روی گوشی واقعی API 26/28 آزمایش شوند. اجرای دیمون به معنی موفقیت ضبط دوطرفه تماس نیست.

### Explicit non-claims / مواردی که همچنان ادعا نمی‌کنیم

This source audit does not prove that the API-31 references are the only blockers, that hidden APIs behave identically across OEMs, that `VOICE_CALL` is available to the shell on every Android 8/9 device, or that PSTN answering-machine audio can be injected. A full framework-symbol inventory, dependency metadata audit, daemon API-26 build, and physical-device tests remain required.

این ممیزی سورس ثابت نمی‌کند ارجاع‌های API 31 تنها موانع هستند، APIهای مخفی در همه سازندگان یکسان رفتار می‌کنند، منبع `VOICE_CALL` روی تمام دستگاه‌های Android 8/9 برای shell قابل استفاده است یا صدای منشی تلفنی به تماس سیم‌کارتی تزریق می‌شود. فهرست کامل نمادهای framework، ممیزی metadata وابستگی‌ها، build آزمایشی دیمون API 26 و آزمایش گوشی واقعی همچنان لازم‌اند.


## Phase B implementation / پیاده‌سازی فاز B

The following source changes are now in the compatibility follow-up branch. They are implementation work, not proof of device-level support:

- The daemon call watcher uses the long-standing `PhoneStateListener` registration path instead of extending API-31 `TelephonyCallback`. This removes API-31 class linkage from the watcher and keeps call-state notifications available on API 26/28.
- API-31 audio-mode callbacks are registered reflectively. Where the callback does not exist, the phone-call capture polls the audio mode only for the lifetime of that capture, and the VoIP watcher retains its existing bounded polling loop. The call watcher also polls while the daemon is active when the callback is unavailable.
- `AudioRecord.Builder.setContext`, `setPrivacySensitive`, audio capture-policy/silenced-state queries, active-recording configuration, and the selected communication-device query are resolved only when available. Missing pre-API-29/30/31 observations use conservative defaults; they are not reported as positive capabilities.
- `Platform.simCallState()` uses the default subscription's `TelephonyManager.getCallState()` before API 31. This is intentionally a single/default-SIM fallback; it does not claim complete multi-SIM visibility.
- Call termination uses `TelecomManager.endCall()` from API 28 onward and the legacy `TelephonyManager.endCall()` path before API 28. Emergency-number checks use the older `PhoneNumberUtils` API before API 29.
- `Workarounds` resolves `AttributionSource` by reflection so API-31 framework types are not linked by the shared workaround class on older Android versions.
- `shellserver/build.sh` keeps `DAEMON_MIN_API=31` as its production default. Setting `DAEMON_MIN_API=26` is an isolated DEX compatibility experiment only; it does not lower the shipped daemon's default floor.

موارد زیر در شاخه تکمیلی سازگاری پیاده‌سازی شده‌اند. این تغییرات کار اجرایی هستند، نه اثبات پشتیبانی روی دستگاه واقعی:

- پایش تماس دیمون به‌جای ارث‌بری از `TelephonyCallback` سطح API 31، از مسیر قدیمی‌تر و سازگار `PhoneStateListener` استفاده می‌کند.
- callback تغییر حالت صوتی API 31 به‌صورت reflective ثبت می‌شود. در نسخه‌هایی که این callback وجود ندارد، پایش تماس و تماس‌های VoIP از polling محدود به طول عمر watcher/capture استفاده می‌کنند.
- متدهای جدید `AudioRecord.Builder`، تنظیم privacy، سیاست ضبط، وضعیت silenced، پیکربندی ضبط فعال و دستگاه ارتباطی فقط در صورت وجود و از طریق reflection خوانده می‌شوند. نبود این قابلیت‌ها با مقدار محافظه‌کارانه گزارش می‌شود و به‌عنوان قابلیت موجود تفسیر نمی‌شود.
- پیش از API 31، `Platform.simCallState()` از `TelephonyManager.getCallState()` برای سیم‌کارت پیش‌فرض استفاده می‌کند. این fallback پوشش کامل چندسیم‌کارته را تضمین نمی‌کند.
- پایان تماس از API 28 به بعد از `TelecomManager.endCall()` و پیش از آن از مسیر قدیمی `TelephonyManager.endCall()` استفاده می‌کند. بررسی شماره اضطراری در نسخه‌های پیش از API 29 از `PhoneNumberUtils` استفاده می‌کند.
- `Workarounds` نوع `AttributionSource` را با reflection می‌خواند تا کلاس مشترک به نوع API 31 وابستگی مستقیم نداشته باشد.
- مقدار پیش‌فرض تولیدی `DAEMON_MIN_API=31` باقی مانده است. مقدار `DAEMON_MIN_API=26` فقط برای آزمایش مستقل ساخت DEX است و کف نسخه تولیدی را تغییر نمی‌دهد.

### Focused CI policy / سیاست CI متمرکز

- Documentation-only changes run the documentation generator/consistency check only.
- Daemon-only changes run `:daemon-tests:test`, `:daemon-lint:lint`, and the isolated API-26 daemon compile/DEX experiment. They do not rebuild the app APK or rerun R8.
- Changes that can affect app code, dependencies, Gradle, tooling, or the release pipeline continue to run the full Android validation workflow.
- Full release validation remains an explicit release-stage activity.

- تغییرات صرفاً مستنداتی فقط بررسی تولید و یکپارچگی مستندات را اجرا می‌کنند.
- تغییرات صرفاً مربوط به دیمون فقط تست‌های دیمون، Lint دیمون و آزمایش مستقل compile/DEX با API 26 را اجرا می‌کنند؛ APK برنامه دوباره ساخته نمی‌شود و R8 تکراری اجرا نمی‌شود.
- تغییرات کد برنامه، وابستگی‌ها، Gradle، ابزارها یا خط انتشار همچنان بررسی کامل اندروید را اجرا می‌کنند.
- اعتبارسنجی کامل انتشار برای مرحله انتشار نگه داشته می‌شود.

### Remaining proof / شواهد باقی‌مانده

The app and libadb still declare API 31 minimums, so the application is not installable on Android 8/9 yet. The production daemon DEX still defaults to API 31. Resolved dependency AAR metadata and the merged app manifest have not yet been cleared for API 26. The API-26 DEX experiment cannot establish hidden-API availability, ADB TCP reachability, VOICE_CALL access, two-way PSTN capture, or answering-machine audio injection. Physical Android 8/API26 and Android 9/API28 device testing remains mandatory before any support claim.

حداقل SDK برنامه و libadb هنوز 31 است؛ بنابراین خود برنامه هنوز روی Android 8/9 نصب نمی‌شود. DEX تولیدی دیمون نیز همچنان به‌صورت پیش‌فرض API 31 است. metadata واقعی AARهای resolveشده و Manifest نهایی برنامه هنوز برای API 26 تأیید نشده‌اند. آزمایش DEX با API 26 دسترسی به APIهای مخفی، بازبودن ADB TCP، دسترسی به VOICE_CALL، ضبط دوطرفه تماس سیم‌کارتی یا تزریق صدای منشی تلفنی را ثابت نمی‌کند. پیش از هر ادعای پشتیبانی، آزمایش روی دستگاه واقعی Android 8/API26 و Android 9/API28 الزامی است.
