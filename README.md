# RYSAL (ريسال) — Android Messaging App (`v2.2.0`, `versionCode = 3`)

تطبيق مراسلة فوري أصلي لنظام Android مبني بـ **Kotlin + Jetpack Compose + Material 3 + Room + DataStore + Firebase Auth/Firestore + WebRTC**، بتصميم أخضر وأبيض مع الوضع الداكن، ودعم كامل للعربية (`RTL`) والإنجليزية.

> **تنبيه مهم حول نوع ملف التثبيت:** ملف **`RYSAL-v2.2.0.apk`** (و`APK/app-debug.apk` داخل `RYSAL-Complete.zip`) هو **Debug APK** موقّع بمفتاح التطوير القياسي، وليس Release APK موقّعًا بمفتاح نشر إنتاجي، لأن مفتاح Release وكلمات مروره غير متوفرة في بيئة البناء.

---

## 1. المعلومات الأساسية للإصدار
| البند | القيمة |
| --- | --- |
| الاسم | **RYSAL (ريسال)** |
| معرّف التطبيق (`applicationId`) | `com.aistudio.rysal.mkrxqp` |
| الإصدار (`versionName`) | `2.2.0` |
| رقم البناء (`versionCode`) | `3` |
| مشروع Firebase | `gen-lang-client-0704448319` |
| قاعدة Firestore المسماة | `ai-studio-android-rysal-e12ce9a5-614f-4189-9a5d-57f6136439cc` |
| حالة التسجيل العام | مغلق افتراضيًا (`registrationOpen = false`) حتى يفتحه المالك |

---

## 2. المزايا الرئيسية
- محادثات فورية (1-1 ومجموعات) مع حفظ محلي `Room` وإرسال آمن دون تكرار عند عودة الإنترنت.
- مكالمات صوتية وفيديو عبر **WebRTC** (`stream-webrtc-android`) مع طلب صلاحيات وقت التشغيل ودعم خادم TURN اختياري وإعادة ربط `ICE restart`.
- بحث دقيق باسم المستخدم `@username` فقط دون استعراض قائمة المستخدمين.
- حالات (Stories) لمدة 24 ساعة، تفاعلات، تعديل مع سجل تعديلات، رسائل مؤقتة، استطلاعات، أقسام فرعية، وحماية من السبام.
- نسخ احتياطي محلي مشفر بالكامل (`AES-256-GCM` + `PBKDF2WithHmacSHA256` مع 120,000 دورة).
- لوحة تحكم مالك (`OWNER`) محمية من الخادم عبر `firestore.rules` ووثيقة `system/owner_lock`.

---

## 3. طريقة التثبيت على Android
1. نزّل ملف **`APK/app-debug.apk`** من داخل `RYSAL-Complete.zip` (أو **`RYSAL-v2.2.0.apk`** من صفحة GitHub Releases بعد رفع المشروع).
2. فعّل **"السماح بالتثبيت من هذا المصدر"** إذا طلب النظام ذلك.
3. أكمل التثبيت وتأكد داخل **الإعدادات ← التحديثات** أو **لوحة المالك** من ظهور الإصدار **`v2.2.0`** ورقم البناء **`3`**.

*(لا تثبّت الملف القديم `RYSAL_Delivery_Package.zip` — فهو نسخة `v1.0` القديمة باللونين الأسود والذهبي.)*

---

## 4. التشغيل والبناء من المصدر
```bash
# تشغيل اختبارات JVM وRobolectric
./gradlew :app:testDebugUnitTest

# بناء ملفات Debug APK (مع ABI splits + Universal APK)
./gradlew :app:assembleDebug
```
مخرجات البناء تكون في `app/build/outputs/apk/debug/`.

لبناء نسخة Release موقّعة بمفتاحك الخاص (خارج المستودع):
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=...
export KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

---

## 5. الأمان والخصوصية في المستودع
- تم تحديث `.gitignore` لاستبعاد جميع المفاتيح الخاصة والملفات الحساسة (`*.jks`, `*.keystore*`, `debug.keystore.base64`, `.env`, `*.apk`, `*.zip`, `local.properties`, `service-account*.json`) مع السماح الصريح بـ `!app/google-services.json`.
- **لا توجد أي أسرار أو كلمات مرور أو مفاتيح توقيع خاصة** داخل ملفات الكود أو الحزمة.
- ملف `app/google-services.json` يحتوي فقط على إعدادات عميل Android القياسية (وليس مفتاح حساب خدمة)، وهو لازم لتوليد `default_web_client_id` تلقائيًا عبر Google Services Plugin.
- راجع ملف `.env.example` لإعداد متغيرات خادم TURN الاختيارية عبر Secrets أو متغيرات البيئة.
- راجع `CHANGELOG.md` لقائمة التعديلات والإصلاحات في `v2.2.0`.

---

## 6. الرفع إلى GitHub وبناء Release تلقائيًا
يحتوي المشروع على ملف Workflow جاهز في `.github/workflows/build-apk.yml`:
1. تأكد من وجود `app/google-services.json` في المستودع **أو** أضف محتواه (JSON خام أو Base64) كـ GitHub Actions Secret باسم **`GOOGLE_SERVICES_JSON`** في `Settings → Secrets and variables → Actions`.
2. يفحص الـ Workflow تلقائيًا قبل تشغيل Gradle صحة JSON ومطابقة `project_id` و`package_name` (`com.aistudio.rysal.mkrxqp`) ووجود OAuth Web Client (`client_type = 3`)، ويتحقق أيضًا من توليد `default_web_client_id` قبل ترجمة Kotlin وبناء APK.
3. بعد الدفع، أنشئ Tag باسم `v2.2.0` وارفعه لتفعيل بناء **Debug APK** وإنشاء GitHub Release تلقائيًا:
   ```bash
   git tag v2.2.0
   git push origin v2.2.0
   ```
*(ملاحظة: هذا الـ Workflow لم يُشغّل داخل GitHub بعد لعدم توفر صلاحيات GitHub في بيئة البناء الحالية.)*

---

## 7. قواعد Firestore والاختبار
```bash
firebase deploy --only firestore:rules
```
لاختبار القواعد محليًا (عبر Firebase Emulator): راجع `firestore.test.js` و`firebase.json`.
