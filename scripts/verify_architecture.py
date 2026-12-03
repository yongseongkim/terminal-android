#!/usr/bin/env python3
"""
아키텍처 경계와 문서 규약을 기계적으로 검사하는 결정론적 검증 스크립트.

검사 항목:
1. domain/ 패키지는 Android·Compose·Room·JSch·termlib·BouncyCastle에 의존하지 않는다.
2. ui/ 패키지는 Room·JSch·BouncyCastle·adapter.db 내부 타입을 직접 import하지 않는다.
3. app/src/main/java 아래에 구버전 결합 패키지(data/db, input/TmuxInputMapper)가 남아 있지 않다.
4. README.md와 AGENTS.md 본문은 한 줄에 한 문장 규칙을 지킨다.
"""

from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC_ROOT = ROOT / "app/src/main/java/com/personal/terminal"
DOC_PATHS = (
    ROOT / "README.md",
    ROOT / "AGENTS.md",
)

IMPORT_RE = re.compile(r"^\s*import\s+([A-Za-z0-9_.*]+)")

DOMAIN_FORBIDDEN_PREFIXES = (
    "android.",
    "androidx.",
    "com.jcraft.jsch.",
    "org.connectbot.terminal.",
    "org.bouncycastle.",
    "com.personal.terminal.adapter.",
    "com.personal.terminal.ui.",
)

UI_FORBIDDEN_PREFIXES = (
    "androidx.room.",
    "com.jcraft.jsch.",
    "org.bouncycastle.",
    "com.personal.terminal.adapter.db.",
    "com.personal.terminal.data.db.",
)


def check_imports(subdir: pathlib.Path, forbidden: tuple[str, ...], label: str) -> list[str]:
    violations: list[str] = []
    if not subdir.exists():
        violations.append(f"[{label}] 필수 디렉터리가 없다: {subdir.relative_to(ROOT)}")
        return violations
    kt_files = sorted(subdir.rglob("*.kt"))
    if not kt_files:
        violations.append(f"[{label}] Kotlin 소스 파일이 없다: {subdir.relative_to(ROOT)}")
        return violations
    for path in kt_files:
        for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            match = IMPORT_RE.match(line)
            if not match:
                continue
            target = match.group(1)
            if any(target.startswith(prefix) for prefix in forbidden):
                violations.append(
                    f"[{label}] 금지된 의존성 {target} ({path.relative_to(ROOT)}:{line_no})"
                )
    return violations


def check_legacy_removed() -> list[str]:
    violations: list[str] = []
    legacy_paths = [
        SRC_ROOT / "data",
        SRC_ROOT / "input",
        SRC_ROOT / "ssh",
    ]
    for path in legacy_paths:
        if path.exists():
            violations.append(f"[legacy] 제거 대상 구버전 패키지가 남아 있다: {path.relative_to(ROOT)}")
    return violations


def check_doc_prose() -> list[str]:
    violations: list[str] = []
    for path in DOC_PATHS:
        if not path.exists():
            violations.append(f"[docs] 필수 문서가 없다: {path.relative_to(ROOT)}")
            continue
        in_code = False
        for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            if line.strip().startswith("```"):
                in_code = not in_code
                continue
            if in_code or line.startswith("|") or line.startswith("#"):
                continue
            if "다. " in line or "요. " in line:
                violations.append(
                    f"[docs] 한 줄에 두 문장 이상이 있다 ({path.relative_to(ROOT)}:{line_no})"
                )
    return violations


def main() -> int:
    violations: list[str] = []
    violations.extend(check_imports(SRC_ROOT / "domain", DOMAIN_FORBIDDEN_PREFIXES, "domain"))
    violations.extend(check_imports(SRC_ROOT / "ui", UI_FORBIDDEN_PREFIXES, "ui"))
    violations.extend(check_legacy_removed())
    violations.extend(check_doc_prose())

    if violations:
        print(f"아키텍처 검증 실패 ({len(violations)}건):")
        for item in violations:
            print(f"  - {item}")
        return 1

    domain_count = len(list((SRC_ROOT / "domain").rglob("*.kt")))
    adapter_count = len(list((SRC_ROOT / "adapter").rglob("*.kt")))
    ui_count = len(list((SRC_ROOT / "ui").rglob("*.kt")))
    print(
        "아키텍처 검증 통과: "
        f"domain={domain_count}개, adapter={adapter_count}개, ui={ui_count}개, 경계 위반 0건"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
