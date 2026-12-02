#!/usr/bin/env python3
"""How far each translation of Klover's text has got, and a way to start a new one.

    python tools/translation_status.py            how much of the text each language has
    python tools/translation_status.py ro         the strings that are still missing or still in English for Romanian
    python tools/translation_status.py --init ro  start values-ro with a copy of the English files to translate
    python tools/translation_status.py --sync ro  add the English texts that values-ro does not have yet (new ones, after the
                                                  English text grew), and list the ones that are no longer in English
    python tools/translation_status.py --sync ro --prune   also remove those
    python tools/translation_status.py --readme   write each language's percentage into the table in README.md

A text that is the same in a language because that is the right word there (a name, "Standard", "Server") is listed in
tools/translation_same/<code>.txt, one name per line, and then counts as translated.

The English text is app/src/main/res/values/strings*.xml. A language is a folder next to it, values-ro for Romanian, with
files of the same names. The unit tests (TranslationsTest) check what a translation has, for instance that a text keeps its
%1$s and %d, and that Romanian plurals have the "few" form.
"""
import re
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res"
FILES = "strings*.xml"
# strings that are the same in every language (names, symbols) and so are not "left in English"
SAME = re.compile(r"^[\W\d_]*$|^Klover$|^Kavita$|^MangaDex$|^OK$")


def load(folder):
    found = {}
    for f in sorted(folder.glob(FILES)):
        for node in ET.parse(f).getroot():
            if node.get("translatable") == "false":
                continue
            name = node.get("name")
            if node.tag == "string":
                found[name] = ("".join(node.itertext()).strip(),)
            elif node.tag == "plurals":
                found[name] = tuple("".join(i.itertext()).strip() for i in node.findall("item"))
    return found


SAME_DIR = Path(__file__).resolve().parent / "translation_same"


def same_on_purpose(code):
    """The names of the texts a language keeps the same as English on purpose (tools/translation_same/<code>.txt)."""
    path = SAME_DIR / (code + ".txt")
    if not path.is_file():
        return set()
    lines = (line.split("#")[0].strip() for line in path.read_text(encoding="utf-8").splitlines())
    return {line for line in lines if line}


def still_english(folder, english, mine):
    """The texts a language has but has left as the English ones, unless it keeps them that way on purpose."""
    on_purpose = same_on_purpose(folder.name.removeprefix("values-"))
    return [n for n in mine if n in english and mine[n] == english[n] and n not in on_purpose
            and not all(SAME.match(t) for t in english[n])]


def languages():
    return sorted(p for p in RES.glob("values-*") if re.fullmatch(r"values-[a-z]{2,3}(-r[A-Z]{2})?", p.name))


def report(folder, detail):
    english = load(RES / "values")
    mine = load(folder)
    missing = [n for n in english if n not in mine]
    same = still_english(folder, english, mine)
    extra = [n for n in mine if n not in english]
    done = len(english) - len(missing) - len(same)
    print("%-12s %4d of %d translated (%d%%)  missing %d, still English %d, not in English %d" % (
        folder.name, done, len(english), 100 * done // len(english), len(missing), len(same), len(extra)))
    if detail:
        for title, names in (("missing", missing), ("still the same as English", same), ("not in the English text (remove)", extra)):
            if names:
                print("\n%s (%d):" % (title, len(names)))
                for n in names:
                    print("  " + n + ("   " + english[n][0][:70] if n in english and title != "not in the English text (remove)" else ""))


def init(code):
    target = RES / ("values-" + code)
    if target.exists():
        sys.exit("%s already exists; nothing was changed" % target)
    target.mkdir()
    for f in sorted((RES / "values").glob(FILES)):
        shutil.copy(f, target / f.name)
    print("Copied the English files to %s. Translate the text between the tags, leave the names and the %%1$s, %%d and \\n parts "
          "as they are, then run this script again to see what is left." % target)


# one <string> or <plurals> element as written in the file, with its name
ELEMENT = re.compile(r"[ \t]*<(string|plurals)\b([^>]*)>.*?</\1>[ \t]*\n?", re.S)
NAME = re.compile(r'name="([^"]+)"')


def elements(text):
    """(name, raw text, translatable) of every string and plural in a resource file, in order."""
    found = []
    for m in ELEMENT.finditer(text):
        name = NAME.search(m.group(2))
        if name:
            found.append((name.group(1), m.group(0), 'translatable="false"' not in m.group(2)))
    return found


def read(path):
    """The text of a file and the line ending it uses, with the endings made plain."""
    raw = path.read_bytes().decode("utf-8")
    return raw.replace("\r\n", "\n"), "\r\n" if "\r\n" in raw else "\n"


def write(path, text, newline):
    path.write_bytes(text.replace("\n", newline).encode("utf-8"))


def sync(code, prune):
    """Adds what English has and the language lacks, as English text to translate; nothing translated is changed."""
    target = RES / ("values-" + code)
    if not target.is_dir():
        sys.exit("there is no %s yet; start it with --init %s" % (target.name, code))
    added, gone = [], []
    for english_file in sorted((RES / "values").glob(FILES)):
        english_text, _ = read(english_file)
        mine_file = target / english_file.name
        if not mine_file.exists():
            shutil.copy(english_file, mine_file)
            added += [n for n, _, tr in elements(english_text) if tr]
            continue
        mine_text, newline = read(mine_file)
        have = {n for n, _, _ in elements(mine_text)}
        wanted = {n for n, _, tr in elements(english_text) if tr}
        new = [raw if raw.endswith("\n") else raw + "\n" for n, raw, tr in elements(english_text) if tr and n not in have]
        if new:
            at = mine_text.rindex("</resources>")
            mine_text = mine_text[:at].rstrip("\n") + "\n" + "".join(new) + mine_text[at:]
            added += [n for n, _, tr in elements(english_text) if tr and n not in have]
        # texts the language has that English no longer has (renamed or removed)
        for n, raw, _ in elements(mine_text):
            if n not in wanted:
                gone.append(n)
                if prune:
                    mine_text = mine_text.replace(raw, "", 1)
        if new or (prune and gone):
            write(mine_file, mine_text, newline)
    print("%s: added %d text(s) to translate%s" % (target.name, len(added), "" if not added else ":"))
    for n in added:
        print("  + " + n)
    if gone:
        print("%d text(s) are not in the English text any more%s:" % (len(gone), " and were removed" if prune else " (use --prune to remove them)"))
        for n in gone:
            print("  - " + n)
    if not added and not gone:
        print("nothing to do: it has every text English has")
    elif added:
        print("The new texts are English until you translate them; python tools/translation_status.py %s lists them." % code)


# languages by their code, for the table in the README; one that is not here is shown by its code
NAMES = {"ro": "Romanian", "de": "German", "fr": "French", "es": "Spanish", "it": "Italian", "pt": "Portuguese",
         "nl": "Dutch", "pl": "Polish", "cs": "Czech", "sv": "Swedish", "da": "Danish", "hu": "Hungarian", "tr": "Turkish",
         "ru": "Russian", "uk": "Ukrainian", "ja": "Japanese", "ko": "Korean", "zh": "Chinese"}
TABLE = re.compile(r"(<!-- translations:start -->\n).*?(<!-- translations:end -->)", re.S)


def counts(folder):
    english = load(RES / "values")
    mine = load(folder)
    same = still_english(folder, english, mine)
    done = len(english) - len([n for n in english if n not in mine]) - len(same)
    return done, len(english)


def readme():
    """Writes the percentage of each language into the table between the markers in README.md."""
    path = RES.parent.parent.parent.parent / "README.md"
    raw = path.read_bytes().decode("utf-8")
    newline = "\r\n" if "\r\n" in raw else "\n"
    text = raw.replace("\r\n", "\n")
    if not TABLE.search(text):
        sys.exit("README.md has no <!-- translations:start --> ... <!-- translations:end --> table to update")
    rows = ["| Language | Translated |", "|---|---|", "| English | 100% (the original) |"]
    for folder in languages():
        code = folder.name.removeprefix("values-")
        done, total = counts(folder)
        rows.append("| %s | %d%% (%d of %d texts) |" % (NAMES.get(code, code), 100 * done // total, done, total))
    table = "\n".join(rows) + "\n\nThe rest of a language is shown in English. This table is written by `python tools/translation_status.py --readme`.\n"
    text = TABLE.sub(lambda m: m.group(1) + table + m.group(2), text, count=1)
    path.write_bytes(text.replace("\n", newline).encode("utf-8"))
    print("README.md table updated")


def main():
    # a Windows console is not UTF-8 by default and the texts have symbols in them
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    args = sys.argv[1:]
    if args[:1] == ["--init"] and len(args) == 2:
        init(args[1])
    elif args == ["--readme"]:
        readme()
    elif args[:1] == ["--sync"] and len(args) in (2, 3) and (len(args) == 2 or args[2] == "--prune"):
        sync(args[1], len(args) == 3)
    elif len(args) == 1 and not args[0].startswith("-"):
        folder = RES / ("values-" + args[0])
        if not folder.is_dir():
            sys.exit("there is no %s yet; start it with --init %s" % (folder.name, args[0]))
        report(folder, True)
    elif not args:
        langs = languages()
        if not langs:
            print("No translations yet: the app is in English only. Start one with: python tools/translation_status.py --init ro")
        for folder in langs:
            report(folder, False)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
