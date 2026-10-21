> **Disclaimer: updates are paused for a while.** Klover is going through the F-Droid review, and publishing a new
> version now would restart that review and delay the release on F-Droid. New releases will resume once Klover is
> accepted. Bug reports are still welcome, they will be fixed in the next release.

<div align="center">

# Klover

### A native Android client for [Kavita](https://www.kavitareader.com/): read your manga, comics, EPUB books and PDFs, with real foldable support.

[![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](#built-with)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)](#built-with)
[![Works with Kavita](https://img.shields.io/badge/works%20with-Kavita-1f6feb)](https://www.kavitareader.com/)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](#license)
[![Status](https://img.shields.io/badge/status-solo%20project%2C%20in%20active%20development-orange)](#roadmap)

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FAnRomanianGuy%2FKlover-Kavita-Android"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="64"></a>

<img src="docs/media/hero.gif" alt="Klover, a Kavita client for Android, showing the library, a comic in the reader and the foldable book mode" width="720">

</div>

Klover is an unofficial Android app for people who run a [Kavita](https://www.kavitareader.com/) server and want a
reader that feels at home on their phone. It opens manga, comics, webtoons, EPUB books and PDFs, keeps your progress in
sync with the server, works offline, and uses **two pages on a foldable** like a real book.

I built it for myself first. I read on a Pixel Fold and I wanted the unfolded screen to show two pages, the half-open
posture to turn pages like paper, and the whole app to look like it belongs to Android 15+ (Material 3 Expressive, not a
web page in a wrapper). If you self-host your library and read on Android, it might be what you were looking for too.

> **Not affiliated with Kavita.** Klover is an independent client that talks to your own Kavita server. You need a
> Kavita server to use it.

> **Built with AI assistance.** I made Klover with the help of an AI coding assistant ([Claude Code](https://claude.com/claude-code)).
> It is not generated end to end: I decide what the app does and how it should feel, I test it on real devices, and I
> steer every change. More in [AI assistance](#ai-assistance).

---

## Contents

- [What's new in 1.1.1](#whats-new-in-111)
- [What's new in 1.1](#whats-new-in-11)
- [Source code](#source-code)
- [See it](#see-it)
- [Features](#features)
  - [Library and discovery](#library-and-discovery)
  - [Readers: manga, comics, webtoons, EPUB and PDF](#readers-manga-comics-webtoons-epub-and-pdf)
  - [Foldable phones and tablets](#foldable-phones-and-tablets)
  - [Offline reading and downloads](#offline-reading-and-downloads)
  - [Reading stats, time left and the clover garden](#reading-stats-time-left-and-the-clover-garden)
  - [Profiles and accounts](#profiles-and-accounts)
  - [Make it yours](#make-it-yours)
  - [Privacy](#privacy)
- [Supported formats](#supported-formats)
- [Requirements](#requirements)
- [Install](#install)
- [Built with](#built-with)
- [Roadmap](#roadmap)
- [Known issues](#known-issues)
- [AI assistance](#ai-assistance)
- [Feedback and contributing](#feedback-and-contributing)
- [License](#license)

---

## What's new in 1.1.1

- **Read aloud keeps going with the screen off.** It moves on from section to section by itself and shows as a media
  control (notification, lock screen, quick settings) with the book's cover, previous and next sentence, and headset
  buttons. Closing the reader ends it.
- **Ready for Obtainium and F-Droid.** See [Other ways to get it](#other-ways-to-get-it). The F-Droid build has no
  update announcement and no MangaDex lookup.

---

## What's new in 1.1

- **Update announcement.** When a newer Klover is on the Releases page, a card on Home says so and shows the release
  notes, with a button to download it and one to skip that version. About has a "Check now" button. It is a setting you
  can turn off, nothing about you is sent, and nothing is installed by itself.
- **Backup.** Export your streak, clovers, badges, stats, time-left learning, bookmarks, settings and profile look to one
  file, and import it on a new phone or after a reinstall.
- **A much more capable EPUB reader.** It now follows a good part of the book's CSS (alignment, indents, margins, colours,
  sizes), draws tables and SVG pictures, and keeps covers that are wrapped in an SVG.
- **Sharper PDF zoom.** The part of the page you are looking at is rendered again at screen resolution.
- **Seasonal events.** Halloween brings webs, a friendly spider, bats and pumpkins to the app, the left page of the
  foldable book mode included, and an animated border for your profile picture. Your colours never change, the reader
  is left alone, and one switch turns events off.
- **Fix:** a crash on foldables when scrolling a series that has loose chapters outside any volume.

---

## Source code

It is all in this repository, under the [Apache License 2.0](LICENSE): the app in `app/`, the unit tests in
`app/src/test`, and in `tools/` a small fake Kavita server and the scripts that made the demo library for the GIFs.

To build it you need a recent Android Studio (it brings the JDK) and the Android SDK for API 37:

```
./gradlew assembleDebug          # debug build
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleRelease        # shrunk release build with the baseline profile
```

`-PkloverSuffix=.debug` installs a build next to the real app, with its own storage. A release build is signed with
the key described in `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword); that file is not in the
repo, and without it the release build falls back to the debug key.

The code is kept plain on purpose, with few comments. Parts of it were written with an AI assistant, see
[AI assistance](#ai-assistance).

---

## See it

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/media/peek.gif" alt="Holding a cover lifts it into a quick view with actions" width="260"><br><sub>Hold a cover for the quick view</sub></td>
    <td align="center" width="33%"><img src="docs/media/downloads.gif" alt="Downloading a whole book and watching progress on the Downloads tab" width="260"><br><sub>Downloads with live progress</sub></td>
    <td align="center" width="33%"><img src="docs/media/reader-epub.gif" alt="Reading an EPUB book with the native text reader" width="260"><br><sub>Native EPUB reader</sub></td>
  </tr>
  <tr>
    <td align="center" colspan="3"><img src="docs/media/fold-book.gif" alt="A foldable held half open turning pages like a printed book" width="420">&nbsp;&nbsp;<img src="docs/media/fold-dual.gif" alt="An unfolded foldable showing two comic pages at once" width="420"><br><sub>Half open, pages turn over the spine like paper &nbsp;&middot;&nbsp; Unfolded, two pages at once</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/media/time-left.gif" alt="The time left estimate and reading streak in the EPUB reader" width="260"><br><sub>Time left and streak</sub></td>
    <td align="center" width="33%"><img src="docs/media/garden.gif" alt="The clover garden that grows as you finish chapters" width="260"><br><sub>The clover garden</sub></td>
    <td align="center" width="33%"><img src="docs/media/themes.gif" alt="Changing accent colour, light and dark theme in settings" width="260"><br><sub>Themes and accent colours</sub></td>
  </tr>
</table>

---

## Features

### Library and discovery

- **Home** with continue reading, recently updated and recently added rails, plus a one-tap *Continue* button and a
  launcher shortcut that jumps straight back into the last chapter you opened.
- **Library** with search, sorting, filters (genre, tags, people, rating, status and more), unread-only and a type
  switch for Manga, Comics and Books. The grid loads as you scroll.
- **Want to read** shelf, synced with Kavita.
- **Series page** with summary, genres, writers, progress, volumes and chapters, and a *Continue reading* button that
  knows where you stopped.
- **Quick view:** hold any cover and it lifts off the page with its actions underneath: open, mark read or unread,
  download, add to Want to read.
- **Swipe actions** on chapters: swipe one way to mark read, the other to download.
- **Made-up covers** for books and PDFs that have no real cover (or only a first page of text), so the grid never
  shows blank tiles.

### Readers: manga, comics, webtoons, EPUB and PDF

- **Comics and manga** (images and archives): swipe or tap zones to turn pages, pinch and double-tap to zoom, left to
  right or right to left (remembered per series, with a default per library type), single page or two pages.
- **Webtoon mode** for tall strips: one continuous scroll with pinch zoom and optional auto-scroll.
- **EPUB** is drawn by the app itself, not a WebView: paged columns, text size, line spacing, margins, justified text,
  hyphenation, paragraph spacing and first-line indent, serif, sans or mono, and page colours (App, Paper, Sepia, Dark,
  Black). Table of contents and in-book links work.
- **The book's own styling** is followed (there is a switch to turn it off): CSS selectors, margins and indents, text
  alignment, colours that stay readable on your page colour, letter spacing, capitals and small capitals, list
  markers, poems that keep their line breaks, and page breaks. Tables are laid out as tables, with their rows, header
  and column spans. SVG pictures work: inline SVG, SVG files and covers wrapped in an SVG. Pictures keep the size
  the book asks for.
- **Read aloud** for EPUB with the system voice: the current sentence is highlighted, the page follows the voice, and
  you can set speed and a sleep timer. It keeps going with the screen off or another app in front, moves on from section
  to section by itself, and shows as a media control (notification, lock screen, quick settings) with the book's cover,
  previous and next sentence, and headset buttons. Closing the reader ends it.
- **PDF** through Android's own renderer. Zooming in renders the part you are looking at again at screen resolution,
  so text stays sharp.
- **Page turn styles:** slide, fade, instant, or a **book flip**.
- **Bookmarks with notes** and a **history** of finished chapters.
- Reading progress goes back to Kavita as you read. Marks you make while the server is away are kept on the device and
  sent when it answers again.

### Foldable phones and tablets

This is the part I care about most, and it was designed on a foldable rather than patched in afterwards.

- **Unfolded:** two pages side by side (two text columns for EPUB), kept clear of the hinge. A cover can stand alone
  like in a printed book.
- **Half open like a book (vertical hinge):** pages lift off the spine and turn over it, a soft spine shadow sits on
  the fold, the app's menu moves to the left page and the content to the right, and sheets open on the right page so
  nothing sits across the fold.
- **Half open like a laptop (horizontal hinge):** *tabletop* mode puts the page above the fold and the controls below
  it.
- **Folded shut:** back to a single page, and your place is kept.
- The long-press quick view also centres itself on the right page in book posture.

### Offline reading and downloads

- Download a chapter, a volume, unread chapters or a whole series, or just the chapters of a volume you want (a volume
  that is one file can be downloaded by chapter ranges).
- **Smart downloads:** while you read, the next few chapters of the series fetch themselves, on Wi-Fi only, and tidy
  up after you read them.
- Wi-Fi-only switch, one to three downloads at once, pause and resume, a notification while the app is in the
  background, and optional *delete after reading*.
- Downloaded comics, PDFs and EPUBs open in the normal readers with no connection. Your offline position is sent to
  Kavita once the server is back.
- Downloads use the same endpoints the readers use, so Kavita's separate download permission is not needed.

### Reading stats, time left and the clover garden

- A **time left** estimate in the reader. It learns how fast *you* read each kind of content (manga, comics, webtoons,
  PDF, text, novels), per series and per sitting, and it checks its own guesses against how long chapters really took.
  Until it has earned your trust it shows a range ("3 to 8 min") instead of pretending to be exact. For EPUBs it also
  learns from downloaded books.
- A **reading streak** (a day counts after a minute of reading) with a warning when today is still open.
- A **weekly goal**, a **stats screen**, and an **accuracy card** that shows how good the estimates have been.
- The **clover garden:** every finished chapter grows a clover. Three leaves are common, four are lucky, five are
  rare and glow gold, and there is a pity counter so luck always arrives eventually. Skimming a chapter does not count.
  There are twelve badges to earn.
- Everything here can be switched off, and **incognito** reading records nothing at all.

### Profiles and accounts

- Sign in with username and password, or with a Kavita API key. Tokens refresh by themselves.
- Keep several accounts on the device (up to twelve) and switch from the profile picker without typing passwords
  again. Each profile has its own name, ring colour, shape and photo.
- Stats, pace, history, bookmarks, streak and app settings are kept per account.
- **Backup:** Settings -> Account -> Backup exports your streak, clovers, badges, reading stats, time-left learning,
  bookmarks and settings to one file, and imports it again (on a new phone, or after a reinstall). It is restored into
  the account you are signed in as. The file never holds your sign-in, and downloads are not included.

### Make it yours

| Area | Options |
| --- | --- |
| Theme | System, light or dark; true black for OLED |
| Colour | Wallpaper colours (dynamic), a custom hue slider, or seven presets |
| Contrast | Standard, medium, high |
| Shape and type | Sharp, standard or round corners; default, serif or mono app typeface |
| Motion | Bouncy, calm or reduced (reduced stops all decorative motion) |
| Reader | Background, tap zone size and swap, page turn, double-tap zoom level, pages on screen, direction by library |
| Books | Typeface, size, spacing, margins, justify, hyphenation, indent, page colour |
| Other | Start tab, haptics, cover size, hold-to-peek on or off |
| Seasonal events | Halloween (a week before the day and a week after): webs, a spider, bats and pumpkins on the screen, and a Halloween border for your profile picture that turns slowly. St. Patrick's Day (a week before and a week after): bunting, clovers and coins, a pot of gold, a leprechaun's hat and a rainbow, with a green and gold border. Christmas (from two weeks before, until the day) brings a string of lights, snowflakes, trees and presents, and from the day after Christmas the New Year joins in with fireworks, stars, confetti and a clock about to strike twelve, until a week after New Year's Day, with a red and green border (gold once the New Year is in). It never changes your colours, the reader is left alone, and one switch turns events off |

Klover is English only for now.

### Privacy

- Tokens and API keys are stored encrypted with a key in the Android Keystore.
- No analytics, no ads, no crash-reporting service. The app talks to your Kavita server and nothing else, with two
  optional exceptions, each a setting you can turn off:
  - chapter names for volumes that are a single file can be looked up in MangaDex's public catalogue (only the series
    title and volume number are sent, never your server or login). In incognito it only uses what was found earlier.
  - a check for a newer Klover: the app reads this repository's public releases page each time you open it and shows a
    card on Home when a newer version is out. Nothing about you is sent, and nothing is installed by itself: the card
    opens the release page and you decide.
- **Incognito reading:** no progress sent to the server or kept on the device, nothing counted in stats, and the
  time-left estimate learns nothing from it, including from books you download while it is on.
- **Data saver:** covers are not loaded from the server and made-up covers stand in; hold a cover to load one anyway.

---

## Supported formats

| What Kavita serves | In Klover |
| --- | --- |
| Manga and comic images, and archives such as CBZ and CBR | Paged reader or webtoon reader (Kavita extracts the pages, so anything it can open should work) |
| EPUB | Native text reader with read aloud |
| PDF | PDF reader |

Not supported yet: see [known issues](#known-issues).

---

## Requirements

- Android 15 or newer (API 35).
  Is that too new for your phone? Tell me in an [issue](https://github.com/AnRomanianGuy/Klover-Kavita-Android/issues)
  and if enough people need it, I will make a legacy version that runs on older Android versions.
- A Kavita server you can reach from the phone. Klover is developed against Kavita's current API; if your version
  behaves oddly, please [open an issue](https://github.com/AnRomanianGuy/Klover-Kavita-Android/issues) with the version number.
- On Android 17, connecting to a server on your home network needs the *nearby devices* permission. Klover asks for it
  when you type a local address.

---

## Install

<div align="center">

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FAnRomanianGuy%2FKlover-Kavita-Android"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="64"></a>

</div>

Klover is published as an **APK on this repository's [Releases page](https://github.com/AnRomanianGuy/Klover-Kavita-Android/releases)**, the current one is **v1.1.1**. There is no store listing.

1. Download `Klover-1.1.1.apk` on your phone from the Releases page.
2. Open it. Android will ask you to allow installs from that app (your browser or file manager); allow it for this one install.
3. Open Klover, enter your Kavita server address, and sign in with your username and password or an API key.

Klover tells you when a new version is out (a card on Home, and it can be turned off). Updating is still by hand: download
the new APK and install it over the old one, your sign-in and data stay. Releases are
signed with the project's own key. The very first v1.0 upload was signed with a development key and was replaced; if you
installed that one, uninstall it once before installing the current one.

### Other ways to get it

- **Obtainium.** Klover works with [Obtainium](https://obtainium.imranr.dev/), which watches this repository's Releases
  and installs new versions for you. In Obtainium choose *Add app* and paste
  `https://github.com/AnRomanianGuy/Klover-Kavita-Android`, or tap the badge above on the phone (it opens Obtainium with
  Klover ready to add).
  It is the same APK, signed with the same key as the one you would download by hand. Obtainium then does the telling, so
  you can switch off Klover's own update card in Settings -> Account.
- **F-Droid.** Being prepared: the build is ready for it (see below) and the recipe is drafted in `fdroid/`, but it is not
  in the F-Droid repository yet. F-Droid signs its apps with its own key, so an F-Droid install and a GitHub or Obtainium
  install cannot update each other; uninstall once to switch from one to the other (your data is in the backup file, see
  [Backup](#profiles-and-accounts)).
- **Building for a store.** `./gradlew assembleRelease -PkloverFdroid=true` makes an unsigned release APK for the store to
  sign, without the update announcement (a store does the updating), without the MangaDex chapter-name lookup (so it
  talks to your server and nothing else) and without the dependency block Google's plugin adds. The store listing text is in `fastlane/metadata/android/`.

---

## Built with

- Kotlin 2.4, Jetpack Compose, **Material 3 Expressive** (`material3 1.5.0-beta01`, where the Expressive APIs are
  public)
- Navigation 3 and the Material 3 adaptive library for list-detail and fold-aware layouts
- Koin, Retrofit 3, OkHttp 5, kotlinx.serialization, Coil 3, DataStore, jsoup
- Android Keystore for secrets, baseline profile for start-up, `PdfRenderer` for PDFs, `TextToSpeech` for read aloud

Roughly 430 unit tests cover the reading-time maths, download logic, offline queues, parsers and the fold layouts;
instrumented tests cover gestures and encryption.

---

## Roadmap

Done so far: the three readers, offline downloads with smart downloads, foldable book mode and tabletop mode, profiles,
reading stats and time-left estimates, themes, and a calmer start-up.

Next, roughly in this order. These are ideas, not promises, and there are no dates:

- [x] **First release: a downloadable APK on GitHub Releases** (v1.0, early)
- [x] Publish the source code
- [x] Sharper PDF zoom (the visible part is rendered again at screen resolution)
- [x] Update announcement: a note in the app when a newer version is on GitHub (can be switched off)
- [x] Read aloud in the background, with lock-screen and notification controls and headset buttons
- [ ] Quiet notifications when a series on Want to read gets a new chapter
- [ ] Reading lists and collections
- [ ] Search inside a book, and your own highlights and notes in EPUB
- [x] Embedded fonts in EPUB (TrueType and OpenType, in the next release)
- [ ] Footnote pop-ups in EPUB
- [ ] Comic guided view: panel by panel zoom
- [ ] Manga tools: trim white borders, contrast tweaks
- [ ] A dyslexia-friendly font and an accessibility pass (TalkBack labels, larger touch targets)
- [ ] Automatic backup to a folder you pick
- [x] A shareable "year in reading" recap card, with a note on Home when it is ready (in the next release)
- [x] Christmas, then Christmas with the New Year, as one winter season (in the next release)
- [x] St. Patrick's Day (in the next release)
- [ ] More seasonal events (Valentine's, Easter)
- [ ] Home screen widgets: continue reading and streak
- [ ] Automatic builds and checks on GitHub for every push and release
- [x] Install and update with Obtainium (straight from the GitHub releases)
- [ ] F-Droid (the build and the listing are ready, the recipe in `fdroid/` still has to be sent to F-Droid) and IzzyOnDroid
- [ ] A "copy diagnostics" button for bug reports, where you choose what to share
- [ ] More languages (the UI is English only today)
- [ ] Bookmarks in the EPUB reader (comics have them already)
- [x] EPUB tables, SVG images and more of the book's CSS
- [ ] Chapter thumbnails in the volume sheet
- [ ] Downloads and reader settings per account (stats already are)
- [ ] Retry for reading progress that could not be sent because the connection dropped as a chapter closed
- [ ] More testing on real foldables and tablets, and on more Kavita versions
- [ ] More than one server: sign in to several Kavita servers, and maybe other kinds of server later, and show their
  libraries together as one. Series ids, progress and downloads are per server today, so this is a big one

If something here matters to you, say so in an issue. That is how I decide what comes first.

---

## Known issues

I would rather you hear it from me:

- **EPUB limits.** The reader uses its own layout, not a browser. It follows a good part of the book's CSS, but not all of
  it. A picture the book floats to a side has the text flowing round it when it is narrower than about three fifths of
  the column (wider ones stand on their own), and only for the paragraphs right after it. A small picture in the middle
  of a sentence stays in its line when the book asks for it small or calls it an icon, a glyph or the like; a bigger
  one splits the paragraph. Fonts a book brings along are used when "Use the book's own styling" is on and they are
  TrueType or OpenType files (WOFF is not read). A drop cap is shown as a big first letter that stays on the first
  line, not sunk into the lines below it. A table cell that spans rows leaves its place empty in the rows under it, and
  the lines still run through it. Text a stylesheet adds with `::before` / `::after` is shown when it is plain text
  (counters and pictures are not). A letter-spaced word in a justified paragraph keeps its spacing: the lines are
  justified by the app, by widening the spaces, and a line with very few spaces is left as it is.
- **A PDF's sharper picture takes a moment.** When you zoom, the page first shows the soft picture and swaps in the
  sharp one a split second after you stop.
- **Most testing was on an emulator.** The foldable features (book flip, spine, tabletop, posture changes) were built and
  checked on the Pixel Fold emulator. Speed was measured on a Pixel 8a. They have not been through a lot of real foldable
  hardware yet.
- **Time left is an estimate.** It is good once it knows you and rough before that. It shows a range for that reason.
- **Resume position differs by one page from Kavita's web reader** when you switch between the two in the middle of a
  chapter (Kavita stores pages read, the web reader resumes at that index).
- **Downloads are per device, not per account**, and are keyed by chapter on one server, so using two different
  servers with overlapping chapter numbers on one phone can clash.
- **A progress save can be lost** if you close a chapter that is not downloaded at the exact moment the connection
  drops (downloaded chapters keep it and send it later).
- **The launch screen colour is fixed to your system theme.** If the in-app theme differs from the system's, the launch
  screen can be the wrong shade for a moment.
- **Material 3 is a beta dependency**, on purpose, so the app may need small changes when the stable release lands.

---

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

---

## Feedback and contributing

Klover is a solo project, so replies are quick when I am at my desk and slow when I am not. Bug reports with the Kavita
version, your phone and what you were doing help the most. Ideas are welcome too.

- [Open an issue](https://github.com/AnRomanianGuy/Klover-Kavita-Android/issues): bug reports and ideas are welcome right now.
- Pull requests are welcome. For anything bigger than a small fix, open an issue first so we agree on the direction.

---

## License

Klover's code is licensed under the [Apache License, Version 2.0](LICENSE). In short: you may use, change and share it,
including commercially, as long as you keep the license and copyright notices; it comes with no warranty.

---

<sub>Made by <a href="https://github.com/AnRomanianGuy">AnRomanianGuy</a>, with AI assistance. Klover is not affiliated with, endorsed by or supported by the Kavita project or MangaDex. Kavita is a project of its
own contributors; the name is used here only to say what the app works with. Special thanks to usedcvnt for the ultraviolet album that powered all of the night coding.</sub>

<!--
GIFs in docs/media/ (recorded on a Pixel 9 Pro Fold with demo content whose art and text are all generated for this purpose,
so they can be published freely):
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
