(function (customView, outputAspect) {
    const fullscreen = document.fullscreenElement || document.webkitFullscreenElement;
    const videos = fullscreen?.tagName === "VIDEO" ? [fullscreen] :
        Array.from((fullscreen || document).querySelectorAll("video"));
    const visible = videos.filter(v => v.videoWidth && v.videoHeight && v.clientWidth && v.clientHeight);
    const video = visible.find(v => !v.paused) || visible.sort(
        (a, b) => b.clientWidth * b.clientHeight - a.clientWidth * a.clientHeight
    )[0];
    if (!video) return null;

    const aspect = video.videoWidth / video.videoHeight;
    if (customView) {
        if (fullscreen !== video) return null;
        const width = Math.min(1, aspect / outputAspect);
        const height = Math.min(1, outputAspect / aspect);
        return [(1 - width) / 2, (1 - height) / 2, width, height, aspect];
    }

    const viewport = window.visualViewport;
    const rect = video.getBoundingClientRect();
    const style = getComputedStyle(video);
    if (!viewport || !rect.width || !rect.height || style.visibility !== "visible" ||
        style.transform !== "none" || style.clipPath !== "none" ||
        video.offsetWidth !== video.clientWidth || video.offsetHeight !== video.clientHeight ||
        style.padding !== "0px") return null;
    for (let parent = video.parentElement; parent; parent = parent.parentElement) {
        const parentStyle = getComputedStyle(parent);
        if (parentStyle.transform !== "none" || parentStyle.clipPath !== "none") return null;
        if (parentStyle.overflowX !== "visible" || parentStyle.overflowY !== "visible") {
            const bounds = parent.getBoundingClientRect();
            if ((parentStyle.overflowX !== "visible" && (rect.left < bounds.left || rect.right > bounds.right)) ||
                (parentStyle.overflowY !== "visible" && (rect.top < bounds.top || rect.bottom > bounds.bottom))) return null;
        }
    }

    let width = rect.width, height = rect.height;
    if (style.objectFit === "contain" && style.objectPosition === "50% 50%") {
        width = Math.min(width, height * aspect);
        height = Math.min(height, width / aspect);
    } else if (style.objectFit !== "fill" && Math.abs(rect.width / rect.height / aspect - 1) > .005) {
        return null;
    }
    const left = (rect.left + (rect.width - width) / 2 - viewport.offsetLeft) / viewport.width;
    const top = (rect.top + (rect.height - height) / 2 - viewport.offsetTop) / viewport.height;
    width /= viewport.width;
    height /= viewport.height;
    if (left < -.001 || top < -.001 || left + width > 1.001 || top + height > 1.001) return null;
    return [Math.max(0, left), Math.max(0, top), Math.min(width, 1 - left), Math.min(height, 1 - top), aspect];
})
