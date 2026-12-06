#!/usr/bin/env python3
"""Compare paired Java sources for the 1.21.11 and 26.2 client targets."""

from __future__ import annotations

import argparse
import re
from pathlib import Path


DECLARATION = re.compile(
    r"\b(?:class|interface|enum|record)\s+([A-Za-z_$][\w$]*)"
)
PUBLIC_METHOD = re.compile(
    r"\bpublic\s+(?:(?:static|final|abstract|synchronized|native|default)\s+)*"
    r"(?:<[^>{}]+>\s*)?[\w.$<>?,\[\] ]+\s+([A-Za-z_$][\w$]*)\s*\("
)


def java_files(root: Path) -> dict[str, Path]:
    return {
        path.relative_to(root).as_posix(): path
        for path in root.rglob("*.java")
    }


def effective_12111_files(shared_root: Path, override_root: Path) -> dict[str, Path]:
    files = java_files(shared_root)
    files.update(java_files(override_root))
    return files


def declarations(path: Path) -> tuple[set[str], set[str]]:
    source = path.read_text(encoding="utf-8")
    classes = set(DECLARATION.findall(source))
    methods = set(PUBLIC_METHOD.findall(source))
    methods.difference_update(classes)
    return classes, methods


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
    args = parser.parse_args()

    root = args.root.resolve()
    shared_root = root / "spotify-overlay" / "src" / "main" / "java"
    override_root = root / "mc1_21_11" / "src" / "main" / "java"
    right_root = root / "mc26_2" / "src" / "main" / "java"
    left = effective_12111_files(shared_root, override_root)
    right = java_files(right_root)
    left_only = sorted(left.keys() - right.keys())
    right_only = sorted(right.keys() - left.keys())

    print(f"1.21.11 effective Java files: {len(left)}")
    print(f"26.2 Java files: {len(right)}")
    print(f"Files only in 1.21.11 effective sources ({len(left_only)}):")
    for path in left_only:
        print(f"  {path}")
    print(f"Files only in 26.2 ({len(right_only)}):")
    for path in right_only:
        print(f"  {path}")

    class_differences = 0
    method_differences = 0
    for relative in sorted(left.keys() & right.keys()):
        left_classes, left_methods = declarations(left[relative])
        right_classes, right_methods = declarations(right[relative])
        missing_right = sorted(left_classes - right_classes)
        missing_left = sorted(right_classes - left_classes)
        methods_left = sorted(left_methods - right_methods)
        methods_right = sorted(right_methods - left_methods)
        if missing_right or missing_left:
            class_differences += 1
            print(f"Class declaration difference: {relative}")
            if missing_right:
                print(f"  only 1.21.11: {', '.join(missing_right)}")
            if missing_left:
                print(f"  only 26.2: {', '.join(missing_left)}")
        if methods_left or methods_right:
            method_differences += 1
            print(f"Public method-name difference: {relative}")
            if methods_left:
                print(f"  only 1.21.11: {', '.join(methods_left)}")
            if methods_right:
                print(f"  only 26.2: {', '.join(methods_right)}")

    print(f"Paired files with class differences: {class_differences}")
    print(f"Paired files with public method-name differences: {method_differences}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
