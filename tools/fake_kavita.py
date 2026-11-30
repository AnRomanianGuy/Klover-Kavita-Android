"""Minimal fake Kavita server for exercising the Klover client without a real install.

Implements only the endpoints the client calls, with the same JSON shapes as the real API
(verified against Kavita's source). Images are generated on the fly with Pillow.

    python fake_kavita.py [--port 5055] [--token-ttl 0]

--token-ttl N makes every issued JWT expire after N seconds so the 401 -> refresh path can be tested.
"""
import argparse
import io
import json
import re
import struct
import time
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

from PIL import Image, ImageDraw, ImageFont

API_KEY = "demo-key"
USER = {"id": 1, "username": "demo", "email": "demo@example.com", "kavitaVersion": "0.9.0-fake"}

NAMES = [
    "Clover Fields", "Moonlit Archive", "Paper Lanterns", "The Last Lighthouse", "Ink & Ember",
    "Northern Rails", "Glass Orchard", "Tidewater", "Saffron Skies", "Quiet Machines",
    "The Cartographer's Dog", "Violet Hours", "Hollow Crown", "Salt & Thread", "Neon Parish",
    "Fox Mountain", "Dust Choir", "Cinder Atlas", "Kitchen Gods", "Orbit Cafe",
    "Winter Telegraph", "Bright Machinery", "Lost Property", "Paper Moons", "Harbor Lights",
    "Velvet Static", "The Long Thaw", "Wildflower Protocol", "Iron Garden", "Blue Hour",
]
LIBRARIES = [{"id": 1, "name": "Manga", "type": 0}, {"id": 2, "name": "Comics", "type": 1}, {"id": 3, "name": "Books", "type": 2}]
PALETTE = [(46, 125, 80), (36, 99, 140), (150, 70, 90), (190, 120, 40), (95, 80, 160), (40, 130, 130)]

SERIES = []
for i, name in enumerate(NAMES, start=1):
    SERIES.append({
        "id": i, "name": name, "originalName": name, "localizedName": name, "sortName": name,
        "pages": 60, "pagesRead": 0, "format": 1, "libraryId": 1 if i % 3 else 2,
        "libraryName": "Manga" if i % 3 else "Comics", "userRating": 0,
    })
# two extra series: a PDF (format 4) and an EPUB (format 3), both in the Books library
for sid, name, fmt in ((31, "Field Notes (PDF)", 4), (32, "The Clover Almanac (EPUB)", 3)):
    SERIES.append({"id": sid, "name": name, "originalName": name, "localizedName": name, "sortName": name,
                   "pages": 8, "pagesRead": 0, "format": fmt, "libraryId": 3, "libraryName": "Books", "userRating": 0})
# a webtoon: a comic whose pages are tall strips meant to be read as one long scroll
WEBTOON = 33
SERIES.append({"id": WEBTOON, "name": "Tower of Dawn (Webtoon)", "originalName": "Tower of Dawn", "localizedName": "Tower of Dawn",
               "sortName": "Tower of Dawn", "pages": 12, "pagesRead": 0, "format": 1, "libraryId": 2, "libraryName": "Comics", "userRating": 0})
SERIES_BY_ID = {x["id"]: x for x in SERIES}

# ---- a book made to exercise the EPUB reader: CSS, SVG, tables, lists, page breaks (series STYLE_TEST) ----
STYLE_TEST = 34
SERIES.append({"id": STYLE_TEST, "name": "Style Test (EPUB)", "originalName": "Style Test", "localizedName": "Style Test",
               "sortName": "Style Test", "pages": 8, "pagesRead": 0, "format": 3, "libraryId": 3, "libraryName": "Books", "userRating": 0})
SERIES_BY_ID[STYLE_TEST] = SERIES[-1]

# series for the reader's page tools and for telling manga, comics and strips apart: a grey scan with wide margins, tall
# pages in a Manga library, a Manga-library series tagged Western, and a Japanese raw in the Comics library
SCAN_TEST, TALL_TEST, WESTERN_TEST, RAW_TEST, PANEL_TEST = 35, 36, 37, 38, 39
for sid, name, lib in ((SCAN_TEST, "Scan Test (Manga)", 1), (TALL_TEST, "Tall Pages (Manga)", 1),
                       (WESTERN_TEST, "Western Tagged (Manga)", 1), (RAW_TEST, "Japanese Raw (Comics)", 2),
                       (PANEL_TEST, "Panel Test (Comics)", 2)):
    SERIES.append({"id": sid, "name": name, "originalName": name, "localizedName": name, "sortName": name,
                   "pages": 10, "pagesRead": 0, "format": 1, "libraryId": lib,
                   "libraryName": "Manga" if lib == 1 else "Comics", "userRating": 0})
    SERIES_BY_ID[sid] = SERIES[-1]
TAG_OVERRIDES = {WESTERN_TEST: {5}}
LANGUAGES = {RAW_TEST: "ja"}

STYLE_TITLES = ["Selectors and spacing", "Pictures and SVG", "Tables", "Lists and breaks", "Poems and ruby", "Odds and ends", "Generated text and spans",
                "Floats, fonts, pictures in lines", "Footnotes and notes", "Vertical: English", "Vertical: Japanese"]
# a TrueType file served to the book as its own font (--font PATH); none is kept in the repository
FONT_FILE = ""

SAMPLE_SVG = (
    '<svg xmlns="http://www.w3.org/2000/svg" width="240" height="140" viewBox="0 0 240 140">'
    '<rect width="240" height="140" rx="14" fill="#1e5a46"/><circle cx="70" cy="70" r="40" fill="#f2d16b"/>'
    '<path d="M120 110 L160 40 L200 110 Z" fill="#8fc48f"/><text x="120" y="132" font-size="14" fill="#fff" text-anchor="middle">logo.svg</text></svg>'
)



def ttf_to_woff(data):
    """The same font as a WOFF 1 file: every table squeezed with zlib, as a book would bring it."""
    flavor, count = struct.unpack(">IH", data[:6])
    tables, sfnt = [], 12 + 16 * count
    for i in range(count):
        tag, checksum, offset, length = struct.unpack(">4sIII", data[12 + 16 * i:28 + 16 * i])
        raw = data[offset:offset + length]
        packed = zlib.compress(raw)
        tables.append((tag, checksum, packed if len(packed) < length else raw, length))
        sfnt += (length + 3) & ~3
    directory, body = b"", b""
    for tag, checksum, packed, length in tables:
        directory += struct.pack(">4sIIII", tag, 44 + 20 * count + len(body), len(packed), length, checksum)
        body += packed + b"\0" * (-len(packed) % 4)
    header = struct.pack(">4sIIHHIHHIIIII", b"wOFF", flavor, 44 + len(directory) + len(body), count, 0, sfnt, 1, 0, 0, 0, 0, 0, 0)
    return header + directory + body


WORDS = ("The field was quiet and the light came in low across the furrows, so that every clod threw a long soft shadow. "
         "Nobody had walked there since the thaw, and the roots went on with their slow arithmetic underground. ")


def style_test_html(cid, page, host):
    base = f"//{host}/api/book/{cid}/book-resources?apiKey={API_KEY}&file="
    if page == 0:
        return (
            "<style>"
            ".reading-section p{margin:0;text-indent:1.5em;text-align:justify} .reading-section p.first{text-indent:0}"
            " .reading-section h1{text-align:center;font-size:1.8em;margin:.6em 0 .6em;text-indent:0}"
            " .reading-section blockquote{margin:1em 2em;font-style:italic}"
            " .reading-section blockquote p{text-indent:0}"
            " .reading-section .note{margin-left:2.5em;font-size:.9em;text-indent:0}"
            " .reading-section .chapter > p + p.tight{margin-top:0}"
            " .reading-section span.red{color:#b00020} .reading-section span.pale{color:#202020}"
            " .reading-section .upper{text-transform:uppercase} .reading-section .spaced{letter-spacing:.25em}"
            " .reading-section #special{font-weight:bold} .reading-section p[lang='fr']{font-style:italic}"
            " .reading-section .strike{text-decoration:line-through} .reading-section .right{text-align:right;text-indent:0}"
            " .reading-section .gap{margin-top:1.5em}"
            " @media print{.reading-section p{display:none}} @media screen{.reading-section .screen-only{font-weight:bold}}"
            " .reading-section .never::marker{content:'x'}"
            "</style>"
            '<div class="chapter"><h1>Selectors and spacing</h1>'
            f'<p class="first">{WORDS}</p><p>{WORDS}</p>'
            '<blockquote><p>A blockquote with a left and right margin, set in italics by the book.</p></blockquote>'
            '<p class="note">A note with a left margin and a smaller size, so it sits apart from the text above it.</p>'
            f'<p class="gap">A paragraph with extra space above it. {WORDS}</p>'
            '<p id="special">Selected by id: this paragraph is bold.</p>'
            '<p lang="fr">Selected by an attribute: this one is in italics, like a foreign phrase.</p>'
            '<p>Colour with <span class="red">a dark red word</span> and one that is <span class="pale">almost black</span>, '
            'then <span class="upper">upper case by CSS</span>, <span class="spaced">spaced letters</span> and <span class="strike">struck out</span>.</p>'
            '<p class="screen-only">Inside an @media screen block: bold.</p><p class="right">Right aligned <span class="spaced">and spaced</span> by a class.</p>'
            '<p class="never">A paragraph whose ::marker rule must not break anything.</p></div>'
        )
    if page == 1:
        return (
            "<style>.reading-section img.small{width:30%} .reading-section p.img{text-align:center;text-indent:0}</style>"
            '<div class="chapter"><h1>Pictures and SVG</h1><p>An inline SVG made of shapes and text:</p>'
            '<p class="img"><svg xmlns="http://www.w3.org/2000/svg" width="200" height="120" viewBox="0 0 200 120">'
            '<rect width="200" height="120" rx="12" fill="#3a2f6b"/><circle cx="60" cy="60" r="34" fill="#f2b84b"/>'
            '<polygon points="110,95 150,25 190,95" fill="#7fd0b0"/><text x="100" y="112" font-size="12" fill="#fff" text-anchor="middle">inline svg</text></svg></p>'
            '<p>A raster picture wrapped in an SVG, the way cover pages are made:</p>'
            f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="100%" height="100%" viewBox="0 0 900 520" preserveAspectRatio="xMidYMid meet">'
            f'<image width="900" height="520" xlink:href="{base}fig1.png"/></svg>'
            f'<p>An SVG file used as a normal image:</p><p class="img"><img src="{base}logo.svg" alt="logo"></p>'
            f'<p>The same picture at thirty percent of the width, set by CSS:</p><p class="img"><img class="small" src="{base}fig2.png" alt="small figure"></p>'
            f'<p>And a picture with a width attribute:</p><p class="img"><img src="{base}fig3.png" width="120" alt="narrow figure"></p></div>'
        )
    if page == 2:
        return (
            "<style>.reading-section table{border-collapse:collapse} .reading-section th{text-align:left}"
            " .reading-section td.num{text-align:right} .reading-section caption{font-style:italic}</style>"
            '<div class="chapter"><h1>Tables</h1><p>A small table with a header row:</p>'
            '<table><caption>Yield by field</caption><thead><tr><th>Field</th><th>Crop</th><th class="num">Tonnes</th></tr></thead>'
            '<tbody><tr><td>North</td><td>Clover</td><td class="num">12.5</td></tr>'
            '<tr><td>South</td><td>Barley, which has a longer name that wraps</td><td class="num">8.0</td></tr>'
            '<tr><td>East</td><td>Fallow</td><td class="num">0</td></tr>'
            '<tr><td colspan="2"><b>Total</b></td><td class="num"><b>20.5</b></td></tr></tbody></table>'
            f'<p>The text goes on after the table. {WORDS}</p>'
            '<table><tr><td>One</td><td>Two</td><td>Three</td><td>Four</td></tr><tr><td>Five</td><td>Six</td><td>Seven</td><td>Eight</td></tr></table>'
            '<p>A cell that reaches down over three rows, with a long neighbour that makes the first row tall:</p>'
            '<table><tr><th rowspan="3">Season</th><td>Spring: ' + WORDS + '</td></tr><tr><td>Summer</td></tr><tr><td>Autumn</td></tr>'
            '<tr><th>Winter</th><td>Rest</td></tr></table>'
            '<p>A table of pictures, each cell with a caption:</p>'
            f'<table><tr><td><img src="{base}fig2.png" alt="one">First figure</td><td><img src="{base}fig3.png" alt="two">Second figure</td></tr>'
            f'<tr><td><img src="{base}logo.svg" alt="three">Third</td><td>Only text in this cell, beside a picture.</td></tr></table>'
            '<p>A row taller than a screen, which carries on in the next one:</p>'
            '<table><tr><th>Notes</th><td>' + (WORDS * 22) + '</td><td>Short.</td></tr><tr><td>After</td><td>The row after the long one.</td><td>Done</td></tr></table>'
            '<p>The end of the tables.</p></div>'
        )
    if page == 3:
        return (
            "<style>.reading-section ul.sq{list-style-type:square} .reading-section ol.alpha{list-style-type:lower-alpha}"
            " .reading-section ol.roman{list-style-type:upper-roman} .reading-section ul.none{list-style-type:none}"
            " .reading-section h2{page-break-before:always;text-align:center}</style>"
            '<div class="chapter"><h1>Lists and breaks</h1><ul class="sq"><li>Square markers</li><li>Another item</li></ul>'
            '<ol class="alpha"><li>Lower alpha</li><li>Second</li><li>Third</li></ol><ol class="roman"><li>Roman</li><li>Numerals</li></ol>'
            '<ul class="none"><li>No marker at all</li><li>Not even one</li></ul>'
            '<ul><li>Nested<ul><li>Inner one</li><li>Inner two</li></ul></li><li>Back out</li></ul>'
            f'<h2>This heading starts on a new page</h2><p>{WORDS}</p>'
            '<p style="page-break-before:always">And this paragraph asks for a new page too.</p></div>'
        )
    if page == 4:
        return (
            "<style>.reading-section .poem{white-space:pre-line;margin:1em 2em;text-indent:0} .reading-section .verse p{margin:0;text-indent:0}</style>"
            '<div class="chapter"><h1>Poems and ruby</h1>'
            '<p class="poem">The roots go down\nthe leaves go up\nand in between\nthe patient seasons turn.</p>'
            '<div class="verse"><p>Line one of a verse</p><p>Line two, a little shorter</p><p>Line three</p></div>'
            '<p>Ruby text: <ruby>漢字<rp>(</rp><rt>かんじ</rt><rp>)</rp></ruby> should read as the base text only.</p>'
            '<pre>preformatted   text\n  keeps its   spaces</pre></div>'
        )
    if page == 7:
        para = f"{WORDS}{WORDS}"
        return (
            "<style>"
            f"@font-face{{font-family:'Test Face';src:url({base}font.ttf) format('truetype')}}"
            f" @font-face{{font-family:'Woff Face';src:url({base}font.woff2) format('woff2'), url({base}font.woff) format('woff')}}"
            " .reading-section .fancy{font-family:'Test Face', serif;font-size:1.25em}"
            " .reading-section .woff{font-family:'Woff Face', serif;font-size:1.25em;font-style:italic}"
            " .reading-section img.wide{float:left;width:55%;margin:0 .8em .2em 0}"
            " .reading-section img.fl{float:left;width:32%;margin:0 .8em .2em 0}"
            " .reading-section img.fr{float:right;width:30%;margin:0 0 .2em .8em}</style>"
            '<div class="chapter"><h1>Floats, fonts, pictures in lines</h1>'
            f'<p>An icon <img class="emoji" src="{base}logo.svg" alt="logo"> in the middle of a sentence, and a small picture '
            f'<img src="{base}fig3.png" height="22" alt="tiny"> sized by the book, both stay in their line.</p>'
            f'<img class="fl" src="{base}fig2.png" alt="left figure"><p>{para}</p><p>{WORDS}</p>'
            f'<img class="fr" src="{base}fig3.png" alt="right figure"><p>{para}</p>'
            '<p class="fancy">This paragraph is set in a font the book brings along, whatever the reader font is.</p>'
            '<p class="woff">This one is set in a WOFF font, which has to be unpacked before Android can use it (it needs --font).</p>'
            f'<img class="wide" src="{base}fig1.png" alt="wide figure"><p>A picture more than half the column wide, with the text narrow beside it. {WORDS}</p><p>{WORDS}</p>'
            f'<p>{WORDS}</p></div>'
        )
    if page == 9:
        return (
            "<style>.vtext{writing-mode:vertical-rl} .vtext p{margin:0;text-indent:1em;text-align:justify}</style>"
            '<div class="chapter vtext"><h1>Vertical English</h1>'
            f'<p>{WORDS}{WORDS}</p><p>Numbers like 2026 and words such as Klover lie on their side, the way Latin text sits in a vertical line.</p>'
            f'<p>{WORDS}</p><p>The first column is on the right and the columns follow towards the left.</p></div>'
        )
    if page == 10:
        base = f"//{host}/api/book/{cid}/book-resources?apiKey={API_KEY}&file="
        return (
            "<style>.vtext{writing-mode:vertical-rl} .vtext p{margin:0;text-indent:1em}</style>"
            '<div class="chapter vtext"><h1>吾輩は猫である</h1>'
            "<p><ruby>吾輩<rt>わがはい</rt></ruby>は猫である。名前はまだ無い。12月5日の夜、どこで生れたかとんと見当がつかぬ。何でも薄暗いじめじめした所でニャーニャー泣いていた事だけは記憶している。"
            "吾輩はここで始めて人間というものを見た。しかもあとで聞くとそれは書生という人間中で一番獰悪な種族であったそうだ。</p>"
            "<p>「この書生というのは時々我々を捕えて煮て食うという話である。」と猫は言った。2026年のKloverでも、英語の単語はこのように横になる。</p>"
            f'<img src="{base}fig3.png" alt="figure" height="120">'
            f'<p>小さな絵<img src="{base}logo.svg" height="22" alt="logo">が文の中に入る。</p>'
            "<p>しかしその当時は何という考もなかったから別段恐しいとも思わなかった。ただ彼の掌に載せられてスーと持ち上げられた時何だかフワフワした感じがあったばかりである。</p></div>"
        )
    if page == 8:
        return (
            '<div class="chapter"><h1>Footnotes and notes</h1>'
            f'<p>This sentence has a note<sup><a href="#n1" epub:type="noteref">1</a></sup> and another<a href="#n2">[2]</a> '
            f'that points further down. {WORDS}</p>'
            '<p>A link that is not a note: <a href="#contents">back to the contents</a>.</p>'
            f'<p>{WORDS}{WORDS}</p><p>{WORDS}</p>'
            '<aside id="n1" epub:type="footnote"><p>1. The first note is short, so it opens in a small sheet over the page.</p></aside>'
            '<p id="n2">2. The second note is a plain paragraph with an id, found the same way.</p>'
            '<h2 id="contents">Contents</h2><p>The end.</p></div>'
        )
    if page == 6:
        return (
            "<style>"
            ".reading-section .lead::first-letter{font-size:3em;font-weight:bold;color:#1e5a46}"
            " .reading-section .drop::first-letter{float:left;font-size:4em;font-weight:bold;color:#1e5a46;padding-right:.1em}"
            " .reading-section h1.chap::before{content:'Chapter 7 \\2014  ';font-style:italic}"
            " .reading-section .ornament::after{content:'\\2766 \\2766 \\2766';display:block;text-align:center}"
            " .reading-section a.ext::after{content:' \\2197'}"
            " .reading-section .n::before{content:'[' attr(data-n) '] ';font-weight:bold}"
            " .reading-section table{border-collapse:collapse} .reading-section th{text-align:left}</style>"
            '<div class="chapter"><h1 class="chap">Generated text, first letters, spanning cells</h1>'
            f'<p class="lead">“The first letter of this paragraph is big, with its opening quote.” {WORDS}</p>'
            '<p>An external link: <a class="ext" href="https://example.com/">example.com</a> gets an arrow after it.</p>'
            '<p class="n" data-n="42">This paragraph has a number taken from an attribute in front of it.</p>'
            '<div class="ornament"></div>'
            f'<p class="lead">The same rule on a second paragraph. {WORDS}</p>'
            f'<p class="drop">Sunk into the lines below: a drop cap floated left by the book, with the first lines running short beside it. {WORDS}{WORDS}</p>'
            '<p>A table with cells that reach down over two rows:</p>'
            '<table><tr><th rowspan="2">Region</th><th>Q1</th><th>Q2</th></tr><tr><td>5</td><td>7</td></tr>'
            '<tr><th rowspan="2">East</th><td>1</td><td>2</td></tr><tr><td>3</td><td>4</td></tr></table>'
            '<p>The end.</p></div>'
        )
    return (
        "<style>.reading-section .sc{font-variant:small-caps} .reading-section .cap1{text-transform:capitalize}"
        " .reading-section .big{font-size:150%} .reading-section .box{margin:1em 0;padding:.5em;border:1px solid #888}"
        " .reading-section hr.dash{border:0;border-top:1px dashed #888}</style>"
        '<div class="chapter"><h1>Odds and ends</h1><p class="sc">Small capitals by CSS, where the font has them.</p>'
        '<p class="cap1">capitalised by css text-transform</p><p class="big">Bigger by a percentage.</p>'
        '<div class="box"><p>A boxed paragraph.</p></div><hr class="dash"><p>After the rule. Footnote<sup>1</sup> and H<sub>2</sub>O.</p>'
        '<p><a href="https://example.com/">An external link</a> and <a href="#local">an internal one</a>.</p>'
        '<p><abbr title="Extensible">XML</abbr> &amp; <q>a short quotation</q> with a <mark>mark</mark> and <del>deleted</del> text.</p>'
        '<p>Dr. Smith paid $1,250.50 on 3/14/2025 at 10:30 a.m. and wrote to https://example.com/a?b=1 about it, e.g. page 5. '
        '&#8220;Well,&#8221; she said, &#8220;it&#8217;s 5&#8217;10&#8243; and 3.5 kg&#8230; I&#8217;m not sure; King Henry VIII met Louis XIV in 1520 &#8212; '
        'or so they say.&#8221; Then the 2nd of May came, with 100% of the &#163;40 gone and No. 7 still missing.</p></div>'
    )


# Metadata the filters and the global search work on, derived from the series id so it is stable.
GENRES = [(1, "Slice of Life"), (2, "Drama"), (3, "Fantasy"), (4, "Mystery"), (5, "Sci-Fi"), (6, "Comedy")]
TAGS = [(1, "Cozy"), (2, "Farming"), (3, "Found Family"), (4, "Winter"), (5, "Western")]
PEOPLE = [(1, "A. Fieldhouse", 3), (2, "M. Clover", 3), (3, "R. Vale", 8)]  # id, name, role
PERSON_FIELDS = {3: 17, 8: 12}  # role -> filter field (writer, cover artist)


def genres_of(s):
    return {1 + s % 6, 1 + (s * 2) % 6}


def tags_of(s):
    return TAG_OVERRIDES.get(s) or {1 + s % 4}


def people_of(s):
    return {1 + s % 2, 3} if s % 3 == 0 else {1 + s % 2}


def rating_of(s):
    return s % 6  # 0 means unrated


def status_of(s):
    return s % 3


def matches(item, st):
    s, field, val = item["id"], st["field"], st["value"]
    ids = {int(x) for x in val.split(",") if x.strip().lstrip("-").isdigit()}
    if field == 19:
        return str(item["libraryId"]) == val
    if field == 1:
        return val.lower() in item["name"].lower()
    if field == 2:
        return status_of(s) in ids
    if field == 18:
        return bool(genres_of(s) & ids)
    if field == 6:
        return bool(tags_of(s) & ids)
    if field in PERSON_FIELDS.values():
        roles = [r for r, f in PERSON_FIELDS.items() if f == field]
        return any(pid in ids and PEOPLE[pid - 1][2] in roles for pid in people_of(s))
    if field == 20:
        return item["pagesRead"] == 0 if val == "0" else True
    if field == 5:
        return rating_of(s) >= int(val)
    return True


def apply_statements(items, statements):
    for st in statements:
        items = [i for i in items if matches(i, st)]
    return items
WANT = {5, 12}  # series on the Want to read shelf
PROGRESS = {}  # chapterId -> page
SCROLL = {}  # chapterId -> where in the page (bookScrollId)
VOLS, CHAPS, PAGES = 3, 2, 10


def chapter_id(s, v, c):
    return 10000 + s * 100 + v * 10 + c


def pages_for(s):
    if s == WEBTOON:
        return 12
    fmt = SERIES_BY_ID[s]["format"]
    return 8 if fmt == 4 else (11 if s == STYLE_TEST else 6) if fmt == 3 else PAGES


def decode_chapter(cid):
    n = cid - 10000
    return n // 100, (n % 100) // 10, n % 10


def chapter_dto(s, v, c):
    cid = chapter_id(s, v, c)
    read = PROGRESS.get(cid, 0)
    return {
        "id": cid, "range": str(v * CHAPS + c), "number": str(v * CHAPS + c), "minNumber": v * CHAPS + c,
        "maxNumber": v * CHAPS + c, "pages": pages_for(s), "pagesRead": read, "isSpecial": False,
        "title": f"Chapter {v * CHAPS + c}", "titleName": "", "summary": "", "volumeId": s * 100 + v,
        "files": [{"id": cid, "filePath": f"/library/{SERIES_BY_ID[s]['name']}/v{v}.cbz", "pages": pages_for(s), "bytes": 1, "format": SERIES_BY_ID[s]["format"]}],
    }


LOOSE = 0  # --loose N: chapters that belong to no volume
PAGE_COVERS = False  # --page-covers: with --showcase, volume and chapter covers are the first page of the chapter, like a library that has no cover art
BW_COVERS = False  # --bw-covers: volume covers are grey, like a page of a manga, to try the MangaDex cover swap
INNER = 0  # --inner N: pages are named like ch001_001.png, a chapter every N pages, so a file shows chapters inside it


def loose_chapter_dto(s, n):
    dto = chapter_dto(s, 1, 1)
    cid = 900000 + s * 100 + n
    dto.update({"id": cid, "range": str(100 + n), "number": str(100 + n), "minNumber": 100 + n, "maxNumber": 100 + n,
                "title": f"Chapter {100 + n}", "volumeId": 0, "pagesRead": 0})
    dto["files"] = [dict(dto["files"][0], id=cid)]
    return dto


# chapters "added" while the server runs: GET /__add-chapter?seriesId=N, for trying the new chapter notification
ADDED = {}
EXTRA_PAGES = {}


def series_dto(s):
    d = dict(SERIES_BY_ID[s])
    read = sum(PROGRESS.get(chapter_id(s, v, c), 0) for v in range(1, VOLS + 1) for c in range(1, CHAPS + 1))
    d["pagesRead"] = read
    d["pages"] = d["pages"] + EXTRA_PAGES.get(s, 0)
    d["lastChapterAddedUtc"] = ADDED.get(s, "2026-10-20T10:00:00Z")
    return d


def detail_dto(s):
    vols = []
    for v in range(1, VOLS + 1):
        chs = [chapter_dto(s, v, c) for c in range(1, CHAPS + 1)]
        vols.append({
            "id": s * 100 + v, "minNumber": v, "maxNumber": v, "name": str(v), "number": v,
            "pages": pages_for(s) * CHAPS, "pagesRead": sum(c["pagesRead"] for c in chs), "seriesId": s, "chapters": chs,
        })
    loose = [loose_chapter_dto(s, n) for n in range(1, LOOSE + 1)]
    # Kavita lists chapters that are not in a volume under both "chapters" and "storylineChapters"
    return {"specials": [], "chapters": loose, "volumes": vols, "storylineChapters": loose, "libraryType": 0,
            "unreadCount": 0, "totalCount": VOLS * CHAPS + LOOSE}


def continue_point(s):
    for v in range(1, VOLS + 1):
        for c in range(1, CHAPS + 1):
            dto = chapter_dto(s, v, c)
            if dto["pagesRead"] < dto["pages"] - 1:
                return dto
    return chapter_dto(s, 1, 1)


def font(size):
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def cover_png(seed, label, w=400, h=600):
    base = PALETTE[seed % len(PALETTE)]
    img = Image.new("RGB", (w, h), base)
    d = ImageDraw.Draw(img)
    for y in range(h):  # vertical gradient to dark
        k = y / h
        d.line([(0, y), (w, y)], fill=tuple(int(c * (1 - 0.55 * k)) for c in base))
    d.ellipse([w * 0.15, h * 0.12, w * 0.85, h * 0.52], outline=(255, 255, 255), width=6)
    f = font(44)
    words, lines, cur = label.split(), [], ""
    for wd in words:
        if len(cur + " " + wd) > 12 and cur:
            lines.append(cur)
            cur = wd
        else:
            cur = (cur + " " + wd).strip()
    lines.append(cur)
    y = h * 0.62
    for ln in lines:
        bbox = d.textbbox((0, 0), ln, font=f)
        d.text(((w - (bbox[2] - bbox[0])) / 2, y), ln, fill=(255, 255, 255), font=f)
        y += 52
    out = io.BytesIO()
    img.save(out, "PNG")
    return out.getvalue()


def is_wide(s, v, c, page):
    return s == 1 and v == 1 and c == 1 and page in (4, 5)  # series 1 has a two-page spread at 4-5


def strip_png(page, pages=12, w=800, h=2400):
    """One piece of a webtoon: the colour blends into the next piece's, so a seam anywhere would show."""
    def tone(t):
        i = int(t)
        a, b = PALETTE[i % len(PALETTE)], PALETTE[(i + 1) % len(PALETTE)]
        f = t - i
        return tuple(int(a[k] + (b[k] - a[k]) * f) for k in range(3))
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        d.line([(0, y), (w, y)], fill=tone(page + y / h))
    big = font(300)
    txt = str(page + 1)
    bb = d.textbbox((0, 0), txt, font=big)
    d.text(((w - (bb[2] - bb[0])) / 2, h * 0.35), txt, fill=(255, 255, 255), font=big)
    d.rectangle([60, 120, w - 60, 520], outline=(255, 255, 255), width=6)  # a "panel"
    d.text((90, 150), f"Tower of Dawn - strip {page + 1}/{pages}", fill=(255, 255, 255), font=font(40))
    d.rectangle([60, h - 700, w - 60, h - 160], outline=(255, 255, 255), width=6)
    d.text((90, h - 680), "scroll on", fill=(255, 255, 255), font=font(40))
    out = io.BytesIO()
    img.save(out, "PNG")
    return out.getvalue()


def scan_png(page, w=800, h=1200):
    """A grey scan: faded ink, grey paper, and a wide empty margin round the art."""
    img = Image.new("RGB", (w, h), (206, 206, 200))
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1 = 160, 220, w - 160, h - 220
    d.rectangle([x0, y0, x1, y1], outline=(70, 70, 70), width=5)
    d.text((x0 + 30, y0 + 30), f"scan page {page + 1}", fill=(80, 80, 80), font=font(44))
    big = font(280)
    txt = str(page + 1)
    bbox = d.textbbox((0, 0), txt, font=big)
    d.text(((w - (bbox[2] - bbox[0])) / 2, (h - (bbox[3] - bbox[1])) / 2), txt, fill=(95, 95, 95), font=big)
    out = io.BytesIO()
    img.save(out, "PNG")
    return out.getvalue()


# page layouts for guided view: panels as shares of the page, in the order they are read left to right
PANEL_PAGES = [
    [(0.06, 0.04, 0.94, 0.30), (0.06, 0.34, 0.94, 0.66), (0.06, 0.70, 0.94, 0.96)],
    [(0.06, 0.04, 0.49, 0.48), (0.51, 0.04, 0.94, 0.48), (0.06, 0.52, 0.49, 0.96), (0.51, 0.52, 0.94, 0.96)],
    [(0.06, 0.04, 0.49, 0.96), (0.51, 0.04, 0.94, 0.48), (0.51, 0.52, 0.94, 0.96)],
    [(0.04, 0.03, 0.96, 0.97)],
    [(0.06, 0.04, 0.94, 0.20), (0.06, 0.24, 0.30, 0.50), (0.34, 0.24, 0.94, 0.50), (0.06, 0.54, 0.94, 0.96)],
]


def panel_png(page, w=800, h=1200):
    """White paper with framed, coloured panels; each carries its number in reading order. Page 3 has slanted gutters and
    page 4 art that runs to the edge."""
    img = Image.new("RGB", (w, h), (252, 252, 250))
    d = ImageDraw.Draw(img)
    big = font(220)

    def label(cx, cy, n):
        txt = str(n)
        bbox = d.textbbox((0, 0), txt, font=big)
        d.text((cx - (bbox[2] - bbox[0]) / 2, cy - (bbox[3] - bbox[1]) / 2 - 20), txt, fill=(255, 255, 255), font=big)

    kind = (page + 5) % (len(PANEL_PAGES) + 2)
    if kind == 0:
        # three rows, each cut in two by a slanted gutter
        n = 0
        for top, bottom in ((40, 400), (440, 800), (840, 1160)):
            mid = 300 + (n // 2) * 120
            slant = 70 if (n // 2) % 2 == 0 else -70
            left = [(40, top), (mid + slant, top), (mid - slant, bottom), (40, bottom)]
            right = [(mid + slant + 34, top), (760, top), (760, bottom), (mid - slant + 34, bottom)]
            for poly in (left, right):
                n += 1
                d.polygon(poly, fill=PALETTE[n % len(PALETTE)], outline=(20, 20, 20))
                # the middle of the shape, so the number does not reach over its slanted edge
                label(sum(x for x, _ in poly) / 4, (top + bottom) / 2, n)
    elif kind == 1:
        # no margin: the panels run to the edge of the page
        cells = [(0, 0, 800, 380), (0, 414, 380, 800), (414, 414, 800, 800), (0, 834, 800, 1200)]
        for n, box in enumerate(cells):
            d.rectangle(box, fill=PALETTE[(n + 2) % len(PALETTE)])
            label((box[0] + box[2]) / 2, (box[1] + box[3]) / 2, n + 1)
    else:
        for n, (l, t, r, b) in enumerate(PANEL_PAGES[kind - 2]):
            box = [int(l * w), int(t * h), int(r * w), int(b * h)]
            d.rectangle(box, fill=PALETTE[(n + page) % len(PALETTE)], outline=(20, 20, 20), width=6)
            label((box[0] + box[2]) / 2, (box[1] + box[3]) / 2, n + 1)
    out = io.BytesIO()
    img.save(out, "PNG")
    return out.getvalue()


def page_png(cid, page):
    s, v, c = decode_chapter(cid)
    if s == WEBTOON:
        return strip_png(page)
    if s == PANEL_TEST:
        return panel_png(page)
    if s == SCAN_TEST:
        return scan_png(page)
    if s == TALL_TEST:
        return strip_png(page, PAGES, 800, 4000)
    wide = is_wide(s, v, c, page)
    w, h = (1600, 1200) if wide else (800, 1200)
    shade = 245 if page % 2 == 0 else 236
    img = Image.new("RGB", (w, h), (shade, shade, shade - 6))
    d = ImageDraw.Draw(img)
    d.rectangle([20, 20, w - 20, h - 20], outline=(30, 30, 30), width=4)
    d.text((60, 50), f"{SERIES_BY_ID[s]['name']}  v{v} c{c}", fill=(60, 60, 60), font=font(40))
    big = font(360)
    txt = str(page + 1)
    bbox = d.textbbox((0, 0), txt, font=big)
    d.text(((w - (bbox[2] - bbox[0])) / 2, (h - (bbox[3] - bbox[1])) / 2 - 40), txt,
           fill=PALETTE[(s + page) % len(PALETTE)], font=big)
    d.text((60, h - 100), "SPREAD" if wide else ("left" if page % 2 else "right"), fill=(90, 90, 90), font=font(48))
    out = io.BytesIO()
    img.save(out, "PNG")
    return out.getvalue()


def pdf_bytes(cid):
    s, v, c = decode_chapter(cid)
    pages = []
    for i in range(8):
        wide = i == 3  # one landscape page
        w, h = (1400, 990) if wide else (990, 1400)
        img = Image.new("RGB", (w, h), (252, 252, 248))
        d = ImageDraw.Draw(img)
        d.rectangle([30, 30, w - 30, h - 30], outline=(40, 40, 40), width=4)
        d.text((70, 70), f"{SERIES_BY_ID[s]['name']} - page {i + 1}", fill=(70, 70, 70), font=font(44))
        big = font(420)
        txt = str(i + 1)
        bb = d.textbbox((0, 0), txt, font=big)
        d.text(((w - (bb[2] - bb[0])) / 2, (h - (bb[3] - bb[1])) / 2 - 40), txt, fill=PALETTE[i % len(PALETTE)], font=big)
        pages.append(img)
    out = io.BytesIO()
    pages[0].save(out, "PDF", save_all=True, append_images=pages[1:], resolution=100)
    return out.getvalue()


LOREM = ("Clover grows low and spreads wide, taking whatever light the taller plants leave behind. "
         "Farmers once sowed it between rows of wheat, not for the harvest but for the soil it gave back. "
         "Every season the roots drew nitrogen from the air and left it in the ground, quietly, without being asked. ")


def book_html(cid, page, host):
    base = f"//{host}/api/book/{cid}/book-resources?apiKey={API_KEY}&file="
    paras = "".join(f"<p>{LOREM * (1 + (i + page) % 2)}</p>" for i in range(9))
    nxt = f'<a kavita-page="{page + 1}" href="javascript:void(0)">Continue to section {page + 2}</a>' if page < 5 else "The end."
    return (
        "<style>.reading-section p{margin:0 0 1em 0;text-align:justify} .reading-section h1{font-size:1.6em;margin:.2em 0 .6em}"
        " .reading-section .cap{font-style:italic;opacity:.7}</style>"
        f'<div class="chapter"><h1>Section {page + 1}: The Patient Plant</h1>{paras}'
        f'<p><img src="{base}fig{page}.png" alt="figure"></p><p class="cap">Figure {page + 1}. A clover field at dusk.</p>'
        f"{paras}<p>{nxt}</p></div>"
    )


# ---- showcase mode: --showcase swaps the plain test images for original, generated artwork (tools/showcase_art.py) ----
def summary_html(sid):
    return ("<p>A quiet story about <b>patience</b>, soil and the plants nobody notices.</p><p>Spread over six volumes, it follows a "
            "family of farmers through four seasons &amp; one very long winter. Critics call it <i>gentle but devastating</i>.</p>")


def book_section_title(i):
    return f"Section {i + 1}: The Patient Plant"


def figure_seed(book_id, path):
    m = re.search(r"fig(\d+)", path)
    return int(m.group(1)) if m else book_id % 7


def install_showcase():
    global cover_png, page_png, pdf_bytes, book_html, summary_html, book_section_title, figure_seed
    import showcase_art as art
    art.SERIES_BY_ID = SERIES_BY_ID
    for s_id, nice in ((31, "Field Notes"), (32, "The Clover Almanac"), (WEBTOON, "Tower of Dawn")):
        for key in ("name", "originalName", "localizedName", "sortName"):
            SERIES_BY_ID[s_id][key] = nice
    art.STYLE_FOR.update({"Field Notes": 4, "The Clover Almanac": 0, "Tower of Dawn": 4})
    art.PALETTE_FOR.update({"Field Notes": 1, "The Clover Almanac": 3, "Tower of Dawn": 6})
    cover_png = art.cover_png

    def page(cid, n):
        s_id, v, c = decode_chapter(cid)
        if s_id == WEBTOON:
            return art.to_png(art.webtoon_strip(n))
        colour = SERIES_BY_ID[s_id]["libraryId"] == 2
        return art.to_png(art.comic_page(None, s_id, v, c, n, wide=is_wide(s_id, v, c, n), colour=colour, chapter_no=v * CHAPS + c))
    page_png = page
    pdf_bytes = lambda cid: art.pdf_bytes()
    book_html = lambda cid, n, host: art.book_html(cid, n, host, API_KEY)
    summary_html = lambda sid: art.summary_for(SERIES_BY_ID[sid]["name"]) or art.DEFAULT_SUMMARY
    book_section_title = lambda i: f"{i + 1}. {art.EPUB_TITLES[i % len(art.EPUB_TITLES)]}"


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    ttl = 0
    delay = 0.0  # seconds added to every page / picture / PDF request, to make downloads visible
    tokens = {}  # token -> issue time
    refresh = {}  # refresh token -> True
    counter = 0

    def log_message(self, fmt, *args):
        print(f"{self.command} {self.path} -> {args[1] if len(args) > 1 else ''}", flush=True)

    # ---- helpers ----
    def send(self, code, body=b"", ctype="application/json", extra=None):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        elif isinstance(body, str):
            body = body.encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def _read_body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(n) if n else b""

    def body_json(self):
        raw = getattr(self, "_body", b"")
        try:
            return json.loads(raw) if raw else {}
        except ValueError:
            return {}

    def new_tokens(self):
        Handler.counter += 1
        tok, ref = f"jwt-{Handler.counter}", f"refresh-{Handler.counter}"
        Handler.tokens[tok] = time.time()
        Handler.refresh[ref] = True
        return tok, ref

    def user_dto(self):
        tok, ref = self.new_tokens()
        return {**USER, "token": tok, "refreshToken": ref, "apiKey": API_KEY}

    def authed(self):
        auth = self.headers.get("Authorization", "")
        tok = auth[7:] if auth.startswith("Bearer ") else None
        q = parse_qs(urlparse(self.path).query)
        if tok is None and q.get("apiKey", [None])[0] == API_KEY:
            return True  # image requests may carry only the api key
        issued = Handler.tokens.get(tok)
        if issued is None:
            return False
        return not (Handler.ttl and time.time() - issued > Handler.ttl)

    def paged(self, items, q, filt=None):
        page = int(q.get("pageNumber", ["1"])[0])
        size = int(q.get("pageSize", ["30"])[0])
        total = len(items)
        pages = max(1, -(-total // size))
        chunk = items[(page - 1) * size: page * size]
        hdr = json.dumps({"currentPage": page, "itemsPerPage": size, "totalItems": total, "totalPages": pages})
        return chunk, {"Pagination": hdr}

    # ---- routing ----
    def do_POST(self):
        self._body = self._read_body()
        u = urlparse(self.path)
        q = parse_qs(u.query)
        p = u.path
        if p == "/api/Account/login":
            b = self.body_json()
            ok = (b.get("apiKey") == API_KEY) or (b.get("username") == "demo" and b.get("password") == "demo")
            return self.send(200, self.user_dto()) if ok else self.send(401, "Invalid username or password")
        if p == "/api/Plugin/authenticate":
            if q.get("apiKey", [""])[0] == API_KEY:
                return self.send(200, self.user_dto())
            return self.send(401, "Unauthorized")
        if p == "/api/Account/refresh-token":
            b = self.body_json()
            if Handler.refresh.pop(b.get("refreshToken"), None):
                tok, ref = self.new_tokens()
                return self.send(200, {"token": tok, "refreshToken": ref})
            return self.send(401, "bad refresh")
        if not self.authed():
            return self.send(401, "")
        if p == "/api/Series/on-deck":
            items = [series_dto(s) for s in (3, 7, 1, 12, 5) if series_dto(s)["pagesRead"] or s in (3, 7, 1)]
            chunk, h = self.paged(items, q)
            return self.send(200, chunk, extra=h)
        if p == "/api/Series/recently-updated-series":
            items = [{"seriesName": SERIES_BY_ID[s]["name"], "seriesId": s, "libraryId": 1, "libraryType": 0,
                      "chapterId": chapter_id(s, 3, 2), "volumeId": s * 100 + 3, "id": s, "format": 1, "count": 1 + s % 3}
                     for s in (9, 4, 15, 2, 21, 8)]
            return self.send(200, items)
        if p == "/api/Series/recently-added-v2":
            chunk, h = self.paged([series_dto(s) for s in range(30, 20, -1)], q)
            return self.send(200, chunk, extra=h)
        if p == "/api/want-to-read/v2":
            b = self.body_json()
            items = [series_dto(i) for i in sorted(WANT)]
            items = apply_statements(items, b.get("statements", []))
            so = b.get("sortOptions") or {}
            if so.get("sortField", 1) == 1:
                items.sort(key=lambda i: i["sortName"], reverse=not so.get("isAscending", True))
            chunk, h = self.paged(items, q)
            return self.send(200, chunk, extra=h)
        if p in ("/api/want-to-read/add-series", "/api/want-to-read/remove-series"):
            ids = self.body_json().get("seriesIds", [])
            for i in ids:
                if p.endswith("add-series"):
                    WANT.add(i)
                else:
                    WANT.discard(i)
            print("WANT now", sorted(WANT), flush=True)
            return self.send(200, "")
        if p == "/api/Series/all-v2":
            b = self.body_json()
            items = [series_dto(s) for s in range(1, len(SERIES) + 1)]
            items = apply_statements(items, b.get("statements", []))
            so = b.get("sortOptions") or {}
            if so.get("sortField", 1) == 1:
                items.sort(key=lambda i: i["sortName"], reverse=not so.get("isAscending", True))
            else:
                items.sort(key=lambda i: i["id"], reverse=not so.get("isAscending", True))
            chunk, h = self.paged(items, q)
            return self.send(200, chunk, extra=h)
        if p in ("/api/Reader/mark-read", "/api/Reader/mark-unread"):
            b = self.body_json()
            sid = b["seriesId"]
            for v in range(1, VOLS + 1):
                for c in range(1, CHAPS + 1):
                    cid = chapter_id(sid, v, c)
                    if p.endswith("mark-read"):
                        PROGRESS[cid] = pages_for(sid)
                    else:
                        PROGRESS.pop(cid, None)
            return self.send(200, "")
        if p in ("/api/Reader/mark-volume-read", "/api/Reader/mark-volume-unread"):
            b = self.body_json()
            sid, v = b["seriesId"], b["volumeId"] % 100
            for c in range(1, CHAPS + 1):
                cid = chapter_id(sid, v, c)
                if p.endswith("-read"):
                    PROGRESS[cid] = pages_for(sid)
                else:
                    PROGRESS.pop(cid, None)
            return self.send(200, "")
        if p == "/api/Reader/mark-chapter-read":
            b = self.body_json()
            PROGRESS[b["chapterId"]] = pages_for(b["seriesId"])
            return self.send(200, "")
        if p == "/api/Reader/mark-multiple-unread":
            b = self.body_json()
            for cid in b.get("chapterIds", []):
                PROGRESS.pop(cid, None)
            return self.send(200, "")
        if p == "/api/Reader/progress":
            b = self.body_json()
            PROGRESS[b["chapterId"]] = b["pageNum"]
            SCROLL[b["chapterId"]] = b.get("bookScrollId")
            print("SAVED pagesRead=%s chapter=%s scroll=%s" % (b["pageNum"], b["chapterId"], b.get("bookScrollId")), flush=True)
            return self.send(200, "")
        self.send(404, "")

    def do_GET(self):
        if Handler.delay and ("/Reader/" in self.path or "book-resources" in self.path or "/book-page" in self.path.lower()):
            time.sleep(Handler.delay)
        u = urlparse(self.path)
        q = parse_qs(u.query)
        p = u.path
        if p == "/repos/AnRomanianGuy/Klover-Kavita-Android/releases":
            # the app's update check: a newer version than the one installed
            return self.send(200, [
                {"tag_name": "v9.9", "name": "Klover 9.9", "draft": False, "prerelease": False,
                 "html_url": "https://github.com/AnRomanianGuy/Klover-Kavita-Android/releases/tag/v9.9",
                 "body": "What is new\n\n- Reading lists and collections\n- Quiet notifications for new chapters\n- Fixes for foldables"},
                {"tag_name": "v1.0", "name": "Klover 1.0", "draft": False, "prerelease": True,
                 "html_url": "https://github.com/AnRomanianGuy/Klover-Kavita-Android/releases/tag/v1.0", "body": "First release"},
            ])
        if p == "/__add-chapter":
            sid = int(q.get("seriesId", ["0"])[0])
            EXTRA_PAGES[sid] = EXTRA_PAGES.get(sid, 0) + 12
            ADDED[sid] = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
            return self.send(200, {"seriesId": sid, "pages": EXTRA_PAGES[sid]})
        if not self.authed():
            return self.send(401, "")
        g = lambda k: int(q.get(k, ["0"])[0])  # noqa: E731
        if p == "/api/want-to-read":
            return self.send(200, "true" if g("seriesId") in WANT else "false")
        if p == "/api/Server/server-info-slim":
            return self.send(200, {"kavitaVersion": "0.8.7.0", "installId": "demo-install"})
        if p == "/api/Metadata/genres":
            return self.send(200, [{"id": i, "title": t} for i, t in GENRES])
        if p == "/api/Metadata/tags":
            return self.send(200, [{"id": i, "title": t} for i, t in TAGS])
        if p == "/api/Search/search":
            needle = q.get("queryString", [""])[0].lower()
            return self.send(200, {
                "series": [{"seriesId": x["id"], "name": x["name"], "libraryId": x["libraryId"], "libraryName": x["libraryName"]}
                           for x in SERIES if needle in x["name"].lower()][:6],
                "genres": [{"id": i, "title": t} for i, t in GENRES if needle in t.lower()],
                "tags": [{"id": i, "title": t} for i, t in TAGS if needle in t.lower()],
                "persons": [{"id": i, "name": n, "role": r} for i, n, r in PEOPLE if needle in n.lower()],
                "collections": [], "readingLists": [], "libraries": [], "files": [], "chapters": [], "bookmarks": [],
            })
        if p == "/api/Library/libraries":
            return self.send(200, LIBRARIES)
        m = re.fullmatch(r"/api/Series/(\d+)", p)
        if m:
            return self.send(200, series_dto(int(m.group(1))))
        if p == "/api/Series/metadata":
            sid = g("seriesId")
            return self.send(200, {
                "summary": summary_html(sid),
                "genres": [{"id": i, "title": t} for i, t in GENRES if i in genres_of(sid)],
                "tags": [{"id": i, "title": t} for i, t in TAGS if i in tags_of(sid)],
                "writers": [{"id": i, "name": n} for i, n, r in PEOPLE if i in people_of(sid) and r == 3],
                "releaseYear": 2019 + sid % 6, "publicationStatus": status_of(sid), "seriesId": sid,
                "language": LANGUAGES.get(sid, ""),
            })
        if p == "/api/Series/series-detail":
            return self.send(200, detail_dto(g("seriesId")))
        if p == "/api/Series/chapter":
            # The word count the time-left estimate starts a book from. The EPUB's real text is about 48000 characters, i.e. roughly
            # 8000 words, so this count is a good deal too low - which is what lets the estimate learn how far counts can be off.
            return self.send(200, {"id": int(g("chapterId")), "pages": 8, "wordCount": 8000})
        if p == "/api/Reader/continue-point":
            return self.send(200, continue_point(g("seriesId")))
        if p == "/api/Reader/get-progress":
            cid = g("chapterId")
            s, v, _ = decode_chapter(cid)
            return self.send(200, {"volumeId": s * 100 + v, "chapterId": cid, "pageNum": PROGRESS.get(cid, 0),
                                   "seriesId": s, "libraryId": 1, "bookScrollId": SCROLL.get(cid)})
        if p == "/api/Reader/chapter-info":
            cid = g("chapterId")
            s, v, c = decode_chapter(cid)
            dims = [{"width": 1600 if is_wide(s, v, c, i) else 800, "height": 2400 if s == WEBTOON else 4000 if s == TALL_TEST else 1200, "pageNumber": i,
                     "fileName": page_name(i), "isWide": is_wide(s, v, c, i)} for i in range(pages_for(s))]
            return self.send(200, {
                "chapterNumber": str(v * CHAPS + c), "volumeNumber": str(v), "volumeId": s * 100 + v,
                "seriesName": SERIES_BY_ID[s]["name"], "seriesFormat": SERIES_BY_ID[s]["format"], "seriesId": s, "libraryId": SERIES_BY_ID[s]["libraryId"],
                "libraryType": {1: 0, 2: 1, 3: 2}[SERIES_BY_ID[s]["libraryId"]],
                "chapterTitle": "", "pages": pages_for(s), "fileName": f"v{v}.cbz", "isSpecial": False,
                "title": f"Chapter {v * CHAPS + c}", "pageDimensions": dims, "doublePairs": {},
            })
        if p == "/api/Image/series-cover":
            s = g("seriesId")
            return self.send(200, cover_png(s, SERIES_BY_ID[s]["name"]), "image/png")
        if p == "/api/Image/volume-cover":
            vid = g("volumeId")
            png = page_png(chapter_id(vid // 100, vid % 100, 1), 0) if PAGE_COVERS else cover_png(vid, f"Vol {vid % 100}")
            if BW_COVERS:
                import io
                from PIL import Image
                out = io.BytesIO()
                Image.open(io.BytesIO(png)).convert("L").save(out, "PNG")
                png = out.getvalue()
            return self.send(200, png, "image/png")
        if p == "/api/Image/chapter-cover":
            cid = g("chapterId")
            try:
                png = page_png(cid, 0) if PAGE_COVERS else cover_png(cid, f"Ch {cid % 100}")
            except Exception:
                png = cover_png(cid, f"Ch {cid % 100}")
            return self.send(200, png, "image/png")
        if p == "/api/Reader/pdf":
            return self.send(200, pdf_bytes(g("chapterId")), "application/pdf")
        m = re.fullmatch(r"/api/Book/(\d+)/book-page", p)
        if m:
            host = self.headers.get("Host", "10.0.2.2:5055")
            if decode_chapter(int(m.group(1)))[0] == STYLE_TEST:
                return self.send(200, style_test_html(int(m.group(1)), int(g("page")), host), "text/plain; charset=utf-8")
            return self.send(200, book_html(int(m.group(1)), g("page"), self.headers.get("Host", "10.0.2.2:5055")), "text/plain; charset=utf-8")
        m = re.fullmatch(r"/api/Book/(\d+)/chapters", p)
        if m and decode_chapter(int(m.group(1)))[0] == STYLE_TEST:
            return self.send(200, [{"title": t, "part": "", "page": i, "children": []} for i, t in enumerate(STYLE_TITLES)])
        if m:
            return self.send(200, [{"title": book_section_title(i), "part": "", "page": i, "children": []} for i in range(6)])
        m = re.fullmatch(r"/api/book/(\d+)/book-resources", p, re.I)
        if m and q.get("file", [""])[0].endswith(".ttf"):
            if not FONT_FILE:
                return self.send(404, "")
            with open(FONT_FILE, "rb") as f:
                return self.send(200, f.read(), "font/ttf")
        if m and q.get("file", [""])[0].endswith(".woff"):
            if not FONT_FILE:
                return self.send(404, "")
            with open(FONT_FILE, "rb") as f:
                return self.send(200, ttf_to_woff(f.read()), "font/woff")
        if m and q.get("file", [""])[0].endswith(".svg"):
            return self.send(200, SAMPLE_SVG, "image/svg+xml")
        if m:
            return self.send(200, cover_png(figure_seed(int(m.group(1)), self.path), "Figure", 900, 520), "image/png")
        if p == "/api/Reader/image":
            return self.send(200, page_png(g("chapterId"), g("page")), "image/png")
        self.send(404, "")


def page_name(i):
    return f"ch{i // INNER + 1:03d}_{i + 1:03d}.png" if INNER else f"{i}.png"


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=5055)
    ap.add_argument("--token-ttl", type=int, default=0)
    ap.add_argument("--showcase", action="store_true", help="serve original generated artwork and prose (for screenshots and recordings)")
    ap.add_argument("--loose", type=int, default=0, help="chapters that belong to no volume, listed twice like Kavita does")
    ap.add_argument("--page-covers", action="store_true", help="with --showcase, serve a manga page as each volume and chapter cover")
    ap.add_argument("--bw-covers", action="store_true", help="serve volume covers in grey, like a page of a manga")
    ap.add_argument("--title", action="append", default=[], metavar="ID=NAME", help="rename a series, for a title the real MangaDex knows")
    ap.add_argument("--chaps", type=int, default=0, help="files in each volume (default 2); 1 makes a volume one file, which shows the chapters inside it")
    ap.add_argument("--inner", type=int, default=0, help="name pages like ch001_001.png with a new chapter every N pages")
    ap.add_argument("--font", default="", help="a .ttf file to serve to the style test book as its embedded font")
    ap.add_argument("--delay", type=float, default=0.0, help="seconds to wait before serving each page / picture / PDF")
    args = ap.parse_args()
    Handler.ttl = args.token_ttl
    FONT_FILE = args.font
    LOOSE = args.loose
    INNER = args.inner
    BW_COVERS = args.bw_covers
    PAGE_COVERS = args.page_covers
    for item in args.title:
        sid, _, name = item.partition("=")
        SERIES_BY_ID[int(sid)].update({"name": name, "originalName": name, "localizedName": name, "sortName": name})
    if args.chaps:
        CHAPS = args.chaps
    if args.showcase:
        install_showcase()
    Handler.delay = args.delay
    print(f"fake kavita on :{args.port} (user demo/demo, api key {API_KEY}, ttl={args.token_ttl}s)", flush=True)
    ThreadingHTTPServer(("0.0.0.0", args.port), Handler).serve_forever()
