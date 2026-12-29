import html, mimetypes, os, re, shutil, time, urllib.parse, urllib.request
import yt_dlp

UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"}


def _open(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=30)


def _save(resp, outdir):
    ctype = resp.headers.get_content_type()
    ext = mimetypes.guess_extension(ctype) or os.path.splitext(urllib.parse.urlparse(resp.url).path)[1]
    path = os.path.join(outdir, f"media_{int(time.time() * 1000)}{ext}")
    with open(path, "wb") as f:
        shutil.copyfileobj(resp, f)


def _is_media(resp):
    return resp.headers.get_content_maintype() in ("image", "video", "audio")


def download(url, outdir):
    # 1. Direct image/video link
    try:
        with _open(url) as r:
            if _is_media(r):
                _save(r, outdir)
                return
            page = r.read(3_000_000).decode("utf-8", "ignore")
    except Exception:
        page = ""
    # 2. Video sites supported by yt-dlp (single file, no ffmpeg needed)
    opts = {
        "outtmpl": os.path.join(outdir, "%(title).60B_%(id)s.%(ext)s"),
        "format": "best[ext=mp4][vcodec!=none][acodec!=none]/best[vcodec!=none][acodec!=none]/best",
        "noplaylist": True,
    }
    try:
        with yt_dlp.YoutubeDL(opts) as y:
            y.download([url])
        return
    except Exception as e:
        error = e
    # 3. Fallback: preview media declared by the web page
    for prop in ("og:video:secure_url", "og:video", "og:image"):
        for tag in re.findall(r"<meta[^>]+>", page):
            if re.search(rf"""["']{prop}["']""", tag):
                m = re.search(r"""content=["']([^"']+)""", tag)
                if m:
                    with _open(urllib.parse.urljoin(url, html.unescape(m.group(1)))) as r:
                        if _is_media(r):
                            _save(r, outdir)
                            return
    raise error
