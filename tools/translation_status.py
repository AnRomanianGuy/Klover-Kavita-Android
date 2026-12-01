#!/usr/bin/env python3
"""How far each translation of Klover's text has got, and a way to start a new one.

    python tools/translation_status.py            how much of the text each language has
    python tools/translation_status.py ro         the strings that are still missing or still in English for Romanian
    python tools/translation_status.py --init ro  start values-ro with a copy of the English files to translate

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


def languages():
    return sorted(p for p in RES.glob("values-*") if re.fullmatch(r"values-[a-z]{2,3}(-r[A-Z]{2})?", p.name))


def report(folder, detail):
    english = load(RES / "values")
    mine = load(folder)
    missing = [n for n in english if n not in mine]
    same = [n for n in mine if n in english and mine[n] == english[n] and not all(SAME.match(t) for t in english[n])]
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


def main():
    # a Windows console is not UTF-8 by default and the texts have symbols in them
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    args = sys.argv[1:]
    if args[:1] == ["--init"] and len(args) == 2:
        init(args[1])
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
