#!/usr/bin/env python3
"""확정 Markdown 원문에서 공개용 법적 문서 사이트를 생성."""

from __future__ import annotations

import argparse
import hashlib
import html
import json
import re
import shutil
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "legal-site/documents.json"
OUTPUT = ROOT / "legal-site/public/legal"
SUPPORT_SOURCE = ROOT / "docs/support.md"
JAPANESE_TRANSLATIONS = ROOT / "legal-site/japanese-translations.json"
DEVELOPER_SOURCE = ROOT / "website-draft"
LINK_PATTERN = re.compile(r"\[([^]]+)]\(((?:https?://|mailto:)[^)]+)\)")


def inline(value: str) -> str:
    """Markdown 인라인 링크와 코드의 안전한 HTML 변환."""
    escaped = html.escape(value, quote=True)
    escaped = re.sub(r"`([^`]+)`", r"<code>\1</code>", escaped)
    return LINK_PATTERN.sub(
        lambda match: f'<a href="{html.escape(match.group(2), quote=True)}" rel="noreferrer">{match.group(1)}</a>',
        escaped,
    )


def render_markdown(source: str) -> tuple[str, list[tuple[str, str]]]:
    """게시 원문에 사용된 Markdown 부분집합의 HTML 변환."""
    lines, output, toc = source.splitlines(), [], []
    index = section = 0
    while index < len(lines):
        line = lines[index]
        if not line.strip():
            index += 1
            continue
        heading = re.match(r"^(#{1,3})\s+(.+)$", line)
        if heading:
            level, title = len(heading.group(1)), heading.group(2)
            if level > 1:
                section += 1
                anchor = f"section-{section}"
                toc.append((anchor, title))
                output.append(f'<h{level} id="{anchor}">{inline(title)}</h{level}>')
            index += 1
            continue
        if line.lstrip().startswith("|") and index + 1 < len(lines) and re.match(r"^\s*\|?\s*:?-+", lines[index + 1]):
            rows = []
            while index < len(lines) and lines[index].lstrip().startswith("|"):
                rows.append([cell.strip() for cell in lines[index].strip().strip("|").split("|")])
                index += 1
            output.append('<div class="table-wrap"><table><thead><tr>')
            output.extend(f"<th>{inline(cell)}</th>" for cell in rows[0])
            output.append("</tr></thead><tbody>")
            for row in rows[2:]:
                output.append("<tr>" + "".join(f"<td>{inline(cell)}</td>" for cell in row) + "</tr>")
            output.append("</tbody></table></div>")
            continue
        item = re.match(r"^\s*(?:[-*]|\d+\.)\s+(.+)$", line)
        if item:
            ordered = bool(re.match(r"^\s*\d+\.", line))
            tag = "ol" if ordered else "ul"
            output.append(f"<{tag}>")
            while index < len(lines):
                current = re.match(r"^\s*(?:[-*]|\d+\.)\s+(.+)$", lines[index])
                if not current or bool(re.match(r"^\s*\d+\.", lines[index])) != ordered:
                    break
                output.append(f"<li>{inline(current.group(1))}</li>")
                index += 1
            output.append(f"</{tag}>")
            continue
        paragraph = [line.strip()]
        index += 1
        while index < len(lines) and lines[index].strip():
            if re.match(r"^(#{1,3})\s+|^\s*(?:[-*]|\d+\.)\s+", lines[index]) or lines[index].lstrip().startswith("|"):
                break
            paragraph.append(lines[index].strip())
            index += 1
        output.append(f"<p>{inline(' '.join(paragraph))}</p>")
    return "\n".join(output), toc


def page(
    title: str,
    body: str,
    toc: list[tuple[str, str]],
    canonical: str,
    version: str,
    effective: str,
    locale: str = "ko",
    preview: bool = False,
) -> str:
    """독립 실행 가능한 접근성 중심 HTML 문서 구성."""
    if locale == "ja":
        robots = '<meta name="robots" content="noindex,nofollow">' if preview else ""
        notice = '<p role="note">確認用の日本語プレビューです。公開・同意取得には使用しないでください。</p>' if preview else ""
        toc_html = "".join(f'<li><a href="#{anchor}">{inline(label)}</a></li>' for anchor, label in toc)
        nav = f'<nav aria-label="目次"><strong>目次</strong><ol>{toc_html}</ol></nav>' if toc else ""
        effective_html = (f'<p class="effective">原文の施行日 {html.escape(version)} · 基準日時（UTC）{html.escape(effective)}</p>'
                          if version else "")
        return f'''<!doctype html>
<html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
{robots}<title>{html.escape(title)} | メチュリ</title>
<link rel="canonical" href="https://meochuri.xyz{canonical}"><link rel="stylesheet" href="/legal/assets/legal.css"></head><body>
<header><a href="/legal/ja/">メチュリ 法的文書</a></header><main><article><h1>{html.escape(title)}</h1>
{notice}
{effective_html}{nav}{body}</article></main>
<footer><a href="/legal/ja/terms">利用規約</a><a href="/legal/ja/privacy">プライバシーポリシー</a><a href="/legal/ja/consents">任意の同意文書</a><a href="/legal/ja/support">サポート</a></footer></body></html>'''
    toc_html = "".join(f'<li><a href="#{anchor}">{inline(label)}</a></li>' for anchor, label in toc)
    nav = f'<nav aria-label="문서 목차"><strong>목차</strong><ol>{toc_html}</ol></nav>' if toc else ""
    year, month, day = (int(part) for part in version.split("-"))
    return f'''<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{html.escape(title)} | 메추리</title><link rel="canonical" href="https://meochuri.xyz{canonical}">
<link rel="stylesheet" href="/legal/assets/legal.css"></head><body>
<header><a href="/legal/">메추리 법적 문서</a></header><main><article><h1>{html.escape(title)}</h1>
<p class="effective">시행일 {year}년 {month}월 {day}일 · 기준 시각 {html.escape(effective)}</p>{nav}{body}</article></main>
<footer><a href="/legal/terms">이용약관</a><a href="/legal/privacy">개인정보 처리방침</a><a href="/legal/consents">선택 동의 문서</a></footer></body></html>'''


def support_page(body: str, toc: list[tuple[str, str]], locale: str = "ko", preview: bool = False) -> str:
    """App Store와 Google Play에서 사용할 고객지원 페이지 구성."""
    if locale == "ja":
        return page("メチュリ サポート", body, toc, "/legal/ja/support", "", "", locale="ja", preview=preview)
    toc_html = "".join(f'<li><a href="#{anchor}">{inline(label)}</a></li>' for anchor, label in toc)
    nav = f'<nav aria-label="페이지 목차"><strong>목차</strong><ol>{toc_html}</ol></nav>' if toc else ""
    return f'''<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>고객지원 | 메추리</title><link rel="canonical" href="https://meochuri.xyz/support">
<link rel="stylesheet" href="/legal/assets/legal.css"></head><body>
<header><a href="/support">메추리 고객지원</a></header><main><article><h1>메추리 고객지원</h1>
{nav}{body}</article></main>
<footer><a href="/legal/terms">이용약관</a><a href="/legal/privacy">개인정보 처리방침</a></footer></body></html>'''


CSS = '''*{box-sizing:border-box}body{margin:0;background:#faf6ef;color:#241c1a;font:16px/1.75 -apple-system,BlinkMacSystemFont,"Apple SD Gothic Neo",sans-serif}header,footer{padding:18px max(24px,calc((100% - 880px)/2));background:#fffaf5;border-bottom:1px solid #e3d8ce}header a{font-weight:800;color:#241c1a;text-decoration:none}main{max-width:880px;margin:auto;padding:44px 24px 80px}article{background:#fff;padding:clamp(24px,5vw,56px);border-radius:24px;box-shadow:0 6px 24px #50352a12}h1{font-size:clamp(2rem,5vw,3rem);line-height:1.25;margin:0 0 8px}h2{margin-top:2.5em;border-top:1px solid #eadfd6;padding-top:1.4em}h3{margin-top:2em}.effective{color:#766963}nav{margin:32px 0;padding:20px 24px;background:#faf6ef;border-radius:14px}nav ol{list-style:none;padding-left:0}a{color:#9b4e39}table{border-collapse:collapse;width:100%;min-width:620px}th,td{padding:12px;border:1px solid #ddd0c6;text-align:left;vertical-align:top}th{background:#f5ece5}.table-wrap{overflow-x:auto}code{background:#f4ebe4;padding:.1em .35em;border-radius:4px}footer{display:flex;gap:20px;flex-wrap:wrap;border-top:1px solid #e3d8ce;border-bottom:0}@media print{header,footer,nav{display:none}body,article{background:#fff}article{box-shadow:none;padding:0}}'''


def build(destination: Path, *, preview_japanese: bool = False) -> dict:
    """한국어 게시본과 검수한 일본어 번역·해시 생성.

    preview_japanese가 참이면 일본어 페이지에 미리보기 표시·색인 차단 적용.
    원문이 변경되면 ValueError로 재검수 요구. 게시된 버전 페이지 덮어쓰기 거부.
    """
    if preview_japanese:
        target, published = destination.resolve(), OUTPUT.resolve()
        if target == published or published in target.parents or target in published.parents:
            # 미리보기의 운영 배포물 혼입 방지
            raise ValueError("일본어 미리보기는 운영 산출물과 분리된 미리보기 경로를 사용해야 합니다.")
    config = json.loads(CONFIG.read_text(encoding="utf-8"))
    documents = list(config["documents"])
    translations = json.loads(JAPANESE_TRANSLATIONS.read_text(encoding="utf-8"))
    originals = {item["source"]: item for item in documents if item.get("current", True)}
    for translation in translations["documents"]:
        original = originals.get(translation["originalSource"])
        if original is None:
            raise ValueError(f'현재 한국어 게시본과 연결되지 않은 일본어 번역: {translation["originalSource"]}')
        original_hash = hashlib.sha256((ROOT / translation["originalSource"]).read_bytes()).hexdigest()
        if original_hash != translation["originalSha256"]:
            raise ValueError(f'일본어 번역 원문 재검수 필요: {translation["originalSource"]}')
        # 정책 버전·UTC 시행 시각은 현재 한국어 문서와 공유
        documents.append({**original, "source": translation["source"], "title": translation["title"],
                          "originalSource": translation["originalSource"], "originalSha256": translation["originalSha256"],
                          "locale": "ja", "status": "preview" if preview_japanese else "published",
                          "path": "ja/" + original["path"]})
    (destination / "assets").mkdir(parents=True, exist_ok=True)
    (destination / "assets/legal.css").write_text(CSS, encoding="utf-8")
    entries = []
    for document in documents:
        version = document.get("version", config["version"])
        effective = document.get("effectiveAt", config["effectiveAt"])
        raw = (ROOT / document["source"]).read_bytes()
        body, toc = render_markdown(raw.decode("utf-8"))
        relative = f'{document["path"]}/{version}'
        version_path = f"/legal/{relative}"
        content = page(document["title"], body, toc, version_path, version, effective,
                       locale=document.get("locale", "ko"), preview=preview_japanese)
        version_target = destination / relative / "index.html"
        if version_target.exists() and version_target.read_text(encoding="utf-8") != content:
            raise ValueError(f"게시된 버전 원문 변경 금지: {version_target}")
        targets = [version_target]
        if document.get("current", True):
            targets.append(destination / document["path"] / "index.html")
        for target in targets:
            target.parent.mkdir(parents=True, exist_ok=True)
            current_content = content
            if target != version_target and document.get("noticePath"):
                # 현재 대표 페이지에만 공고 표시, 날짜별 게시 원문 보존
                notice = (f'<aside aria-label="개정 공고" style="max-width:880px;margin:24px auto;padding:0 24px"><p><a href="/legal/{html.escape(document["noticePath"], quote=True)}">'
                          f'{html.escape(document["noticeTitle"])}</a></p></aside>')
                current_content = content.replace("</header>", "</header>" + notice, 1)
            target.write_text(current_content, encoding="utf-8")
        entries.append({"type": document["type"], "version": version, "effectiveAt": effective,
                        "source": document["source"], "sha256": hashlib.sha256(raw).hexdigest(),
                        "url": f'https://meochuri.xyz/legal/{document["path"]}', "versionUrl": f'https://meochuri.xyz{version_path}'})
        if document.get("locale") == "ja":
            entries[-1].update({key: document[key] for key in ("locale", "status", "originalSource", "originalSha256")})
    manifest = {"schemaVersion": 1, "documents": entries}
    (destination / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    current_documents = [document for document in config["documents"] if document.get("current", True)]
    _write_index(destination, config, current_documents, "약관 및 개인정보 문서", "/legal/")
    _write_index(destination / "consents", config, [d for d in current_documents if d["path"].startswith("consents/")], "선택 동의 문서", "/legal/consents")
    support_body, support_toc = render_markdown(SUPPORT_SOURCE.read_text(encoding="utf-8"))
    support_target = destination / "support/index.html"
    support_target.parent.mkdir(parents=True, exist_ok=True)
    support_target.write_text(support_page(support_body, support_toc), encoding="utf-8")
    japanese = [document for document in documents if document.get("locale") == "ja"]
    _write_index(destination / "ja", config, japanese, "利用規約・個人情報に関する文書", "/legal/ja/", locale="ja", preview=preview_japanese)
    _write_index(destination / "ja/consents", config, [d for d in japanese if "/consents/" in d["path"]],
                 "任意の同意文書", "/legal/ja/consents", locale="ja", preview=preview_japanese)
    support_body, support_toc = render_markdown((ROOT / translations["supportSource"]).read_text(encoding="utf-8"))
    (destination / "ja/support").mkdir(parents=True, exist_ok=True)
    (destination / "ja/support/index.html").write_text(support_page(support_body, support_toc, locale="ja", preview=preview_japanese), encoding="utf-8")
    build_developer_site(destination / "developer")
    return manifest


def build_developer_site(destination: Path) -> None:
    """개발자 사이트 HTML·참조 이미지와 광고 판매자 인증 파일 포함."""
    source = (DEVELOPER_SOURCE / "index.html").read_text(encoding="utf-8")
    destination.mkdir(parents=True, exist_ok=True)
    (destination / "index.html").write_text(source, encoding="utf-8")
    for relative in set(re.findall(r'<img\b[^>]*\bsrc="([^"]+)"', source)):
        asset = (DEVELOPER_SOURCE / relative).resolve()
        if not relative.startswith("assets/") or not asset.is_relative_to((DEVELOPER_SOURCE / "assets").resolve()):
            raise ValueError(f"개발자 사이트 이미지 경로는 assets/ 내부여야 합니다: {relative}")
        target = destination / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(asset, target)
    shutil.copyfile(DEVELOPER_SOURCE / "app-ads.txt", destination / "app-ads.txt")


def _write_index(destination: Path, config: dict, documents: list[dict], title: str, canonical: str,
                 locale: str = "ko", preview: bool = False) -> None:
    """대표 문서 목록 페이지 생성."""
    destination.mkdir(parents=True, exist_ok=True)
    links = "".join(f'<li><a href="/legal/{d["path"]}">{html.escape(d["title"])}</a></li>' for d in documents)
    (destination / "index.html").write_text(
        page(title, f"<ul>{links}</ul>", [], canonical,
             "" if locale == "ja" else config["version"],
             "" if locale == "ja" else config["effectiveAt"], locale=locale, preview=preview),
        encoding="utf-8",
    )


def _same_tree(left: Path, right: Path) -> bool:
    """두 디렉터리의 상대 경로와 파일 바이트 비교."""
    files = lambda root: {path.relative_to(root): path.read_bytes() for path in root.rglob("*") if path.is_file()}
    return files(left) == files(right)


def main() -> int:
    """정적 사이트 생성 또는 커밋 산출물 최신성 검증."""
    parser = argparse.ArgumentParser()
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check", action="store_true")
    mode.add_argument("--preview-japanese", type=Path, metavar="OUTPUT")
    args = parser.parse_args()
    if args.preview_japanese:
        build(args.preview_japanese, preview_japanese=True)
        return 0
    if args.check:
        with tempfile.TemporaryDirectory() as temp:
            candidate = Path(temp) / "legal"
            build(candidate)
            if not OUTPUT.exists() or not _same_tree(candidate, OUTPUT):
                raise SystemExit("법적 문서 산출물이 원문과 일치하지 않습니다. 생성 명령을 실행해 주세요.")
        return 0
    build(OUTPUT)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
