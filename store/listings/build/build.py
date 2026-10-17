# -*- coding: utf-8 -*-
"""Generate one copy-paste Markdown file per Play Console language and validate
Play's character limits (title 30, short 80, full 4000, what's new 500).

Run:  python build.py
"""
import importlib.util
import pathlib
import sys

HERE = pathlib.Path(__file__).parent
OUT = HERE.parent  # store/listings

LIMITS = {"short": 80, "full": 4000, "whats_new": 500}
TITLE = "LocalSend Plus"
BATCHES = ["data_a", "data_b", "data_c", "data_d", "data_e", "data_f"]

# Output file name per locale, matching the language codes Play Console shows.
# Locales not listed here already use their Play code (pt-BR, zh-CN, zh-TW) or
# a plain ISO code that Play also shows as-is (ar, be, ca, et, fa, hr, id, lt,
# lv, ms, ro, sk, sl, sr, th, uk, vi).
PLAY_CODE = {
    "bn": "bn-BD",
    "cs": "cs-CZ",
    "da": "da-DK",
    "de": "de-DE",
    "el": "el-GR",
    "es": "es-ES",
    "fi": "fi-FI",
    "fr": "fr-FR",
    "gl": "gl-ES",
    "he": "he-IL",
    "hi": "hi-IN",
    "hu": "hu-HU",
    "it": "it-IT",
    "ja": "ja-JP",
    "ko": "ko-KR",
    "mk": "mk-MK",
    "nb": "nb-NO",
    "nl": "nl-NL",
    "pl": "pl-PL",
    "pt": "pt-PT",
    "ru": "ru-RU",
    "sv": "sv-SE",
    "tr": "tr-TR",
}


def load(name):
    spec = importlib.util.spec_from_file_location(name, HERE / f"{name}.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.DATA


def render(code, d):
    return f"""# {TITLE} — {d['name']} ({code})

Play Console → Grow → Store presence → Main store listing → manage translations → **{code}**.
Copy each block below into the matching field.

## Title (30 max) — {len(TITLE)} chars

```
{TITLE}
```

## Short description (80 max) — {len(d['short'])} chars

```
{d['short']}
```

## Full description (4000 max) — {len(d['full'])} chars

```
{d['full']}
```

## What's new (500 max) — {len(d['whats_new'])} chars

```
{d['whats_new']}
```
"""


def main():
    data = {}
    for batch in BATCHES:
        path = HERE / f"{batch}.py"
        if not path.exists():
            continue
        for k, v in load(batch).items():
            data[k] = v

    problems = []
    for code, d in sorted(data.items()):
        play = PLAY_CODE.get(code, code)
        for field, limit in LIMITS.items():
            n = len(d[field])
            if n > limit:
                problems.append(f"{play} {field}: {n} > {limit}")
        (OUT / f"{play}.md").write_text(render(play, d), encoding="utf-8")

    print(f"{len(data)} locales written to {OUT}")
    for code, d in sorted(data.items()):
        print(
            f"  {PLAY_CODE.get(code, code):6} short {len(d['short']):3}/80   "
            f"full {len(d['full']):4}/4000   new {len(d['whats_new']):3}/500"
        )
    if problems:
        print("\nPROBLEMS:")
        for p in problems:
            print(" ", p)
        sys.exit(1)
    print("All lengths within Play limits.")


if __name__ == "__main__":
    main()
