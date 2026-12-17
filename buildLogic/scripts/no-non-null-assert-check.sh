#!/usr/bin/env bash
#
# Copyright 2026 The Collect One Authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Rejects Kotlin non-null assertion operators (`!!`) in production source sets
# (`src/main/kotlin/` and `src/*Main/kotlin/`).
#
# Uses a lightweight Kotlin lexer in Python 3 so `//` line comments, nested `/* ... */` block
# comments, character literals, backtick identifiers, and single- or triple-quoted string literals
# (including multi-dollar interpolation strings such as `$$"""..."""`) do not trigger false
# positives — for example JavaScript `!!window.foo` inside `@JsFun("...")` or HTML templates —
# while still inspecting Kotlin expressions nested inside `${...}` string templates.
#
# Usage:
#   buildLogic/scripts/no-non-null-assert-check.sh          # Check only; exits non-zero on any `!!`.
#   buildLogic/scripts/no-non-null-assert-check.sh --check  # Same as above.

set -euo pipefail

case "${1:-}" in
  "" | --check) ;;
  *)
    echo "Usage: $0 [--check]" >&2
    exit 2
    ;;
esac

if ! command -v python3 > /dev/null 2>&1; then
  echo "error: python3 is required to run $0." >&2
  exit 1
fi

export LC_ALL=C

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
# Overridable so the script can be exercised against a scratch tree outside the repository.
scan_root="${NO_NON_NULL_ASSERT_ROOT:-${repo_root}}"

python3 - "${scan_root}" <<'PY'
import os
import re
import sys

PRUNED_DIRS = {
    ".git",
    ".worktrees",
    "build",
    ".gradle",
    ".kotlin",
    "node_modules",
    "kotlin-js-store",
    ".nx",
    "dist",
    ".cache",
}

MAIN_KOTLIN_RE = re.compile(r"(^|/)src/([A-Za-z0-9_]*Main|main)/kotlin/.*\.kt$")


def count_run(src: str, idx: int, ch: str) -> int:
    n = len(src)
    end = idx
    while end < n and src[end] == ch:
        end += 1
    return end - idx


def find_non_null_assertions(src: str) -> list[tuple[int, str]]:
    """Returns (1-based line number, raw line) for each Kotlin `!!` token in code."""
    lines = src.splitlines()
    hits: list[tuple[int, str]] = []
    # Stack entries:
    #   ["code", brace_depth]
    #   ["string", dollar_count]
    #   ["raw_string", dollar_count]
    stack: list[list[object]] = [["code", 0]]
    n = len(src)
    i = 0
    line = 1

    while i < n:
        mode = stack[-1][0]
        ch = src[i]

        if mode == "code":
            if ch == "\n":
                line += 1
                i += 1
            elif ch == "/" and i + 1 < n and src[i + 1] == "/":
                i += 2
                while i < n and src[i] != "\n":
                    i += 1
            elif ch == "/" and i + 1 < n and src[i + 1] == "*":
                depth = 1
                i += 2
                while i < n and depth > 0:
                    if src[i] == "\n":
                        line += 1
                        i += 1
                    elif src[i] == "/" and i + 1 < n and src[i + 1] == "*":
                        depth += 1
                        i += 2
                    elif src[i] == "*" and i + 1 < n and src[i + 1] == "/":
                        depth -= 1
                        i += 2
                    else:
                        i += 1
            elif ch == "`":
                i += 1
                while i < n and src[i] != "`" and src[i] != "\n":
                    i += 1
                if i < n and src[i] == "`":
                    i += 1
            elif ch == "'":
                i += 1
                if i < n and src[i] == "\\":
                    if i + 1 < n and src[i + 1] == "\n":
                        line += 1
                    i += 2
                while i < n and src[i] != "'" and src[i] != "\n":
                    i += 1
                if i < n and src[i] == "'":
                    i += 1
            elif ch == "$":
                dollars = count_run(src, i, "$")
                if src[i + dollars : i + dollars + 3] == '"""':
                    stack.append(["raw_string", dollars])
                    i += dollars + 3
                elif i + dollars < n and src[i + dollars] == '"':
                    stack.append(["string", dollars])
                    i += dollars + 1
                else:
                    i += dollars
            elif ch == '"':
                if src[i : i + 3] == '"""':
                    stack.append(["raw_string", 1])
                    i += 3
                else:
                    stack.append(["string", 1])
                    i += 1
            elif ch == "{":
                if len(stack) > 1:
                    stack[-1][1] = int(stack[-1][1]) + 1
                i += 1
            elif ch == "}":
                if len(stack) > 1:
                    depth = int(stack[-1][1])
                    if depth == 0:
                        stack.pop()
                    else:
                        stack[-1][1] = depth - 1
                i += 1
            elif ch == "!" and i + 1 < n and src[i + 1] == "!":
                raw = lines[line - 1] if line - 1 < len(lines) else ""
                hits.append((line, raw))
                i += 2
            else:
                i += 1

        elif mode == "string":
            dollar_count = int(stack[-1][1])
            if ch == "\\":
                if i + 1 < n and src[i + 1] == "\n":
                    line += 1
                i += 2
            elif ch == '"':
                stack.pop()
                i += 1
            elif ch == "$":
                dollars = count_run(src, i, "$")
                if dollars >= dollar_count and i + dollars < n and src[i + dollars] == "{":
                    stack.append(["code", 0])
                    i += dollars + 1
                else:
                    i += dollars
            elif ch == "\n":
                line += 1
                i += 1
            else:
                i += 1

        else:  # raw_string
            dollar_count = int(stack[-1][1])
            if ch == '"' and src[i : i + 3] == '"""':
                quotes = count_run(src, i, '"')
                stack.pop()
                i += quotes
            elif ch == "$":
                dollars = count_run(src, i, "$")
                if dollars >= dollar_count and i + dollars < n and src[i + dollars] == "{":
                    stack.append(["code", 0])
                    i += dollars + 1
                else:
                    i += dollars
            elif ch == "\n":
                line += 1
                i += 1
            else:
                i += 1

    return hits


def iter_main_kotlin_files(root: str) -> list[tuple[str, str]]:
    found: list[tuple[str, str]] = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if d not in PRUNED_DIRS)
        for name in sorted(filenames):
            if not name.endswith(".kt"):
                continue
            abs_path = os.path.join(dirpath, name)
            rel_path = os.path.relpath(abs_path, root).replace(os.sep, "/")
            if MAIN_KOTLIN_RE.search(rel_path):
                found.append((rel_path, abs_path))
    found.sort(key=lambda pair: pair[0])
    return found


def main() -> int:
    root = sys.argv[1]
    files = iter_main_kotlin_files(root)
    violations: list[tuple[str, int, str]] = []
    for rel_path, abs_path in files:
        with open(abs_path, encoding="utf-8", errors="replace") as handle:
            src = handle.read()
        for line_no, raw_line in find_non_null_assertions(src):
            violations.append((rel_path, line_no, raw_line))

    if violations:
        print(
            f"Found {len(violations)} forbidden non-null assertion(s) (`!!`) in main Kotlin sources:",
            file=sys.stderr,
        )
        for rel_path, line_no, raw_line in violations:
            print(f"{rel_path}:{line_no}:{raw_line}", file=sys.stderr)
        print(
            "Use `requireNotNull`, `checkNotNull`, safe calls (`?.`), or explicit null handling instead.",
            file=sys.stderr,
        )
        return 1

    print(
        f"No non-null assertions (`!!`) found across {len(files)} main Kotlin source files.",
        file=sys.stderr,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
PY
