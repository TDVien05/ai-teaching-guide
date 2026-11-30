"""Offline tests with self-written sample content. Run: python -m unittest discover -s tests"""

import unittest

from kg.common import normalize, parse_pages
from kg.extract import parse_reply, validate
from kg.load import build_rows
from kg.sections import exercise_content

PAGES = [
    (1, "MỤC LỤC\nBài 1. Khu vườn nhỏ ........ 3"),
    (2, "# BÀI 1: KHU VƯỜN NHỎ\n## BÀI TẬP\n### I. ĐỌC\n#### CÂY KHẾ SAU NHÀ\nSau nhà em có một cây khế."),
    (3, "**1.** Tìm hai *từ láy* trong văn bản.\n## HƯỚNG DẪN LÀM BÀI TẬP\n1. Đáp án mẫu."),
    (4, "Phần tiếp theo của đáp án."),
    (5, "# BÀI 2: DÒNG SÔNG\n1. Em hãy kể về dòng sông."),
]


def exercise(**changes):
    return {"section": "DOC", "number": 1, "page": 3, "quote": "Tìm hai từ láy trong văn bản.",
            "skills": ["WORD_STRUCTURE"], "about_texts": ["t1"], "concepts": ["từ láy"], **changes}


TEXT = {"key": "t1", "title": "Cây khế sau nhà", "author": None, "genre": None, "page": 2,
        "quote": "Sau nhà em có một cây khế."}


class SectionsTest(unittest.TestCase):
    def test_answer_guides_and_text_before_a_lesson_are_dropped(self):
        lessons = exercise_content(PAGES)
        joined = "".join(t for lesson in lessons.values() for t in lesson["pages"].values())
        self.assertEqual([1, 2], sorted(lessons))
        self.assertEqual([2, 3], sorted(lessons[1]["pages"]))
        self.assertNotIn("Đáp án", joined)
        self.assertNotIn("đáp án", joined)
        self.assertNotIn("MỤC LỤC", joined)

    def test_a_page_gap_closes_the_lesson(self):
        lessons = exercise_content([PAGES[1], PAGES[3]])
        self.assertEqual([2], sorted(lessons[1]["pages"]))

    def test_guide_headings_without_markers_also_close_the_lesson(self):
        for heading in ("HƯỚNG DẪN LÀM BÀI TẬP", "Hướng dẫn làm bài tập", "**Hướng dẫn giải bài tập**"):
            lessons = exercise_content([(1, f"# BÀI 1: A\nCâu hỏi\n{heading}\nĐáp án")])
            self.assertNotIn("Đáp án", lessons[1]["pages"][1], heading)

    def test_page_given_as_a_string_is_accepted(self):
        pages = exercise_content(PAGES)[1]["pages"]
        _, exercises, _ = validate({"exercises": [exercise(page="3", about_texts=[])]}, pages)
        self.assertEqual(3, exercises[0]["page"])


class ValidateTest(unittest.TestCase):
    def setUp(self):
        self.pages = exercise_content(PAGES)[1]["pages"]

    def test_supported_items_are_kept(self):
        texts, exercises, problems = validate({"texts": [TEXT], "exercises": [exercise()]}, self.pages)
        self.assertEqual((1, 1, []), (len(texts), len(exercises), problems))

    def test_unsupported_quotes_are_dropped(self):
        for changes in ({"quote": "Câu không có thật."}, {"page": 2}, {"quote": "Đáp án mẫu."}, {"quote": ""}):
            _, exercises, problems = validate({"exercises": [exercise(about_texts=[], **changes)]}, self.pages)
            self.assertEqual([], exercises, changes)
            self.assertTrue(problems)

    def test_unknown_values_are_removed(self):
        item = exercise(skills=["INVENTED"], about_texts=["t9"], concepts=["ẩn dụ"])
        _, exercises, problems = validate({"texts": [dict(TEXT, author="Người Lạ", genre="X")],
                                           "exercises": [item]}, self.pages)
        self.assertEqual(([], [], []), (exercises[0]["skills"], exercises[0]["about_texts"], exercises[0]["concepts"]))
        self.assertEqual(5, len(problems))

    def test_sub_questions_returned_separately_are_merged(self):
        _, exercises, problems = validate(
            {"texts": [TEXT], "exercises": [exercise(), exercise(skills=["PLOT"], concepts=[])]}, self.pages)
        self.assertEqual((1, []), (len(exercises), problems))
        self.assertEqual(["WORD_STRUCTURE", "PLOT"], exercises[0]["skills"])

    def test_unnumbered_exercise_is_number_one_and_long_quotes_are_shortened(self):
        pages = {3: "Viết một đoạn văn " + "về cây khế " * 40}
        _, exercises, _ = validate(
            {"exercises": [exercise(number="", quote=pages[3].strip(), about_texts=[], concepts=[])]}, pages)
        self.assertEqual(1, exercises[0]["number"])
        self.assertLessEqual(len(exercises[0]["quote"]), 240)

    def test_malformed_replies_are_rejected(self):
        for reply in ("no json", '{"exercises": "x"}', '{"texts": [1]}'):
            with self.assertRaises(ValueError):
                parse_reply(reply)


class HelpersTest(unittest.TestCase):
    def test_page_ranges(self):
        self.assertEqual([3, 4, 5, 9], parse_pages("3-5,9"))
        with self.assertRaises(ValueError):
            parse_pages("5-3")

    def test_matching_ignores_markdown_but_keeps_diacritics(self):
        self.assertEqual(normalize("Tìm  **từ láy**"), normalize("tìm từ láy"))
        self.assertNotEqual(normalize("từ láy"), normalize("tu lay"))

    def test_every_relationship_points_to_an_existing_node(self):
        texts, exercises, _ = validate({"texts": [TEXT], "exercises": [exercise()]}, exercise_content(PAGES)[1]["pages"])
        extraction = {"lessons": [{"number": 1, "title": "A", "page": 2, "texts": texts, "exercises": exercises}]}
        nodes, edges, quotes = build_rows(extraction)
        for start_label, start, _, end_label, end in edges:
            self.assertIn(start, nodes[start_label])
            self.assertIn(end, nodes[end_label])
        self.assertEqual(2, len(quotes))


if __name__ == "__main__":
    unittest.main()
