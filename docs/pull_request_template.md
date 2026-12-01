**What this changes and why**

<!-- One or two sentences. If it fixes an issue, write "Fixes #123". For anything bigger than a small fix, please open an issue first. -->

**How you tried it**

<!-- The device or emulator and the Android version, and what you did. For a change you can see, a screenshot or a short recording helps. -->

**Checks**

Run these with Java 21; the same ones run on GitHub for every pull request.

- [ ] `./gradlew testDebugUnitTest`
- [ ] `./gradlew lintDebug`
- [ ] `./gradlew assembleDebug`

**Before it is merged**

- [ ] New text is in `app/src/main/res/values/` (English), not written into the code, and the placeholders are numbered (`%1$s`, `%2$d`)
- [ ] A change in how something works or looks is in the README (What's new, or Known issues if it is not finished)
- [ ] I read the whole diff, and I understand what it does
- [ ] Nothing private is in it: no addresses, passwords, keys, or pages from a library
- [ ] I wrote it, or it comes from something whose licence allows it here (say what in the description)

**Translations only**

<!-- Delete this part if the pull request is not a translation. -->

- Language and who to credit:
- [ ] `python tools/translation_status.py <code>` shows nothing missing or wrongly shaped, and `./gradlew testDebugUnitTest --tests '*TranslationsTest*'` passes (a language that is only partly done is welcome; say so)

**AI assistance**

<!-- Klover itself is made with AI help and says so in the README. If you used an AI tool for this change, say so in a line. It is not held against it. -->
