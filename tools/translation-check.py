#!/usr/bin/env python3
"""Offline string resource checks (Compose resources and Android-only res). Usage: py -I tools/translation-check.py [de pt-rBR ...].

CLDR cardinal categories for the shipped/planned languages are listed explicitly:
Portuguese (including Brazil), Spanish and French: one/many/other; German: one/other;
Indonesian: other; Turkish: one/other. Android accepts all six quantity names; older ICU
versions fall back to other when they do not select many. New locales must be
reviewed here rather than silently assuming English rules. Compose resource texts must not
use Android-only escapes, unindexed placeholders or double-quoted text. tools/check.ps1 runs
this check. No third-party packages.
"""

from collections import Counter
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
# Shared texts are Compose resources; app/src/main/res keeps the few Android-only ones
# (notifications, lock screen). Both trees use the same values-<qualifier> folders.
TREES = [ROOT / "shared/src/commonMain/composeResources", ROOT / "app/src/main/res"]
CATEGORIES = {
    "de": {"one", "other"}, "pt": {"one", "many", "other"},
    "es": {"one", "many", "other"}, "fr": {"one", "many", "other"},
    "id": {"other"}, "tr": {"one", "other"},
}
QUANTITIES = {"zero", "one", "two", "few", "many", "other"}
# java.util.Formatter, including indexed arguments, flags, width and date formats.
FORMAT = re.compile(r"%(?:\d+\$)?[-#+ 0,(<]*(?:\d+)?(?:\.\d+)?(?:[tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaA%n])")
BRAND = "Free\u2060Period"
COMPOSE = TREES[0]
# Compose resources decode only these escapes; Android's others (\' \" \@ \?) would show their backslash.
# Weblate and Android Studio write Android strings, so translations copied in must be checked for these forms.
COMPOSE_ESCAPE = re.compile(r"\\(?:u[0-9a-fA-F]{4}|[nt\\])")
# Compose resources insert only indexed %1$s / %1$d arguments; %d, %s or %.1f would show literally (iOS).
COMPOSE_ARGUMENT = re.compile(r"%\d+\$[sd]")


def placeholders(value):
    """Keep exact tokens and their multiplicity; indexed tokens may be reordered."""
    return Counter(FORMAT.findall(value))


def apostrophe_error(value):
    # Android accepts apostrophes inside double-quoted text or after an odd
    # number of backslashes. XML entities have already been decoded by ET.
    quoted = False
    escaped = False
    for char in value:
        if escaped:
            escaped = False
        elif char == "\\":
            escaped = True
        elif char == '"':
            quoted = not quoted
        elif char == "'" and not quoted:
            return True
    return False


def text_of(element):
    return "".join(element.itertext())


def read_resources(path, errors):
    try:
        # Parsing also rejects bare ampersands and malformed numeric entities.
        root = ET.parse(path).getroot()
    except (OSError, ET.ParseError) as exc:
        errors.append(f"{path}: {exc}")
        return {}
    if root.tag != "resources":
        errors.append(f"{path}: expected <resources> root")
    result = {}
    for node in root:
        if node.tag not in ("string", "plurals"):
            continue
        key = node.get("name")
        if not key or key in result:
            errors.append(f"{path}: missing or duplicate resource name {key!r}")
        result[key] = node
    return result


def compose_errors(value):
    """Android forms that Compose resources would show literally (Weblate writes Android strings)."""
    found = []
    rest = COMPOSE_ESCAPE.sub("", value)
    if "\\" in rest:
        found.append("Android escape (write ' and \" plainly; only \\n, \\t, \\uXXXX, \\\\ work)")
    if any(not COMPOSE_ARGUMENT.fullmatch(token) for token in FORMAT.findall(value)):
        found.append("unsupported placeholder (use %1$s / %1$d)")
    if len(value) > 1 and value.startswith('"') and value.endswith('"'):
        found.append("Android double-quoted text (Compose keeps the quotes)")
    return found


def check_text(source, target, label, errors, warnings, compose=False):
    if placeholders(source) != placeholders(target):
        errors.append(f"{label}: placeholders differ from EN")
    if compose:
        errors.extend(f"{label}: {problem}" for problem in compose_errors(target))
    elif apostrophe_error(target):
        errors.append(f"{label}: unescaped apostrophe")
    if source.count(BRAND) != target.count(BRAND):
        errors.append(f"{label}: keep Free&#8288;Period and its word joiner")
    # Soft hyphens and Android escape sequences do not occupy extra display space.
    def display_length(value):
        return len(re.sub(r"\\(.)", r"\1", value).replace("\u00ad", ""))
    original = display_length(source)
    if original and display_length(target) > 1.6 * original:
        warnings.append(f"{label}: length {display_length(target) / original:.2f} x EN")


def check_locale(locale, sources, errors, warnings):
    if not re.fullmatch(r"[a-z]{2,3}(?:-r[A-Z]{2}|-[A-Za-z0-9+]+)?", locale):
        errors.append(f"Invalid locale qualifier: {locale!r}")
        return
    # Android uses the legacy resource qualifier in for Indonesian (BCP-47 id).
    language = locale.split("-")[0]
    categories = CATEGORIES.get("id" if language == "in" else language)
    if categories is None:
        errors.append(f"{locale}: add reviewed CLDR cardinal categories to CATEGORIES")
    strings = plurals = 0
    # Each tree is checked on its own: a key present in both (lock, reminder texts) must be translated in both,
    # since Android reads only app/src/main/res and iOS only the Compose resources.
    for tree, source in sources.items():
        compose = tree == COMPOSE
        where = "" if compose else " (Android res)"
        target = read_resources(tree / f"values-{locale}" / "strings.xml", errors)
        expected = {k: v for k, v in source.items() if v.get("translatable") != "false"}
        for key in sorted(expected.keys() - target.keys()):
            errors.append(f"{locale}/{key}{where}: missing key")
        for key in sorted(target.keys() - expected.keys()):
            reason = "non-translatable key must not appear" if key in source else "extra key"
            errors.append(f"{locale}/{key}{where}: {reason}")
        for key in expected.keys() & target.keys():
            original, translated = expected[key], target[key]
            label = f"{locale}/{key}{where}"
            if translated.get("translatable") == "false":
                errors.append(f"{label}: translation must not be marked non-translatable")
            if original.tag != translated.tag:
                errors.append(f"{label}: resource type differs from EN")
                continue
            if original.tag == "string":
                check_text(text_of(original), text_of(translated), label, errors, warnings, compose)
                continue
            items = {}
            for item in translated:
                quantity = item.get("quantity")
                if item.tag != "item" or quantity not in QUANTITIES or quantity in items:
                    errors.append(f"{label}: invalid or duplicate plural item {quantity!r}")
                items[quantity] = item
            for quantity in sorted((categories or {"other"}) - items.keys()):
                errors.append(f"{label}: missing plural category {quantity}")
            originals = {i.get("quantity"): i for i in original}
            for quantity, item in items.items():
                # Target-only categories (pt many) use the EN other contract.
                reference = originals.get(quantity, originals.get("other"))
                if reference is not None:
                    check_text(text_of(reference), text_of(item), f"{label}[{quantity}]", errors, warnings, compose)
        strings += sum(n.tag == "string" for n in target.values())
        plurals += sum(n.tag == "plurals" for n in target.values())
    print(f"{locale}: {strings} strings, {plurals} plurals")


def main(args):
    errors, warnings = [], []
    sources = {tree: read_resources(tree / "values/strings.xml", errors) for tree in TREES}
    android = sources[TREES[1]]
    for key, node in sources[COMPOSE].items():
        # app_name, lock and reminder texts exist in both trees on purpose (Android res, iOS Compose resources).
        if key in android and ET.tostring(android[key]) != ET.tostring(node):
            errors.append(f"{key}: differs between resource trees")
        for element in [node] if node.tag == "string" else list(node):
            errors.extend(f"en/{key}: {problem}" for problem in compose_errors(text_of(element)))
    locales = args or sorted({p.parent.name[7:] for tree in TREES for p in tree.glob("values-*/strings.xml")})
    for locale in locales:
        check_locale(locale, sources, errors, warnings)
    for warning in sorted(warnings):
        print(f"WARN: {warning}")
    for error in sorted(errors):
        print(f"ERROR: {error}")
    print(f"{len(errors)} errors, {len(warnings)} length warnings; {len(locales)} locales checked")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
