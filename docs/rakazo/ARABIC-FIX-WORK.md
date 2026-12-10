# BitChord Mi5G Lite — ملف عمل لراكازوا: إصلاح مشاكل العربية وRTL

تاريخ الإعداد: 10 ديسمبر 2026 (بتوقيت مسقط UTC+4).
هذا فحص للكود والموارد فقط، لأنه لا يوجد محاكي. لم يُعدَّل أي كود في التطبيق أثناء الفحص؛ الإصلاحات ينفّذها راكازوا.

## السياق

- المستودع: https://github.com/al3nkboot/BitChord-Mi5G (عام، ويبقى عامًا حسب قرار المالك).
- الفرع: `lite`. عند الإعداد: `lite` = `main` = `f7012cc4` (الإصدار المنشور v0.2.0، و`versionName`‏ `0.2.0`، و`versionCode`‏ `47`).
- الحزمة: `com.music.bitchord.mi5g`. وحدة التطبيق `:app` (النكهة `prod`). وحدة `:tv` لا تُشحن ولا تُبنى، فتجاهلها.
- العربية (`ar`) مضافة كلغة في التطبيق: `app/src/main/res/values-ar/strings.xml`، و`SUPPORTED_LANGUAGES` في `AppLanguageDialog.kt`، و`locales_config.xml`. و`android:supportsRtl="true"` موجود.
- **مصادر النصوص اثنان:**
  1. موارد أندرويد في `app/src/main/res/values*/strings.xml` (فيها عربية).
  2. موارد Compose Multiplatform في `sharedUi/src/commonMain/composeResources/values*/strings.xml` (تُستعمل عبر `Res.string.*` في `sharedUi`، **ولا يوجد لها مجلد `values-ar`**).

## أوامر البناء والاختبار

```bash
export JAVA_HOME=/home/box/jdk/jdk-17.0.20.1+1
export PATH=/home/box/jdk/jdk-17.0.20.1+1/bin:$PATH   # apksigner يحتاج java على المسار
export ANDROID_HOME=/home/box/android-sdk

timeout 2400 ./gradlew --no-daemon :app:testProdDebugUnitTest
timeout 3000 ./gradlew --no-daemon :app:assembleProdRelease
./gradlew --stop   # لا تترك عمليات java تعمل (الجهاز 16GB)
```

- فحص التوقيع: `/home/box/android-sdk/build-tools/37.0.0/apksigner verify --print-certs <apk>` (بصمة SHA-1 المتوقعة `279a433070e168ecdc2e7ae448272dc4d307d356`).
- فحص الحزمة والإصدار: `/home/box/android-sdk/build-tools/37.0.0/aapt2 dump badging <apk>`.
- `LocaleStringsTest` يفحص موارد `app` فقط، ولا يفحص موارد `sharedUi`. أضف فحصًا لموارد `sharedUi` (انظر البند H1).

## قواعد العمل (إلزامية)

- **لا تغيّر شكل الواجهة الإنجليزية أو اتجاه LTR.** كل إصلاح للعربية أو RTL يكون مشروطًا بـ `LocalLayoutDirection.current == LayoutDirection.Rtl` أو بمجلد اللغة، ولا يمسّ القيم الافتراضية للإنجليزية.
- أصغر تغيير كامل لكل بند، وكوميت واحد لكل بند أو مجموعة بنود مترابطة.
- لا مكتبات جديدة.
- اشتغل على فرع `lite`. لا تلمس `main`، ولا تعمل merge أو tag أو release أو نشر قبل موافقة صريحة من المالك.
- الإصدار: ارفع `versionCode` من 47 إلى 48 (في `build.gradle.kts`: `extra["bitchordVersionCode"]`)، واترك `versionName` كما يقرره المالك.
- الكوميتات باسم `midroid5G <midroid5G@users.noreply.github.com>`.
- لا يظهر أي اسم شخصي في أي مكان؛ فقط `@midroid5G`. يبقى رابط الدعم https://paypal.me/Midroid5G (في README وتذييل الإعدادات).
- لا ترفع أي keystore أو `keystore.properties` أو أسرار إلى git.
- في النهاية اذكر ما تخطّيته وما لم يُختبر (خصوصًا جهاز حقيقي بالعربية).

## نمط الإصلاح السابق (مرجع من 6e83844d)

في `SettingsPageTitle` (ملف `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt:2485`):

```kotlin
val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
// displayLarge's negative letterSpacing breaks Arabic width measurement,
// wrapping the last letter onto its own line. In RTL, drop it and never wrap.
val style = if (rtl) {
    MaterialTheme.typography.displayLarge.copy(letterSpacing = 0.sp)
} else {
    MaterialTheme.typography.displayLarge
}
Text(
    text = text,
    style = style,
    maxLines = if (rtl) 1 else Int.MAX_VALUE,
    softWrap = !rtl,
    ...
)
```

السبب: `displayLarge` فيه `letterSpacing = (-0.5).sp` (و`(-0.8).sp` في الخط القديم `LegacyTypography`)، والخط المدمج SF Pro Display لا يحتوي حروفًا عربية، فتُرسم العربية بخط احتياطي، والتباعد السالب يكسر قياس عرضها فينزل الحرف الأخير وحده في سطر جديد.

اقتراح للأسلوب الموحّد: بدل تكرار الشرط في كل مكان، أضف دالة مساعدة واحدة مثل `@Composable fun TextStyle.forRtlScript(): TextStyle` تُرجع `copy(letterSpacing = 0.sp)` في RTL والنمط نفسه في LTR، واستعملها في العناوين الكبيرة. (اختياري، ما دام LTR لا يتغير.)

---

## قائمة الإصلاحات حسب الأولوية

### أولوية عالية

#### H1. موارد `sharedUi` بلا عربية (263 نصًا)
- **الدليل:** `sharedUi/src/commonMain/composeResources/` فيه `values`, `values-he`, `values-de` ... ولا يوجد `values-ar`.
- **الأثر:** الشاشات المشتركة تستعمل `Res.string.*` (حوالي 290 استعمالًا في `sharedUi`)، فتظهر بالإنجليزية في الواجهة العربية. أمثلة:
  - عنوان المكتبة الكبير: `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/LibraryScreen.kt:143` (`Res.string.library` = "Library")، بينما تبويب المكتبة في الشريط السفلي عربي لأنه من `R.string.library` (`MainActivity.kt:1243`).
  - «On Device»: `LibraryScreen.kt:128` (`Res.string.on_device`).
  - «Recent searches»: `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/SearchScreen.kt:827-828` (`Res.string.recent_searches` بنمط `headlineMedium` الذي فيه تباعد سالب `(-0.25).sp`) و`:875`.
  - قائمة الانتظار والمشغّل وكلمات الأغاني وغيرها.
- **ملاحظة:** 92 اسمًا من أسماء نصوص `sharedUi` موجودة أيضًا في `app/src/main/res/values` ومترجمة في `values-ar`، فيمكن نسخ ترجمتها العربية كما هي.
- **الإصلاح المقترح:**
  1. أنشئ `sharedUi/src/commonMain/composeResources/values-ar/strings.xml`.
  2. انسخ الترجمة العربية للأسماء المشتركة من `app/src/main/res/values-ar/strings.xml`.
  3. ترجم الباقي (حوالي 171 اسمًا) بعربية فصحى سليمة، مع إبقاء أسماء العلامات باللاتينية (BitChord، YouTube Music، Automix، Replay ...).
  4. صيغ الجمع الست: zero/one/two/few/many/other.
- **اختبار:** أضف فحصًا (مثل `LocaleStringsTest`) يقارن `sharedUi/.../values/strings.xml` مع `sharedUi/.../values-ar/strings.xml` لكل لغة في `SUPPORTED_LANGUAGES`.

#### H2. عناوين كبيرة بتباعد حروف سالب خارج `SettingsPageTitle` (نفس خلل نزول الحرف الأخير)
- **الدليل:**
  - المكتبة: `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/LibraryScreen.kt:144` (`displayLarge`).
  - صفحة التفاصيل (الألبوم/القائمة/الفنان): `app/src/main/java/com/music/bitchord/ui/screens/DetailScreen.kt:1457` (`displayLarge`، `maxLines = 2`).
  - Replay: `app/src/main/java/com/music/bitchord/ui/replay/ReplayScreen.kt:266` (`displayLarge`، النص "Replay" لاتيني، فالأثر أقل).
  - قصص Replay: `app/src/main/java/com/music/bitchord/ui/replay/ReplayStories.kt:529` و`:683` (`displayLarge`)، و`:745` (`headlineLarge`، تباعد سالب `(-0.4).sp`).
  - الترحيب: `app/src/main/java/com/music/bitchord/ui/onboarding/OnboardingScreen.kt:219-222` (`displayLarge.copy(fontSize = 40.sp, letterSpacing = (-1.2).sp)`، والنص العربي «اربط حسابك على YouTube»).
  - البحث «Recent searches»: `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/SearchScreen.kt:827-828` و`:875` (`headlineMedium`، تباعد سالب `(-0.25).sp`؛ عنوان أصغر فالأثر أخف).
  - قصة السنة في Replay: `app/src/main/java/com/music/bitchord/ui/replay/year/ReplayYearSlides.kt:135-136` (`(-0.5).sp` و`(-3).sp`) ومواضع أخرى في الملف نفسه (`:561`, `:575`, `:646`, `:676`, `:744`, `:781`, `:902`, `:928`, `:996`).
- **غير متأثر:** الرئيسية تستعمل `displayLarge` لقياس حجم الشعار فقط، ولا ترسم به نصًا (`HomeScreen.kt:484`). شريط العنوان العلوي يستعمل `titleMedium` بتباعد موجب و`maxLines = 1`.
- **الإصلاح المقترح:** طبّق نمط 6e83844d (تصفير `letterSpacing` في RTL فقط). لا تفرض `maxLines = 1` على صفحة التفاصيل وقصص Replay لأنها تعرض عناوين محتوى قد تكون طويلة وتحتاج سطرين؛ هناك يكفي تصفير التباعد. للعناوين الثابتة القصيرة (المكتبة) يمكن إضافة `maxLines = 1` في RTL كما في الإعدادات.

#### H3. أيقونات اتجاهية لا تنعكس في RTL (زر الرجوع وسهم الدخول)
- **الدليل:**
  - `app/src/main/java/com/music/bitchord/ui/icons/SfIcons.kt:136` (`ArrowBack` = `SFChevronBackward`) و`:145` (`ChevronRight`). مكتبة `com.composables.sfsymbols` تبني `ImageVector` بدون `autoMirror`، والغلّاف `bold()` ينسخ `autoMirror` كما هو (الافتراضي `false`).
  - زر الرجوع: `app/src/main/java/com/music/bitchord/ui/components/FrostedTopBar.kt:308` و`:372`، و`SongActionsMenu.kt:707`، و`PlaylistPickerSheet.kt:440` و`:581`.
  - سهم الدخول في صفوف الإعدادات: `SettingsSheet.kt:2773` (`Chevron()`)، و`SourcesScreen.kt:864`.
  - `BitChordIcons.ChevronRight` (`sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/icons/BitChordIcons.kt:440`، بدون `autoMirror`): `LibraryScreen.kt:291`، و`ReplayScreen.kt:424`، و`LocalFolder.kt:797`.
  - للمقارنة: أيقونات Material الاتجاهية مستعملة بصيغة `Icons.AutoMirrored.*` في مواضع كثيرة، فهي سليمة.
- **الأثر:** في العربية زر الرجوع يبقى يشير إلى اليسار، وسهم «الدخول» في الصفوف يشير إلى اليمين، وكلاهما عكس المتوقع.
- **الإصلاح المقترح:** في `SfIcons` أنشئ نسخًا معكوسة (`autoMirror = true`) للأيقونات الاتجاهية فقط (الرجوع، ChevronRight، Open)، أو مرّر `autoMirror = true` في `canvas(...)` عند تعريفها. وكذلك في `BitChordIcons.ChevronRight`. لا تعكس أيقونات التشغيل (Play/Next/Previous) إلا إذا أكد المالك ذلك (انظر L3).
- **استثناء:** في `PlayerLyrics.kt:3031-3036` يوجد قلب يدوي `scaleX = -1f` لسهم مرتبط باتجاه نص الكلمات نفسه (لا باتجاه الواجهة)؛ لا تلمسه قبل التأكد على جهاز.

### أولوية متوسطة

#### M1. نصوص إنجليزية مكتوبة مباشرة في الكود
- **الدليل:**
  - «Top result» في البحث: `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/SearchScreen.kt:529`.
  - «No downloaded tracks» في مجلد التنزيلات: `app/src/main/java/com/music/bitchord/ui/MainViewModel.kt:3265`.
  - إشعار استئناف التنزيلات «Resuming downloads» / «Checking the interrupted queue»: `app/src/main/java/com/music/bitchord/download/DownloadRecoveryWorker.kt:64-65`، واسم القناة «Download recovery» في الملف نفسه `:55`.
  - اسم قناة التنزيلات «Downloads»: `app/src/main/java/com/music/bitchord/download/DownloadService.kt:249` (يوجد `R.string.download_channel_name` مترجم).
  - «Unknown artist» من المحلّل: `shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/innertube/InnertubeParser.kt:772` ومواضع أخرى.
- **غير مستعمل (أولوية منخفضة):** `AccountChannelDialog.kt:115,125-131,169,174` («Listen as»، «Close» ...) لا يوجد له مستدعٍ في الكود. يوجد `R.string.listen_as` مترجم («الاستماع باسم»).
- **الإصلاح المقترح:** انقل كل نص ظاهر للمستخدم إلى الموارد (مع ترجمة عربية في `values-ar` للمصدرين). للنصوص القادمة من طبقة البيانات استعمل معرّفًا يُترجم في الواجهة، أو اتركه إن لم يظهر للمستخدم.

#### M2. عناوين رفوف الرئيسية من YouTube لا تُترجم للعربية محليًا
- **الدليل:** `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/HomeScreen.kt:570` (`localizeShelfTitle`) يطابق عناوين بالإنجليزية والفيتنامية واليابانية فقط، ويعيد العنوان كما جاء في `else -> title` (`:673`). لا توجد أي حروف عربية في كود Kotlin.
- **الأثر:** إذا وصلت العناوين من YouTube بالإنجليزية تظهر بالإنجليزية في الواجهة العربية. وضع «بدون إنترنت» لا يتأثر لأنه يعرض رفوفًا محلية مترجمة.
- **الإصلاح المقترح:** أضف مطابقة للعناوين العربية التي يرسلها YouTube (إن أرسلها بالعربية) إلى نفس الموارد، أو اعتمد على `hl=ar` وتحقق على جهاز.

#### M3. ترجمات عربية ركيكة أو غير دقيقة (عينة من `app/src/main/res/values-ar/strings.xml`)
| المفتاح | الإنجليزي | العربي الحالي | المقترح |
|---|---|---|---|
| `loudness_target_subtitle` | Quieter suits headphones; louder suits a car or a phone speaker | الهدوء يناسب السماعات؛ والارتفاع يناسب السيارة أو سماعة الهاتف | الصوت الأهدأ يناسب سماعات الرأس، والأعلى يناسب السيارة أو سماعة الهاتف |
| `system_equalizer_footer` | Using both applies both. | استخدام الاثنين يطبّق كليهما. | استعمال المعادلين معًا يجمع تأثيرهما. |
| `drive_connect_subtitle` | Choose an account on this phone to back up to | اختر حسابًا على هذا الهاتف لإنشاء نسخة احتياطية عليه | اختر حسابًا على هذا الهاتف لحفظ النسخة الاحتياطية فيه |
| `listen_together_syncing_clock` | Measuring the clock… | جارٍ قياس الساعة… | جارٍ قياس فرق التوقيت… |
| `spatial_audio_atmos_subtitle` | Dolby Atmos is already spatial | Dolby Atmos مكاني بالفعل | Dolby Atmos صوت محيطي أصلًا |
| `lyrics_sources_order` | …unless syllable lyrics take priority | …ما لم تكن لكلمات مقطعًا بمقطع أولوية | …ما لم تكن الأولوية للكلمات المتزامنة مقطعًا صوتيًا |
| `hide_home_videos_subtitle` | Shelves of only videos go too. | تُخفى أيضًا الرفوف التي لا تحتوي إلا على فيديوهات. | صياغة أوضح: تُخفى أيضًا الأقسام التي تحتوي على فيديوهات فقط. |
| `automix` | Automix [BETA] | Automix [بيتا] | Automix [تجريبي] |
| `offline_mode` | Offline mode | وضع عدم الاتصال | المالك يسميه «وضع بدون إنترنت»؛ وحّد المصطلح بعد سؤاله |
| `track` (كلمات كثيرة) | track | المقطع | في تطبيق موسيقى «الأغنية» أوضح غالبًا؛ راجع حسب السياق |

- **الإصلاح المقترح:** راجع `values-ar` كاملًا (1309 نصًا) وقارنه بالإنجليزي، وأصلح الركيك فقط. حافظ على العناصر النائبة (`%1$s`, `%1$d`) كما هي.

#### M4. صيغ الجمع العربية للمثنى مع رقم
- **الدليل:** في `values-ar/strings.xml` صيغة `two` تكرر الرقم مع صيغة المثنى، مثل `song_count_plural`: `two:%1$d أغنيتان`، و`uploading_song_count`: `two:جارٍ رفع %1$d أغنيتين`، و`downloading_song_count`، و`songs_added_to_queue`.
- **الأثر:** يظهر «2 أغنيتان»، والصحيح «أغنيتان» بدون رقم، أو «أغنيتين» حسب موقعها في الجملة.
- **الإصلاح المقترح:** في `quantity="two"` احذف `%1$d` واستعمل المثنى المناسب إعرابيًا. راجع كل الـ 29 من صيغ الجمع.

#### M5. أرقام لاتينية في الواجهة العربية
- **الدليل:**
  - لا توجد أرقام عربية (٠-٩) في `values-ar/strings.xml`.
  - أرقام مركّبة في الكود: `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt:840` (`"$count ${stringResource(R.string.selected)}"`) و`:650-652`.
  - مدد زمنية بـ `Locale.ROOT`: `MainActivity.kt:5972`، و`sharedUi/.../PlayerControls.kt:2123`، و`SongActionsMenu.kt:866`.
  - حجم الذاكرة المؤقتة: `SettingsSheet.kt:2161-2164` (`"$mb MB"`).
- **ملاحظة:** كثير من التطبيقات العربية تستعمل الأرقام اللاتينية، والمدد الزمنية (3:45) لاتينية عادة. **اسأل المالك قبل تغيير نوع الأرقام.**
- **الإصلاح المقترح (إن طلب المالك):** استعمل تنسيقًا يتبع لغة التطبيق (`NumberFormat.getInstance(locale)` أو مورد بصيغة `%1$d`).

### أولوية منخفضة

#### L1. نصوص موارد `app` الناقصة في `values-ar`
- المفاتيح الناقصة كلها `translatable="false"` (أسماء أيقونات وعلامات وروابط)، فلا تظهر مشكلة. لا يلزم عمل.

#### L2. اتجاه الكلمات (Lyrics)
- `PlayerLyrics.kt:200-201` يستعمل `TextAlign.Left/Right` و`TextDirection` حسب لغة نص الكلمات، و`PlayerLyrics.kt:633` و`:2451` يفرضان اتجاهًا حسب الكلمات. هذا مقصود للكلمات ثنائية اللغة. لا تغيّره إلا إذا ظهر خلل على جهاز.

#### L3. أزرار التالي/السابق في المشغّل
- `sharedUi/src/commonMain/composeResources/drawable/ic_player_next.xml` و`ic_player_previous.xml` بدون `autoMirrored`. في مشغلات الموسيقى تبقى عادة كما هي (الزمن يسير من اليسار). لا تغيّرها إلا بطلب المالك.

#### L4. تذييل الإعدادات
- `SettingsSheet.kt:1890-1908`: «bitchord 0.2.0  GitHub  Upstream  Support» و«~YouTube Music»، كلها لاتينية. في RTL قد يتغير موضع علامة `~` أو ترتيب الروابط بصريًا. المسافة السفلية أُصلحت في 6e83844d (`:1915`). تحقق على جهاز قبل أي تعديل، ولا تحذف رابط الدعم.

#### L5. ارتفاعات أسطر ثابتة صغيرة
- `sharedUi/.../ReplayCard.kt:206` (`fontSize = 7.sp`, `lineHeight = 8.sp`). الخط العربي قد يُقصّ عند الحواف مع التشكيل. تحقق على جهاز.

#### L6. شاشات غير مستعملة في نسخة Lite
- `ExploreScreen.kt:89,327` و`MixesScreen.kt:109` تستعمل `displayLarge`، لكن لا يوجد مستدعٍ لها في `:app` بعد حذف الاستكشاف. تجاهلها ما لم تعد.

---

## معايير القبول

- [ ] الواجهة العربية لا تعرض نصوصًا إنجليزية من موارد `sharedUi` (المكتبة، البحث، المشغّل، قائمة الانتظار، الكلمات).
- [ ] `sharedUi/.../values-ar/strings.xml` موجود ويغطي كل مفاتيح `sharedUi/.../values/strings.xml`، ويوجد اختبار يتحقق من ذلك.
- [ ] العناوين الكبيرة في المكتبة وصفحة التفاصيل والترحيب وReplay لا ينزل حرفها الأخير في سطر مستقل بالعربية.
- [ ] زر الرجوع وأسهم الدخول في الصفوف تنعكس في RTL.
- [ ] النصوص المذكورة في M1 مأخوذة من الموارد ومترجمة.
- [ ] الترجمات الركيكة في M3 وأمثالها مصححة، وصيغ المثنى في M4 سليمة، والعناصر النائبة محفوظة.
- [ ] الإنجليزية وLTR بدون أي تغيير مرئي (قارن لقطات أو راجع الفرق).
- [ ] `./gradlew --no-daemon :app:testProdDebugUnitTest` ناجح، و`:app:assembleProdRelease` ناجح وموقّع بالشهادة نفسها.
- [ ] `versionCode` مرفوع إلى 48.
- [ ] لا merge ولا نشر، ولا أسرار في git، ولا اسم شخصي، ورابط PayPal باقٍ.

## التسليم

- جدول: البند | تم / جزئي / لم يتم | الملفات | الاختبار.
- قائمة صريحة بما تُخطّي وما لم يُختبر على جهاز حقيقي بالعربية.
