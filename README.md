# Seif Cam v1.0.0 — تطبيق الكاميرا الاحترافي (Honor / Android)

تطبيق كاميرا احترافي مبني بـ **Kotlin + Jetpack Compose + Camera2 API** بواجهة **AMOLED True Black (`#000000`)** جاهز للبناء التلقائي عبر **GitHub Actions** ونشر نسخة **Release APK** مباشرة في **GitHub Releases**.

## أبرز المميزات
- **محرك Camera2 احترافي بالكامل**: تحكم يدوي في **ISO / Shutter Speed / EV / White Balance (Kelvin) / Manual Focus / AE-AF Lock**.
- **تصوير RAW (DNG) + JPEG**: حفظ ملفات DNG الخام (إذا كان الحساس يدعمها) بجانب JPEG بجودة قابلة للضبط (حتى 100%).
- **وضع Night Burst**: التقاط ودمج متعدد الإطارات (Multi-frame stacking) لتقليل النويز ورفع تفاصيل الإضاءة الضعيفة.
- **8 فلاتر ألوان سينمائية حية (Looks)**: *Natural, Leica Classic, Portra 400, Cinema T&O, Noir B&W, Golden Hour, Crisp Vivid, Matte Film* مع شريط تحكم في الشدة (`0%–100%`).
- **أدوات المحترفين (Pro HUD)**: *Live Luma Histogram*, *Highlights Clipping Warning*, *Horizon Level (Sensor)*, *Grid Overlays (3×3 / Golden / 4×4 / Crosshair)*.
- **فيديو سينمائي (4K / 1080p / 720p)**: معدلات `24 / 30 / 60 fps` مع `OIS` و`H.264/AAC`.
- **إطار توقيع SEIF CAM اختياري**: يضيف اسم التطبيق والموديل وبيانات الـ EXIF أسفل الصورة.
- **معرض داخلي + فحص EXIF** + **شاشة تشخيص كاميرا Honor (Camera2 Diagnostics)**.
- **دعم أزرار الصوت (Volume Shutter)** والعدّاد التنازلي (`3s / 5s / 10s`) والاهتزاز اللمسي.

## طريقة بناء الـ APK عبر GitHub Actions
1. أنشئ Repository جديد على GitHub (مثلاً `SeifCam`).
2. ارفع محتويات هذا المجلد (تأكد أن مجلد `.github/workflows/build-apk.yml` في الجذر).
3. ادخل على تبويب **Actions** — هيبدأ البناء تلقائياً.
4. بعد انتهاء البناء، افتح **Releases** وحمّل ملف **`SeifCam-v1.0.0.apk`** وثبّته مباشرة على موبايلك Honor.
