package org.sulaimansu.tgmusic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** In-app language: "system", "en" or "ar". Read inside composition so screens refresh on change. */
object Lang {
    var code by mutableStateOf("system")

    fun isArabic(): Boolean = when (code) {
        "ar" -> true
        "en" -> false
        else -> Locale.getDefault().language == "ar"
    }
}

private val ar: Map<String, String> = mapOf(
    "Library" to "المكتبة", "Sources" to "المصادر", "Settings" to "الإعدادات",
    "Songs" to "الأغاني", "Artists" to "الفنانون", "Albums" to "الألبومات", "Genres" to "الأنواع", "Timeline" to "الخط الزمني",
    "Downloaded only" to "المحمّلة فقط",
    "No sources yet" to "لا توجد مصادر بعد",
    "Pick channels, groups, bots or people to build your library." to "اختر قنوات أو مجموعات أو بوتات أو أشخاصاً لبناء مكتبتك.",
    "Choose sources" to "اختيار المصادر",
    "Collecting tracks..." to "جارٍ جمع الأغاني...",
    "Nothing downloaded yet" to "لا شيء محمّل بعد",
    "No tracks found" to "لم يتم العثور على أغانٍ",
    "Download all" to "تحميل الكل", "Cancel" to "إلغاء",
    "Oldest first" to "الأقدم أولاً", "Newest first" to "الأحدث أولاً",
    "Title A-Z" to "العنوان أ-ي", "Artist A-Z" to "الفنان أ-ي",
    "Play next" to "تشغيل التالي", "Add to queue" to "إضافة إلى القائمة",
    "Remove download" to "حذف التحميل", "Download" to "تحميل", "Hide song" to "إخفاء الأغنية",
    "Search songs, artists, albums, sources" to "ابحث عن أغانٍ أو فنانين أو ألبومات أو مصادر",
    "Albums and genres come from file tags, which are read when a track is downloaded or played." to
        "الألبومات والأنواع تأتي من وسوم الملفات، وتُقرأ عند تحميل الأغنية أو تشغيلها.",
    "Update" to "تحديث",
    "Search chats, channels, bots" to "ابحث عن محادثات أو قنوات أو بوتات",
    "All chats" to "كل المحادثات", "Folder" to "مجلد",
    "Everything" to "الكل", "Channels" to "القنوات", "Groups" to "المجموعات", "People" to "الأشخاص", "Bots" to "البوتات",
    "Nothing here" to "لا شيء هنا",
    "Channel" to "قناة", "Group" to "مجموعة", "Bot" to "بوت", "Saved messages" to "الرسائل المحفوظة", "Person" to "شخص",
    "first scan unfinished" to "الفحص الأول لم يكتمل",
    "Open" to "فتح",
    "Appearance" to "المظهر", "Theme" to "السمة", "System" to "النظام", "Light" to "فاتح", "Dark" to "داكن",
    "Material You colors" to "ألوان Material You",
    "Use your wallpaper colors" to "استخدم ألوان الخلفية",
    "Needs Android 12 or newer" to "يتطلب Android 12 أو أحدث",
    "Pure black (AMOLED)" to "أسود نقي (AMOLED)",
    "Black background in dark theme" to "خلفية سوداء في السمة الداكنة",
    "Default sort" to "الترتيب الافتراضي",
    "Newest" to "الأحدث", "Oldest" to "الأقدم", "Title" to "العنوان", "Artist" to "الفنان",
    "Hide tracks shorter than" to "إخفاء الأغاني الأقصر من",
    "Off" to "إيقاف", "30 s" to "30 ث", "1 min" to "دقيقة", "2 min" to "دقيقتان",
    "Online lookups" to "البحث عبر الإنترنت",
    "Fill in genres (MusicBrainz) and fetch lyrics (LRCLIB). Sends only title, artist, album and duration." to
        "تعبئة الأنواع (MusicBrainz) وجلب كلمات الأغاني (LRCLIB). يرسل العنوان والفنان والألبوم والمدة فقط.",
    "Hide duplicates" to "إخفاء المكررات",
    "Show a song once when the same song is in several sources" to "عرض الأغنية مرة واحدة عندما تكون في عدة مصادر",
    "Close" to "إغلاق", "Show all" to "إظهار الكل", "Hidden songs" to "الأغاني المخفية",
    "No hidden songs" to "لا توجد أغانٍ مخفية", "Show" to "إظهار",
    "Sync on start" to "المزامنة عند التشغيل",
    "Check the chosen sources for new tracks when the app opens" to "فحص المصادر المختارة بحثاً عن أغانٍ جديدة عند فتح التطبيق",
    "Sync now" to "زامن الآن", "Rebuild index" to "إعادة بناء الفهرس", "Clear index" to "مسح الفهرس", "Erase listening history" to "مسح سجل الاستماع", "Remember what I listen to" to "تذكّر ما أسمعه", "Keeps a private listening history on this phone for a future summary. It never leaves the phone." to "يحفظ سجل استماع خاص على هذا الهاتف لملخص قادم. لا يغادر الهاتف أبداً.", "Home" to "الرئيسية", "Edit" to "تعديل", "Done" to "تم", "Nothing playing" to "لا شيء قيد التشغيل", "Player" to "المشغل", "Lyrics" to "الكلمات", "Clock" to "الساعة", "Background" to "الخلفية", "Themes" to "الثيمات", "Options" to "خيارات", "Reset position and size" to "إعادة الموضع والحجم", "Reset layout" to "إعادة ضبط التخطيط", "Show visualizer" to "إظهار المؤثر البصري", "Bars follow the music; the bright part is the progress. It sleeps when the music is paused." to "الأعمدة تتبع الموسيقى والجزء الساطع هو التقدم. تنام عند إيقاف الموسيقى.", "Particles follow the music" to "الشظايا تتبع الموسيقى", "Export video" to "تصدير فيديو", "Records the card with the music, from the current position. The video is saved to the gallery." to "يسجل البطاقة مع الموسيقى من الموضع الحالي. يُحفظ الفيديو في المعرض.", "Exporting..." to "جارٍ التصدير...", "Menu" to "القائمة", "Clear lyrics" to "مسح الكلمات المحفوظة", "Retry" to "إعادة المحاولة", "No connection, lyrics not saved yet." to "ما في اتصال، الكلمات لسا ما انحفظت.",
    "Offline" to "بدون إنترنت", "Offline mode" to "وضع عدم الاتصال",
    "Only show tracks stored on this device" to "عرض الأغاني المخزنة على هذا الجهاز فقط",
    "Download on Wi-Fi only" to "التحميل عبر Wi-Fi فقط",
    "Explicit downloads wait for an unmetered network" to "التحميلات التي تطلبها تنتظر شبكة غير محدودة",
    "Re-check storage" to "إعادة فحص التخزين", "Read tags of downloads" to "قراءة وسوم التحميلات", "Delete downloads" to "حذف التحميلات",
    "Updates" to "التحديثات",
    "Check on start" to "التحقق عند التشغيل",
    "Look for a new release when the app opens" to "البحث عن إصدار جديد عند فتح التطبيق",
    "Check for updates" to "التحقق من التحديثات",
    "Account" to "الحساب", "Log out" to "تسجيل الخروج", "About" to "حول",
    "Unofficial app that uses the Telegram API." to "تطبيق غير رسمي يستخدم واجهة Telegram البرمجية.",
    "Lyrics" to "الكلمات",
    "Online lookups are off. Turn them on in Settings to fetch lyrics." to "البحث عبر الإنترنت متوقف. فعّله من الإعدادات لجلب كلمات الأغاني.",
    "Lyrics timing" to "توقيت الكلمات",
    "Positive shows each line earlier. Lines already show 0.3 s early." to "القيمة الموجبة تُظهر كل سطر أبكر. تظهر الأسطر مبكرًا 0.3 ث أصلًا.",
    "Show queue" to "عرض القائمة",
    "Hide queue" to "إخفاء القائمة",
    "Look" to "المظهر",
    "Storage" to "التخزين",
    "App" to "التطبيق",
    "Most played" to "الأكثر استماعاً",
    "Recent" to "الأحدث",
    "Recent (24 h)" to "المضافة حديثاً (24 ساعة)",
    "No results" to "لا نتائج",
    "Could not load lyrics (check the connection)." to "تعذّر تحميل الكلمات (تحقق من الاتصال).",
    "No lyrics found for this song." to "لم يتم العثور على كلمات لهذه الأغنية.",
    "Instrumental" to "موسيقى فقط",
    "Add as source" to "إضافة كمصدر", "Message" to "رسالة",
    "Phone number (with country code)" to "رقم الهاتف (مع رمز الدولة)",
    "Next" to "التالي", "Code from Telegram" to "الرمز من Telegram", "Confirm" to "تأكيد",
    "2FA password" to "كلمة مرور التحقق بخطوتين",
    "Waiting for Telegram..." to "بانتظار Telegram...",
    "This build has no Telegram api_id/api_hash. Set TG_API_ID and TG_API_HASH and rebuild." to
        "لا يحتوي هذا الإصدار على api_id/api_hash الخاصين بـ Telegram. عيّن TG_API_ID وTG_API_HASH وأعد البناء.",
    "Unofficial app that uses the Telegram API. Not made or endorsed by Telegram." to
        "تطبيق غير رسمي يستخدم واجهة Telegram البرمجية. غير صادر عن Telegram أو معتمد منها.",
    "Checking..." to "جارٍ التحقق...",
    "Allow installs from this app, then tap Update again" to "اسمح بالتثبيت من هذا التطبيق ثم اضغط تحديث مجدداً",
    "Unknown artist" to "فنان غير معروف", "Unknown album" to "ألبوم غير معروف", "Unknown genre" to "نوع غير معروف",
    "oldest" to "الأقدم", "synced" to "تمت المزامنة", "Language" to "اللغة", "Liked" to "المعجبة", "Like" to "إعجاب", "Unlike" to "إزالة الإعجاب",
    "Storage" to "التخزين", "Manage storage" to "إدارة التخزين", "Save to Downloads" to "حفظ في التنزيلات",
    "Delete from cache" to "حذف من الذاكرة المؤقتة", "Cached" to "مؤقتاً", "Saved" to "محفوظة", "All" to "الكل", "Select all" to "تحديد الكل",
    "Also save to Downloads" to "حفظ في التنزيلات أيضاً",
    "Songs you download are also copied to Downloads/RythmGram, so other apps can see them. This uses extra storage." to
        "الأغاني التي تحمّلها تُنسخ أيضاً إلى Downloads/RythmGram لتظهر في التطبيقات الأخرى. هذا يستهلك مساحة إضافية.",
    "Saved songs are copies in Downloads/RythmGram and use extra storage. Deleting from cache keeps those copies." to
        "الأغاني المحفوظة نسخ في Downloads/RythmGram وتستهلك مساحة إضافية. الحذف من الذاكرة المؤقتة يُبقي هذه النسخ.", "Font" to "الخط", "Font size" to "حجم الخط",
    "Small" to "صغير", "Normal" to "عادي", "Large" to "كبير", "Extra large" to "كبير جداً",
    "Story button" to "زر الستوري", "Show your profile picture in the library header. It opens a card you can screen-record for a story." to "يعرض صورة حسابك في أعلى المكتبة. يفتح بطاقة تصورها فيديو للستوري.",
    "Show on the card" to "أظهر على البطاقة", "Profile" to "الحساب", "Bio" to "البايو", "Lyrics" to "الكلمات", "Visualizer" to "المؤثر البصري", "Time" to "الوقت", "App name" to "اسم التطبيق",
    "Tap the screen to hide the buttons before you record." to "المس الشاشة لتخفي الأزرار قبل التسجيل.",
    "Cover pulse" to "نبض الكوفر", "Animated profile photo" to "صورة البروفايل المتحركة", "Particles" to "الشظايا", "Off" to "إيقاف", "Embers" to "شرر", "Ash" to "رماد", "Snow" to "ثلج", "Fireflies" to "يراعات", "Bubbles" to "فقاعات",
    "Show source on song rows" to "إظهار المصدر في صفوف الأغاني", "Shows the chat or channel name under each song." to "يعرض اسم المحادثة أو القناة تحت كل أغنية.",
    "Name Z-A" to "الاسم ي-أ", "Name A-Z" to "الاسم أ-ي", "Most songs" to "الأكثر أغاني", "Fewest songs" to "الأقل أغاني", "Unmerge" to "فك الدمج", "Merge" to "دمج", "Merge artists" to "دمج الفنانين", "Name to show" to "الاسم المعروض",
    "Playlists" to "قوائم التشغيل", "Playlist name" to "اسم القائمة", "New playlist" to "قائمة جديدة", "Create" to "إنشاء", "Add to playlist" to "إضافة إلى قائمة تشغيل", "Rename playlist" to "إعادة تسمية القائمة", "Save" to "حفظ", "Delete playlist" to "حذف القائمة", "The songs stay in your library." to "الأغاني تبقى في مكتبتك.",
    "Empty playlist. Select songs in a list and choose Add to playlist." to "القائمة فارغة. حدد أغاني من أي قائمة واختر إضافة إلى قائمة تشغيل.", "No playlists yet" to "لا توجد قوائم تشغيل بعد",
    "Remove" to "إزالة", "Remove from playlist" to "إزالة من القائمة", "Move up" to "تحريك للأعلى", "Move down" to "تحريك للأسفل", "All" to "الكل", "Hide" to "إخفاء", "Rename" to "إعادة تسمية", "Delete" to "حذف", "Play" to "تشغيل",
    "Colors from cover" to "ألوان من الكوفر", "Player buttons and the story bars take an accent color from the song cover." to "أزرار المشغل وأعمدة الستوري تأخذ لوناً من كوفر الأغنية.",
    "Roboto" to "Roboto",
)

private val rules: List<Pair<Regex, String>> = listOf(
    Regex("^Update (.+) is available$") to "التحديث \$1 متاح",
    Regex("^Syncing\\s+(.*)$") to "جارٍ المزامنة  \$1",
    Regex("^(\\d+) tracks$") to "\$1 أغنية",
    Regex("^(\\d+) selected$") to "\$1 محدد",
    Regex("^Hidden songs \\((\\d+)\\)$") to "الأغاني المخفية (\$1)",
    Regex("^(\\d+) tracks from (\\d+) sources$") to "\$1 أغنية من \$2 مصدر",
    Regex("^(\\d+) tracks stored on this device \\((.*)\\)$") to "\$1 أغنية مخزنة على هذا الجهاز (\$2)",
    Regex("^Installed version (.+)$") to "الإصدار المثبت \$1",
    Regex("^Update to (.+)$") to "التحديث إلى \$1",
    Regex("^Queue\\s+\\((\\d+)\\)$") to "قائمة التشغيل (\$1)",
    Regex("^Downloading\\s+(.*)$") to "جارٍ التحميل  \$1",
    Regex("^Waiting for Wi-Fi\\s+(.*)$") to "في انتظار Wi-Fi  \$1",
    Regex("^Version (.+) is available$") to "الإصدار \$1 متاح",
    Regex("^You are up to date \\((.+)\\)$") to "تطبيقك محدّث (\$1)",
    Regex("^Update check failed \\((.+)\\)$") to "فشل التحقق من التحديث (\$1)",
    Regex("^Update check failed: (.+)$") to "فشل التحقق من التحديث: \$1",
    Regex("^Download failed: (.+)$") to "فشل التحميل: \$1",
    Regex("^Read tags of (\\d+) downloaded tracks$") to "تمت قراءة وسوم \$1 أغنية محمّلة",
    Regex("^Saving (\\d+)/(\\d+)$") to "جارٍ الحفظ \$1/\$2",
    Regex("^Saved (\\d+) of (\\d+)(.*)$") to "تم حفظ \$1 من \$2\$3",
    Regex("^Player: (.+)$") to "المشغّل: \$1",
)

/** Translates a UI string when the app language is Arabic; anything unknown passes through. */
fun tr(s: String): String {
    if (s.isEmpty() || !Lang.isArabic()) return s
    ar[s]?.let { return it }
    if (s.contains('\n')) return s.lines().joinToString("\n") { tr(it) }
    for ((rx, to) in rules) if (rx.matches(s)) return rx.replace(s, to)
    // "a  \u2022  b" subtitles are built from translated pieces already
    return s
}
