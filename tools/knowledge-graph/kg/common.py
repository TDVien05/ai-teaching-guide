"""Shared helpers: paths, configuration, page ranges, text matching and the OpenRouter call."""

import json
import re
import time
import unicodedata
import urllib.error
import urllib.request
from pathlib import Path

TOOL_DIR = Path(__file__).resolve().parents[1]
REPO_DIR = TOOL_DIR.parents[1]
DATA_DIR = TOOL_DIR / "data"
PROMPT_DIR = TOOL_DIR / "prompts"


def read_env(path):
    values = {}
    if path.exists():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip().strip("\"'")
    return values


def parse_pages(spec):
    """'3-7,10' -> [3, 4, 5, 6, 7, 10] (1-based PDF page numbers)."""
    pages = set()
    for part in spec.split(","):
        first, _, last = part.strip().partition("-")
        start, end = int(first), int(last or first)
        if start < 1 or end < start:
            raise ValueError(f"Invalid page range: {part}")
        pages.update(range(start, end + 1))
    return sorted(pages)


def normalize(text):
    """Form used to check that a quote occurs in a page: ignores layout and Markdown, keeps diacritics."""
    text = unicodedata.normalize("NFC", text or "")
    text = re.sub(r"[*_#|`]", "", text)
    return re.sub(r"\s+", " ", text).strip().casefold()


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".tmp")
    temp.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")
    temp.replace(path)


def load_prompt(name):
    """Returns (version, text). The first line of a prompt file is '# version: <v>'."""
    first, _, body = (PROMPT_DIR / f"{name}.txt").read_text(encoding="utf-8").partition("\n")
    return first.split(":", 1)[1].strip(), body.strip()


class LlmError(Exception):
    pass


class LlmClient:
    """Calls the single chat model configured in the repository .env (same privacy settings as the backend)."""

    def __init__(self):
        env = read_env(REPO_DIR / ".env")
        self.api_key = env.get("OPENROUTER_API_KEY")
        self.model = env.get("OPENROUTER_MODEL")
        self.base_url = (env.get("OPENROUTER_BASE_URL") or "https://openrouter.ai/api/v1").rstrip("/")
        self.data_collection = env.get("LLM_PROVIDER_DATA_COLLECTION") or "deny"
        if not self.api_key or not self.model:
            raise LlmError("Set OPENROUTER_API_KEY and OPENROUTER_MODEL in the repository .env.")

    def chat(self, messages, max_tokens, attempts=3):
        body = {
            "model": self.model,
            "messages": messages,
            "max_tokens": max_tokens,
            "temperature": 0,
            "reasoning": {"enabled": False},
            "provider": {"data_collection": self.data_collection},
            "usage": {"include": True},
        }
        request = urllib.request.Request(
            self.base_url + "/chat/completions",
            data=json.dumps(body).encode("utf-8"),
            headers={"Authorization": f"Bearer {self.api_key}", "Content-Type": "application/json"},
        )
        for attempt in range(1, attempts + 1):
            try:
                with urllib.request.urlopen(request, timeout=240) as response:
                    payload = json.load(response)
                break
            except urllib.error.HTTPError as error:
                if error.code not in (408, 429, 500, 502, 503, 504) or attempt == attempts:
                    detail = error.read(200).decode("utf-8", "replace")
                    raise LlmError(f"OpenRouter returned HTTP {error.code}: {detail}") from None
            except (urllib.error.URLError, TimeoutError) as error:
                if attempt == attempts:
                    raise LlmError(f"Could not reach OpenRouter: {type(error).__name__}") from None
            time.sleep(5 * attempt)
        choice = (payload.get("choices") or [{}])[0]
        content = (choice.get("message") or {}).get("content")
        usage = payload.get("usage") or {}
        if choice.get("finish_reason") == "length":
            raise LlmError(f"The reply was cut off at {max_tokens} tokens (cost {usage.get('cost')}).")
        if not content or not content.strip():
            raise LlmError("OpenRouter returned an empty reply.")
        return content.strip(), usage
