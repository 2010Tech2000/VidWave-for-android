import hashlib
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
if "/" in REPOSITORY:
    OWNER, REPO = REPOSITORY.split("/", 1)
else:
    OWNER = os.environ.get("VIDWAVE_OWNER", "")
    REPO = os.environ.get("VIDWAVE_REPO", "")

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
        print("No GitHub repository configured; set GITHUB_REPOSITORY (owner/repo).")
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

    home_url = "./" if root_path == "./" else root_path.rstrip("/")

    return rf"""<!DOCTYPE HTML PUBLIC "-//W3C//DTD HTML 4.01 Transitional//EN"
    "http://www.w3.org/TR/html4/loose.dtd">
<html class="theme-dark">
<head>
    <title>{title} - {SITE_NAME}</title>
    <meta http-equiv="Content-Type"
          content="text/html; charset=UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="theme-color" content="#3A6EA5">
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
                        <div class="sidebar-card-body" style="text-align: center; padding: 10px;">
                            <img src="{root_path}assets/vidwave-icon.png" alt="VidWave"
                                 width="64" height="64" style="image-rendering: pixelated;">
                            <img src="{root_path}assets/vidwave-logo.png" alt="VidWave"
                                 style="width: 100%; max-width: 190px; height: auto; margin-top: 6px;">
                        </div>
                    </div>

                    <div class="sidebar-card">
                        <div class="sidebar-card-title">Pages</div>
                        <div class="sidebar-card-body">
                            <ul>
                                {link(home_url, "Home", active == "home")}
                                {link(root_path + "readme/", "About the app (readme)", active == "readme")}
                                {link(root_path + "downloads/", "Downloads", active == "downloads")}
                            </ul>
                        </div>
                    </div>

                    <div class="sidebar-card">
                        <div class="sidebar-card-title">VidWave</div>
                        <div class="sidebar-card-body">
                            <ul>
                                <li>&#9658; <a class="side-link" href="https://vidwave.me" target="_blank" rel="noopener">vidwave.me</a></li>
                                <li>&#9658; <a class="side-link" href="{root_path}downloads/">Downloads</a></li>
                                {github_releases_link}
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
        VidWave for Android &mdash;
        <a href="https://vidwave.me" style="color: #FFFFFF;">vidwave.me</a>
        | Android client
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

    readme_note = (
        "The README is left for the project author. Downloads are served from GitHub releases."
        if not readme_path.is_file()
        else ""
    )

    content = rf"""
    <div class="content-box">
        <div style="text-align: center; margin: 4px 0 12px;">
            <img src="assets/vidwave-logo.png" alt="VidWave"
                 style="width: 100%; max-width: 360px; height: auto;">
        </div>
        <h2 style="text-align: center; border: 0; margin: 0 0 6px;">VidWave for Android</h2>
        <p style="text-align: center; margin: 0 0 12px;">
            An Android client for <a href="https://vidwave.me">vidwave.me</a> &mdash;
            browse, search, watch, and manage your VidWave account from a phone.
        </p>
        {intro}
        <p style="text-align: center;">
            <a class="btn" href="readme/">Read the README</a>
            <a class="btn" href="downloads/">Download the app</a>
        </p>
        <p class="muted">{readme_note}</p>
    </div>

    <div class="content-box">
        <h2>What you can do</h2>
        <ul>
            <li>Browse standard feeds: Most recent, Most viewed, Top rated, Trending, Most popular, and Top favorites.</li>
            <li>Search for videos and open the player.</li>
            <li>Browse channels, add channels, and view subscriptions.</li>
            <li>Keep favorites, history, uploads, and playlists.</li>
            <li>Sign in with your VidWave username and app password to use account features.</li>
            <li>Toggle a signature, clear the thumbnail cache, and subscribe to the creator from Settings.</li>
        </ul>
    </div>

    <div class="content-box">
        <h2>About the app</h2>
        <p>
            VidWave for Android is an older Android client (version 0.4.0) built for
            devices running Android 1.5 and newer. It uses the VidWave GData API and
            is designed for the classic VidWave experience. The app is published as
            GitHub releases; see the Downloads page.
        </p>
    </div>

    <div class="content-box">
        <h2>Explore</h2>
        <ul>
            <li><a href="readme/">About the app (readme)</a></li>
            <li><a href="downloads/">Download VidWave</a></li>
            <li><a href="https://vidwave.me" target="_blank" rel="noopener">vidwave.me</a></li>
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
        <div class="content-box">
            <h2>README coming soon</h2>
            <p>
                The README for VidWave for Android is intentionally left for the
                project author. Add a <code>README.md</code> at the root of the
                project and run <code>python website/build.py</code> to generate
                this page from it.
            </p>
        </div>

        <div class="content-box">
            <h2>About VidWave for Android</h2>
            <p>
                VidWave is an Android client for <a href="https://vidwave.me">vidwave.me</a>.
                It browses feeds and search results, opens videos, and lets you manage
                channels, favorites, history, playlists, uploads, and subscriptions
                when you sign in.
            </p>
            <p>
                The app is built for older Android versions (minimum SDK 3 /
                Android 1.5, target SDK 10) and uses the VidWave GData API.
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
            "<p>No releases found on GitHub. Configure the repository with "
            "<code>GITHUB_REPOSITORY</code> (owner/repo) and attach APK files to a "
            "release.</p>"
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

    content += (
        "</div>"
        '<div class="content-box">'
        "<h2>Official site</h2>"
        "<p>For the live VidWave service, visit "
        '<a href="https://vidwave.me">vidwave.me</a>.</p>'
        "</div>"
    )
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