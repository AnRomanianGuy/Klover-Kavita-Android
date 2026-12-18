<div align="center">

# Klover

A native Android client for [Kavita](https://www.kavitareader.com/). Read manga, comics, EPUB books and PDFs, with two-page
reading on foldables.

[![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](#building)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)](#building)
[![Works with Kavita](https://img.shields.io/badge/works%20with-Kavita-1f6feb)](https://www.kavitareader.com/)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![Status](https://img.shields.io/badge/status-solo%20project%2C%20in%20active%20development-orange)](#roadmap)
[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/G8U22C9CH6)

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FAnRomanianGuy%2FKlover-Kavita-Android"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="64"></a>

<img src="docs/media/hero.gif" alt="Klover showing the library, a comic in the reader and the foldable book mode" width="720">

</div>

Klover is an unofficial app for people who run their own Kavita server. It opens manga, comics, webtoons, EPUB books and
PDFs, keeps your progress in sync with the server, works offline, and shows two pages on a foldable.

I wrote it for myself. I read on a Pixel Fold and wanted the unfolded screen to show two pages, the half-open posture to
turn pages like paper, and the rest of the app to look like Android 15 (Material 3 Expressive) and not a web page in a
wrapper.

Klover is not affiliated with Kavita. You need a Kavita server to use it.

Klover was built with an AI coding assistant, [Claude Code](https://claude.com/claude-code). I decide what the app does,
test it on my own phones and review every change, but a large share of the code was written by the assistant. See
[AI assistance](#ai-assistance).

## What's new in 1.2

- **Merge servers into one library.** Profiles on different Kavita servers can be merged in Edit profiles. A merged
  profile has one Library and one Want to read shelf with the series of every server, name by name. A series that is on
  both servers is one card, with a small badge for each server, and its page lists the servers too. Tapping a card opens
  the copy you have read furthest, and Klover signs in to that server first if it has to. Your place is copied to the
  other server as you read, forward only, and kept and sent again if that server is away at the time. Adding to Want to
  read is copied too. The reading statistics become one set, the one of the account that had read the most. Only Kavita
  for now; other kinds of server are planned.
- **Every profile in the picker.** The picker shows the profiles of all your servers, each with a small badge for its
  server, and merged profiles are one tile.
- **Romanian.** The whole app is translated, the first language besides English.
- **Year in reading.** A recap card on the Stats screen that you can share as a picture. After you first see it, a pill
  on the Home card points to it for a day.
- **A better EPUB reader.** Pictures can sit inside a line of text, floated pictures have the text flowing round them,
  and books can bring their own TrueType, OpenType and WOFF fonts. Text added with `::before` and `::after` and big first
  letters work, and a first letter the book floats to the left is sunk into the lines below it like a printed drop cap.
  Table cells can span rows and hold pictures, a table row taller than a screen carries on in the next one, a table
  inside a table keeps its text, and letter-spaced text stays spaced when it is justified.
- **More ways to set up the EPUB reader.** The side, top and bottom margins are sliders. You can pick the text weight and
  the letter and word spacing, add your own font file (TTF or OTF), and make a page colour of your own. A switch in the reader gives
  one series a look of its own. Page turns can slide, fade or be instant, and brightness and a warm tint are in the sheet.
  Hyphenation, indents and paragraph spacing, which were only in Settings, are in the reader sheet too.
- **An info bar.** A quiet line at the bottom of the reader with the title, how far along you are, the battery and the
  clock. Books, PDFs, comics and webtoons each have their own, in Settings, Reader and in each reader's sheet, and it is
  off until you turn it on. On comics, PDFs and webtoons it sits on a small frosted patch and hides while you zoom, and on
  a webtoon while you scroll. Held half open like a laptop, it is in the lower half with the controls.
- **A warm tint that really warms.** The tint in the reader sheet now takes the blue (and some green) out of everything the
  reader shows, pictures included, instead of laying an orange film over it.
- **The launch screen follows your theme.** With the app set to Dark or Light, the screen you see while Klover starts is
  dark or light too, whatever the system is set to.
- **Progress that waits for the connection.** When the connection drops as you close a chapter, Klover keeps the place
  and sends it when the server answers again, and the chapter reopens there meanwhile.
- **Read aloud in the language of the book.** Klover tells the language from the text of each section (Romanian,
  English, French, German, Spanish, Italian, Portuguese, Dutch, Polish, Czech, Swedish, Danish, Russian, Turkish or
  Hungarian), then from the language Kavita has for the series, and
  you can pick the voice language yourself. When the phone has no voice for it, Klover says so and uses the usual one.
- **Your place inside a section.** Reopening an EPUB goes back to the page you were on, not the start of the section.
  Kavita only keeps the section, so the place inside it is kept on the phone.
- **Downloads per account.** Each account keeps its own downloads, and downloads from before move to the account for their
  server. Removing a profile removes its downloads.
- **Bookmarks, footnotes and selecting text in EPUB.** The book's top bar has a bookmark button. A mark belongs to the screen
  it was made on and opens there, even after you change the font. A footnote mark opens its note in a small sheet instead of
  jumping away. A long press picks a word, More widens it to the sentence and then the paragraph, and you can copy it, look
  it up with any app on the phone that handles text, share it or have it read aloud from there.
- **Search, highlights and notes in EPUB.** The top bar has a search button. It looks through every section of the book,
  ignoring capitals and accents, and lists each match with the words around it. Choosing one opens the page with all the
  matches marked, and a small bar steps to the next or the previous one. A long press then Highlight marks the text in
  yellow, green, blue or pink, or Note marks it and asks for a note. Tap a highlight to change its colour, write or edit its
  note, copy or share it, or remove it. The Notes tab next to Contents lists them all, and Share all sends them as plain text.
  Search lists up to 2000 matches, and a highlight finds its words again in another edition of the book when the spacing,
  the quotes or a word or two have changed.
- **The place inside a section follows you between devices.** Kavita only keeps the section you are in. Klover also sends
  where on the page you stopped, a few seconds after you rest on a screen, and opens there on another device. See Known
  issues about how far this has been checked.
- **Vertical text, experimental.** Settings, Reader has an Experimental section, off by default, with a warning that it can
  be slow or wrong. Vertical text runs in columns from the right, as in Japanese books. Chinese, Japanese and Korean stand
  upright with their vertical punctuation. For English you pick letters upright one under another, words upright one under
  another, or turned on their side. It can be used for books that ask for it or for all text.
  Pages turn from the right, two-digit numbers stand upright, ruby is drawn beside the words, and pictures in a line stay.
  (See Known issues for what is still missing.)
- **A softer touch.** A press shows a flat tint the moment your finger lands and fades after it lifts, switches and choices
  tick with haptics (one switch in Settings), and screens slide in and out, with a swipe back that follows your finger.
- **A dyslexia-friendly font.** OpenDyslexic is a fourth typeface in the reader settings, next to Serif, Sans and Mono, with its
  regular, bold, italic and bold italic styles. It covers Latin, Cyrillic and Greek, so Romanian, Polish and Russian books
  work. It is under the SIL Open Font License, which is in the app's files and credited in About. The font adds about 0.5 MB
  to the app. It is a choice some readers find easier and others do not, so it is not the default.
- **A first pass for screen readers and large text.** A page of a comic or a PDF is announced as "Page 3 of 205", and a
  screen of an EPUB is read out with its text and the descriptions of its pictures, which a screen reader could not see
  before because the app draws the text itself. Next page, Previous page and Show or hide the controls are in the screen
  reader's actions menu, since the taps at the edges are gestures it cannot use. The colour choices for highlights are
  48 dp targets that say which one is selected, and the labels of the navigation bar wrap instead of running off the edge
  at the largest text sizes.
- **Page tools for manga, comics and PDFs.** Trim the white borders round each page so the art is bigger, turn grey scans
  white and faded ink black with Auto contrast, and touch up contrast and brightness with sliders. They are remembered
  per series, the first two can be on by default for new series in Settings, and webtoon strips get the sliders only.
  PDFs have them now too, and the sharp part of a zoomed PDF page comes sooner.
- **Guided view for comics, experimental.** In the Experimental section of Settings, Reader, off by default. It zooms the
  page to one panel at a time: tap the edges or press the volume keys to go to the next panel, and past the last one the
  next page opens on its first. Panels are found from the paper-coloured gutters between them and read across first, then
  down, from the right for manga. A page without clear gutters, like a splash page, and a page that is one picture, like a chapter's title page, is shown whole, and it works on a single
  page at a time. It is not good enough yet on real manga (see Known issues), so it is kept in the experimental section
  while it is worked on. "Outline the panels it finds" draws what was found and in what order, to check a page.
- **New chapter notices name the chapter.** "Chapter 45 was added" (or the volume) instead of only saying that one came
  in, when the series page can be read at that moment.
- **Better detection.** The reading direction and the webtoon scroll are now picked for each series from its tags,
  language and page shapes, not only from the library: tall pages open as a webtoon even in a Manga library, a series
  tagged Western, Manhwa or Manhua opens left to right, and a Japanese one right to left. Your own choice for a series
  still wins, and the option can be turned off.
- **Time left starts better.** In the first pages the starting guess now fades out gradually instead of being dropped
  after two pages, and webtoons are counted by how long each piece is, so a pace learned on short pieces carries over
  to long ones. Once the app knows you, the estimate is the same as before.
- **Smoother turns between sections.** The page slides into the next section and keeps the speed of your swipe. Held
  like a book, the page leaf follows your finger over the end of a section.
- **Read aloud.** The highlight now follows justified lines exactly, and the Listen button on a picked word starts
  from that word. A sentence no longer ends at Mr., Dr. or an initial, closing quotes stay with their sentence, and
  Japanese and Chinese text is split at 。！？. The marks stay readable on vivid wallpaper colours.
- **AniList tracking.** Connect your AniList account in Settings, Account, and finishing a chapter moves that series
  forward on your AniList list: chapters (or volumes, for a series counted in volumes), "Reading" when you start,
  "Completed" when you pass the last chapter of a finished series, with the dates. Progress only moves forward. A series
  is linked to its AniList entry when exactly one entry has its title, or by hand from the series menu, Track on AniList,
  where you can also set the status, the progress and the score. What AniList could not take (no connection) is sent
  later. Off until you connect, nothing is sent in incognito, and only in the GitHub and Obtainium builds. Tried against
  a fake AniList only: it has not talked to the real one yet.
- **Keep zoom between pages.** A switch in Settings, Reader, Controls. A zoomed page stays zoomed, in the same place, on
  the next one, so you can read a page in zoomed parts and turn with the volume keys or the edges. Off by default, only in
  the paged reader (not the webtoon or book readers), and not used in guided view. On a folded phone a zoom held to one
  page of a spread follows to the same side of the next spread.
- **Real volume covers.** When a volume has no cover in Kavita, or its cover is only a black and white page of the manga,
  Klover can show the volume's real cover from MangaDex instead. Settings, Reader has three levels: Off, Pages only (the
  default, colour covers are left alone) and Always. Nothing is changed in Kavita. MangaDex is only asked about manga,
  comic and light novel libraries, never about books, and not with data saver. Incognito is about reading, so it does not
  stop the covers.
- **No more manga pages as covers.** A volume, chapter or series whose cover is only a black and white page of panels,
  with nothing better from MangaDex, now gets the made-up cover with its title, like a text page already did. Settings,
  Appearance has a switch for it. Full-page art, colour pages and real covers are left alone.
- **Chapter thumbnails.** The list of chapters in a volume shows a picture for each one: its own cover, or for a chapter
  inside a comic file the page it starts at. The bar along the bottom shows how far you are, and a read chapter is
  dimmed with a check. A page of manga panels shows as a soft tile with the number, not as the page itself (the
  switch for made-up covers in Settings, Appearance covers this too). Downloaded chapters keep their pictures offline,
  books and PDFs keep the number, and Data saver turns the pictures off.
- **Quiet notifications.** Turn on New chapters in Settings and Klover looks at your Want to read shelf a few times a day
  and says so when a series gets a new chapter: one notice for each, with its cover, stacked into one when there are
  several. Tapping it opens the series. A series that finishes downloading gets a notice too, when Klover is not
  open. Both are silent, never pop up, and show only "Klover" and a short line on a locked screen. Smart downloads
  and downloads made in incognito are never announced.
- **Home screen widgets.** Continue reading shows the cover, the series and the chapter you stopped at, and one tap
  opens it where you left off. Reading streak shows your streak, whether today counts yet, and the last seven days when
  it is wide. Both resize from a wide card down to a single cell and need nothing from the network except the cover. They
  take the accent and theme you picked in Klover, or your wallpaper's colours when the accent is Wallpaper. With
  Incognito on, the Continue widget hides what you read.
- **Seasonal events.** Christmas running into New Year, and St. Patrick's Day, join Halloween. Halloween and St. Patrick's
  Day run from a week before to a week after. Christmas starts two weeks before and carries on through New Year until a
  week after New Year's Day. One switch still turns them all off.
- **Home and Library.** Pull to refresh shows the Material 3 Expressive indicator and keeps it up for a moment. The
  Library asks the server for its libraries each time you open it, so the category buttons are right. The update check
  now runs when you open the app, at most once every ten minutes, instead of every twelve hours.
- **Report a problem.** Settings, About has a button that makes a diagnostic report on the phone: versions, how the app
  was installed (F-Droid, Obtainium, Google Play or a file) and which key signed it, the Kavita version and how fast it
  answered, the phone, your settings (with a line saying whether an experimental switch is on), and the last crash and failed requests. It opens in a sheet with a warning to
  check it for private data, and a switch for the server address, which is off. You read it, copy it and paste it into
  an issue. Nothing is sent by the app. Release builds now keep readable names in crash traces.
- **About.** A Source code button next to the Kavita website one. The version no longer shows the build number.
- **A tidier Settings.** The hints are cut to a line or two, and the Account tab shows one profile row that opens the
  editor, instead of repeating the colour, shape and holiday-border pickers.
- **Fixes.** The profile editor now scrolls, so Choose a photo is reachable on a short window. The webtoon progress panel
  no longer covers the time and streak pills. A connection that dropped while a book's pictures were loading could
  crash the reader. A PDF could be closed while a page was still being drawn. A comic chapter with no pages now says so
  instead of failing.

Notes for older versions are on the [Releases page](https://github.com/AnRomanianGuy/Klover-Kavita-Android/releases).

## Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/media/peek.gif" alt="Holding a cover lifts it into a quick view with actions" width="260"><br><sub>Hold a cover for the quick view</sub></td>
    <td align="center" width="33%"><img src="docs/media/downloads.gif" alt="Downloading a whole book and watching progress on the Downloads tab" width="260"><br><sub>Downloads</sub></td>
    <td align="center" width="33%"><img src="docs/media/reader-epub.gif" alt="Reading an EPUB book with the native text reader" width="260"><br><sub>EPUB reader</sub></td>
  </tr>
  <tr>
    <td align="center" colspan="3"><img src="docs/media/fold-book.gif" alt="A foldable held half open turning pages like a printed book" width="420">&nbsp;&nbsp;<img src="docs/media/fold-dual.gif" alt="An unfolded foldable showing two comic pages at once" width="420"><br><sub>Half open, pages turn over the spine &nbsp;&middot;&nbsp; Unfolded, two pages at once</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/media/time-left.gif" alt="The time left estimate and reading streak in the EPUB reader" width="260"><br><sub>Time left and streak</sub></td>
    <td align="center" width="33%"><img src="docs/media/garden.gif" alt="The clover garden that grows as you finish chapters" width="260"><br><sub>Clover garden</sub></td>
    <td align="center" width="33%"><img src="docs/media/themes.gif" alt="Changing accent colour, light and dark theme in settings" width="260"><br><sub>Themes</sub></td>
  </tr>
</table>

## Features

**Library**
- Home with continue reading, recently updated and recently added, a Continue button, and a launcher shortcut to the last
  chapter you opened.
- Two home screen widgets: continue reading, and your reading streak with the last seven days.
- Quiet notices for new chapters on Want to read and for finished downloads, each one switch in Settings.
- Library with search, sorting, filters (genre, tags, people, rating, status), unread-only, and a Manga, Comics or Books
  switch. A Want to read shelf synced with Kavita.
- Several servers: sign in to more than one Kavita server, and merge the profiles into one library with a badge for the
  server of each series. Progress and Want to read are kept the same on both.
- Series page with summary, progress, volumes and chapters. Hold a cover for a quick view with open, mark read, download
  and Want to read.
- Generated covers for books and PDFs that have none.

**Readers**
- Comics and manga: swipe or tap to turn pages, pinch and double-tap to zoom, left-to-right or right-to-left (remembered
  per series), single or double page. Webtoon mode for tall strips, with optional auto-scroll. Direction and webtoon mode
  are picked per series from its tags, language and page shapes. Trim white borders, auto contrast and a contrast and
  brightness touch-up, remembered per series.
- EPUB is laid out by the app itself, not a WebView: paged columns, text size, line spacing, letter spacing, text weight,
  side, top and bottom margins, justification, hyphenation, three typefaces or your own font file, and the App, Paper,
  Sepia, Dark, Black and your own page colours, for every book or for one series. It follows much of the book's own
  CSS (alignment, indents, margins, colours, small caps, tables, SVG pictures, floated pictures and pictures inside a line
  of text, embedded TrueType, OpenType and WOFF fonts), with a switch to turn that off.
- Search inside an EPUB across all its sections, and highlights in four colours with notes, kept per account and in the
  backup. A highlight is stored as a place in the text and its words, so it survives a change of font or screen size.
- Experimental vertical text for EPUB: columns from the right, upright Chinese, Japanese and Korean, and English as
  upright letters, upright words or sideways. Off by default.
- Read aloud for EPUB with the system voice, in the language of the book. It highlights the sentence and the word, follows
  along on the page, and keeps going with the screen off, with media controls on the lock screen and headset buttons. Speed
  and sleep timer included.
- PDF through Android's renderer, re-rendered at screen resolution when you zoom.
- Slide, fade, instant or book-flip page turns. Bookmarks with notes, and a history of finished chapters.
- An optional info bar with the title, progress, battery and clock, one for each kind of reader, and a warm tint that takes the blue
  light out of the reader, for reading at night.
- Progress is sent to Kavita as you read. Marks made while the server is unreachable are kept and sent later.

**Foldables**
- Unfolded: two pages side by side (two columns for EPUB), kept clear of the hinge. A cover can stand alone.
- Half open like a book: pages turn over the spine, the menu moves to the left page and the content to the right.
- Half open like a laptop: the page sits above the fold and the controls below it.
- Folded shut: back to one page, with your place kept.

**Offline**
- Download a chapter, a volume, unread chapters or a whole series. Wi-Fi-only option, one to three downloads at once,
  pause and resume, and optional delete after reading.
- Smart downloads fetch the next few chapters while you read, on Wi-Fi only.
- Downloaded files open in the normal readers with no connection, and the position is sent when the server is back.
- Downloads belong to the account that made them.

**Reading stats**
- A time-left estimate that learns how fast you read each kind of content and shows a range until it is accurate.
- A reading streak, a weekly goal, a stats screen, and a clover garden where each finished chapter grows a clover (three
  leaves common, five rare). Skimming a chapter does not count. All of it can be turned off, and incognito reading
  records nothing.
- A year in reading recap card you can share as a picture.

**Accounts and settings**
- Sign in with a password or an API key. Up to twelve accounts on one device, each with its own name, picture, stats,
  bookmarks and settings.
- Backup of stats, bookmarks and settings to one file, restored into whichever account you are signed in as. The file
  never contains your sign-in.
- Theme (system, light, dark, true black), wallpaper colours, a custom hue or seven presets, contrast, corner shape,
  typeface, motion, tap zones, start tab and more.
- Optional seasonal decorations (Halloween, St. Patrick's Day, Christmas and New Year). They never change your colours,
  leave the reader alone, and have one off switch.
- A bug report you build on the phone and paste into an issue yourself. It shows you the whole text first and sends
  nothing.

Klover is English only for now.

## Privacy

- Tokens and API keys are stored encrypted with a key in the Android Keystore.
- No analytics, ads or crash reporting. The app talks to your Kavita server and nothing else, apart from optional
  lookups you can turn off:
  - Chapter names for single-file volumes, from MangaDex's public catalogue. Only the series title and volume number are
    sent, and only for manga, comic and light novel libraries.
  - Volume covers from MangaDex, for a volume whose own cover is missing or only a page. The series title is sent to find the
    series, and the pictures come from MangaDex's image server, which sees your IP address like any website does.
  - A check of this repository's public releases page for a newer Klover. Nothing about you is sent and nothing is
    installed for you. The F-Droid build has neither.
  - AniList tracking, only if you connect your account (Settings, Account). The AniList token is kept encrypted with a
    key that stays on the phone. AniList is told the series title (to find the entry) and where you are in it, for
    series you link, never in incognito. The F-Droid build does not have it.
- New chapter notices are off until you turn them on. The check is made by the phone, asks your Kavita server for the
  Want to read shelf and compares it with what it saw last time. Nothing leaves your server and nothing is kept apart
  from page counts and dates for those series.
- Incognito reading sends no progress, keeps nothing on the device, and teaches the time-left estimate nothing.
- Data saver loads no covers from the server and shows generated ones instead.
- The bug report in Settings, About is made on the phone only when you tap the button, and you read it before you copy
  it. It holds versions, how the app was installed, phone and settings, and the last crash and failed requests with no address, query or id in
  them. It leaves out the server address unless you switch that on, and your username, password, API key, names and
  reading history. Klover never sends it. It can still hold something private that Klover could not know about, so read
  it before you post it in a public issue. What you share is your responsibility.

## Requirements

- **Android 15 or newer (API 35).** Klover does not install on older versions of Android. You can see yours in Settings,
  About phone.
- **Phone too old?** Please [open an issue](https://github.com/AnRomanianGuy/Klover-Kavita-Android/issues/new?template=older_android.md)
  and write your phone model and Android version. I count these, and if enough people need it I will look at a version
  for older Android.
- A Kavita server your phone can reach. If your Kavita version behaves oddly, open an issue with the version number.
- On Android 17, connecting to a server on your home network needs the nearby devices permission. Klover asks when you
  type a local address.

## Install

Have an IOS? Check out the [IOS App](https://github.com/AnRomanianGuy/Klover-Kavita-IOS).

> **Klover needs Android 15 or newer.** If your phone is older, see [Requirements](#requirements) and open an issue so I
> know you need it.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FAnRomanianGuy%2FKlover-Kavita-Android"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="64"></a>

Download `Klover-1.2.apk` from the [Releases page](https://github.com/AnRomanianGuy/Klover-Kavita-Android/releases),
open it, and allow installs from your browser or file manager when Android asks. Then enter your Kavita address and sign
in. Release notes for every version are on the same page.

Updates are manual unless you use Obtainium: install the new APK over the old one and your data stays. Releases are signed
with the project's own key. The first v1.0 upload used a development key, so if you installed that one, uninstall it once.

- **Obtainium** watches the Releases page and installs new versions. Choose *Add app*, paste the repository URL, or tap the
  badge above. It is the same APK with the same signature, so you can switch off Klover's own update card in
  Settings, Account.
- **F-Droid** is coming: Klover is waiting there for review. That build is made from source and signed by F-Droid. It will
  have no update card, no MangaDex lookup, no MangaDex covers and no AniList tracking. F-Droid signs with its own key, so
  installs from F-Droid and from GitHub cannot update each other. Back up first and reinstall to switch.
- **Building for a store:** `./gradlew assembleRelease -PkloverFdroid=true` makes an unsigned APK without the update check,
  the MangaDex lookup and covers, the AniList tracking or Google's dependency block. The listing text is in `fastlane/metadata/android/`.

## Building

You need a recent Android Studio and the Android SDK for API 37.

```
./gradlew assembleDebug          # debug build
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleRelease        # shrunk release build with the baseline profile
```

`-PkloverSuffix=.debug` installs next to the real app with separate storage. Release builds are signed with the key
described in `keystore.properties` (not in the repo); without it the release build falls back to the debug key.
The signing key stays on my machine; GitHub never holds it. Pushing a tag such as `v1.2` runs
`.github/workflows/release.yml`, which checks the tag against the app's version, runs the tests and drafts a release. The
signed APK is attached to that draft by hand. When the release is published the workflow checks the APK: not signed with the
debug key, the version of the tag, and, if the repository variable `RELEASE_CERT_SHA256` (the key's public SHA-256
fingerprint) is set, signed with exactly that key. A release that fails the check goes back to a draft.
`tools/` has a small fake Kavita server and the scripts that generate the demo library used in the GIFs.

Built with Kotlin, Jetpack Compose with Material 3 Expressive (`material3 1.5.0-beta01`), Navigation 3, the Material 3
adaptive library, Koin, Retrofit, OkHttp, kotlinx.serialization, Coil, DataStore and jsoup. About 600 unit tests cover the
reading-time maths, downloads, offline queues, parsers and the fold layouts, including a parser test on thousands of
random books. Instrumented tests cover gestures, encryption and laying out hundreds of random books on a device.

## Roadmap

Done so far: the three readers, offline downloads with smart downloads, foldable book mode and tabletop mode, profiles,
reading stats and time-left estimates, themes, read aloud, page tools for comics, seasonal decorations and a report
you can send when something breaks.

Next, roughly in this order. These are ideas, not promises, and there are no dates:

- [x] **First release: a downloadable APK on GitHub Releases** (v1.0, early)
- [x] Publish the source code
- [x] Sharper PDF zoom (the visible part is rendered again at screen resolution)
- [x] Update announcement: a note in the app when a newer version is on GitHub (can be switched off)
- [x] Read aloud in the background, with lock-screen and notification controls and headset buttons
- [x] Quiet notifications when a series on Want to read gets a new chapter, and when a series finishes downloading
- [ ] Reading lists and collections
- [x] Search inside a book, and your own highlights and notes in EPUB
- [ ] Vertical text that is finished: pages turning from the right, pictures and tables, and then for normal text too
- [x] Embedded fonts in EPUB (TrueType, OpenType and WOFF)
- [x] Footnote pop-ups in EPUB
- [ ] Comic guided view: panel by panel zoom (there is an experimental version in Settings, not good enough on real manga yet)
- [x] Manga tools: trim white borders, auto contrast and a touch-up, and detection of direction and webtoon style
- [x] A dyslexia-friendly font (OpenDyslexic)
- [ ] More accessibility: the reader's pages and text are described to a screen reader now; the rest of the pass is below under Known issues
- [ ] Automatic backup to a folder you pick
- [x] A shareable "year in reading" recap card, with a note on Home when it is ready
- [x] Seasonal events: Halloween, St. Patrick's Day, and Christmas running into New Year
- [ ] More seasonal events (Valentine's, Easter)
- [x] Home screen widgets: continue reading and streak
- [ ] Automatic builds and checks on GitHub for every push and release
- [x] Install and update with Obtainium (straight from the GitHub releases)
- [ ] F-Droid (waiting for review)
- [x] A "report a problem" button in About, where you read the report and choose what to share
- [x] A first translation: Romanian
- [ ] More languages (see Translating)
- [x] Bookmarks in the EPUB reader
- [x] Select text in a book: copy, look up, share
- [x] EPUB tables, SVG images, pictures in text and more of the book's CSS
- [x] Chapter thumbnails in the volume sheet
- [x] Volume covers from MangaDex when Kavita's is only a page
- [x] Downloads and reader settings per account (stats already were)
- [x] More ways to set up the EPUB reader: your own fonts and page colours, margins, and a look for one series
- [x] An info bar in every reader
- [x] Retry for reading progress that could not be sent because the connection dropped as a chapter closed
- [ ] More testing on real foldables and tablets, and on more Kavita versions
- [x] More than one Kavita server, shown together as one library
- [ ] Other kinds of server in the same library (Komga is the next one I want to try)
- [x] Tracking on AniList, off until you connect and only in the GitHub and Obtainium builds. The F-Droid build does not
  have it, the same way it has no update check and no MangaDex lookup, so that F-Droid does not label Klover with its
  Tracking anti-feature
- [ ] Tracking on MyAnimeList

If something here matters to you, say so in an issue. That is how I decide what comes first.

## Known issues

- **Screen reader support is a first pass.** The page descriptions and the page actions were checked in the accessibility
  tree on an emulator, not with TalkBack on a phone, and not with a person who uses one. A screen reader reads a whole EPUB
  screen as one block, without the sentence by sentence moving that Read aloud has. Pages with panels (guided view), the
  webtoon reader's gestures, the stats charts and the garden have not been looked at, and neither have the other screens at
  the largest text sizes, beyond the navigation bar. Reports from people who use a screen reader are the way to find what
  is wrong.

- **The place inside an EPUB section is not checked against a real Kavita.** Klover sends it the way Kavita's web reader
  writes it, as read from its source: the path of the element at the top of the screen, in lower case, counted from the
  book's own body (`//body/div[2]/p[5]`, or `id("note1")/p[2]` when an element on the way has an id). It was tested against
  a stand-in server only. Kavita's page may carry other elements round the book's text, so Klover matches the end of the
  path and falls back to the place it kept on the device. Whether the web reader opens at the place Klover sent, and Klover
  at the place the web reader sent, still has to be tried on a real server.
- **Search and highlights belong to the text as Klover reads it.** Search reads each section when you ask, so a long book
  takes a moment the first time in each reading session, and the list stops at 2000 matches. If the words of a highlight
  are really gone from the book, it is still listed under Notes but is not drawn on the page.
- **Guided view is experimental and only works well on clean pages.** It finds panels from the frame lines and the empty
  gutters between them. On 16 hand-marked pages from two real manga it found 60% of the panels (74% on one series with
  clear frames, 47% on the other, where art overlaps the panel edges), and about one box in four was wrong, so it can zoom
  on a character or on a blank spot. A page that is one picture, like a chapter's title page, is left whole. It can also
  cut a panel in the wrong place or join two when art fades into the paper, panels overlap, or a balloon without an
  outline reaches across a panel edge. It was first tuned on made-up pages (98 of 100 read right), which did not carry over
  to real scans, and the real numbers above come from a small set that was also used to tune it, so on other pages expect
  a little less. It is for pictures of pages (not PDFs or webtoons) and for one page on screen, and it is one setting for
  all series. Better results would need a trained model, which is not planned for now.
- **Made-up covers for manga pages go by what a page looks like**: black and white, with panel borders. A real black and
  white cover with a frame drawn round the art can be taken for a page, and a page without panel borders is kept. The
  switch in Settings, Appearance turns it off.
- **MangaDex covers are matched by title and by whole volume numbers.** A series MangaDex lists under another title,
  or a volume numbered 1.5 or by name, keeps Kavita's cover. MangaDex has covers for volumes only, so a chapter keeps
  its own first page.
- **The bug report names how the app was installed from what Android recorded.** Some updaters or phones may show up as
  a downloaded file or as unknown. The report can also still hold something private that Klover cannot know about, so
  read it before you post it.
- **EPUB layout is not a browser.** It follows a good part of the book's CSS but not all of it. A drop cap is sunk only
  when the book floats the first letter to the left, and not when the book's own styles are switched off or the text runs
  right to left. A table row taller than one screen is not cut when it holds a picture. When rows tied together by a cell
  that reaches down are more than a screen tall, the cell stays in its first row. WOFF 2 fonts are not read. Floated
  pictures wrap text only when narrower than about three quarters of the column.
- **Vertical text is unfinished.** Floated pictures are left out and tables are not set vertically. Ruby (the small
  reading beside a word) is drawn only in vertical text, a number of two digits stands upright in one cell but a single
  digit lies on its side, and a picture in a line is as wide as it is, so it can reach into the next column. English
  among Chinese, Japanese or Korean text lies on its side whatever the English setting says. Its speed and battery use
  have not been measured.
- **Trim and auto contrast work page by page**, so pages with different margins are cropped differently, and neither
  applies to webtoon strips. Detection of direction and webtoon style is a guess from tags, language and page
  shapes; set it by hand in the reader when it is wrong.
- **PDF zoom** shows the soft page for a moment before the sharp one swaps in. The first sharp part is asked for sooner than
  the ones after it.
- **Most testing was on emulators.** Book flip, spine, tabletop and posture changes were built and checked on the Pixel Fold
  emulator. Speed was measured on a Pixel 8a. They have not seen much real foldable hardware yet.
- **New chapter notices are a guess from the server's page count and date**, so a rescan that adds pages, or a chapter
  that was added a while ago and only now scanned, can also trigger one. The look is every six hours or so, when
  Android runs it and there is a network, so a notice can be a few hours late. Away from a home server it finds
  nothing and tries again at the next time. It names the newest chapter you have not started, which is the new one most of
  the time but not always, and says only that one came in when the series cannot be read at that moment.
- **Time left is rough** until it has learned your pace, which is why it shows a range.
- **Resume position can differ by one page from Kavita's web reader** when you switch between them mid-chapter.
- **A merged library is simple for now.** It is sorted by name, with search, and has no filters, sort choices or quick actions
  on the cards. Home and the Continue button still follow the profile that is signed in. A series is matched with its twin
  on the other server by its title, and a chapter by its volume and chapter number, so two copies that are numbered
  differently are not synced, and two series with one title on a server are left alone. Opening a series that is only on
  the other server signs in to that profile, which restarts the app screen. This was tested on emulators with two test
  servers, not on two real ones.
- **Downloads are per account on the device.** Two accounts that use the same server each keep their own copy of a chapter,
  because they may not be allowed to read the same libraries. Chapters from different servers never share a folder.
- **Your own EPUB font shows only the weights in its file.** A plain font ignores Light and Medium and the system draws the
  bold.
- **Read aloud tells the language from the text for fifteen languages.** Danish and Swedish are the closest pair and give
  no answer when they tie. Another language is used only when Kavita has it for the series. The voices were checked on an
  emulator, without sound.
- **The launch screen takes the theme of the profile signed in last**, so with profiles that use different themes it can be
  the wrong shade for a moment after you switch.
- **Material 3 is a beta dependency**, so small changes may be needed when the stable release lands.

## AI assistance

I want to be upfront about how this was made. Klover was built with the help of an AI coding assistant, [Claude Code](https://claude.com/claude-code),
working in my project at my direction. It was **assisted, not fully generated**:

- **The ideas and the taste are mine.** What the app does, what is in and out of scope, how it should look and move, and
  what counts as done all come from me. A lot of the details exist because I used the app, found something that annoyed
  me, and asked for it to be fixed.
- **The assistant writes and checks code with me.** It reads the project, proposes and writes changes, runs the unit tests,
  lint and builds, and tries the app on an emulator and on real phones. I review what comes out and send it back when it
  is wrong.
- **The demo content is generated too.** The covers, comic pages and book text in the GIFs above are original, drawn and
  written by code, so nothing in them belongs to anyone else.
- **It can still be wrong.** AI-assisted code has bugs like any other, and the [known issues](#known-issues) are real.
  If you find one, please tell me.

If you are curious about the tool, or just want to know what you are installing, that is the whole story.

## Contributing

Klover is a solo project, so replies can be slow. During the week there will be few or no commits because of my
schedule. The weekend is when most of the work happens, with more activity and more problem solving.

For a bug, open Settings, About and tap "Make a report", then paste the report into the issue and say what you were doing.
[Open an issue](https://github.com/AnRomanianGuy/Klover-Kavita-Android/issues) for bugs and ideas. Pull requests are
welcome, and for anything bigger than a small fix please open an issue first.

Every pull request is built and checked on GitHub: the unit tests, lint, the debug build and the store build. Run the same
three commands before you open one, with Java 21:

```
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Translations are welcome: the steps are in [Translating](#translating) below.

A bug report without the diagnostic report gets the label "needs info" and a note asking for it. Reports that stay
unanswered for a month are closed after two more weeks, and can be opened again.

## Translating

Klover is in English and Romanian, and you can add your language without writing any code. You can do a language a piece at a time:
whatever is not translated yet is shown in English, so a half finished translation is still useful. Romanian is
complete, and other languages are welcome.

<!-- translations:start -->
| Language | Translated |
|---|---|
| English | 100% (the original) |
| Romanian | 100% (873 of 873 texts) |

The rest of a language is shown in English. This table is written by `python tools/translation_status.py --readme`.
<!-- translations:end -->

1. Fork the repository and clone it. You need Python 3 and a text editor, and Java 21 only if you want to run the checks.
2. Start your language, with its two letter code (`ro`, `de`, `fr`...):
   ```
   python tools/translation_status.py --init ro
   ```
   This copies the English text to `app/src/main/res/values-ro/`.
3. Open the files there and replace the English between the tags with your translation. Leave the `name="..."` parts and
   placeholders like `%1$s` and `%d` as they are. Plurals need one line for each form your language has.
4. See what is left, and bring the language up to date when English gets new texts:
   ```
   python tools/translation_status.py ro          what is missing or still English
   python tools/translation_status.py --sync ro   add the new English texts to translate
   ```
5. Check it. The test fails with the name of the text if a placeholder was lost or a plural form is missing:
   ```
   ./gradlew testDebugUnitTest --tests '*TranslationsTest*'
   ```
6. See it in the app: build with `./gradlew installDebug`, then choose your language for Klover under Android Settings,
   System, Languages, App languages.
7. Open a pull request with the `values-xx` folder, and say who to credit.

The full guide, [docs/TRANSLATING.md](docs/TRANSLATING.md), has the details: what to escape (apostrophes, `&`), how plurals
work, notes for Romanian, how to find text that cannot be translated, and the store listing for F-Droid.

## License

[Apache License 2.0](LICENSE).

<sub>Made by <a href="https://github.com/AnRomanianGuy">AnRomanianGuy</a>, with AI assistance. Klover is not affiliated with, endorsed by or supported by the Kavita project or MangaDex. The name Kavita is used only to say what the app works with. Special thanks to usedcvnt for the ultraviolet album that powered the night coding.</sub>

<!--
GIFs in docs/media/ were recorded on a Pixel 9 Pro Fold with demo content whose art and text are all generated for this
purpose, so they can be published freely:
  hero.gif          library -> open a series -> comic page turns
  peek.gif          long-press a cover: lift, blur, options, close
  downloads.gif     download a whole book, progress on the Downloads tab
  reader-epub.gif   EPUB reader: page turns, a figure, the streak pill
  time-left.gif     EPUB reader controls with the time-left pill and streak
  fold-dual.gif     unfolded: two comic pages, turning
  fold-book.gif     half open: pages flipping over the spine
  garden.gif        the clover garden, luck card and badges
  themes.gif        accent colours and light / dark switching live
-->
