# Translating Klover

The app's text is in `app/src/main/res/values/` (English). A language is a folder next to it, named `values-` and the
language code (`values-ro` for Romanian), with files of the same names. Android shows the text of the phone's language, or
of the language chosen for Klover alone in the system settings, and English for anything that is not translated yet, so a
translation can be added a piece at a time.

There are about 850 texts, and some of them are plurals. The unit tests and `tools/translation_status.py` tell you what is
left and what is wrong, so you do not have to find it by reading.

## Start a language

```
python tools/translation_status.py --init ro
```

This copies the English files to `app/src/main/res/values-ro/`. Open them and replace the English text between the tags with
your translation. You can do it in any order and in several sittings.

```
python tools/translation_status.py            how far each language has got
python tools/translation_status.py ro         what is missing or still English, with the English text beside the name
```

When English gets new texts (a new feature, a changed sentence), bring your language up to date with one command:

```
python tools/translation_status.py --sync ro
```

It adds every English text that `values-ro` does not have yet, as English text to translate, in the file of the same name, and
leaves everything you have translated exactly as it is. A text that English no longer has (renamed or removed) is only
listed; `--sync ro --prune` removes it. Run it again as often as you like: with nothing new it does nothing. The added texts
count as "still English" until you translate them, so `python tools/translation_status.py ro` shows what is left.

Some texts are the same in your language on purpose: a name, a unit, or a word like "Standard" that your language uses as it
is. The script would count them as "still English". Add their names, one per line, to `tools/translation_same/<code>.txt`
(see `ro.txt`) and they count as translated. Do this only for words that are really right as they are.

The percentage in the README's Translating table is written by `python tools/translation_status.py --readme`. Run it before
you open a pull request, so the number matches the work.

## What to change and what to keep

Change only the text between the tags.

```xml
<string name="nav_library">Library</string>        becomes        <string name="nav_library">Bibliotecă</string>
```

Keep these exactly as they are:

- the `name="..."` part. It is how the app finds the text.
- `%1$s`, `%2$d`, `%d`, `%s`. They are filled in by the app (a name, a number). You may move them to where they belong in
  your sentence: `%2$d of %1$s` can become `%2$d din %1$s`. Do not leave one out and do not add one.
- `%%`. It shows one `%`.
- `\n` for a new line.

Escape what XML and Android need:

| Write | For |
|---|---|
| `\'` | an apostrophe (`n\'am`) |
| `\"` | a quotation mark inside the text |
| `&amp;` | `&` |
| `&lt;` | `<` |
| `\@` | `@` as the first character |

Texts that must not be translated (the app's name, Kavita, MangaDex) are marked `translatable="false"` in the English file
and are left out of the copy checks. If you find one that should not be translated, say so in an issue.

## Plurals

A plural has one line for each form of the language. English has two (`one`, `other`). Romanian has three, and the
unit tests ask for all three once you translate a plural:

| Form | Used for | Example for "chapter" |
|---|---|---|
| `one` | 1 | `1 capitol` |
| `few` | 0, and 2 to 19, and any number that ends in 01 to 19 (102, 1011) | `2 capitole`, `19 capitole` |
| `other` | everything else: 20 and up (not 101 to 119) | `20 de capitole`, `100 de capitole` |

```xml
<plurals name="series_pages">
    <item quantity="one">%d pagină</item>
    <item quantity="few">%d pagini</item>
    <item quantity="other">%d de pagini</item>
</plurals>
```

A text that talks about "one" may leave the number out (`o pagină`); the other forms need it.

## Romanian

- Write with the comma-below letters **ș** and **ț**, not the cedilla ones (ş, ţ), and with ă, â, î.
- Choose one way of speaking to the reader and keep to it everywhere: the polite form (dumneavoastră) or the plain one.
  Short imperatives (`Alege`, `Șterge`) avoid the question in most buttons.
- Romanian words are longer than English ones, often by a fifth. Short texts on buttons and tabs should stay short, or they
  are cut off.

## Check it

1. `python tools/translation_status.py ro`
2. `./gradlew testDebugUnitTest --tests '*TranslationsTest*'` tells you if a text lost a `%d`, if something is not in the
   English text (a misspelled name), or if a plural lacks a form.
3. Install the app and set the language: Android Settings, System, Languages, App languages, Klover. A build from the
   repository lists every language that has a `values-xx` folder by itself.
4. The debug build also offers two made-up languages, English (XA) and Arabic (XB). English (XA) shows every text with accents
   and made longer: text that stays plain English is not in the resources, and text that is cut off will not fit in a longer
   language either. Report both.

`./gradlew lintDebug` warns about every text that is still missing or still English (it does not fail the build for them).
The unit test is what fails when you translate a plural and leave a form out.

## The store listing

The listing on F-Droid is in `fastlane/metadata/android/<language>/`: `title.txt` (up to 30 characters),
`short_description.txt` (up to 80), `full_description.txt` (up to 4000) and the changelogs. Romanian is there already
(`fastlane/metadata/android/ro/`). Keep it in step when the English one changes.

## Send it

Open a pull request with the `values-xx` folder, and the fastlane folder if you did that too. Say who should be credited.
A language that is only partly done is welcome; what is missing shows in English.
