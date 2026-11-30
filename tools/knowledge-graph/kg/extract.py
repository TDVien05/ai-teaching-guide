"""Step 2: extract texts and exercises from each lesson, then keep only what the transcription supports."""

import json
import re

from .common import DATA_DIR, LlmClient, LlmError, load_prompt, normalize, write_json
from .sections import exercise_content
from .taxonomy import GENRES, SECTIONS, SKILLS
from .transcribe import page_file

MAX_QUOTE_CHARS = 240


def validate(raw, lesson_pages):
    """
    raw: parsed model reply. lesson_pages: {page_number: exercise text}. Returns (texts, exercises, problems).
    Items without a verifiable quote are dropped. Unknown skills, genres, links and concepts are removed.
    """
    texts, exercises, problems = [], [], []
    pages = {number: normalize(text) for number, text in lesson_pages.items()}
    whole = " ".join(pages[n] for n in sorted(pages))

    def supported(item, label):
        if str(item.get("page")).isdecimal():
            item["page"] = int(item["page"])
        quote, page = item.get("quote"), item.get("page")
        if isinstance(quote, str) and len(quote) > MAX_QUOTE_CHARS:
            # A shorter beginning of a real quote is still a real quote.
            quote = item["quote"] = quote[:MAX_QUOTE_CHARS].rsplit(" ", 1)[0]
        if not isinstance(quote, str) or not normalize(quote):
            problems.append(f"{label}: missing quote")
        elif page not in pages or normalize(quote) not in pages[page]:
            problems.append(f"{label}: quote not found on page {page}")
        else:
            return True
        return False

    def in_lesson(value):
        return isinstance(value, str) and bool(normalize(value)) and normalize(value) in whole

    text_keys = set()
    for item in raw.get("texts") or []:
        label = f"text {item.get('key')}"
        if not item.get("key") or item["key"] in text_keys or not in_lesson(item.get("title")):
            problems.append(f"{label}: missing or duplicate key, or title not in the lesson")
            continue
        if not supported(item, label):
            continue
        genre = item.get("genre")
        if genre is not None and genre not in GENRES:
            problems.append(f"{label}: unknown genre removed")
            genre = None
        author = item.get("author")
        if author is not None and not in_lesson(author):
            problems.append(f"{label}: author not in the lesson, removed")
            author = None
        text_keys.add(item["key"])
        texts.append({"key": item["key"], "title": item["title"].strip(), "author": author, "genre": genre,
                      "page": item["page"], "quote": item["quote"]})

    seen = {}
    for item in raw.get("exercises") or []:
        # An exercise without a printed number is number 1.
        section, number = item.get("section"), str(item.get("number") or "1").strip()
        label = f"exercise {section}/{number}"
        if section not in SECTIONS or not re.fullmatch(r"\d{1,2}", number):
            problems.append(f"{label}: unknown section or bad number")
            continue
        if not supported(item, label):
            continue
        skills = [s for s in item.get("skills") or [] if s in SKILLS]
        about = [k for k in item.get("about_texts") or [] if k in text_keys]
        concepts = [c.strip() for c in item.get("concepts") or [] if in_lesson(c)]
        for name, before, after in (("skill", item.get("skills"), skills), ("text link", item.get("about_texts"), about),
                                    ("concept", item.get("concepts"), concepts)):
            if len(before or []) != len(after):
                problems.append(f"{label}: unsupported {name} removed")
        first = seen.get((section, int(number)))
        if first is not None:
            # The model sometimes returns the sub-questions (a, b, c) of one exercise separately: merge their labels.
            for key, values in (("skills", skills), ("about_texts", about), ("concepts", concepts)):
                first[key] = list(dict.fromkeys(first[key] + values))
            continue
        seen[(section, int(number))] = {"section": section, "number": int(number), "page": item["page"],
                                        "quote": item["quote"], "skills": skills, "about_texts": about,
                                        "concepts": concepts}
        exercises.append(seen[(section, int(number))])
    return texts, exercises, problems


def parse_reply(reply):
    start, end = reply.find("{"), reply.rfind("}")
    value = json.loads(reply[start:end + 1]) if start >= 0 and end > start else None
    if not isinstance(value, dict):
        raise ValueError("The reply is not a JSON object.")
    for key in ("texts", "exercises"):
        items = value.get(key, [])
        if not isinstance(items, list) or not all(isinstance(item, dict) for item in items):
            raise ValueError(f"'{key}' is not a list of objects.")
    return value


def run(pages):
    version, prompt = load_prompt("extract-lesson")
    prompt = (prompt
              .replace("{{SKILLS}}", "\n".join(f"- {code}: {name}" for code, name in SKILLS.items()))
              .replace("{{GENRES}}", ", ".join(GENRES))
              .replace("{{SECTIONS}}", ", ".join(f"{code} ({name})" for code, name in SECTIONS.items())))
    missing = [n for n in pages if not page_file(n).exists()]
    if missing:
        raise SystemExit(f"Transcribe these pages first: {missing}")
    transcribed = [(n, json.loads(page_file(n).read_text(encoding="utf-8"))["text"]) for n in pages]
    lessons = exercise_content(transcribed)
    if not lessons:
        raise SystemExit("No lesson heading found. The page range must include the first page of a lesson.")
    client = LlmClient()
    result = {"model": client.model, "prompt_version": version, "source_pages": pages, "lessons": []}
    total_cost = 0.0
    for number, lesson in sorted(lessons.items()):
        document = "\n".join(f"<trang so=\"{n}\">\n{text}</trang>" for n, text in sorted(lesson["pages"].items()))
        try:
            reply, usage = client.chat(
                [{"role": "system", "content": prompt}, {"role": "user", "content": document}], max_tokens=8000)
            raw = parse_reply(reply)
        except (LlmError, ValueError) as error:
            raise SystemExit(f"Lesson {number} failed: {error}")
        texts, exercises, problems = validate(raw, lesson["pages"])
        total_cost += float(usage.get("cost") or 0)
        first_page = min(lesson["pages"])
        result["lessons"].append({"number": number, "title": lesson["title"], "page": first_page, "texts": texts,
                                  "exercises": exercises, "problems": problems})
        print(f"lesson {number}: {len(texts)} texts, {len(exercises)} exercises, {len(problems)} problems, "
              f"cost ${usage.get('cost')}")
        for problem in problems:
            print(f"  - {problem}")
    write_json(DATA_DIR / "extraction.json", result)
    print(f"Cost of this run: ${total_cost:.6f}")
