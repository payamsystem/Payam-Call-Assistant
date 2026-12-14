# ممیزی سازگاری Android 8 و 9 — Payam Call Assistant

تاریخ بررسی: 2026-12-14  
مبنای بررسی: شاخه `main` در زمان بررسی  
شاخه گزارش: `audit/android-8-9-compatibility`

## جمع‌بندی اجرایی

هدف محصول، نصب هسته برنامه روی Android 8.0 (API 26) و Android 9 (API 28) است. اما موتور ضبط فعلی JemRec را نمی‌توان با تغییر ساده `minSdk` به این نسخه‌ها منتقل کرد. چند وابستگی معماری، نه صرفاً تنظیمات Gradle، حداقل Android 12 (API 31) را تحمیل می‌کنند.

**تصمیم فعلی:** تا پایان امکان‌سنجی، `minSdk` شاخه اصلی تغییر نمی‌کند. موتور فعلی Android 12+ حفظ می‌شود و مسیر قدیمی به‌صورت جداگانه بررسی خواهد شد.

## یافته‌های تأییدشده در سورس

| محل | وضعیت فعلی | اثر بر Android 8/9 |
|---|---|---|
| `app/build.gradle.kts` | `minSdk = 31` | APK فعلی روی API 26/28 نصب نمی‌شود. |
| `libadb/build.gradle.kts` | `minSdk = 31` | ماژول ارتباط ADB نیز API 26/28 را هدف نمی‌گیرد. |
| `shellserver/build.sh` | `d8 --min-api 31` و توضیح صریح «Android 12 and later» | Daemon فعلی برای Android 12+ ساخته می‌شود. |
| `docs/DEVELOPMENT.md` | daemon و lint با کف API 31 توصیف شده‌اند | تست‌ها و قرارداد فعلی نیز کف 31 را فرض می‌کنند. |
| `DaemonLauncher.kt` | انتقال فایل daemon و اجرای آن از طریق ADB shell | بدون transport و daemon سازگار، ضبط فعلی راه‌اندازی نمی‌شود. |
| `AnsweringMachine.kt` | تنظیمات و تصمیم‌گیری سمت اپ؛ اجرای واقعی در daemon | UI/تنظیمات به‌تنهایی منشی تلفنی ایجاد نمی‌کنند. |
| `AndroidManifest.xml` | سرویس تماس با foreground service type از نوع `specialUse` | مسیر سرویس باید برای نسخه‌های قدیمی بازبینی شود؛ typeهای جدید باید فقط در نسخه‌های مربوط به API استفاده شوند. |

## ناسازگاری‌های API که در کد برنامه نیز دیده شد

در بررسی تکمیلی `CallMonitorService.kt` دو مورد مشخص پیدا شد که پیش از هر تلاش برای نصب روی API 26/28 باید اصلاح یا از مسیر legacy جدا شوند:

- `AudioManager.OnModeChangedListener` به‌عنوان نوع یک property در سرویس استفاده شده است؛ این API از سطح 31 است. باید type و ثبت listener به پیاده‌سازی جداگانه یا مسیر محافظت‌شده منتقل شود تا بارگذاری کلاس در Android 8/9 به نوع ناموجود وابسته نباشد.
- `Notification.Builder.setForegroundServiceBehavior(...)` در ساخت notification فراخوانی می‌شود، در حالی که این API از Android 12/API 31 است. این فراخوانی باید فقط روی API 31+ انجام شود؛ برای API پایین‌تر notification بدون این رفتار ساخته شود.

این دو مورد علاوه بر موانع ADB/daemon هستند؛ حتی پس از ساخت transport جایگزین نیز باید پیش از اجرای سرویس تماس اصلاح شوند.

## مانع معماری اصلی

1. **مسیر ADB کلاسیک و Wireless debugging:** کد Revive یک مسیر اتصال از طریق پورت کلاسیک adbd نیز دارد که به Wireless debugging وابسته نیست؛ اما فقط وقتی قابل استفاده است که adbd روی پورت TCP پیکربندی‌شده‌ای گوش کند و propertyهای خود adbd همان پورت را تأیید کنند (در کد: `service.adb.tcp.port` و در صورت خالی بودن `persist.adb.tcp.port`). اگر چنین پورتی تنظیم نشده باشد، روی گوشی معمولی مسیر کلاسیک در دسترس نیست. مسیر pairing/Wireless debugging نیز در Android 8/9 وجود ندارد. اگر propertyهای adbd قابل خواندن نباشند، یک استثنای محدود وجود دارد: وقتی JemRec در همین boot درخواست بازکردن پورت خودش را ثبت کرده باشد، کد می‌تواند پورت ذخیره‌شده خودش را بدون تأیید property امتحان کند؛ همچنین پورت ۵۵۵۵ فقط در صورت ثبت بازشدن آن در همین boot یا رفتار پیش‌فرض emulator امتحان می‌شود. این fallback به معنی فعال بودن عمومی ADB TCP روی گوشی نیست. هنوز با سورس فعلی نمی‌توان پشتیبانی این مسیر کلاسیک را روی Android 8 یا 9 تأیید کرد؛ باید روی دستگاه واقعی و نسخه دقیق adbd آزمایش شود.
2. **Shell daemon:** daemon فعلی با `--min-api 31` ساخته می‌شود و کد آن برای کف Android 12 lint می‌شود. پایین آوردن minSdk اپ، این daemon را سازگار نمی‌کند.
3. **دسترسی صدای تماس:** Android API عمومی و یکسانی برای دریافت صدای دوطرفه تماس سیم‌کارتی توسط برنامه عادی ارائه نمی‌کند. نتیجه به مسیر صوتی، firmware، سازنده و امتیازهای سیستمی دستگاه وابسته است.
4. **منشی تلفنی:** منشی فعلی فقط یک صفحه تنظیمات نیست؛ daemon تماس را مدیریت می‌کند، greeting را به مسیر صوتی تماس می‌فرستد و پیام تماس‌گیرنده را ضبط می‌کند. APIهای عمومی screening به‌تنهایی امکان پاسخ‌گویی صوتی و تزریق صدای greeting به هر تماس سیم‌کارتی را نمی‌دهند.

## نکته مهم درباره تنظیمات SDK

`compileSdk`، `targetSdk` و `minSdk` سه مفهوم مستقل‌اند. مستندات Android توضیح می‌دهد که می‌توان با SDK جدید کامپایل کرد و همچنان نسخه‌های قدیمی‌تر را هدف گرفت؛ به شرط آنکه APIهای جدید در زمان اجرا guard شوند و تمام وابستگی‌ها حداقل نسخه موردنیاز را پشتیبانی کنند.

پس compileSdk 37.1 به‌تنهایی مانع Android 8 نیست. موانع واقعی این پروژه، حداقل نسخه ماژول‌ها، transport مبتنی بر Wireless debugging، daemon و APIهای استفاده‌شده در زمان اجرا هستند.

## طرح فنی پیشنهادی

### مسیر ۱ — هسته قابل نصب روی API 26+

- رابط کاربری، تنظیمات، آرشیو، پخش فایل، یادداشت‌ها و مدیریت محلی را از transport ضبط جدا کنیم.
- برای نسخه قدیمی، مسیر build جداگانه در نظر بگیریم تا وابستگی `:libadb` و daemon فعلی وارد APK قدیمی نشوند.
- APIهای جدید Android را در لایه‌های مناسب با بررسی نسخه محافظت کنیم.
- حداقل نسخه واقعی کتابخانه‌ها را از metadata وابستگی‌ها و اجرای build بررسی کنیم؛ هنوز این بررسی build-time انجام نشده است.

### مسیر ۲ — موتور ضبط

- موتور فعلی JemRec بدون تغییر برای API 31+ حفظ شود.
- برای API 26/28 ابتدا امکان‌سنجی سازنده‌محور انجام شود؛ هر adapter باید روی دستگاه واقعی و با ثبت مدل، نسخه سیستم، مسیر صوتی و نتیجه ضبط تأیید شود.
- هیچ ادعای «ضبط دوطرفه روی همه گوشی‌ها» منتشر نشود.
- اگر هیچ مسیر قابل اتکایی برای یک دستگاه وجود نداشت، برنامه باید صریحاً قابلیت را غیرفعال/ناسازگار اعلام کند، نه اینکه فایل بی‌صدا یا یک‌طرفه را ضبط موفق نشان دهد.

### مسیر ۳ — منشی تلفنی

- منشی تلفنی سیم‌کارتی و VoIP دو قابلیت جداگانه محسوب شوند.
- ابتدا بررسی شود آیا دستگاه/سازنده راهکار مجاز برای پاسخ خودکار و مسیر صوتی دارد.
- `CallScreeningService` یا `ConnectionService` به‌عنوان راه‌حل عمومی تزریق greeting به تماس سیم‌کارتی فرض نشوند.
- در نبود پشتیبانی دستگاه، قابلیت‌های مکمل مانند مدیریت greeting و پیام‌های ذخیره‌شده ارائه شوند؛ اما به‌عنوان پاسخ خودکار واقعی معرفی نشوند.

## مراحل بعدی و معیار پذیرش

1. استخراج همه استفاده‌های API 29+، 30+، 31+ و 34+ در Kotlin، Java، manifest و daemon.
2. بررسی `minSdk` همه AARها و کتابخانه‌های runtime و ساخت یک جدول سازگاری.
3. ساخت یک variant قدیمی که از `:libadb` و daemon فعلی مستقل باشد.
4. اجرای lint با کف API 26 و تست‌های JVM/Robolectric مناسب API 26 و 28.
5. نصب APK روی حداقل یک گوشی Android 8 و یک گوشی Android 9.
6. آزمون جداگانه تماس ورودی/خروجی، صدای هر دو طرف، speaker/earpiece/Bluetooth، منشی تلفنی، ذخیره پیام، توقف اجباری و reboot.
7. فقط پس از موفقیت تست‌های واقعی، اعلام قابلیت‌های پشتیبانی‌شده برای هر مدل گوشی.

## وضعیت آزمایش

- بررسی فایل‌های تنظیمات، manifest، launcher، lifecycle، answering machine، سرویس تماس و اسناد توسعه انجام شد.
- Context7 برای مستندات Android Developers و Android Gradle Plugin استفاده شد.
- **هیچ build یا تست دستگاهی در این ممیزی اجرا نشده است.**
- در این مرحله فقط گزارش ممیزی ثبت می‌شود؛ `minSdk`، manifest، شناسه برنامه و موتور ضبط دست‌کاری نشده‌اند.

---

# Android 8 and 9 compatibility audit

**Date:** 2026-12-14  
**Audited base:** `main`  
**Report branch:** `audit/android-8-9-compatibility`

## Executive conclusion

The product goal is to make the shared app core installable on Android 8.0 (API 26) and Android 9 (API 28). The current JemRec recording engine cannot be brought to those releases by changing `minSdk` alone. Its transport, embedded daemon, and module configuration deliberately have Android 12 (API 31) as their runtime floor.

**Current decision:** Do not change `minSdk` on the main branch during feasibility work. Preserve the current Android 12+ engine and investigate a separate legacy path.

## Confirmed source findings

- `app/build.gradle.kts`: `minSdk = 31`.
- `libadb/build.gradle.kts`: `minSdk = 31`.
- `shellserver/build.sh`: dexes the daemon with `--min-api 31` and documents Android 12+ as its floor.
- `docs/DEVELOPMENT.md`: documents the daemon and lint floor as API 31.
- `DaemonLauncher.kt`: starts the embedded daemon through an ADB shell transport.
- `AnsweringMachine.kt`: stores settings and makes app-side decisions; the daemon performs the actual call handling, greeting playback and message capture.
- `AndroidManifest.xml`: declares foreground-service types and services that need a compatibility review for older releases.
- `CallMonitorService.kt`: references `AudioManager.OnModeChangedListener` / `addOnModeChangedListener` (API 31) and calls `Notification.Builder.setForegroundServiceBehavior(...)` (API 31). The listener type, registration and removal must be isolated behind an API-31 implementation or another load-safe abstraction; the notification call must be guarded and omitted below API 31.

## Main architectural blockers

1. The transport has two paths, not Wireless debugging alone. Revive can connect through adbd's classic TCP port without Wireless debugging, but only when adbd is configured to listen on a port confirmed by its own properties (`service.adb.tcp.port`, falling back to `persist.adb.tcp.port`). A normal phone with no such configured port has no classic-port route. The pairing/Wireless debugging path is unavailable on Android 8/9. There is one narrow fallback when adbd's port properties are unreadable: if JemRec recorded that it requested its own port during the current boot, it may try that saved port without property confirmation; port 5555 may also be tried only if JemRec recorded opening it during this boot or the emulator listens there by default. This fallback does not mean ADB-over-TCP is generally enabled on ordinary phones. Whether the classic-port route works on Android 8 or 9 remains unverified and must be tested against real devices and their adbd builds.
2. The daemon is built with API 31 as its minimum runtime API.
3. Ordinary third-party apps do not have a universal public API for capturing both sides of cellular calls. Results depend on device firmware, audio routing and privileged/OEM capabilities.
4. The answering machine depends on the daemon's call control and audio path. Call-screening APIs alone do not provide a universal way to answer a cellular call and inject a greeting.

## Recommended implementation

- Separate the shared UI, local archive, playback and settings from the recording transport.
- Build a legacy variant that does not package or depend on the current `:libadb` module or API-31 daemon.
- Keep the existing recorder unchanged for API 31+.
- Investigate OEM-specific recording/answering adapters for API 26/28, and only advertise combinations verified on real devices.
- Keep cellular and VoIP answering-machine capabilities distinct.
- Audit every newer platform API and every runtime dependency before lowering the app floor.

## Acceptance criteria

1. Inventory API-level-specific calls in app, manifest and daemon.
2. Verify each runtime dependency's minSdk/AAR metadata.
3. Build a legacy variant independent of the current ADB transport and daemon.
4. Run lint and automated tests against API 26 and 28.
5. Install and test on at least one real Android 8 and one real Android 9 phone.
6. Test incoming/outgoing calls, both audio sides, speaker/earpiece/Bluetooth, answering, message storage, force-stop and reboot.
7. Publish only device combinations that pass real-device tests.

## Test status

Source/configuration review and Context7 documentation review were performed. **No Gradle build, emulator run or real-device test was performed for this audit.** Only this audit document is added; no minSdk, manifest, application ID or recording-engine code is changed.
