"""Step 1: render PDF pages and transcribe them with the vision model, one cached file per page."""

import base64
import hashlib
import io
import json

import pypdfium2 as pdfium

from .common import DATA_DIR, LlmClient, LlmError, load_prompt, write_json

DPI = 150


def render_png(pdf, number):
    image = pdf[number - 1].render(scale=DPI / 72).to_pil().convert("RGB")
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


def page_file(number):
    return DATA_DIR / "pages" / f"p{number:03}.json"


def run(pdf_path, pages):
    version, prompt = load_prompt("transcribe-page")
    client = LlmClient()
    pdf = pdfium.PdfDocument(pdf_path)
    if pages[-1] > len(pdf):
        raise SystemExit(f"The PDF has only {len(pdf)} pages.")
    total_cost, failed = 0.0, []
    for number in pages:
        png = render_png(pdf, number)
        key = {"model": client.model, "prompt_version": version, "image_sha256": hashlib.sha256(png).hexdigest()}
        target = page_file(number)
        if target.exists():
            cached = json.loads(target.read_text(encoding="utf-8"))
            if all(cached.get(k) == v for k, v in key.items()):
                print(f"page {number}: cached")
                continue
        image_url = "data:image/png;base64," + base64.b64encode(png).decode("ascii")
        try:
            text, usage = client.chat(
                [
                    {"role": "system", "content": prompt},
                    {"role": "user", "content": [{"type": "image_url", "image_url": {"url": image_url}}]},
                ],
                max_tokens=8000,
            )
        except LlmError as error:
            print(f"page {number}: FAILED - {error}")
            failed.append(number)
            continue
        write_json(target, {"page": number, **key, "usage": usage, "text": text})
        (DATA_DIR / "pages" / f"p{number:03}.png").write_bytes(png)
        total_cost += float(usage.get("cost") or 0)
        print(f"page {number}: {len(text)} chars, {usage.get('prompt_tokens')} in / "
              f"{usage.get('completion_tokens')} out, cost ${usage.get('cost')}")
    print(f"Cost of this run: ${total_cost:.6f}")
    if failed:
        raise SystemExit(f"Failed pages: {failed}. Run the same command again to retry only those.")
