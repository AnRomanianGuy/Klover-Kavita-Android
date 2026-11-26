package com.romanianguy.klover.ui.reader.book

import java.util.Locale

// the languages the reader can tell apart from the text; a choice in the settings can name any of them
val SPEECH_LANGUAGES = listOf("ro", "en", "fr", "de", "es", "it", "pt", "nl")

private const val MIN_WORDS = 30
private const val MAX_CHARS = 24_000
private const val MIN_SHARE = 0.15f
private const val MIN_LEAD = 1.35f
private const val MIN_GAP = 0.04f
private const val MAX_LETTER_BONUS = 0.1f

private fun words(vararg list: String) = list.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSet()

// short everyday words of each language; running text is a third or more of them. Words that a nearby language
// spells the same way are left out where a sure one exists, so the languages that look alike do not tie
private val STOPWORDS: Map<String, Set<String>> = mapOf(
    "ro" to words(
        "și să că nu este sunt într în pentru care din mai sau cu de la un o pe se ce ca fost fi am ai au era dar dacă când cum",
        "nici doar după acum lui ei ea el eu tu noi voi ele mea tău fiind avea între despre foarte aici atunci așa toate acest",
        "această aceste cel cea cei cele unei unui prin fără până sub peste încă deja dupa daca cand asa fara pana aceasta intre",
        "nimic lucru zise spuse mult multe puțin ori fie",
    ),
    "en" to words(
        "the and of to a in that is was he for it with as his on be at by i this had not are but from or have an they which you",
        "were her all she there would their we him been has when who will more no if out so said what up its about into than them",
        "can only other some could these two may then do any my now such like our over me even most made after also did many",
        "before must through back where much your way well down should because each just those how too very",
    ),
    "fr" to words(
        "le la les des du de un une et est en que qui dans pour pas sur au avec ce il elle ne se par plus son sa ses mais ou où",
        "comme nous vous ils elles était être avoir fait tout très aussi leur cette ces sans sous entre bien ont sont",
        "je tu lui moi toi y été dit encore même alors donc quand jamais rien",
    ),
    "de" to words(
        "der die das und ist nicht ein eine zu den dem des mit von auf für im sich auch es als an er sie wir ich aber oder wie",
        "wenn nur noch nach bei aus dass wird war hat haben sind werden kann über vor so doch schon mehr immer ihm ihr ihn sein",
        "diese dieser einen einem einer man was wurde hatte sagte jetzt dann nun",
    ),
    "es" to words(
        "el la los las de que y en un una es por con no para se su al lo como más pero sus le ya o este sí porque esta entre",
        "cuando muy sin sobre también me hasta hay donde quien desde todo nos durante uno ni contra otros ese eso ante ellos",
        "esto antes algunos qué unos yo otro otras otra él tanto esa estos mucho nada muchos cual poco ella estar estas algo",
    ),
    "it" to words(
        "il lo la i gli le di che e è un una in per non con su si come più ma anche sono del della dei delle al alla nel nella",
        "da ha ho mi ci questo quella suo loro era essere quando molto tutto già perché se io lui lei noi voi cosa fatto",
        "degli dello nello sul sulla negli alle allo sua sui tra fra però ancora sempre",
    ),
    "pt" to words(
        "o a os as de que e do da em um uma para é com não por mais se na no como mas foi ao ele das tem à seu sua ou ser",
        "quando muito há nos já está eu também só pelo pela até isso ela entre era depois sem mesmo aos ter seus quem nas",
        "esse eles estão você tinha foram essa num nem lhe dos aquele",
    ),
    "nl" to words(
        "de het een en van ik te dat die in is niet op zijn hij met voor ze er maar aan ook als dan wat bij om nog uit dit",
        "naar wel kan was hem haar over heeft zo mijn nu hun tot geen wordt zou je jij onder jullie zich deze toen",
    ),
)

// letters only one of the languages uses, which count a little on top of the words
private val OWN_LETTERS: Map<String, String> = mapOf("ro" to "ășțşţ", "de" to "ß", "es" to "ñ¿¡", "pt" to "ãõ")

private val WORD = Regex("\\p{L}+")

// the language the text is in, as a two letter code, or null when it is too short, too mixed or not one of the
// languages above. A wrong voice is worse than no change, so it asks for a clear lead over the next best
fun detectLanguage(text: String): String? {
    val sample = if (text.length > MAX_CHARS) text.substring(0, MAX_CHARS) else text
    val tokens = WORD.findAll(sample.lowercase()).map { it.value }.toList()
    if (tokens.size < MIN_WORDS) return null
    val letters = tokens.sumOf { it.length }.coerceAtLeast(1)
    val scores = STOPWORDS.mapValues { (language, list) ->
        val share = tokens.count { it in list }.toFloat() / tokens.size
        val own = OWN_LETTERS[language]?.let { set -> sample.count { it in set } } ?: 0
        share + (own * 10f / letters).coerceAtMost(MAX_LETTER_BONUS)
    }
    val ranked = scores.entries.sortedByDescending { it.value }
    val best = ranked[0]
    val next = ranked[1].value
    return best.key.takeIf { best.value >= MIN_SHARE && best.value >= next * MIN_LEAD && best.value - next >= MIN_GAP }
}

private val ISO3 = mapOf(
    "ron" to "ro", "rum" to "ro", "eng" to "en", "fra" to "fr", "fre" to "fr", "deu" to "de", "ger" to "de",
    "spa" to "es", "ita" to "it", "por" to "pt", "nld" to "nl", "dut" to "nl",
)

// "ro-RO", "ro_RO", "RON" and "ro" are all Romanian; anything that is not a language code gives null
fun languageCode(raw: String?): String? {
    val code = raw.orEmpty().trim().lowercase().split('-', '_').firstOrNull().orEmpty()
    return when {
        code.length == 2 && code.all { it in 'a'..'z' } -> code
        else -> ISO3[code]
    }
}

// which language to speak: what the reader asked for, else what the text is, else what the book says it is, else what
// was spoken before in this book. Null leaves the voice as it is (the phone's language)
fun chooseSpeechLanguage(asked: String, bookLanguage: String?, text: String, before: String?): String? =
    languageCode(asked.takeIf { it in SPEECH_LANGUAGES })
        ?: detectLanguage(text)
        ?: languageCode(bookLanguage)
        ?: before

// a language named in itself ("Română"), so it can be told apart whatever language the phone is in
fun languageName(code: String): String {
    val locale = Locale.forLanguageTag(code)
    return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }.ifBlank { code }
}
