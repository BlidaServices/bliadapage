# AGENTS.md — قواعد إنشاء المشروع وبنائه

هذه القواعد تخص **طريقة بناء المشروع وتسليمه**، وليست وصفًا لنوع التطبيق. يجب على أي وكيل يعمل على هذا المستودع اتباعها حرفيًا.

## 1. المستودع والفرع

- المستودع الرسمي: `BlidaServices/bliadapage` على GitHub.
- الفرع الرئيسي: `main`. لا تعمل على فرع آخر إلا لسبب مؤقت ثم ادمجه في `main`.
- لا تستعمل `force push` ولا تحذف الوسوم أو الإصدارات (`releases`) القديمة.
- التوثيق داخل المشروع يكون بالعربية مع المصطلحات التقنية بالإنجليزية.

## 2. المصادقة على GitHub

- استعمل أداة `gh` المثبتة على الجهاز والحساب النشط `BlidaServices`.
- المصادقة موجودة مسبقًا في `~/.config/gh/hosts.yml`؛ لا تطلب من المستخدم لصق التوكن ولا تطبعه ولا تكتبه في أي ملف أو سجل أو commit.
- أوامر الدفع: `git push origin main` بعد `git add` و`git commit`.
- أوامر متابعة البناء: `gh run list -R BlidaServices/bliadapage` و`gh run watch <id> -R BlidaServices/bliadapage --exit-status` و`gh run view <id> -R BlidaServices/bliadapage --log-failed`.
- عند إنشاء مستودع جديد أو استخدام مستودع بلا أسرار، انسخ الأسرار الأربعة المذكورة في قسم التوقيع من النسخة المحفوظة؛ لا تُنشئ مفتاحًا بديلًا.

## 3. أداة البحث الإلزامية: Kagi المثبتة على الجهاز

- استعمل **أمر `kagi` المثبت على الجهاز** (`which kagi`) في الطرفية، وليس Kagi MCP ولا واجهة API خارجية.
- قبل أي قرار معماري أو اختيار API أو تخطيط أو سلوك: نفّذ بحثًا مثل:
  ```bash
  kagi search "Android InputMethodService ..."
  ```
- سجّل ملخص النتائج والقرار المتخذ في وصف الـ commit أو في `README.md` عند الحاجة.
- إذا فشل أمر `kagi` أو كان الاتصال به متعطلًا، أكمل التنفيذ بخبرتك دون توقف، واذكر ذلك بوضوح في ملخص العمل.

## 4. بيئة البناء

- لا يوجد Android SDK محلي على الجهاز؛ البناء الرسمي يتم عبر **GitHub Actions** فقط.
- إعدادات البناء الثابتة:
  - Runner: `ubuntu-latest`
  - JDK: `temurin` الإصدار `21`
  - Gradle: `9.6.0`
  - Android Gradle Plugin: `9.5.3`
  - `compileSdk 37` و`targetSdk 37` و`minSdk 24`
  - Java source/target: `17`
- أمر البناء: `gradle --no-daemon :app:assembleRelease`.
- لا تضف خطوة `lint` أو `lintVital` إلى مسار البناء؛ أُبقي `checkReleaseBuilds false` لأن تنزيل أدوات lint قد يفشل بسبب حدود Maven Central.
- إذا فشل البناء: اقرأ السجل (`gh run view ... --log-failed`)، أصلح الخطأ، ثم commit جديد وpush. لا تعتمد على تعديلات محلية غير مرفوعة.

## 5. القيود التقنية للكود

- **Java فقط**: لا Kotlin، ولا AndroidX، ولا Material Components، ولا أي مكتبة خارجية. الاستثناء الوحيد مسموح به هو `org.json` الموجود أصلًا في إطار أندرويد.
- `app/build.gradle`: قسم `dependencies` يبقى فارغًا. لا تضف مستودعات أو Gradle plugins جديدة.
- واجهة الكيبورد كلها في `View` واحد مخصص (`KeyboardView`)؛ لا تستعمل `KeyboardView` القديم في Android ولا XML layout للكيبورد ولا `RecyclerView`.
- الشاشة الرئيسية تُبنى برمجيًا بـ Java، والموارد تقتصر على:
  - `strings.xml` (نصوص ضرورية للـ manifest فقط)
  - أيقونات `vector` في `drawable`
  - `xml/method.xml`
- لا تضف صور PNG/JPG ولا خطوطًا ولا أصولًا صوتية ولا ترجمات إضافية.
- لا تستعمل Reflection ولا `getIdentifier` للأصول؛ استعمل ثوابت `R` مباشرة حتى يعمل تقليص الموارد.
- R8 مفعّل مع `shrinkResources true` في الإصدار `release`؛ تأكد أن أي كلاس يدخله النظام عبر الـ manifest يبقى محفوظًا تلقائيًا.
- الألوان والهوامش والأحجام تُحسب داخل الكود؛ لا تنشئ ملفات ألوان أو أنماط إضافية.

## 6. ميزانية الحجم

- الحد الأقصى المقبول: **1,000,000 بايت** للـ APK النهائي، والبناء يفشل تلقائيًا إذا تجاوزه.
- الهدف المفضل: أقل من 200,000 بايت.
- قبل كل إضافة: اسأل هل يمكن تحقيقها بكود Java أو Vector صغير بدل ملف أو مكتبة جديدة.
- أيقونات Material مستوردة كـ Vector XML صغيرة فقط.

## 7. التوقيع وإعادة استعمال المفتاح الموجود

- **ممنوع** إنشاء مفتاح توقيع جديد (`keytool`, `debug.keystore`, مفتاح مؤقت في CI، أو تخمين كلمة مرور).
- التوقيع يعتمد على المفتاح الموجود مسبقًا والمسجل في أسرار المستودع:
  - `DEBUG_KEYSTORE_B64`: نسخة base64 من ملف PKCS12 الموجود (المصدر المحلي الاحتياطي: `~/.secrets/flowboard-debug.p12`، وهو مستثنى من git).
  - `DEBUG_KEYSTORE_PASSWORD`
  - `DEBUG_KEY_ALIAS`
  - `DEBUG_KEY_PASSWORD`
- في `app/build.gradle` تستعمل `storeType "PKCS12"` وتُقرأ القيم من متغيرات البيئة فقط.
- خطوة CI تسمى `Decode existing signing key (never generate a new one)` ويجب أن تفشل إذا كانت `DEBUG_KEYSTORE_B64` فارغة.
- بصمة شهادة التوقيع المعتمدة (SHA-256):
  `367954338019a918f36227bfaff62a07cb080249d489d9ea40921755c80b3bd7`
- خطوة التحقق تستعمل `apksigner verify --print-certs` وتفشل إذا اختلفت البصمة.
- لا ترفع أي ملف مفتاح أو كلمة مرور إلى git؛ `.gitignore` يستثني `*.p12`, `*.jks`, `*.keystore`.

## 8. النشر والتسليم

- العملية تنشر تلقائيًا عند كل push إلى `main` (أو `workflow_dispatch`).
- الوسم الثابت: `latest`، واسم الملف داخل الإصدار: `BlidaKeyboard.apk`.
- الرابط المباشر المتوقع:
  `https://github.com/BlidaServices/bliadapage/releases/download/latest/BlidaKeyboard.apk`
- يجب أن يبقى `make_latest: true` و`prerelease: true` كما في سير العمل الحالي.
- ارفع أيضًا نسخة كـ workflow artifact باسم `BlidaKeyboard-release`.
- تحقق بعد كل نشر من:
  ```bash
  gh release view latest -R BlidaServices/bliadapage --json assets,url --jq '.assets[] | {name,size,url}'
  curl -sL -o /tmp/BlidaKeyboard.apk https://github.com/BlidaServices/bliadapage/releases/download/latest/BlidaKeyboard.apk
  aapt2 dump badging /tmp/BlidaKeyboard.apk
  ```
- أرسل للمستخدم الرابط المباشر وحجم الملف وبصمة التوقيع، ولا ترسل أسرارًا.

## 9. قائمة تحقق قبل كل إصدار

- [ ] `git status` نظيف بعد الدفع.
- [ ] سير العمل الأخير أخضر بالكامل (`gh run list`).
- [ ] حجم APK أقل من 1,000,000 بايت.
- [ ] الشهادة المطبوعة من `apksigner` تطابق البصمة أعلاه.
- [ ] `aapt2 dump badging` يظهر `provides-component:'ime'` و`versionName` الصحيح.
- [ ] فحص سريع للكود: لا توجد مكتبات جديدة، لا صلاحيات خطرة، لا مفاتيح مولدة.
- [ ] اختبار يدوي على الجهاز للوظائف المتأثرة (فتح الكيبورد، اللغات، الأرقام، الضغط المطول، السحب، الحافظة، الثيم) قبل إعلان الإصدار للمستخدم.

## 10. ملخص أبحاث Kagi المستعملة

- `kagi search "minimal Android InputMethodService keyboard custom view clipboard toolbar architecture"` — أكد أن `KeyboardView` القديم مهمل وأن `View` مخصص هو المسار الأخف.
- `kagi search "Android InputMethodService swipe space cursor move delete key swipe word clipboard history IME example"` — استخدم لمراجعة إيماءات المسافة/الحذف وتجربة Gboard.
- `kagi search "Android 13 clipboard access InputMethodService primaryClip restrictions clipboard history app"` — استخدم لمعرفة قيود قراءة الحافظة وأن الـ IME النشط هو المسموح له.
- `kagi search "minimal Android keyboard APK under 1 MB no AndroidX Java custom view InputMethodService"` — للمقارنة مع Simple Keyboard والتأكد من جدوى النهج.
- `kagi search "Arabic AZERTY keyboard layout Algeria letters rows"` و`kagi search "Gboard Arabic keyboard layout rows letters ج د ط position"` — لتحديد صفوف العربية القياسية مع أزرار AZERTY للاتينية.
