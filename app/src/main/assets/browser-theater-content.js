(function () {
    const host = location.hostname;
    const youtube = host === "youtube.com" || host.endsWith(".youtube.com");
    const bili = /(^|\.)bilibili\.(tv|com)$/.test(host);
    if (!youtube && !bili) return null;
    const text = (value, limit) => (value || "").replace(/\s+/g, " ").trim().slice(0, limit);
    const links = [];
    const seen = new Set();
    for (const anchor of document.querySelectorAll("a[href]")) {
        const url = new URL(anchor.href, location.href);
        if (url.origin !== location.origin || url.href === location.href) continue;
        const video = youtube ? url.pathname === "/watch" && url.searchParams.has("v") :
            /\/(play|video)\//.test(url.pathname);
        const playlist = youtube && url.pathname === "/playlist" && url.searchParams.has("list");
        if (!video && !playlist) continue;
        const card = anchor.closest("ytm-compact-video-renderer,ytm-video-with-context-renderer,ytm-playlist-panel-video-renderer");
        const name = text(anchor.getAttribute("aria-label") || anchor.title || anchor.innerText ||
            card?.querySelector("h3,h4,.media-item-headline")?.textContent, 100);
        if (!name || seen.has(url.href)) continue;
        seen.add(url.href);
        links.push({ name, url: url.href });
        if (links.length >= 18) break;
    }
    const comments = Array.from(document.querySelectorAll(
        "ytm-comment-renderer .comment-text,ytm-comment-view-model .yt-core-attributed-string,#content-text,.reply-content,.comment-content"
    ), node => text(node.textContent, 160)).filter(Boolean);
    return { title: text(document.title, 90), links, comments: [...new Set(comments)].slice(0, 18) };
})()
