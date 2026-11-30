package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechLanguageTest {
    private val romanian = "Era o seară liniștită de toamnă și satul adormise de mult. Ion stătea la fereastră și se uita la " +
        "ploaia care cădea peste casele din vale. Nu știa de ce nu putea să doarmă, dar simțea că ceva se va întâmpla înainte " +
        "de dimineață. Mama lui spusese că, dacă vântul se oprește după miezul nopții, vine vremea rea, și el se gândea la " +
        "oile care rămăseseră afară. Pentru prima oară după mulți ani, tatăl lui nu mai era acasă să le adune."

    private val romanianPlain = "Era o seara linistita de toamna si satul adormise de mult. Ion statea la fereastra si se uita la " +
        "ploaia care cadea peste casele din vale. Nu stia de ce nu putea sa doarma, dar simtea ca ceva se va intampla inainte " +
        "de dimineata. Mama lui spusese ca, daca vantul se opreste dupa miezul noptii, vine vremea rea, si el se gandea la " +
        "oile care ramasesera afara. Pentru prima oara dupa multi ani, tatal lui nu mai era acasa sa le adune, dar fara el."

    private val english = "It was a quiet autumn evening and the village had been asleep for a long time. John sat at the " +
        "window and watched the rain that fell on the houses in the valley. He did not know why he could not sleep, but he " +
        "felt that something was going to happen before the morning came. His mother had said that if the wind stopped " +
        "after midnight, the weather would turn, and he thought about the sheep that had been left outside."

    private val french = "C'était un soir d'automne tranquille et le village dormait depuis longtemps. Jean était assis à la " +
        "fenêtre et regardait la pluie qui tombait sur les maisons de la vallée. Il ne savait pas pourquoi il ne pouvait pas " +
        "dormir, mais il sentait que quelque chose allait arriver avant le matin. Sa mère avait dit que si le vent s'arrêtait " +
        "après minuit, le temps allait changer, et il pensait aux moutons qui étaient restés dehors."

    private val german = "Es war ein ruhiger Herbstabend und das Dorf schlief schon seit langem. Johann saß am Fenster und " +
        "sah dem Regen zu, der auf die Häuser im Tal fiel. Er wusste nicht, warum er nicht schlafen konnte, aber er spürte, " +
        "dass noch vor dem Morgen etwas geschehen würde. Seine Mutter hatte gesagt, dass das Wetter umschlägt, wenn der Wind " +
        "nach Mitternacht aufhört, und er dachte an die Schafe, die draußen geblieben waren."

    private val spanish = "Era una tarde de otoño tranquila y el pueblo llevaba mucho tiempo dormido. Juan estaba sentado " +
        "junto a la ventana y miraba la lluvia que caía sobre las casas del valle. No sabía por qué no podía dormir, pero " +
        "sentía que algo iba a pasar antes de la mañana. Su madre había dicho que si el viento se detenía después de la " +
        "medianoche, el tiempo cambiaría, y él pensaba en las ovejas que se habían quedado fuera."

    private val italian = "Era una tranquilla sera d'autunno e il paese dormiva da molto tempo. Giovanni era seduto alla " +
        "finestra e guardava la pioggia che cadeva sulle case della valle. Non sapeva perché non riuscisse a dormire, ma " +
        "sentiva che qualcosa sarebbe successo prima del mattino. Sua madre aveva detto che se il vento si fosse fermato " +
        "dopo la mezzanotte il tempo sarebbe cambiato, e lui pensava alle pecore che erano rimaste fuori."

    private val portuguese = "Era uma tarde de outono tranquila e a aldeia dormia há muito tempo. João estava sentado à " +
        "janela e olhava a chuva que caía sobre as casas do vale. Não sabia por que não conseguia dormir, mas sentia que " +
        "alguma coisa ia acontecer antes da manhã. A mãe dele tinha dito que se o vento parasse depois da meia-noite, o " +
        "tempo mudaria, e ele pensava nas ovelhas que tinham ficado lá fora."

    private val dutch = "Het was een rustige herfstavond en het dorp sliep al lange tijd. Jan zat bij het raam en keek naar " +
        "de regen die op de huizen in de vallei viel. Hij wist niet waarom hij niet kon slapen, maar hij voelde dat er iets " +
        "zou gebeuren voordat de ochtend kwam. Zijn moeder had gezegd dat het weer zou omslaan als de wind na middernacht " +
        "ging liggen, en hij dacht aan de schapen die buiten waren gebleven."

    @Test
    fun eachLanguageIsRecognised() {
        assertEquals("ro", detectLanguage(romanian))
        assertEquals("en", detectLanguage(english))
        assertEquals("fr", detectLanguage(french))
        assertEquals("de", detectLanguage(german))
        assertEquals("es", detectLanguage(spanish))
        assertEquals("it", detectLanguage(italian))
        assertEquals("pt", detectLanguage(portuguese))
        assertEquals("nl", detectLanguage(dutch))
    }

    @Test
    fun romanianWithoutItsAccentsIsStillRomanian() {
        assertEquals("ro", detectLanguage(romanianPlain))
    }

    @Test
    fun theOldCedillaLettersCountToo() {
        assertEquals("ro", detectLanguage(romanian.replace('ș', 'ş').replace('ț', 'ţ')))
    }

    @Test
    fun theLanguagesThatLookAlikeAreNotMixedUp() {
        for (text in listOf(spanish, italian, portuguese, french)) {
            assertEquals(false, detectLanguage(text) == "ro")
        }
        assertEquals(false, detectLanguage(romanian) in listOf("it", "es", "pt", "fr"))
    }

    @Test
    fun aRomanianBookWithAnEnglishTitleAndQuoteStaysRomanian() {
        val mixed = "Chapter One: The Beginning\n\n" + romanian + "\n\n\"I do not know,\" he said.\n\n" + romanian
        assertEquals("ro", detectLanguage(mixed))
    }

    @Test
    fun anEnglishBookWithRomanianNamesStaysEnglish() {
        val names = "Ion and Maria Popescu lived in Cluj, near Sibiu, and Ștefan visited Brașov. " + english
        assertEquals("en", detectLanguage(names))
    }

    @Test
    fun textThatIsTooShortOrNotWordsGivesNoAnswer() {
        assertNull(detectLanguage(""))
        assertNull(detectLanguage("Capitolul 1"))
        assertNull(detectLanguage("la la la le le"))
        assertNull(detectLanguage("1234 5678 ".repeat(40)))
    }

    @Test
    fun aLanguageItDoesNotKnowIsNotForcedIntoAnother() {
        val finnish = "Oli hiljainen syysilta ja kylä oli nukkunut jo pitkään. Juhani istui ikkunan ääressä ja katseli sadetta, " +
            "joka satoi laakson talojen päälle. Hän ei tiennyt, miksi ei voinut nukkua, mutta hän tunsi, että jotain tapahtuisi " +
            "ennen aamua. Hänen äitinsä oli sanonut, että jos tuuli tyyntyy puolenyön jälkeen, sää muuttuu, ja hän ajatteli lampaita."
        assertNull(detectLanguage(finnish))
    }

    private val polish = "To był spokojny jesienny wieczór, a wieś spała już od dawna. Jan siedział przy oknie i patrzył na " +
        "deszcz, który padał na domy w dolinie. Nie wiedział, dlaczego nie może zasnąć, ale czuł, że przed rankiem " +
        "stanie się coś ważnego. Jego matka powiedziała, że jeśli wiatr ucichnie po północy, pogoda się zmieni."

    private val czech = "Byl klidný podzimní večer a vesnice už dlouho spala. Jan seděl u okna a díval se na déšť, který padal " +
        "na domy v údolí. Nevěděl, proč nemůže usnout, ale cítil, že se před ránem stane něco důležitého. Jeho matka řekla, " +
        "že jestli vítr po půlnoci utichne, počasí se změní, a on myslel na ovce, které zůstaly venku."

    private val swedish = "Det var en lugn höstkväll och byn hade sovit länge. Johan satt vid fönstret och tittade på regnet som " +
        "föll över husen i dalen. Han visste inte varför han inte kunde sova, men han kände att något skulle hända före " +
        "morgonen. Hans mor hade sagt att om vinden la sig efter midnatt skulle vädret slå om, och han tänkte på fåren."

    private val danish = "Det var en rolig efterårsaften, og landsbyen havde sovet i lang tid. Jens sad ved vinduet og så på " +
        "regnen, som faldt over husene i dalen. Han vidste ikke, hvorfor han ikke kunne sove, men han følte, at der ville " +
        "ske noget før morgenen. Hans mor havde sagt, at hvis vinden lagde sig efter midnat, ville vejret skifte."

    private val russian = "Был тихий осенний вечер, и деревня уже давно спала. Иван сидел у окна и смотрел на дождь, который " +
        "шёл над домами в долине. Он не знал, почему не может уснуть, но чувствовал, что до утра что-то должно случиться. " +
        "Его мать говорила, что если ветер стихнет после полуночи, погода переменится, и он думал об овцах."

    private val turkish = "Sakin bir sonbahar akşamıydı ve köy uzun zamandır uykudaydı. Ahmet pencerenin yanında oturmuş, vadideki " +
        "evlerin üzerine yağan yağmuru izliyordu. Neden uyuyamadığını bilmiyordu, ama sabah olmadan önce bir şey olacağını " +
        "hissediyordu. Annesi, rüzgâr gece yarısından sonra dinerse havanın değişeceğini söylemişti."

    private val hungarian = "Csendes őszi este volt, és a falu már régóta aludt. János az ablaknál ült, és nézte az esőt, amely a " +
        "völgyben álló házakra hullott. Nem tudta, miért nem tud elaludni, de érezte, hogy reggel előtt valami történni fog. " +
        "Az anyja azt mondta, hogy ha a szél éjfél után elül, megváltozik az idő, és ő a kint maradt juhokra gondolt."

    @Test
    fun theOtherLanguagesAreRecognisedToo() {
        assertEquals("pl", detectLanguage(polish))
        assertEquals("cs", detectLanguage(czech))
        assertEquals("sv", detectLanguage(swedish))
        assertEquals("da", detectLanguage(danish))
        assertEquals("ru", detectLanguage(russian))
        assertEquals("tr", detectLanguage(turkish))
        assertEquals("hu", detectLanguage(hungarian))
    }

    @Test
    fun theNewLanguagesDoNotTakeTheOldOnesText() {
        for (text in listOf(romanian, english, french, german, spanish, italian, portuguese, dutch)) {
            assertEquals(false, detectLanguage(text) in listOf("pl", "cs", "sv", "da", "ru", "tr", "hu"))
        }
    }

    @Test
    fun threeLetterCodesOfTheNewLanguagesAreTheirTwoLetterOnes() {
        assertEquals("pl", languageCode("POL"))
        assertEquals("cs", languageCode("ces"))
        assertEquals("sv", languageCode("swe"))
        assertEquals("ru", languageCode("rus"))
    }

    @Test
    fun languageCodesAreReadInTheirCommonSpellings() {
        assertEquals("ro", languageCode("ro-RO"))
        assertEquals("ro", languageCode("ro_RO"))
        assertEquals("ro", languageCode("RON"))
        assertEquals("ro", languageCode(" ro "))
        assertEquals("ja", languageCode("ja"))
        assertNull(languageCode(""))
        assertNull(languageCode(null))
        assertNull(languageCode("Romanian"))
    }

    @Test
    fun theReaderIsAskedFirstThenTheTextThenTheBookThenWhatCameBefore() {
        assertEquals("fr", chooseSpeechLanguage("fr", "en", romanian, "de"))
        assertEquals("ro", chooseSpeechLanguage("", "en", romanian, "de"))
        assertEquals("ja", chooseSpeechLanguage("", "ja", "short", "de"))
        assertEquals("de", chooseSpeechLanguage("", "", "short", "de"))
        assertNull(chooseSpeechLanguage("", null, "short", null))
    }

    @Test
    fun aBookThatNamesACloseRelativeOfTheDetectedLanguageIsTrusted() {
        assertEquals("nb", chooseSpeechLanguage("", "nb-NO", danish, null))
        assertEquals("no", chooseSpeechLanguage("", "nor", danish, null))
        assertEquals("sk", chooseSpeechLanguage("", "sk", czech, null))
        assertEquals("sk", chooseSpeechLanguage("", "slk", czech, null))
        assertEquals("da", chooseSpeechLanguage("", "da", danish, null))
    }

    @Test
    fun aBookTagThatIsNotARelativeDoesNotOverrideTheText() {
        assertEquals("da", chooseSpeechLanguage("", "en", danish, null))
        assertEquals("cs", chooseSpeechLanguage("", "ro", czech, null))
        assertEquals("da", chooseSpeechLanguage("", null, danish, null))
    }

    @Test
    fun capitalLettersCountForTheLettersOnlyOneLanguageUses() {
        assertEquals("pl", detectLanguage(polish.uppercase()))
        assertEquals("ro", detectLanguage(romanian.uppercase()))
    }

    @Test
    fun aChoiceThatIsNotOneOfTheLanguagesIsIgnored() {
        assertEquals("ro", chooseSpeechLanguage("klingon", null, romanian, null))
    }
}
