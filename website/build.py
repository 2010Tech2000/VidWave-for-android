import html
import json
import os
import re
import shutil
import urllib.error
import urllib.request
from pathlib import Path

import markdown

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "_site"

SITE_NAME = "VidWave for Android"

REPOSITORY = os.environ.get("GITHUB_REPOSITORY", "")
if not REPOSITORY:
    OWNER = os.environ.get("VIDWAVE_OWNER", "")
    REPO = os.environ.get("VIDWAVE_REPO", "")
    REPOSITORY = f"{OWNER}/{REPO}" if OWNER and REPO else ""

if "/" in REPOSITORY:
    OWNER, REPO = REPOSITORY.split("/", 1)
else:
    OWNER = ""
    REPO = ""

GITHUB_API = (
    f"https://api.github.com/repos/{OWNER}/{REPO}/releases"
    if OWNER and REPO
    else ""
)

STYLE_BACKUP_DIR = ROOT / "website" / "style-backups"
ASSET_DIR = ROOT / "website" / "assets"

STYLESHEET_FALLBACK_SCRIPT = r"""
function siteStylesheetFallback(link) {
    var localUrl = link.getAttribute("data-local-url");
    if (localUrl) {
        link.href = localUrl;
    }
}
"""

THEME_INITIALIZER = r"""
var siteThemeControl = (function () {
    var root = document.documentElement;
    var key = "vidwave-theme";
    var theme = "dark";

    function getSavedTheme() {
        var saved = "";

        try {
            if (window.localStorage) {
                saved = window.localStorage.getItem(key) || "";
            }
        } catch (e) {}

        if (saved !== "dark" && saved !== "blue" && saved !== "classic") {
            var cookies = document.cookie.split(";");
            var prefix = key + "=";
            var i;

            for (i = 0; i < cookies.length; i++) {
                var cookie = cookies[i].replace(/^\s+/, "");
                if (cookie.indexOf(prefix) === 0) {
                    saved = cookie.substring(prefix.length);
                    break;
                }
            }
        }

        return saved === "blue" || saved === "classic" ? "blue" : "dark";
    }

    function applyTheme(value) {
        theme = value;
        root.className = "theme-" + value;
    }

    function saveTheme() {
        var expires = new Date();
        expires.setTime(expires.getTime() + 31536000000);
        document.cookie = key + "=" + theme + "; expires="
            + expires.toUTCString() + "; path=/";

        try {
            if (window.localStorage) {
                window.localStorage.setItem(key, theme);
            }
        } catch (e) {}
    }

    applyTheme(getSavedTheme());

    return {
        current: function () {
            return theme;
        },
        toggle: function () {
            applyTheme(theme === "dark" ? "blue" : "dark");
            saveTheme();
            return theme;
        }
    };
})();
"""

THEME_TOGGLE_SCRIPT = r"""
(function () {
    var button = document.getElementById("theme-toggle");

    if (!button) {
        return;
    }

    function updateLabel(theme) {
        button.innerHTML = theme === "dark"
            ? "Switch to blue theme"
            : "Switch to dark theme";
    }

    updateLabel(siteThemeControl.current());
    button.onclick = function () {
        updateLabel(siteThemeControl.toggle());
    };
})();
"""


def get_releases():
    if not GITHUB_API:
        print("No GitHub repository configured; set VIDWAVE_OWNER/VIDWAVE_REPO.")
        return []

    request = urllib.request.Request(
        GITHUB_API + "?per_page=100",
        headers={
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "VidWave-Website-Builder",
        },
    )

    token = os.environ.get("GITHUB_TOKEN")
    if token:
        request.add_header("Authorization", f"Bearer {token}")

    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return json.loads(response.read().decode("utf-8"))
    except (urllib.error.URLError, urllib.error.HTTPError, OSError,
            json.JSONDecodeError) as error:
        print(f"Could not fetch GitHub releases: {error}")
        return []


def convert_markdown(source):
    lines = []
    list_item = re.compile(r" {0,3}(?:[-+*]|\d+[.)])\s+")
    in_fence = False

    for line in source.splitlines():
        if line.strip().startswith(("```", "~~~")):
            in_fence = not in_fence
            lines.append(line)
            continue

        if (
            not in_fence
            and list_item.match(line)
            and lines
            and lines[-1].strip()
            and not list_item.match(lines[-1])
        ):
            lines.append("")

        lines.append(line)

    return markdown.markdown(
        "\n".join(lines),
        extensions=["tables", "fenced_code", "sane_lists"],
    )


def page(title, content, root_path, active):
    title = html.escape(title)
    page_suffix = "" if title == "Home" else " /" + title

    def link(url, label, current=False):
        current_attr = ' aria-current="page"' if current else ""
        return (
            f'<li>&#9658; <a class="side-link" href="{url}"{current_attr}>'
            f"{label}</a></li>"
        )

    github_releases_link = ""
    if OWNER and REPO:
        github_releases_link = (
            f'<li>&#9658; <a class="side-link" href="https://github.com/'
            f'{OWNER}/{REPO}/releases" target="_blank" rel="noopener">'
            f"GitHub releases</a></li>"
        )

    return rf"""<!DOCTYPE HTML PUBLIC "-//W3C//DTD HTML 4.01 Transitional//EN"
    "http://www.w3.org/TR/html4/loose.dtd">
<html class="theme-dark">
<head>
    <title>{title} - {SITE_NAME}</title>
    <meta http-equiv="Content-Type"
          content="text/html; charset=UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <script type="text/javascript">
    {STYLESHEET_FALLBACK_SCRIPT}
    </script>
    <link rel="stylesheet" type="text/css"
        href="{root_path}style.css"
        data-local-url="{root_path}style.css"
        onerror="siteStylesheetFallback(this)">
    <link rel="stylesheet" type="text/css"
        href="{root_path}themes/theme-dark.css"
        data-local-url="{root_path}themes/theme-dark.css"
        onerror="siteStylesheetFallback(this)">
    <link rel="stylesheet" type="text/css"
          href="{root_path}theme-fallback.css">
    <script type="text/javascript">
    {THEME_INITIALIZER}
    </script>
</head>
<body id="top">
    <div class="window">
        <div class="window-header">
            <span>{SITE_NAME}{page_suffix}</span>
            <a href="#sidebar" class="jump-btn">Menu &#9660;</a>
        </div>

        <table class="container" border="0" cellpadding="0" cellspacing="15">
            <tr>
                <td class="main-content">
                    {content}
                </td>

                <td class="sidebar" id="sidebar" width="240">
                    <div class="sidebar-card">
                        <div class="sidebar-card-body" style="background-color: #EFEFFF;">
                            <a href="https://vidwave.me">
                                <img src="https://vidwave.me/u/site/logo-386f2ad07c10fa59.png"
                                     style="width: 100%; height: auto; max-width: 200px;"
                                     display="block" alt="VidWave logo">
                            </a>
                        </div>
                    </div>

                    <div class="sidebar-card">
                        <div class="sidebar-card-title">Pages</div>
                        <div class="sidebar-card-body">
                            <ul>
                                {link("./" if root_path == "./" else root_path.rstrip("/"), "Home", active == "home")}
                                {link(root_path + "readme/", "About the app (readme)", active == "readme")}
                                {link(root_path + "releases/", "Releases", active == "releases")}
                                {link(root_path + "downloads/", "Downloads", active == "downloads")}
                            </ul>
                        </div>
                    </div>

                    <div class="sidebar-card">
                        <div class="sidebar-card-title">Links</div>
                        <div class="sidebar-card-body">
                            <ul>
                                <li><a href="https://2010Tech.page.gd"">2010Tech's website</a></li>
                                <li><a href="https://2010tech2000.github.io/2010sssTV/"">2010sssTV</a></li>
                            </ul>
                        </div>
                    </div>

                    <div class="sidebar-card">
                        <div class="sidebar-card-title">Appearance</div>
                        <div class="sidebar-card-body">
                            <button type="button" class="btn" id="theme-toggle"
                                    style="display: block; width: 100%; box-sizing: border-box;">
                                Turn off dark theme
                            </button>
                        </div>
                    </div>
                </td>
            </tr>
        </table>
    </div>

    <div style="width: 100%; color: #FFFFFF; text-align: center; padding: 6px 0; text-shadow: 1px 1px 2px #000000; filter: drop-shadow(1px 1px 2px rgba(0, 0, 0, 0.7));">
        VidWave for Android | <a href="https://github.com/2010Tech2000/VidWave-for-android" style="color: #FFFFFF;">GitHub repository</a> | from 2010Tech
    </div>
    <script type="text/javascript">
    {THEME_TOGGLE_SCRIPT}
    </script>
</body>
</html>
"""


def write_page(route, title, content, active):
    root_path = "../" if route else "./"
    output_dir = OUTPUT / route if route else OUTPUT
    output_dir.mkdir(parents=True, exist_ok=True)
    (output_dir / "index.html").write_text(
        page(title, content, root_path, active),
        encoding="utf-8",
    )


def format_size(size):
    if size >= 1024 * 1024:
        return f"{size / (1024 * 1024):.2f} MB"
    if size >= 1024:
        return f"{size / 1024:.1f} KB"
    return f"{size} bytes"


def build_home():
    readme_path = ROOT / "README.md"
    intro_lines = []
    if readme_path.is_file():
        intro_lines = readme_path.read_text(encoding="utf-8-sig").splitlines()[:10]
        if intro_lines and intro_lines[0].startswith("# "):
            intro_lines[0] = "#" + intro_lines[0]
    intro = convert_markdown("\n".join(intro_lines)) if intro_lines else ""

    content = rf"""
    <div class="content-box markdown-body">{intro}</div>

    <div class="content-box">
        <h2>Explore the project</h2>

        <ul>
            <li><a href="readme/">Read about the application</a></li>
            <li><a href="releases/">View release notes</a></li>
            <li><a href="downloads/">Download the application</a></li>
        </ul>
    </div>
    """
    write_page("", "Home", content, "home")


def build_readme():
    readme_path = ROOT / "README.md"
    if readme_path.is_file():
        readme = readme_path.read_text(encoding="utf-8-sig")
        content = convert_markdown(readme)
        content = f'<div class="content-box markdown-body">{content}</div>'
    else:
        content = """
        <div class="content-box markdown-body">
            <h1>VidWave for Android</h1>
            <p>
                no readme available.
            </p>
        </div>
        """
    write_page("readme", "README", content, "readme")


def release_assets_markup(assets):
    if not assets:
        return ""

    rows = []
    for asset in assets:
        asset_name = html.escape(asset.get("name", "Download"))
        url = html.escape(asset.get("browser_download_url", ""), quote=True)
        size = format_size(asset.get("size", 0))
        count = asset.get("download_count", 0)
        count_label = "download" if count == 1 else "downloads"
        rows.append(
            "<tr>"
            f"<td class=\"release-asset-name\">"
            f"<a href=\"{url}\">{asset_name}</a>"
            f"</td>"
            f"<td class=\"release-asset-stats\">{size}</td>"
            f"<td class=\"release-asset-stats\">"
            f"{count} {count_label}</td>"
            "</tr>"
        )

    return (
        '<div class="release-assets">'
        f'<h4 class="release-assets-heading">Assets <span>({len(assets)})</span></h4>'
        '<table class="release-assets-table"'
        ' border="0" cellpadding="0" cellspacing="0">'
        "<tbody>" + "".join(rows) + "</tbody>"
        "</table>"
        "</div>"
    )


def build_releases(releases):
    content = ""

    if not releases:
        content += (
            '<div class="content-box"><p>No published releases yet.</p></div>'
        )
    else:
        for release in releases:
            name = html.escape(
                release.get("name") or release.get("tag_name", "Release")
            )
            tag = html.escape(release.get("tag_name", ""))
            date = html.escape((release.get("published_at") or "")[:10])
            body = convert_markdown(release.get("body") or "")
            assets = release_assets_markup(release.get("assets", []))

            content += (
                '<div class="content-box release">'
                f"<h3 class=\"release-title\">{name}</h3>"
                "<p class=\"metadata\">"
                f"Version: {tag} | Published: {date}</p>"
                f"<div class=\"markdown-body\">{body}</div>"
                f"{assets}"
                "</div>"
            )

    write_page("releases", "Releases", content, "releases")


def build_downloads(releases):
    content = '<div class="content-box"><h2>Downloads</h2>'

    if not releases:
        content += (
            "<p>No releases found on GitHub.</p>"
        )
    else:
        found_assets = False
        for release in releases:
            assets = release.get("assets", [])
            if not assets:
                continue
            found_assets = True
            name = html.escape(
                release.get("name") or release.get("tag_name", "Release")
            )
            tag = html.escape(release.get("tag_name", ""))
            content += f"<h3>{name} ({tag})</h3><ul>"
            for asset in assets:
                asset_name = html.escape(asset.get("name", "Download"))
                url = html.escape(asset.get("browser_download_url", ""), quote=True)
                size = format_size(asset.get("size", 0))
                content += (
                    "<li>"
                    f"<a href=\"{url}\">{asset_name}</a> ({size})"
                    "</li>"
                )
            content += "</ul>"
        if not found_assets:
            content += "<p>No downloadable release files yet.</p>"

    content += "</div>"
    write_page("downloads", "Downloads", content, "downloads")


def copy_stylesheets():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    (OUTPUT / "themes").mkdir(parents=True, exist_ok=True)

    shutil.copyfile(
        STYLE_BACKUP_DIR / "style.css",
        OUTPUT / "style.css",
    )
    shutil.copyfile(
        STYLE_BACKUP_DIR / "themes" / "theme-dark.css",
        OUTPUT / "themes" / "theme-dark.css",
    )
    shutil.copyfile(
        ROOT / "website" / "theme-fallback.css",
        OUTPUT / "theme-fallback.css",
    )


def copy_assets():
    assets_src = ASSET_DIR
    assets_dst = OUTPUT / "assets"
    if assets_src.is_dir():
        shutil.copytree(assets_src, assets_dst, dirs_exist_ok=True)


def main():
    print("Cleaning output...")
    if OUTPUT.exists():
        shutil.rmtree(OUTPUT)
    OUTPUT.mkdir(parents=True)

    print("Fetching GitHub releases...")
    releases = get_releases()

    print("Building pages...")
    build_home()
    build_readme()
    build_downloads(releases)
    build_releases(releases)

    print("Copying stylesheets...")
    copy_stylesheets()

    print("Copying assets...")
    copy_assets()

    (OUTPUT / ".nojekyll").write_text("", encoding="utf-8")
    print(f"Website generated successfully in {OUTPUT}")


if __name__ == "__main__":
    main()