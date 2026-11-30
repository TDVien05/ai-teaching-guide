"""Command line: python -m kg transcribe|extract|load"""

import argparse
import sys

from .common import parse_pages


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(prog="python -m kg")
    commands = parser.add_subparsers(dest="command", required=True)
    transcribe = commands.add_parser("transcribe", help="PDF pages -> text (paid AI calls)")
    transcribe.add_argument("--pdf", required=True)
    transcribe.add_argument("--pages", required=True, help="PDF page numbers, for example 3-7")
    extract = commands.add_parser("extract", help="text -> verified items (paid AI calls)")
    extract.add_argument("--pages", required=True)
    commands.add_parser("load", help="verified items -> Neo4j")
    args = parser.parse_args()

    if args.command == "transcribe":
        from . import transcribe as step
        step.run(args.pdf, parse_pages(args.pages))
    elif args.command == "extract":
        from . import extract as step
        step.run(parse_pages(args.pages))
    else:
        from . import load as step
        step.run()


if __name__ == "__main__":
    main()
