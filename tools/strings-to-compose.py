#!/usr/bin/env python3
"""One-time move of app strings, drawables and fonts into Compose Multiplatform resources.

Usage: py -I tools/strings-to-compose.py

- app/src/main/res/values*/strings.xml -> shared/src/commonMain/composeResources/values*/strings.xml.
  Strings that Android-only APIs read (manifest label, notifications, biometric prompt) stay in the Android
  files; ANDROID_AND_COMPOSE ones are kept in both. Text is rewritten so Compose decodes it exactly like
  Android did: Compose knows only the \\n, \\t, \\uXXXX and \\\\ escapes and only indexed %1$s/%1$d arguments.
- app/src/main/res/drawable/*.xml (except launcher and notification icons) and res/font/* move to
  composeResources/drawable and composeResources/font (@android:color/transparent becomes #00000000).
- Kotlin sources in app/src: R.string/R.plurals/R.drawable/R.font references to moved resources become Res.*,
  Android resource functions become their Compose Multiplatform counterparts.
The script checks that every moved string decodes to the same text under both rules before writing.
"""

from pathlib import Path
import re
import shutil
import sys

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
TARGET = ROOT / "shared/src/commonMain/composeResources"
SOURCES = [ROOT / "app/src" / s for s in ("main", "play", "fdroid", "test")]

# Read by Android-only APIs: the manifest label, notifications (channel and texts), the biometric prompt.
ANDROID_ONLY = {
    "reminder_channel", "reminder_daily", "reminder_general", "reminder_period_neutral", "reminder_title",
    "reminder_period_explicit", "unlock", "locked_message", "lock_auth_error",
}
# Also shown in shared Compose UI.
ANDROID_AND_COMPOSE = {"app_name", "lock_unavailable"}
# Launcher and notification icons are Android resources.
ANDROID_DRAWABLES = {"ic_launcher_foreground", "ic_notification"}
# Kotlin files that read the Android-only strings through Android APIs.
ANDROID_STRING_FILES = {"MainActivity.kt", "Notifications.kt", "LockedScreen.kt", "NotificationsTest.kt"}

ENTRY = re.compile(r'(?P<indent>[ \t]*)<(?P<tag>string|plurals)\s+name="(?P<name>[^"]+)"[^>]*>.*?</(?P=tag)>\n', re.S)
TEXT = re.compile(r"(<(?:string|item)[^>]*>)(.*?)(</(?:string|item)>)", re.S)
FORMAT = re.compile(r"%(\d+\$)?([sd])")


def android_decode(text):
    """Android's runtime value for the escapes used in these files."""
    out, i = [], 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            n = text[i + 1]
            if n == "u":
                out.append(chr(int(text[i + 2:i + 6], 16)))
                i += 6
                continue
            out.append({"n": "\n", "t": "\t"}.get(n, n))
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def compose_decode(text):
    """Compose Multiplatform's handleSpecialCharacters (1.9.3)."""
    text = re.sub(r"\\u[a-fA-F\d]{4}|\\n|\\t", lambda m: {"\\n": "\n", "\\t": "\t"}.get(m.group(), None)
                  or chr(int(m.group()[2:], 16)), text)
    return text.replace("\\\\", "\\")


def to_compose(text):
    if re.search(r"\\[^nut\\']", text):
        sys.exit(f"unhandled escape in: {text}")
    converted = text.replace("\\'", "'")
    tokens = FORMAT.findall(converted)
    if any(not index for index, _ in tokens):
        if len(tokens) != 1:
            sys.exit(f"several unindexed arguments in: {text}")
        converted = FORMAT.sub(lambda m: f"%1${m.group(2)}", converted)
    if compose_decode(converted).replace("%1$d", "%d") != android_decode(text).replace("%1$d", "%d"):
        sys.exit(f"decoding differs: {text}")
    return converted


def split_strings(path):
    raw = path.read_text(encoding="utf-8")
    android, compose = raw, raw
    for match in ENTRY.finditer(raw):
        name = match.group("name")
        if name in ANDROID_ONLY:
            compose = compose.replace(match.group(0), "", 1)
        elif name not in ANDROID_AND_COMPOSE:
            android = android.replace(match.group(0), "", 1)
    compose = TEXT.sub(lambda m: m.group(1) + to_compose(m.group(2)) + m.group(3), compose)
    return android, compose


def move_strings():
    for folder in sorted(RES.glob("values*")):
        source = folder / "strings.xml"
        if not source.exists():
            continue
        android, compose = split_strings(source)
        target = TARGET / folder.name / "strings.xml"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(compose, encoding="utf-8", newline="\n")
        source.write_text(android, encoding="utf-8", newline="\n")


def move_files():
    moved = {"drawable": set(), "font": set()}
    for kind in moved:
        (TARGET / kind).mkdir(parents=True, exist_ok=True)
        for file in sorted((RES / kind).iterdir()):
            if file.stem in ANDROID_DRAWABLES:
                continue
            shutil.move(str(file), TARGET / kind / file.name)
            if kind == "drawable":
                # The Compose vector parser reads colours only as literals, not Android resource references.
                moved_file = TARGET / kind / file.name
                text = moved_file.read_text(encoding="utf-8")
                moved_file.write_text(text.replace('"@android:color/transparent"', '"#00000000"'), encoding="utf-8", newline="\n")
            moved[kind].add(file.stem)
    return moved


IMPORTS = {
    "androidx.compose.ui.res.stringResource": "org.jetbrains.compose.resources.stringResource",
    "androidx.compose.ui.res.pluralStringResource": "org.jetbrains.compose.resources.pluralStringResource",
    "androidx.compose.ui.res.painterResource": "org.jetbrains.compose.resources.painterResource",
    "androidx.compose.ui.res.vectorResource": "org.jetbrains.compose.resources.vectorResource",
}


def rewrite_kotlin(moved):
    for base in SOURCES:
        for file in base.rglob("*.kt"):
            text = original = file.read_text(encoding="utf-8")
            android_strings = file.name in ANDROID_STRING_FILES

            def ref(m):
                kind, name = m.group(1), m.group(2)
                if kind in ("string", "plurals"):
                    if android_strings and (name in ANDROID_ONLY or name in ANDROID_AND_COMPOSE):
                        return m.group(0)
                    if name in ANDROID_ONLY:
                        return m.group(0)
                elif name not in moved[kind]:
                    return m.group(0)
                return f"Res.{kind}.{name}"

            text = re.sub(r"(?<![\w.])(?:org\.freeperiod\.app\.)?R\.(string|plurals|drawable|font)\.([A-Za-z0-9_]+)", ref, text)
            if text == original:
                continue
            if not android_strings:
                for old, new in IMPORTS.items():
                    text = text.replace(f"import {old}\n", f"import {new}\n")
            if "import org.freeperiod.shared.resources.*" not in text:
                text = re.sub(r"^(package [^\n]+\n\n)", r"\1import org.freeperiod.shared.resources.*\n", text, count=1, flags=re.M)
            # Context.getString / Resources.getQuantityString overloads for Compose resources (Android-only code, tests).
            for helper in ("getString", "getQuantityString"):
                if re.search(rf"\.{helper}\(", text) and f"import org.freeperiod.shared.{helper}\n" not in text:
                    text = text.replace("import org.freeperiod.shared.resources.*\n",
                                        f"import org.freeperiod.shared.resources.*\nimport org.freeperiod.shared.{helper}\n", 1)
            if not re.search(r"(?<![\w.])R\.", text):
                text = re.sub(r"^import org\.freeperiod\.app\.R\n", "", text, flags=re.M)
            file.write_text(text, encoding="utf-8", newline="\n")


def main():
    if TARGET.exists():
        sys.exit(f"{TARGET} exists already")
    move_strings()
    moved = move_files()
    rewrite_kotlin(moved)


if __name__ == "__main__":
    main()
