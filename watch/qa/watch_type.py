"""Build the four offline typefaces. Run with Python 3, fontTools and pinned Google Fonts sources."""
import argparse
import hashlib
import re
import urllib.request
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parents[1] / "src/main"
DEST = ROOT / "assets/type"
REV = "d50d12f162efc7bde4ce60f64b03949c56c9f317"
SOURCES = {
    "notosanssc": ("NotoSansSC%5Bwght%5D.ttf",
                   "a3041811a78c361b1de50f953c805e0244951c21c5bd412f7232ef0d899af0da",
                   "1c05c68c34f9708415aada51f17e1b0092d2cea709bf4a94cd38114f9e73d7d9"),
    "notoserifsc": ("NotoSerifSC%5Bwght%5D.ttf",
                    "050080d9255a86808f2945bffac582b31ef32bc36411ce29563b4961670c66f9",
                    "5e0da210fb04058a8c0087985d2d456b931c2579811a49655721d3cf0c36b6d6"),
    "zcoolqingkehuangyou": ("ZCOOLQingKeHuangYou-Regular.ttf",
                            "54f0c0df4308cd74cd0f2fd3494ae054dbc4a1fd6fa7d71f4807eb4cdd8b4136",
                            "f1bce31b817dee01c1e4ef8bc45d8ecb95f01f4abbf0a985007cb3cd0fd8123d"),
}


def source(cache, family, license_file=False):
    name, digest, license_digest = SOURCES[family]
    if license_file:
        name, digest = "OFL.txt", license_digest
    local = cache / (family + ("-OFL.txt" if license_file else ".ttf"))
    if not local.exists():
        url = f"https://raw.githubusercontent.com/google/fonts/{REV}/ofl/{family}/{name}"
        with urllib.request.urlopen(url, timeout=90) as response:
            local.write_bytes(response.read())
    if hashlib.sha256(local.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Unexpected source file {local}")
    return local


def characters(display_only):
    # The display face is used for short UI labels. Reading faces also cover GB 2312 level one.
    chars = set("".join(chr(n) for n in range(32, 127)) + "、。·？！「」『』，．—…（）：％＋－《》〈〉“”‘’；～")
    for directory, pattern in (("java", "*.java"), ("res/values", "*.xml")):
        for path in (ROOT / directory).rglob(pattern):
            chars.update(re.findall(r"[\u3400-\u9fff]", path.read_text(encoding="utf-8")))
    if not display_only:
        for high in range(0xB0, 0xD8):
            for low in range(0xA1, 0xFF):
                chars.update(bytes((high, low)).decode("gb2312", errors="ignore"))
    return "".join(sorted(chars))


def build(cache, family, name, weight):
    face = TTFont(source(cache, family), recalcTimestamp=False)
    options = subset.Options()
    options.hinting = False
    options.layout_features = ["kern", "liga", "ccmp"]
    small = subset.Subsetter(options=options)
    small.populate(text=characters(weight is None))
    small.subset(face)
    if weight is not None:
        instantiateVariableFont(face, {"wght": weight}, inplace=True)
    # Give every modified subset a new family name. Keep the source copyright and license.
    title = "ChatAir " + name.capitalize()
    for record in list(face["name"].names):
        if record.nameID in (1, 2, 3, 4, 6, 16, 17):
            value = "Regular" if record.nameID in (2, 17) else title
            record.string = (value.replace(" ", "") if record.nameID == 6 else value).encode(record.getEncoding())
    # Use a shared baseline at 1000 UPM. Preserve the original ink bounds for fallback scripts.
    assert face["head"].unitsPerEm == 1000
    hhea, os2 = face["hhea"], face["OS/2"]
    hhea.ascent = os2.sTypoAscender = 948
    hhea.descent = os2.sTypoDescender = -232
    hhea.lineGap = os2.sTypoLineGap = 0
    os2.usWeightClass = 400  # Each subset is the normal cut of an independent Android family.
    target = DEST / (name + ".ttf")
    face.save(target)
    print(name, len(face.getBestCmap()), target.stat().st_size, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cache", type=Path)
    args = parser.parse_args()
    args.cache.mkdir(exist_ok=True, parents=True)
    DEST.mkdir(exist_ok=True, parents=True)
    for family in SOURCES:
        license_path = source(args.cache, family, True)
        (DEST / license_path.name).write_bytes(license_path.read_bytes())
    build(args.cache, "notosanssc", "obsidian", 550)
    build(args.cache, "notosanssc", "snow", 425)
    build(args.cache, "zcoolqingkehuangyou", "radio", None)
    build(args.cache, "notoserifsc", "ember", 585)
