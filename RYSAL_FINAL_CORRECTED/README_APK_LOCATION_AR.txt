أين يوجد ملف APK النهائي؟ (مهم جدًا)
====================================
مجلد project/ يحتوي على ملفات المشروع والمصدر فقط (بدون مجلدات build الثقيلة).
ملف التثبيت النهائي الفعلي (APK) موجود في المسار التالي:

  RYSAL_FINAL_CORRECTED/apk/app-debug.apk

بيانات النسخة الحالية المؤكدة:
- applicationId: com.aistudio.rysal.mkrxqp
- versionCode: 2
- versionName: 2.1.0
- الحجم: 74,496,089 بايت
- SHA-256: 4b506b090d3006e243db8f55045475616f6011dbb33c2775acb1fbdb28ecdc16

محتويات الحزمة:
- apk/app-debug.apk          -> ملف APK النهائي الجاهز للتثبيت
- screenshots/               -> صور الشاشات الفعلية من Compose (Robolectric Native Graphics) + الأيقونة والبنر
- server/                    -> قواعد Firestore وملف الاختبارات وملفات الإعدادات
- test_reports/unit_test_xml -> تقارير اختبارات JUnit/Robolectric (43/43 ناجح)
- project/                   -> كامل الكود المصدري للمشروع (101 ملف)
- BUILD_REPORT.txt           -> تقرير البناء والاختبارات والإفصاح الصادق
- APK_VERIFICATION.txt       -> ناتج الفحص الثنائي الفعلي (aapt2 + apksigner + SHA-256)

قبل التثبيت على هاتفك:
احذف النسخة القديمة (versionCode = 1) إن وُجدت، ثم ثبّت apk/app-debug.apk
وتأكد من ظهور الشاشة باللون الأخضر والأبيض وظهور شارة v2.1.0 داخل لوحة المالك.
