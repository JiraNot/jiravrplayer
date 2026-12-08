(function () {
    function active(doc) {
        const full = doc.fullscreenElement || doc.webkitFullscreenElement;
        if (full?.tagName === "VIDEO") return full;
        const root = full || doc;
        const videos = Array.from(root.querySelectorAll("video")).filter(v =>
            v.clientWidth >= 120 && v.clientHeight >= 65 &&
            (v.readyState > 0 || v.currentSrc || v.src || v.querySelector("source"))
        );
        const selected = videos.find(v => !v.paused && !v.ended) || videos.sort(
            (a,b) => b.clientWidth*b.clientHeight - a.clientWidth*a.clientHeight
        )[0];
        if (selected) return selected;
        const frames = full?.tagName === "IFRAME" ? [full] : root.querySelectorAll("iframe");
        for (const frame of frames) {
            if (frame.clientWidth >= 120 && frame.clientHeight >= 65 && frame.contentDocument) {
                const video = active(frame.contentDocument);
                if (video) return video;
            }
        }
        return null;
    }

    const video = active(document);
    if (!video) return null;
    return {
        paused: video.paused || video.ended,
        time: Number.isFinite(video.currentTime) ? video.currentTime : 0,
        duration: Number.isFinite(video.duration) ? video.duration : 0,
        issue: video.error ? "media-error" : pausedForProvider(video) ? "app-required" : null
    };

    function pausedForProvider(video) {
        if (!video.paused && !video.ended) return false;
        const host = document.location?.hostname || "";
        if (!/(^|\.)bilibili\.tv$/.test(host) && !/(^|\.)youtube\.com$/.test(host)) return false;
        return [...document.querySelectorAll("button,a,[role=button]")].some(element => {
            const label = (element.innerText || "").trim();
            const rect = element.getBoundingClientRect();
            if (rect.width <= 0 || rect.height <= 0) return false;
            return /^(?:รับชมใน\s*BiliBili|Watch in (?:the )?BiliBili(?: app)?|Watch (?:this video )?(?:on|in) YouTube)$/i.test(label);
        });
    }
})()
