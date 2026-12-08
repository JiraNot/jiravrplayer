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
        if (!fullscreen || (fullscreen !== video && !fullscreen.contains?.(video))) return null;
        const width = Math.min(1, aspect / outputAspect);
        const height = Math.min(1, outputAspect / aspect);
        return [(1 - width) / 2, (1 - height) / 2, width, height, aspect];
    }

    const viewport = window.visualViewport;
    const rect = video.getBoundingClientRect();
    const style = getComputedStyle(video);
    const axisAligned = value => {
        if (value === "none") return true;
        const match = value.match(/^matrix\(([^)]+)\)$/);
        if (!match) return false;
        const [a,b,c,d,x,y] = match[1].split(",").map(Number);
        return [a,b,c,d,x,y].every(Number.isFinite) && a>0 && d>0 &&
            Math.abs(b)<0.0001 && Math.abs(c)<0.0001;
    };
    const rounding = 1.5;
    if (!viewport || !rect.width || !rect.height || style.visibility !== "visible" ||
        !axisAligned(style.transform) || style.clipPath !== "none" ||
        video.offsetWidth !== video.clientWidth || video.offsetHeight !== video.clientHeight ||
        style.padding !== "0px") return null;
    let width = rect.width, height = rect.height;
    if (["contain", "scale-down", "none"].includes(style.objectFit) && style.objectPosition === "50% 50%") {
        if (style.objectFit !== "contain") {
            width = Math.min(width, video.videoWidth);
            height = Math.min(height, video.videoHeight);
        }
        width = Math.min(width, height * aspect);
        height = Math.min(height, width / aspect);
    } else if (style.objectFit !== "fill" && Math.abs(rect.width / rect.height / aspect - 1) > .012) {
        return null;
    }
    const imageLeft = rect.left + (rect.width - width) / 2;
    const imageTop = rect.top + (rect.height - height) / 2;
    for (let parent = video.parentElement; parent; parent = parent.parentElement) {
        const parentStyle = getComputedStyle(parent);
        if (!axisAligned(parentStyle.transform) || parentStyle.clipPath !== "none") return null;
        if (parentStyle.overflowX !== "visible" || parentStyle.overflowY !== "visible") {
            const bounds = parent.getBoundingClientRect();
            if ((parentStyle.overflowX !== "visible" &&
                 (imageLeft < bounds.left-rounding || imageLeft+width > bounds.right+rounding)) ||
                (parentStyle.overflowY !== "visible" &&
                 (imageTop < bounds.top-rounding || imageTop+height > bounds.bottom+rounding))) return null;
        }
    }
    const left = (imageLeft - viewport.offsetLeft) / viewport.width;
    const top = (imageTop - viewport.offsetTop) / viewport.height;
    width /= viewport.width;
    height /= viewport.height;
    if (left < -.001 || top < -.001 || left + width > 1.001 || top + height > 1.001) return null;
    return [Math.max(0, left), Math.max(0, top), Math.min(width, 1 - left), Math.min(height, 1 - top), aspect];
})
