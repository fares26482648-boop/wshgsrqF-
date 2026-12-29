# دليل الإعداد والنشر الكامل — Facebook AI Manager

## 1. إعداد Meta Developer App (الرسمي)
1. افتح [Meta for Developers](https://developers.facebook.com/apps) وأنشئ تطبيقًا من نوع **Business**.
2. أضف منتج **Facebook Login**.
3. في إعدادات OAuth Redirect URIs أضف:
   - `fbaimanager://oauth/callback`
4. اطلب الصلاحيات الرسمية (Permissions) من قسم **App Review > Permissions and Features**:
   - `public_profile`
   - `pages_show_list` (عرض الصفحات التي يديرها المستخدم)
   - `pages_read_engagement` (قراءة التعليقات والتفاعل)
   - `pages_manage_posts` (النشر الرسمي على الصفحات)
   - `pages_manage_engagement` (الرد على التعليقات وإخفاؤها/حذفها)
   - `pages_messaging` (إدارة رسائل Messenger ضمن نافذة 24 ساعة)
   - `read_insights` (إحصائيات الوصول والتفاعل الحقيقية)
5. **أمان هام:** لا تضع `META_APP_SECRET` داخل تطبيق Android إطلاقًا — يُحفظ فقط في Google Cloud Secret Manager للـ Backend.

## 2. ملاحظة رسمية بخصوص الجروبات (Facebook Groups)
أوقفت Meta واجهة النشر الآلي داخل الجروبات لمعظم التطبيقات الخارجية. لذلك يلتزم التطبيق بسياسات Meta الرسمية: قسم **إدارة الجروبات** يحفظ روابط الجروبات وينشئ محتوى مخصصًا بالذكاء الاصطناعي مع جدول تجهيز ونسخ/فتح الجروب دون أي نشر آلي مخالف.

## 3. نشر السيرفر السحابي (Google Cloud Run)
```bash
cd backend
cp .env.example .env
# قم بإنشاء مفتاح تشفير 32-byte للرموز:
node -e "console.log(require('crypto').randomBytes(32).toString('base64'))"

gcloud run deploy facebook-ai-manager-backend \
  --source . \
  --region europe-west3 \
  --allow-unauthenticated \
  --set-env-vars FIREBASE_PROJECT_ID=gen-lang-client-0989360160,FIRESTORE_DATABASE_ID=ai-studio-android-facebook-e077c3b7-4313-41d8-8b2c-fb114ca0bbee,META_APP_ID=YOUR_APP_ID,META_REDIRECT_URI=fbaimanager://oauth/callback \
  --set-secrets META_APP_SECRET=META_APP_SECRET:latest,TOKEN_ENCRYPTION_KEY=TOKEN_ENCRYPTION_KEY:latest,SCHEDULER_SECRET=SCHEDULER_SECRET:latest,GEMINI_API_KEY=GEMINI_API_KEY:latest
```

## 4. جدولة النشر التلقائي (يعمل والهاتف مغلق) — Cloud Scheduler
```bash
gcloud scheduler jobs create http fb-ai-manager-publish-scheduler \
  --location europe-west3 \
  --schedule "*/5 * * * *" \
  --time-zone "Africa/Cairo" \
  --uri "https://YOUR_CLOUD_RUN_URL/api/jobs/run-scheduled" \
  --http-method POST \
  --headers "Content-Type=application/json,X-Scheduler-Secret=YOUR_SCHEDULER_SECRET" \
  --message-body "{}"
```

## 5. ربط تطبيق Android بالسيرفر
- من لوحة **Secrets** في AI Studio أضف المتغيرات العامة فقط (ليست أسرارًا):
  - `BACKEND_BASE_URL=https://YOUR_CLOUD_RUN_URL`
  - `META_APP_ID=YOUR_META_APP_ID`
- أو أدخل رابط Cloud Run وMeta App ID مباشرة داخل شاشة **الإعدادات** في التطبيق.
- يعمل **Gemini AI** داخل تطبيق Android عبر **Firebase AI Logic + App Check** مباشرة بدون الحاجة لإدخال `GEMINI_API_KEY` في الهاتف.

## 6. استخراج ملف APK / AAB
من قائمة الإعدادات في AI Studio اختر تصدير/بناء APK أو AAB، أو محليًا:
```bash
./gradlew :app:assembleRelease
```
تأكد من إعداد مفتاح التوقيع (Signing Key) وإضافة بصمة SHA-1 وSHA-256 لنسخة الإنتاج داخل Firebase Console.
