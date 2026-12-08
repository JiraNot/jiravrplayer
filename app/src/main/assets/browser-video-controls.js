(function (action, commandId) {
    // Kept inside the page: no JavaScript-to-native bridge or URL extraction.
    const state = { id: commandId, status: "pending" };
    window.__jiraVrMediaCommand = state;
    try {
        const videos = Array.from(document.querySelectorAll("video"));
        const video = videos.find(v => !v.paused) || videos.sort(
            (a, b) => b.clientWidth * b.clientHeight - a.clientWidth * a.clientHeight
        )[0];
        if (!video) {
            state.status = "no-video";
        } else if (action === "Play/Pause") {
            if (video.paused) {
                Promise.resolve(video.play()).then(
                    () => { state.status = video.paused ? "failed" : "playing"; },
                    error => { state.status = error && error.name === "NotAllowedError" ? "blocked" : "failed"; }
                );
            } else {
                video.pause();
                state.status = "paused";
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
