"""Keeps only exercise content. The book prints an answer guide after each lesson, which must never enter the graph."""

import re

from .common import normalize

LESSON = re.compile(r"^#\s+BÀI\s+(\d+)\s*[:.\-–]?\s*(.*)$", re.IGNORECASE)
GUIDE = re.compile(r"HƯỚNG\s+DẪN\s+(LÀM|GIẢI)", re.IGNORECASE)
GUIDE_TITLES = ("hướng dẫn làm bài tập", "hướng dẫn giải bài tập")


def exercise_content(pages):
    """
    pages: [(page_number, text)] in order. Returns {lesson_number: {"title", "pages": {page_number: text}}}.

    Fails closed: a line is kept only after a lesson heading and before the next answer-guide heading. A gap in the page
    numbers closes the current lesson, because the missing page may have started the answer guide.
    """
    lessons, current, previous = {}, None, None
    for number, text in pages:
        if previous is not None and number != previous + 1:
            current = None
        previous = number
        for line in text.splitlines():
            heading = LESSON.match(line.strip())
            if heading:
                current = int(heading.group(1))
                lessons.setdefault(current, {"title": heading.group(2).strip(" *"), "pages": {}})
            elif normalize(line).startswith(GUIDE_TITLES) or (
                    GUIDE.search(line) and (line.lstrip().startswith("#") or line.strip(" *").isupper())):
                current = None
            if current is not None:
                page_lines = lessons[current]["pages"]
                page_lines[number] = page_lines.get(number, "") + line + "\n"
    return lessons
