package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import java.io.IOException
import java.text.Normalizer
import java.util.Locale

internal const val VIETNAMESE_PACK = "vietnamese"
internal const val ENABLED_LANGUAGES = "enabled_languages"
internal const val ACTIVE_LANGUAGE = "active_language"

internal enum class KeyboardLanguage(
    val tag: String, val title: String, val layout: List<String> = qwertyRows, val accents: String = "",
) {
    EN("en", "English"),
    VI("vi", "Tiếng Việt (Telex)"),
    ES("es", "Español", accents = "áéíóúüñ¡¿"),
    FR("fr", "Français", listOf("azertyuiop", "qsdfghjkl", "mwxcvbn"), "àâæçéèêëîïôœùûüÿ"),
    DE("de", "Deutsch", listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"), "äöüß"),
    IT("it", "Italiano", accents = "àèéìíîòóùú"),
    PT("pt", "Português", accents = "áàâãçéêíóôõúü"),
    NL("nl", "Nederlands", accents = "áàäâéèëêíïîóöôúüûĳ"),
    SV("sv", "Svenska", accents = "åäöéü"),
    DA("da", "Dansk", accents = "æøåéü"),
    NO("no", "Norsk", accents = "æøåéèêóòô"),
    FI("fi", "Suomi", accents = "äöåšž"),
    PL("pl", "Polski", accents = "ąćęłńóśźż"),
    CS("cs", "Čeština", DE.layout, "áčďéěíňóřšťúůýž"),
    SK("sk", "Slovenčina", DE.layout, "áäčďéíĺľňóôŕšťúýž"),
    HU("hu", "Magyar", DE.layout, "áéíóöőúüű"),
    RO("ro", "Română", accents = "ăâîșț"),
    HR("hr", "Hrvatski", DE.layout, "čćđšž"),
    CA("ca", "Català", accents = "àçèéíïòóúü·"),
    TR("tr", "Türkçe", accents = "çğıöşü"),
    AZ("az", "Azərbaycanca", accents = "çğıöşüə"),
    IS("is", "Íslenska", accents = "áéíóúýþæöð"),
    ET("et", "Eesti", accents = "äöõüšž"),
    LV("lv", "Latviešu", accents = "āčēģīķļņšūž"),
    LT("lt", "Lietuvių", accents = "ąčęėįšųūž"),
    SL("sl", "Slovenščina", accents = "čšž"),
    SQ("sq", "Shqip", accents = "çë"),
    EU("eu", "Euskara", accents = "ñüç"),
    GA("ga", "Gaeilge", accents = "áéíóú"),
    CY("cy", "Cymraeg", accents = "âêîôûŵŷáéíóúẃýàèìòùẁỳëïöü"),
    AF("af", "Afrikaans", accents = "áéíóúèêëîïôöûü"),
    ID("id", "Bahasa Indonesia", accents = "éèê"),
    MS("ms", "Bahasa Melayu", accents = "é"),
    FIL("fil", "Filipino", accents = "ñáéíóúàèìòùâêîôûü"),
    MI("mi", "Te reo Māori", accents = "āēīōū"),
    SW("sw", "Kiswahili"),
    EO("eo", "Esperanto", accents = "ĉĝĥĵŝŭ"),
    MT("mt", "Malti", accents = "ċġħż"),
    UZ("uz", "Oʻzbekcha", accents = "ʻʼ"),
    RU("ru", "Русский", listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю"), accents = "ёъ"),
    UK("uk", "Українська", listOf("йцукенгшщзх", "фівапролджє", "ячсмитьбю"), accents = "ґїʼ"),
    BE("be", "Беларуская", listOf("йцукенгшўзх", "фывапролджэ", "ячсмітьбю"), accents = "ёʼ"),
    KK("kk", "Қазақша", listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю"), accents = "әғқңөұүһіёъ"),
    BG("bg", "Български", listOf("явертъуиопш", "асдфгхйклщ", "зьцжбнмюч"), accents = "ѝ"),
    SR("sr", "Српски", listOf("љњертзуиопш", "асдфгхјклчћ", "џцвбнмђж")),
    MK("mk", "Македонски", listOf("љњертѕуиопш", "асдфгхјклчќ", "зџцвбнмѓж"), accents = "ѐѝ"),
    EL("el", "Ελληνικά", listOf("ςερτυθιοπ", "ασδφγηξκλ", "ζχψωβνμϊ"), accents = "άέήίόύώϊϋΐΰ"),
    HE("he", "עברית", listOf("קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ"), accents = "׳״"),
    AR("ar", "العربية", listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ئءؤرىةوزظ"), accents = "أإآذًٌٍَُِّْـ،؛؟٠١٢٣٤٥٦٧٨٩"),
    FA("fa", "فارسی", listOf("ضصثقفغعهخحج", "شسیبلاتنمکگ", "ظطزرذدپوژ"), accents = "چآأئؤةء‌،؛؟۰۱۲۳۴۵۶۷۸۹"),
    KA("ka", "ქართული", listOf("ქწერტყუიოპ", "ასდფგჰჯკლ", "ზხცვბნმ"), accents = "ჭთშჟძღჩ"),
    HY("hy", "Հայերեն", listOf("քվերտըւիոպ", "ասդֆգհյկլ", "զխցծբնմղճ"), accents = "ևէթփձջչշռժօ՝։՞"),
    HI("hi", "हिन्दी", listOf("ौैाीूबहगदजड", "ोे्िुपरकतचट", "ंमनवलसयशष"), accents = "औऐआईऊभङघधझढञओएअइउफखथछठणड़ढ़।|ँःॉऑऋृऽ़ॅऍॐ॥०१२३४५६७८९"),
    TH("th", "ไทย", listOf("ๆไำพะัีรนยบล", "ฟหกดเ้่าสวง", "ผปแอิืทมใฝ"), accents = "ๅภถุึคตจขชฎฑธํ๊ณญฐฤฆฏโฌ็๋ษ|ศซฉฮฺ์ฒฬฦฃฅ฿ฯู๐๑๒๓๔๕๖๗๘๙");

    val hasCase get() = layout.any { row -> row.any { it.uppercaseChar() != it } }
    val latin get() = layout[0].all { it in 'a'..'z' }

    fun capital(letter: Char) = when {
        letter == 'ß' -> 'ẞ'
        letter == 'ı' -> 'I'
        letter == 'i' && (this == TR || this == AZ) -> 'İ'
        else -> letter.uppercaseChar()
    }

    fun variants(): Map<Char, List<Char>> {
        if (!latin || accents.isEmpty()) return emptyMap()
        return accents.filter(Char::isLetter).groupBy {
            when (it) {
                'ł' -> 'l'
                'œ', 'ø' -> 'o'
                'æ', 'ə' -> 'a'
                'ß' -> 's'
                'ı', 'ĳ' -> 'i'
                'ð', 'đ' -> 'd'
                'þ' -> 't'
                'ħ' -> 'h'
                else -> Normalizer.normalize(it.toString(), Normalizer.Form.NFD).first()
            }
        }
    }

    val hasDictionary get() = this == EN || this == VI
}

private val marks = Regex("\\p{M}+")
private fun String.searchKey() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
    .replace(marks, "").replace('đ', 'd')

internal fun KeyboardLanguage.localName(locale: Locale) = Locale.forLanguageTag(tag).getDisplayLanguage(locale)

internal fun KeyboardLanguage.matches(query: String, locale: Locale): Boolean {
    val key = query.trim().searchKey()
    return key.isEmpty() || key == tag ||
        listOf(title, localName(locale), localName(Locale.ENGLISH)).any { key in it.searchKey() }
}

internal fun availableLanguages(enabled: Set<String>?, vietnameseReady: Boolean): List<KeyboardLanguage> =
    KeyboardLanguage.entries.filter {
        (it != KeyboardLanguage.VI || vietnameseReady) &&
            (enabled?.contains(it.tag) ?: (it == KeyboardLanguage.EN))
    }.ifEmpty { listOf(KeyboardLanguage.EN) }

// Older installs could select Vietnamese without saving an explicit language list.
internal fun SharedPreferences.languageTags(): Set<String> {
    getStringSet(ENABLED_LANGUAGES, null)?.let { return it }
    val legacyVi = getString(ACTIVE_LANGUAGE, null) == "vi" || getBoolean("telex", false) || contains("learned_vi") || contains("habits_vi")
    val tags = if (legacyVi) setOf("en", "vi") else setOf("en")
    if (legacyVi) edit().putStringSet(ENABLED_LANGUAGES, tags).apply()
    return tags
}

internal fun SharedPreferences.enabledLanguages(vietnameseReady: Boolean) =
    availableLanguages(languageTags(), vietnameseReady)

internal fun SharedPreferences.activeLanguage(enabled: List<KeyboardLanguage>): KeyboardLanguage {
    val saved = getString(ACTIVE_LANGUAGE, null) ?: if (getBoolean("telex", false)) "vi" else "en"
    return enabled.firstOrNull { it.tag == saved } ?: enabled.first()
}

internal fun Context.vietnameseCorpus(): String? = try {
    applicationContext.assets.open("vi.txt").bufferedReader().use { it.readText() }
} catch (_: IOException) {
    null
}
