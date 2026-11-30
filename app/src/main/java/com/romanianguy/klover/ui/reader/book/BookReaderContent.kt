package com.romanianguy.klover.ui.reader.book

import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import com.romanianguy.klover.data.history.anchoredIn
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.data.prefs.PageTurn
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.stats.LeftSmoother
import com.romanianguy.klover.data.stats.bookCharsLeft
import com.romanianguy.klover.ui.common.BookSpine
import com.romanianguy.klover.ui.common.Loadable
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.PageSheet
import com.romanianguy.klover.ui.common.loadable
import com.romanianguy.klover.ui.common.reducedMotion
import com.romanianguy.klover.ui.common.rememberBookInset
import com.romanianguy.klover.ui.common.rememberNotificationAsker
import com.romanianguy.klover.ui.common.rememberTouchHaptics
import com.romanianguy.klover.ui.reader.BookmarkButton
import com.romanianguy.klover.ui.reader.BottomControls
import com.romanianguy.klover.ui.reader.EndOfChapter
import com.romanianguy.klover.ui.reader.ImmersiveMode
import com.romanianguy.klover.ui.reader.LeftScope
import com.romanianguy.klover.ui.reader.PageNumberBadge
import com.romanianguy.klover.ui.reader.ReadAloudLeft
import com.romanianguy.klover.ui.reader.ReaderData
import com.romanianguy.klover.ui.reader.ReaderFooter
import com.romanianguy.klover.ui.reader.ReaderForecast
import com.romanianguy.klover.ui.reader.ReaderInsightsLine
import com.romanianguy.klover.ui.reader.ReaderTitle
import com.romanianguy.klover.ui.reader.ReaderToolsButton
import com.romanianguy.klover.ui.reader.ReaderToolsSheet
import com.romanianguy.klover.ui.reader.ReaderViewModel
import com.romanianguy.klover.ui.reader.TabletopPanel
import com.romanianguy.klover.ui.reader.rememberReaderLayout
import com.romanianguy.klover.ui.reader.rememberTabletopMetrics
import com.romanianguy.klover.ui.reader.volumeKeyPaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun BookReaderContent(
    ready: ReaderData,
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    onOpenChapter: (Int) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val layout = rememberReaderLayout(prefs.pageMode, prefs.tabletopMode)
    val tabletop = rememberTabletopMetrics(layout.tabletop)
    val serverUrl = koinInject<SessionManager>().current?.serverUrl.orEmpty()
    val sections = ready.info.pages.coerceAtLeast(1)

    val position = rememberBookPosition(
        ready.chapterId, sections, ready.startPage, ready.startFraction, ready.startSpeech, ready.startScroll,
    )
    val feed = rememberSectionFeed(viewModel, position)
    val pendingSection by rememberUpdatedState(position.section)
    DisposableEffect(viewModel) { onDispose { viewModel.saveProgress(pendingSection) } }
    LaunchedEffect(position.section) {
        delay(600)
        viewModel.saveProgress(position.section)
    }

    val controller = remember { BookPageController() }
    val readAloud = rememberReadAloud()
    // the voice runs on its own (screen off too), so reading is its state, not the page's
    val wantsPlay by readAloud::active
    val paused by readAloud::paused
    val sleepMinutes by readAloud::sleepMinutes // 0 off, -1 end of section
    val askNotifications = rememberNotificationAsker()
    LaunchedEffect(prefs.ttsSpeed) { readAloud.setSpeed(prefs.ttsSpeed) }
    LaunchedEffect(prefs.ttsLanguage) { readAloud.refreshVoice() }
    fun screenFraction(index: Int) = if (position.screens > 1) index / position.screens.toFloat() else 0f
    fun startReading(fromOffset: Int? = null) {
        askNotifications()
        when {
            !position.textReady -> readAloud.beginWithoutText()
            fromOffset != null -> readAloud.begin(position.section, position.text, fromOffset)
            else -> readAloud.begin(position.section, position.text, screenFraction(position.screen))
        }
    }
    fun stopReading() = readAloud.end()
    ReadAloudEffects(position, readAloud, controller)

    val style = rememberBookStyle(prefs, layout)
    val layoutDirection = LocalLayoutDirection.current
    val model by produceState<BookModel?>(null, feed.html) {
        value = null
        value = (feed.html as? Loadable.Ready)?.let { withContext(Dispatchers.Default) { parseBookSection(it.value) } }
    }

    // held like a book, a turn into another section is a page turn too
    val bookTurn = layout.dual && tabletop == null && (layout.hinge != null || prefs.pageTurn == PageTurn.Flip)
    SideEffect { controller.turn = prefs.pageTurn }
    val stage = rememberSectionStage(
        position, feed, model, viewModel, controller, bookTurn,
        LocalAppSettings.current.reducedMotion() || prefs.pageTurn == PageTurn.Instant,
    )
    val client = koinInject<OkHttpClient>()
    val images = remember(serverUrl, viewModel, client) {
        BookImages(serverUrl, client, context.cacheDir) { query -> viewModel.localBookResource(query) }
    }

    val ownLook = viewModel.seriesPrefs.collectAsStateWithLifecycle().value.book.isNotEmpty()
    var overlayVisible by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    if (showTools) ReaderToolsSheet(viewModel, null) { showTools = false }
    // which tab of the contents, search and notes sheet is open, -1 for none
    var sheetTab by rememberSaveable { mutableIntStateOf(-1) }
    val search = remember(ready.chapterId, sections) {
        BookSearch(sections) { n ->
            (loadable { withContext(Dispatchers.Default) { parseBookSection(viewModel.bookSection(n)).speech } } as? Loadable.Ready)?.value
        }
    }
    LaunchedEffect(search) {
        snapshotFlow { search.query }.collectLatest { typed ->
            delay(SEARCH_PAUSE_MS)
            search.search(typed)
        }
    }
    val highlightsHere by viewModel.highlightsHere.collectAsStateWithLifecycle()
    // a few seconds on a screen: its place in the page goes to the server, for the other devices
    LaunchedEffect(position.section, position.screen, model, position.textReady) {
        val parsed = model ?: return@LaunchedEffect
        if (!position.textReady || feed.htmlSection != position.section) return@LaunchedEffect
        delay(SCROLL_PUSH_MS)
        scrollIdAt(parsed, controller.screenStart)?.let { viewModel.saveScroll(position.section, it) }
    }
    var editing by remember { mutableStateOf<Editing?>(null) }
    // the highlights that stand in the section on show, each with where it stands now
    val marked by remember {
        derivedStateOf {
            val text = position.text
            if (!position.textReady || text.isEmpty()) {
                emptyList()
            } else {
                highlightsHere.filter { it.section == position.section }.mapNotNull { h -> h.anchoredIn(text)?.let { h to it } }
            }
        }
    }
    LaunchedEffect(marked) {
        controller.highlights = marked.map { (h, r) -> Marked(r.first, r.last + 1, highlightColor(h.color), h.note.isNotBlank()) }
    }
    // the matches of the search are marked on the page while one of them is being looked at
    LaunchedEffect(search.current, search.hits.size, position.section) {
        val on = search.current >= 0
        controller.found = if (on) search.hitsIn(position.section).map { it.from until it.until } else emptyList()
        controller.foundNow = search.hits.getOrNull(search.current)?.takeIf { on && it.section == position.section }
            ?.let { it.from until it.until }
    }

    var note by remember { mutableStateOf<FootNote?>(null) }
    val scope = rememberCoroutineScope()
    // the text of a note, from the section on show or from the one it lives in; null when it is not short enough to show here
    suspend fun noteText(anchor: String, section: Int): String? =
        if (section == position.section) {
            model?.notes?.get(anchor)
        } else {
            feed.text(section)?.let { html -> withContext(Dispatchers.Default) { noteIn(html, anchor) } }
        }

    var minimized by remember { mutableStateOf(false) }
    var playerTouches by remember { mutableIntStateOf(0) }
    LaunchedEffect(wantsPlay, overlayVisible, playerTouches, minimized) {
        when {
            !wantsPlay || overlayVisible -> minimized = false
            !minimized -> {
                delay(PLAYER_IDLE_MS)
                minimized = true
            }
        }
    }
    ImmersiveMode(
        visible = overlayVisible,
        immersive = prefs.immersive,
        keepScreenOn = prefs.keepScreenOn,
        brightness = prefs.readerBrightness,
        orientation = prefs.readerOrientation,
    )

    // to a place in the text of a section: a screen of this one, or the section that holds it
    fun goToText(section: Int, offset: Int) {
        overlayVisible = false
        if (section == position.section) {
            controller.goToSpeech(offset)
        } else {
            position.open(section, 0f)
            position.resumeSpeech = offset
        }
    }

    fun showHit(index: Int) {
        val hit = search.hits.getOrNull(index) ?: return
        search.current = index
        sheetTab = -1
        goToText(hit.section, hit.from)
    }

    fun markPicked(range: IntRange, color: Int, askNote: Boolean) {
        val from = range.first.coerceIn(0, position.text.length)
        val until = (range.last + 1).coerceIn(0, position.text.length)
        controller.picked = null
        if (until <= from || position.text.substring(from, until).isBlank()) return
        val made = viewModel.addHighlight(position.section, from, until, position.text.substring(from, until), color)
        if (made != null && askNote) editing = Editing(made.id, true)
    }

    fun turn(delta: Int) {
        if (stage.busy) return
        stage.crossing = false
        val target = position.screen + delta
        when {
            target in 0 until position.screens -> {
                controller.goTo(target)
                if (delta > 0) viewModel.notePages(1)
                if (wantsPlay && !paused && position.text.isNotEmpty()) {
                    readAloud.play(position.section, position.text, screenFraction(target))
                }
            }

            delta > 0 && position.section < sections - 1 -> stage.turnInto(1)
            delta < 0 && position.section > 0 -> stage.turnInto(-1)
        }
    }

    NarrationHostEffect(readAloud, position, ready, viewModel, prefs, sections)
    val readAloudBar: @Composable (Modifier) -> Unit = { barModifier ->
        ReadAloudBar(
            paused = paused,
            speed = prefs.ttsSpeed,
            sleepMinutes = sleepMinutes,
            onSeek = { fraction ->
                readAloud.seekTo(position.text, fraction)
            },
            onToggle = readAloud::togglePause,
            onPreviousSentence = readAloud::previousSentence,
            onNextSentence = readAloud::nextSentence,
            onSpeed = { viewModel.setPref(PrefKeys.TTS_SPEED, it) },
            onSleep = readAloud::setSleep,
            onClose = { stopReading() },
            progress = { readAloud.progress },
            modifier = barModifier,
        )
    }

    // rest of this section plus later ones; unseen sections use the server's word count, offline the seen ones
    val words by viewModel.bookWords.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadBookWords() }
    val seen = remember { mutableStateMapOf<Int, Int>() }
    LaunchedEffect(model) { model?.let { seen[position.section] = it.speech.length } }
    LaunchedEffect(sections) {
        viewModel.downloadedBookSizes(sections)?.forEachIndexed { index, size -> if (index !in seen) seen[index] = size }
    }
    LaunchedEffect(seen.size) { viewModel.noteBookSections(seen.values.toList(), sections) }
    val textKind = viewModel.paceKindFor(ready.format)
    val bookLeft = bookCharsLeft(controller.textLeft, position.section, sections, seen, words)
    val bookProgress = (position.section + (position.screen + 1f) / position.screens.coerceAtLeast(1)) / sections
    ReaderForecast(viewModel, textKind, bookLeft ?: controller.textLeft.toFloat(), bookProgress)

    val aloudEstimate = rememberAloudEstimate(readAloud, position.section, prefs.ttsSpeed)
    val insights: @Composable () -> Unit = {
        val aloud = if (wantsPlay && position.textReady && position.text.isNotEmpty()) {
            val inSection = (position.text.length - readAloud.position).coerceAtLeast(0)
            val toBookEnd = if (prefs.ttsAutoNext) bookCharsLeft(inSection, position.section, sections, seen, words) else null
            val seconds = aloudEstimate.secondsLeft(toBookEnd ?: inSection.toFloat(), prefs.ttsSpeed)
            ReadAloudLeft(seconds.toLong(), if (toBookEnd != null) LeftScope.Book else LeftScope.Section)
        } else {
            null
        }
        ReaderInsightsLine(
            viewModel,
            textKind,
            bookLeft ?: controller.textLeft.toFloat(),
            if (bookLeft != null) LeftScope.Book else LeftScope.Section,
            progress = bookProgress,
            readAloud = aloud,
        )
    }

    val listener = remember {
        object : BookPageListener {
            override fun onReady(index: Int, total: Int) {
                track(index, total)
                position.text = controller.speechText()
                position.textReady = true
            }
            override fun onPage(index: Int, total: Int) = track(index, total)
            // when and how much text was left, to learn the reading speed
            private var markSection = -1
            private var markIndex = -1
            private var markLeft = 0
            private var markAt = 0L

            private fun track(index: Int, total: Int) {
                controller.picked = null
                position.screen = index
                position.screens = total
                position.resumeAt = if (total > 1) index / (total - 1f) else 0f
                viewModel.savePlace(position.section, position.resumeAt, controller.screenStart)
                val now = SystemClock.elapsedRealtime()
                val left = controller.textLeft
                if (!wantsPlay && markSection == position.section && index == markIndex + 1 && markLeft > left && markAt > 0) {
                    viewModel.notePace(
                        viewModel.paceKindFor(ready.format),
                        (now - markAt) / 1000f,
                        (markLeft - left).toFloat(),
                    )
                }
                markSection = position.section
                markIndex = index
                markLeft = left
                markAt = now
            }

            override fun onSpeechScreen(index: Int) {
                if (prefs.ttsFollow && wantsPlay && !paused) controller.goTo(index)
            }

            override fun onWordLong(offset: Int) {
                if (position.text.isEmpty()) return
                // pressing a highlight opens it, to change or remove it, instead of picking its word again
                val held = marked.lastOrNull { (_, r) -> offset in r }
                if (held != null) {
                    editing = Editing(held.first.id, false)
                    return
                }
                controller.picked = wordAround(position.text, offset)
            }

            // a tap on a highlight opens it (the newest of any that overlap)
            override fun onTextTap(offset: Int): Boolean {
                if (controller.picked != null) return false
                val tapped = marked.lastOrNull { (_, r) -> offset in r } ?: return false
                editing = Editing(tapped.first.id, false)
                return true
            }

            override fun onSwipe(direction: Int) = turn(direction)

            override fun onEdgeDrag(direction: Int, progress: Float) = stage.edgeDrag(direction, progress)

            override fun onEdgeRelease(direction: Int, progress: Float, speed: Float, commit: Boolean) =
                stage.edgeRelease(direction, progress, speed, commit)

            override fun onSwipeOut(direction: Int, travel: Float, speed: Float) = stage.swipeOut(direction, travel, speed)

            override fun onTap(zone: Int) {
                // zone: -1 left edge, 1 right edge, 0 middle. Tap zones off makes every tap a middle tap
                val effective = if (!prefs.tapZones) 0 else if (prefs.invertTapZones) -zone else zone
                when {
                    controller.picked != null -> controller.picked = null
                    effective == 0 -> overlayVisible = !overlayVisible
                    else -> turn(effective)
                }
            }

            override fun onLink(link: BookLink) {
                scope.launch {
                    val target = link.section ?: position.section
                    val text = if (link.note && link.anchor != null) noteText(link.anchor, target) else null
                    when {
                        text != null -> note = FootNote(text, target)
                        link.section != null -> position.open(link.section, 0f)
                    }
                }
            }
            override fun onExternalLink(url: String) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    val atEnd = position.atEnd
    SideEffect { viewModel.controlsShown = overlayVisible }

    val urls = koinInject<ServerUrls>()
    Box(
        Modifier
            .fillMaxSize()
            .volumeKeyPaging(
                enabled = prefs.volumeKeys,
                refocusOn = position.screen to position.section,
                onPrevious = { turn(-1) },
                onNext = { turn(+1) },
            ),
    ) {
        NarrationCover(
            enabled = wantsPlay && !prefs.incognito,
            url = ready.info.seriesId.takeIf { it > 0 }?.let { urls.seriesCover(it) },
            title = ready.info.seriesName.orEmpty(),
            onArt = { readAloud.artwork = it },
        )
        SectionStageHost(
            stage = stage,
            feed = feed,
            style = style,
            controller = controller,
            listener = listener,
            images = images,
            pageModifier = if (tabletop != null) Modifier.fillMaxWidth().height(tabletop.pageHeight) else Modifier.fillMaxSize(),
            foldX = if (bookTurn) layout.hinge?.center?.x ?: (windowWidthPx / 2f) else null,
            windowWidthPx = windowWidthPx,
            settlesOnFold = layout.hinge != null && layout.dual,
        )

        val bookHinge = if (layout.dual && tabletop == null) layout.hinge else null
        if (bookHinge != null) BookSpine(bookHinge)

        val bar = prefs.infoBook
        val footerOn = bar.any && tabletop == null
        // the footer sits on the stable bar height, so what shares the bottom edge with it has to as well
        val barsBottom = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        val footerBottom = barsBottom + 6.dp
        val aboveFooter = barsBottom + FOOTER_CLEARANCE
        AnimatedVisibility(
            visible = footerOn && !overlayVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ReaderFooter(
                bar = bar,
                title = ready.info.seriesName.orEmpty(),
                page = if (prefs.showPageNumber && !wantsPlay && !atEnd) positionLabel(position, sections) else "",
                atFold = bookHinge != null,
                progress = bookProgress,
                color = style.text,
                sidePadDp = style.sidePadDp,
                modifier = Modifier.padding(bottom = footerBottom),
            )
        }

        // out of the way of the read-aloud player and the end-of-chapter button, which sit in the same place
        val badgeInset = rememberBookInset(bookHinge)
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Spacer(Modifier.width(badgeInset))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                PageNumberBadge(
                    text = positionLabel(position, sections),
                    // with the footer on, the page sits in its line instead
                    visible = prefs.showPageNumber && !overlayVisible && tabletop == null && !wantsPlay && !atEnd && !footerOn,
                )
            }
        }

        if (tabletop != null) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tabletop.panelHeight)) {
                TabletopPanel(
                    title = { ReaderTitle(ready.info) },
                    label = positionLabel(position, sections),
                    index = position.section,
                    lastIndex = sections - 1,
                    rtl = false,
                    onSeek = { position.open(it, 0f) },
                    onPrevious = { turn(-1) },
                    onNext = { turn(+1) },
                    previousChapterId = ready.previousChapterId,
                    nextChapterId = ready.nextChapterId,
                    onOpenChapter = onOpenChapter,
                    onBack = onBack,
                    onSettings = { showSettings = true },
                    extra = { if (wantsPlay) readAloudBar(Modifier) },
                    insights = insights,
                    infoBar = {
                        if (bar.any) {
                            ReaderFooter(
                                bar = bar,
                                title = ready.info.seriesName.orEmpty(),
                                page = "",
                                atFold = false,
                                progress = bookProgress,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                sidePadDp = 0,
                            )
                        }
                    },
                    actions = {
                        BookActions(
                            viewModel,
                            page = position.section,
                            span = controller.screenStart until controller.screenEnd,
                            onTools = { showTools = true },
                            onReadAloud = { if (wantsPlay) stopReading() else startReading() },
                            onContents = { sheetTab = TAB_CONTENTS },
                            onSearch = { sheetTab = TAB_SEARCH },
                        )
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = overlayVisible && tabletop == null,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            TopAppBar(
                title = { ReaderTitle(ready.info) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    BookActions(
                        viewModel,
                        page = position.section,
                        span = controller.screenStart until controller.screenEnd,
                        onTools = { showTools = true },
                        onReadAloud = { if (wantsPlay) stopReading() else startReading() },
                        onContents = { sheetTab = TAB_CONTENTS },
                        onSearch = { sheetTab = TAB_SEARCH },
                    )
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.reader_settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                ),
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val motion = MaterialTheme.motionScheme
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val dockBottom by animateDpAsState(
                when {
                    overlayVisible -> 8.dp
                    footerOn -> aboveFooter
                    else -> 16.dp + navBottom
                },
                motion.defaultSpatialSpec(),
                label = "dock-bottom",
            )
            AnimatedVisibility(
                visible = wantsPlay && tabletop == null,
                enter = fadeIn(spring(stiffness = 400f)) + slideInVertically(spring(dampingRatio = 0.85f, stiffness = 320f)) { it / 2 },
                exit = fadeOut(spring(stiffness = 400f)) + slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 320f)) { it / 2 },
            ) {
                val inset = rememberBookInset(bookHinge)
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(inset))
                    ReadAloudDock(
                        minimized = minimized && !overlayVisible,
                        paused = paused,
                        progress = { readAloud.progress },
                        onExpand = { minimized = false },
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = dockBottom)
                            // watches touches without consuming them
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                        playerTouches++
                                    }
                                }
                            },
                    ) {
                        readAloudBar(Modifier)
                    }
                }
            }
            RisingPanel(visible = atEnd && tabletop == null) {
                val pillGap by animateDpAsState(
                    if (overlayVisible) 8.dp else 24.dp,
                    motion.defaultSpatialSpec(),
                    label = "pill-gap",
                )
                val pillInset = rememberBookInset(bookHinge)
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(pillInset))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        EndOfChapter(
                            nextChapterId = ready.nextChapterId,
                            onOpenNext = onOpenChapter,
                            modifier = if (footerOn && !overlayVisible) {
                                Modifier.padding(bottom = aboveFooter)
                            } else {
                                Modifier
                                    .padding(bottom = pillGap)
                                    .padding(WindowInsets.navigationBars.asPaddingValues())
                            },
                        )
                    }
                }
            }
            RisingPanel(visible = overlayVisible && tabletop == null) {
                BottomControls(
                    label = positionLabel(position, sections),
                    currentIndex = position.section,
                    lastIndex = sections - 1,
                    rtl = false,
                    previousChapterId = ready.previousChapterId,
                    nextChapterId = ready.nextChapterId,
                    onSeek = { position.open(it, 0f) },
                    onOpenChapter = onOpenChapter,
                    insights = insights,
                    hinge = bookHinge,
                )
            }
        }
        // the last pick stays for the bar to show while it closes
        val picked = controller.picked
        var lastPick by remember { mutableStateOf(0 until 0) }
        SideEffect { if (picked != null) lastPick = picked }
        val range = picked ?: lastPick
        val haptics = rememberTouchHaptics()
        val motionStyle = LocalAppSettings.current.motionStyle
        LaunchedEffect(picked != null) {
            if (picked == null) {
                // let go: the mark is wiped off from its first letter to its last before it is gone
                if (controller.drawn != null) {
                    controller.retreating = true
                    val wipe = if (motionStyle == MotionStyle.Reduced) 80 else 200
                    Animatable(controller.pickSwell).animateTo(0f, tween(wipe, easing = FastOutSlowInEasing)) {
                        controller.pickSwell = value
                    }
                    controller.drawn = null
                    controller.retreating = false
                }
                return@LaunchedEffect
            }
            haptics.select()
            // the mark runs out along the text as the bar springs up; it stays inside the word, so it never rings past its end
            val glow = Animatable(controller.pickSwell)
            val spec: AnimationSpec<Float> = when (motionStyle) {
                MotionStyle.Bouncy -> spring(dampingRatio = 0.85f, stiffness = 420f)
                MotionStyle.Calm -> spring(dampingRatio = 1f, stiffness = 320f)
                MotionStyle.Reduced -> tween(100)
            }
            glow.animateTo(1f, spec) { controller.pickSwell = value }
            controller.pickSwell = 1f
        }
        // More widens the pick to the sentence and then the paragraph: the mark stretches out over the words added
        LaunchedEffect(picked) {
            val now = picked ?: return@LaunchedEffect
            val from = controller.drawn ?: return@LaunchedEffect
            if (from == now) return@LaunchedEffect
            val spec: AnimationSpec<Float> = if (motionStyle == MotionStyle.Reduced) tween(80) else tween(260, easing = FastOutSlowInEasing)
            Animatable(0f).animateTo(1f, spec) {
                val t = value.coerceIn(0f, 1f)
                controller.drawn = IntRange(
                    from.first + ((now.first - from.first) * t).toInt(),
                    from.last + ((now.last - from.last) * t).toInt(),
                )
            }
            controller.drawn = now
        }
        SelectionBar(
            visible = picked != null,
            text = position.text.substring(
                range.first.coerceAtMost(position.text.length),
                (range.last + 1).coerceAtMost(position.text.length),
            ),
            onWider = { controller.picked = widerThan(position.text, range) },
            onListen = {
                controller.picked = null
                startReading(range.first)
            },
            onHighlight = { color -> markPicked(range, color, false) },
            onNote = { markPicked(range, 0, true) },
            onClose = { controller.picked = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        SearchStepper(
            visible = search.current >= 0 && picked == null && search.hits.isNotEmpty(),
            index = search.current.coerceAtLeast(0),
            total = search.hits.size,
            onPrevious = { showHit(search.neighbour(-1)) },
            onNext = { showHit(search.neighbour(1)) },
            onClose = { search.current = -1 },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showSettings) {
        PageSheet(onDismissRequest = { showSettings = false }) {
            BookSettingsSheet(
                prefs = prefs,
                dualActive = layout.dual,
                ownLook = ownLook,
                viewModel = viewModel,
            )
        }
    }
    note?.let { shown ->
        PageSheet(onDismissRequest = { note = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text(shown.text, style = MaterialTheme.typography.bodyLarge)
                if (shown.section != position.section) {
                    TextButton(
                        onClick = {
                            note = null
                            position.open(shown.section, 0f)
                            overlayVisible = false
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(stringResource(R.string.book_note_go)) }
                }
            }
        }
    }
    if (sheetTab >= 0) {
        PageSheet(onDismissRequest = { sheetTab = -1 }) {
            BookSheet(
                tab = sheetTab,
                onTab = { sheetTab = it },
                loadContents = viewModel::bookToc,
                currentSection = position.section,
                onSection = {
                    sheetTab = -1
                    position.open(it, 0f)
                    overlayVisible = false
                },
                search = search,
                onHit = ::showHit,
                sections = sections,
                marks = highlightsHere.sortedWith(compareBy({ it.section }, { it.from })),
                onMark = {
                    sheetTab = -1
                    goToText(it.section, it.from)
                },
                onRemove = { viewModel.removeHighlight(it.id) },
                onShareMarks = {
                    val header = resources.getString(R.string.book_notes_header, ready.info.seriesName.orEmpty(), titleOfBook(ready))
                    shareText(context, marksAsText(header, highlightsHere))
                },
            )
        }
    }
    editing?.let { open ->
        val mark = highlightsHere.firstOrNull { it.id == open.id }
        if (mark != null) {
            PageSheet(onDismissRequest = { editing = null }) {
                HighlightEditor(
                    mark = mark,
                    askNote = open.askNote,
                    onColour = { viewModel.recolorHighlight(mark.id, it) },
                    onNote = { viewModel.setHighlightNote(mark.id, it) },
                    onRemove = {
                        viewModel.removeHighlight(mark.id)
                        editing = null
                    },
                )
            }
        }
    }
}

// how long the voice has left, steadied so the number does not jump with every change of speech speed
private class AloudEstimate {
    val speaking = SpeakingRate()
    val smoother = LeftSmoother()
    private var refreshedAt = 0L

    fun secondsLeft(chars: Float, speed: Float): Float {
        val target = chars / speaking.charsPerSecond(speed)
        val now = SystemClock.elapsedRealtime()
        // speech speed wavers, so only re-estimate every few seconds
        return if (now - refreshedAt >= ALOUD_REFRESH_MS) {
            refreshedAt = now
            smoother.next(chars.coerceAtLeast(1f), target)
        } else {
            smoother.scaled(chars.coerceAtLeast(1f), target)
        }
    }
}

@Composable
private fun rememberAloudEstimate(readAloud: ReadAloud, section: Int, speed: Float): AloudEstimate {
    val estimate = remember { AloudEstimate() }
    LaunchedEffect(readAloud.position, readAloud.active, readAloud.paused) {
        if (readAloud.active && !readAloud.paused) {
            estimate.speaking.onPosition(readAloud.position, SystemClock.elapsedRealtime())
        } else {
            estimate.speaking.pause()
        }
    }
    LaunchedEffect(speed) {
        estimate.speaking.reset()
        estimate.smoother.reset()
    }
    LaunchedEffect(readAloud.active, section) { estimate.smoother.reset() }
    return estimate
}

// grows up from the bottom edge while it fades in
@Composable
private fun ColumnScope.RisingPanel(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom),
        content = content,
    )
}

@Composable
private fun ReadAloudEffects(position: BookPosition, readAloud: ReadAloud, controller: BookPageController) {
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(position.section) {
        position.text = ""
        position.textReady = false
        // the voice already moved on to this section by itself; anything else starts the section over
        if (!(readAloud.active && readAloud.section == position.section)) {
            readAloud.reset(position.resumeAt.takeIf { it < 0.95f } ?: 0f)
        }
    }
    // new text arrived while reading: carry on (picture-only pages count as read)
    LaunchedEffect(position.text, position.textReady) {
        if (position.textReady && readAloud.active && !readAloud.paused && readAloud.section != position.section) {
            readAloud.play(position.section, position.text, readAloud.progress)
        }
    }
    LaunchedEffect(readAloud.position, readAloud.wordEnd, readAloud.active, position.textReady) {
        if (readAloud.active && position.textReady && position.text.isNotEmpty()) {
            val sentence = sentenceAt(position.text, readAloud.position)
            controller.highlight(sentence.first, sentence.last + 1, readAloud.position, readAloud.wordEnd)
        } else if (position.textReady) {
            controller.highlight(-1, -1, -1, -1)
        }
    }
    LaunchedEffect(readAloud.missingVoice) {
        val language = readAloud.missingVoice ?: return@LaunchedEffect
        readAloud.voiceMissingShown()
        Toast.makeText(context, resources.getString(R.string.read_aloud_voice_missing, languageName(language)), Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(readAloud.failed) {
        if (readAloud.failed) {
            readAloud.end()
            Toast.makeText(context, R.string.read_aloud_unavailable, Toast.LENGTH_LONG).show()
        }
    }
}

// what the voice needs to carry on alone, and the media notification name (not the book's in incognito)
@Composable
private fun NarrationHostEffect(
    readAloud: ReadAloud,
    position: BookPosition,
    ready: ReaderData,
    viewModel: ReaderViewModel,
    prefs: AppSettings,
    sections: Int,
) {
    val resources = LocalResources.current
    val title = if (prefs.incognito) stringResource(R.string.read_aloud) else ready.info.seriesName.orEmpty()
    val chapter = if (prefs.incognito) "" else ready.info.title?.takeIf { it.isNotBlank() } ?: ready.info.chapterTitle.orEmpty()
    SideEffect {
        readAloud.host = NarrationHost(
            sections = sections,
            autoNext = prefs.ttsAutoNext,
            title = title,
            subtitle = { index ->
                val label = resources.getString(R.string.book_section_label, index + 1, sections)
                if (chapter.isBlank()) label else "$chapter  ·  $label"
            },
            loadSpeech = { index -> withContext(Dispatchers.Default) { parseBookSection(viewModel.bookSection(index)).speech } },
            onAdvanced = { index -> viewModel.saveProgress(index) },
            asked = prefs.ttsLanguage,
            bookLanguage = ready.language,
        )
    }
    // the voice moved to another section while the screen was off: catch the page up
    LaunchedEffect(readAloud.section) {
        val voice = readAloud.section
        if (readAloud.active && voice >= 0 && voice != position.section) position.open(voice, readAloud.progress)
    }
}

@Composable
private fun BookActions(
    viewModel: ReaderViewModel,
    page: Int,
    span: IntRange,
    onTools: () -> Unit,
    onReadAloud: () -> Unit,
    onContents: () -> Unit,
    onSearch: () -> Unit,
) {
    BookmarkButton(viewModel, page, span)
    IconButton(onClick = onSearch) {
        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.book_search))
    }
    ReaderToolsButton(viewModel, onTools)
    IconButton(onClick = onReadAloud) {
        Icon(Icons.Filled.Headphones, contentDescription = stringResource(R.string.read_aloud))
    }
    IconButton(onClick = onContents) {
        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = stringResource(R.string.book_contents))
    }
}

@Composable
private fun positionLabel(position: BookPosition, sections: Int): String =
    stringResource(R.string.book_section_label, position.section + 1, sections) + screenSuffix(position.screen, position.screens)

// "  ·  2 / 5" once the section is longer than one screen
internal fun screenSuffix(screen: Int, screens: Int): String = if (screens > 1) "  ·  ${screen + 1} / $screens" else ""

// from the bottom bars up past the footer line, with a gap
private val FOOTER_CLEARANCE = 22.dp

// what a footnote mark opened, and the section it lives in
private class FootNote(val text: String, val section: Int)

// the highlight open in its sheet, and whether the note box opens with it
private class Editing(val id: Long, val askNote: Boolean)

private fun titleOfBook(ready: ReaderData): String =
    ready.info.title?.takeIf { it.isNotBlank() } ?: ready.info.chapterTitle.orEmpty()

private const val SEARCH_PAUSE_MS = 350L

private const val SCROLL_PUSH_MS = 3_000L

private const val ALOUD_REFRESH_MS = 5_000L

private const val PLAYER_IDLE_MS = 4_000L
