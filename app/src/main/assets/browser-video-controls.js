(function (action, commandId) {
    // Kept inside the page: no JavaScript-to-native bridge or URL extraction.
    const state = { id: commandId, status: "pending" };
    window.__jiraVrMediaCommand = state;
    try {
        const videos = [];
        function visit(doc) {
            const fullscreen = doc.fullscreenElement || doc.webkitFullscreenElement;
            if (fullscreen?.tagName === "VIDEO") {
                videos.push(fullscreen);
                return;
            }
            const container = fullscreen || doc;
            videos.push(...container.querySelectorAll("video"));
            const frames = fullscreen?.tagName === "IFRAME" ? [fullscreen] : container.querySelectorAll("iframe");
            for (const frame of frames) {
                // contentDocument is null for cross-origin or sandboxed players.
                if (frame.contentDocument) visit(frame.contentDocument);
            }
        }
        visit(document);
        const visible = videos.filter(v => v.clientWidth > 0 && v.clientHeight > 0);
        const bySize = (a, b) => b.clientWidth * b.clientHeight - a.clientWidth * a.clientHeight;
        const video = visible.filter(v => !v.paused && !v.ended).sort(bySize)[0] || visible.sort(bySize)[0];
        if (!video) {
            state.status = "no-video";
        } else if (action === "Play/Pause" || action === "Play if paused") {
            if (video.paused || video.ended) {
                Promise.resolve(video.play()).then(
                    () => { state.status = video.paused ? "failed" : "playing"; },
                    error => { state.status = error && error.name === "NotAllowedError" ? "blocked" : "failed"; }
                );
            } else if (action === "Play/Pause") {
                video.pause();
                state.status = "paused";
            } else {
                state.status = "playing";
            }
        } else if (action === "-10s" || action === "+10s") {
            const delta = action === "-10s" ? -10 : 10;
            const duration = Number.isFinite(video.duration) ? video.duration : Infinity;
            video.currentTime = Math.max(0, Math.min(duration, video.currentTime + delta));
            state.status = "seeked";
        } else {
            state.status = "unsupported";
        }
    } catch (error) {
        state.status = error && error.name === "NotAllowedError" ? "blocked" : "failed";
    }
    return state.status;
})
