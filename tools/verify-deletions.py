#!/usr/bin/env python3
"""Catch the defect that broke P1S4: a deleted declaration that something still uses.

Reads a git diff of Kotlin sources, collects every name declared on a removed line,
then looks for remaining uses of that name. A name that is used but no longer
declared anywhere is an unresolved reference, which the compiler reports only
after a full build — this finds it in a second.

Usage:  python3 tools/verify-deletions.py [rev]      (default: HEAD~1..working tree)
Exit:   0 clean, 1 references left behind
"""
import re
import subprocess
import sys

DECL = re.compile(r"\b(?:private |internal |public |protected )?"
                  r"(?:val|var|fun|class|object)\s+([A-Za-z_][A-Za-z0-9_]*)")


def sh(*args):
    return subprocess.run(args, capture_output=True, text=True).stdout


def main():
    rev = sys.argv[1] if len(sys.argv) > 1 else "HEAD~1"
    diff = sh("git", "diff", "-U0", rev, "--", "*.kt")
    if not diff.strip():
        print("no Kotlin changes against %s" % rev)
        return 0

    removed = {}
    for line in diff.splitlines():
        if not line.startswith("-") or line.startswith("---"):
            continue
        text = line[1:]
        for name in DECL.findall(text):
            removed.setdefault(name, 0)
            removed[name] += 1

    problems = []
    for name, count in sorted(removed.items()):
        # uses anywhere in the source tree, excluding declaration lines
        hits = sh("grep", "-rn", "--include=*.kt", r"\b%s\b" % re.escape(name), "app/src/main")
        # a use only counts if it survives stripping string literals: prose that
        # happens to contain a deleted variable's name is not a reference
        uses = []
        for h in hits.splitlines():
            body = h.split(":", 2)[-1]
            if re.match(r"\s*(//|/\*|\*)", body):
                continue                      # a comment is not a reference
            code = re.sub(r'"[^"]*"', '""', body.split("//")[0])
            if re.search(r"\b%s\b" % re.escape(name), code):
                uses.append(h)
        still_declared = any(
            re.search(r"\b(?:val|var|fun|class|object)\s+%s\b" % re.escape(name), h)
            or re.search(r"\b%s\s*:" % re.escape(name), h)      # a parameter or property of the same name
            for h in uses)
        if uses and not still_declared:
            problems.append((name, count, uses))

    print("removed declarations checked: %d" % len(removed))
    if not problems:
        print("clean: nothing refers to a deleted declaration")
        return 0

    print("\nSTILL REFERENCED (%d):" % len(problems))
    for name, count, uses in problems:
        print("  %s  (removed from %d line(s), used %d time(s))" % (name, count, len(uses)))
        for u in uses[:4]:
            print("     ", u.strip()[:120])
    return 1


if __name__ == "__main__":
    sys.exit(main())
