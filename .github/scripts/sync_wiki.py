"""Render developer-docs into a clean ActionLimits.wiki checkout."""
import re
import sys
from pathlib import Path
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[2]
DOCS = ROOT / "developer-docs"
REPO = "https://github.com/tozyx/ActionLimits"
MARKER = "<!-- Generated from ActionLimits/developer-docs. Edit the source in master. -->"
TITLES = {"api": "API", "kubejs": "KubeJS", "compat": "Compatibility"}


def slug(path):
    parts = list(path.relative_to(DOCS).with_suffix("").parts)
    chinese = parts[-1].endswith(".zh-CN")
    parts[-1] = parts[-1].removesuffix(".zh-CN")
    if parts[-1] == "README":
        parts.pop()
    name = "-".join(TITLES.get(p, p.capitalize()) for p in parts) or "Home"
    return name + ("-zh-CN" if chinese else "")


def render(source, pages):
    def link(match):
        href = match[1]
        if href.startswith(("#", "/")) or re.match(r"\w+:", href):
            return match[0]
        path, sep, fragment = href.partition("#")
        target = (source.parent / path).resolve()
        relative = target.relative_to(ROOT).as_posix()
        if not target.exists():
            raise ValueError(f"Broken link in {source}: {href}")
        if target in pages:
            url = f"{REPO}/wiki/{quote(pages[target])}"
        else:
            kind = "tree" if target.is_dir() else "blob"
            url = f"{REPO}/{kind}/master/{quote(relative)}"
        return f"]({url}{sep}{fragment})"

    lines = source.read_text(encoding="utf-8").splitlines()
    fenced = False
    for i, line in enumerate(lines):
        if line.lstrip().startswith(("```", "~~~")):
            fenced = not fenced
        elif not fenced:
            lines[i] = re.sub(r"\]\(([^)]+)\)", link, line)
    return "\n".join(lines)


def publish(wiki):
    pages = {p: slug(p) for p in sorted(DOCS.rglob("*.md"))}
    if "Home" not in pages.values() or len(set(pages.values())) != len(pages):
        raise ValueError("Missing README.md or duplicate Wiki page name")
    output = {name: render(p, pages) for p, name in pages.items()}
    sidebar = []
    for suffix, title in [("", "English"), ("-zh-CN", "简体中文")]:
        sidebar.append(f"### {title}")
        for name, body in output.items():
            if name.endswith("-zh-CN") == bool(suffix):
                label = body.splitlines()[0].lstrip("# ")
                sidebar.append(f"- [{label}]({REPO}/wiki/{quote(name)})")
        sidebar.append("")
    output["_Sidebar"] = "\n".join(sidebar)
    for file in wiki.glob("*.md"):
        body = file.read_text(encoding="utf-8")
        if body.startswith(MARKER):
            if file.stem not in output:
                file.unlink()
        elif file.name == "Home.md" and body.strip() == "Welcome to the ActionLimits wiki!":
            continue
        elif file.stem in output:
            raise ValueError(f"Refusing to overwrite manual page: {file}")
    for name, body in output.items():
        (wiki / f"{name}.md").write_text(f"{MARKER}\n\n{body.rstrip()}\n", encoding="utf-8")


if __name__ == "__main__":
    publish(Path(sys.argv[1]).resolve())
