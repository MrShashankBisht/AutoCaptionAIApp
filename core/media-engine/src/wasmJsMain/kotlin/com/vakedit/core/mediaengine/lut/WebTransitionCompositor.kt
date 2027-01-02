package com.vakedit.core.mediaengine.lut

import kotlin.js.JsAny

/**
 * Offscreen Canvas2D A -> B transition compositor implementing all 36 [com.vakedit.core.domain.model.TransitionType]
 * `shaderId`s (`1..36`) for Web (`wasmJsMain`) preview and WebCodecs/MediaRecorder export.
 */
internal object WebTransitionCompositor {

    fun createScratchCanvas(width: Int, height: Int): JsAny =
        createScratchCanvasJs(width.coerceAtLeast(2), height.coerceAtLeast(2))

    fun copyCanvas(src: JsAny, dest: JsAny, width: Int, height: Int) {
        copyCanvasJs(src, dest, width.coerceAtLeast(2), height.coerceAtLeast(2))
    }

    fun composite(
        dest: JsAny,
        outCanvas: JsAny,
        inCanvas: JsAny?,
        width: Int,
        height: Int,
        transId: Int,
        easedProgress: Float
    ) {
        val p = easedProgress.coerceIn(0f, 1f).toDouble()
        val hasIn = inCanvas != null
        val targetIn = inCanvas ?: outCanvas
        compositeTransitionJs(dest, outCanvas, targetIn, width.coerceAtLeast(2), height.coerceAtLeast(2), transId, p, hasIn)
    }
}

private fun createScratchCanvasJs(width: Int, height: Int): JsAny = js(
    """
    (() => {
        const c = document.createElement('canvas');
        c.width = width;
        c.height = height;
        return c;
    })()
    """
)

private fun copyCanvasJs(src: JsAny, dest: JsAny, width: Int, height: Int): Unit = js(
    """
    (() => {
        if (dest.width !== width) dest.width = width;
        if (dest.height !== height) dest.height = height;
        const ctx = dest.getContext('2d');
        ctx.clearRect(0, 0, width, height);
        ctx.drawImage(src, 0, 0, width, height);
    })()
    """
)

private fun compositeTransitionJs(
    dest: JsAny,
    outC: JsAny,
    inC: JsAny,
    w: Int,
    h: Int,
    id: Int,
    p: Double,
    hasIn: Boolean
): Unit = js(
    """
    (() => {
        if (dest.width !== w) dest.width = w;
        if (dest.height !== h) dest.height = h;
        const ctx = dest.getContext('2d');
        ctx.save();
        ctx.fillStyle = '#000000';
        ctx.fillRect(0, 0, w, h);
        if (id <= 0 || p <= 0.0005) {
            ctx.drawImage(outC, 0, 0, w, h);
            ctx.restore();
            return;
        }
        const midSpike = Math.sin(p * Math.PI);
        const smooth = (e0, e1, x) => {
            const t = Math.max(0, Math.min(1, (x - e0) / Math.max(0.0001, e1 - e0)));
            return t * t * (3 - 2 * t);
        };
        const drawCentered = (img, sc, dxNorm, dyNorm, rotDeg, alpha) => {
            if (alpha <= 0.001) return;
            ctx.save();
            ctx.globalAlpha = Math.max(0, Math.min(1, alpha));
            ctx.translate(w * (0.5 + dxNorm), h * (0.5 + dyNorm));
            if (rotDeg !== 0) ctx.rotate((rotDeg * Math.PI) / 180);
            ctx.scale(sc, sc);
            ctx.drawImage(img, -w / 2, -h / 2, w, h);
            ctx.restore();
        };

        if (id === 1) {
            if (!hasIn) drawCentered(outC, 1, 0, 0, 0, 1 - p);
            else if (p < 0.5) drawCentered(outC, 1, 0, 0, 0, 1 - p * 2);
            else drawCentered(inC, 1, 0, 0, 0, (p - 0.5) * 2);
        } else if (id === 2) {
            ctx.drawImage((p < 0.5 || !hasIn) ? outC : inC, 0, 0, w, h);
            ctx.fillStyle = 'rgba(255,255,255,' + Math.pow(midSpike, 0.75) + ')';
            ctx.fillRect(0, 0, w, h);
        } else if (id === 3) {
            const m = smooth(0.18, 0.82, p);
            drawCentered(outC, 1 + p * 0.9, 0, 0, 0, 1 - m);
            if (hasIn) drawCentered(inC, 0.62 + p * 0.38, 0, 0, 0, m);
        } else if (id === 4) {
            const m = smooth(0.2, 0.8, p);
            drawCentered(outC, 1 - p * 0.55, 0, 0, 0, 1 - m);
            if (hasIn) drawCentered(inC, 1.85 - p * 0.85, 0, 0, 0, m);
        } else if (id === 5 || id === 6) {
            drawCentered(outC, 1, 0, 0, 0, 1 - p);
            if (hasIn) drawCentered(inC, 1, 0, 0, 0, p);
        } else if (id === 7) {
            drawCentered(outC, 1, -p * 0.25, 0, 0, 1 - p * 0.35);
            if (hasIn) drawCentered(inC, 1, 1 - p, 0, 0, 1);
        } else if (id === 8) {
            drawCentered(outC, 1, p, 0, 0, 1);
            if (hasIn) drawCentered(inC, 1, -(1 - p), 0, 0, 1);
        } else if (id === 9) {
            ctx.drawImage(outC, 0, 0, w, h);
            if (hasIn) {
                ctx.save();
                ctx.beginPath();
                ctx.rect(0, 0, w * p, h);
                ctx.clip();
                ctx.drawImage(inC, 0, 0, w, h);
                ctx.restore();
            }
        } else if (id === 10) {
            const m = smooth(0.15, 0.85, p);
            ctx.save();
            ctx.filter = 'blur(' + (midSpike * 16).toFixed(1) + 'px)';
            drawCentered(outC, 1, 0, 0, 0, 1 - m);
            if (hasIn) drawCentered(inC, 1, 0, 0, 0, m);
            ctx.restore();
        } else if (id === 11) {
            const m = smooth(0.22, 0.78, p);
            drawCentered(outC, 1 + p * 0.45, 0, 0, p * 95, 1 - m);
            if (hasIn) drawCentered(inC, 1.45 - p * 0.45, 0, 0, (p - 1) * 95, m);
        } else if (id === 12) {
            const halfH = h * 0.5 * Math.abs(p - 0.5) * 2;
            ctx.save();
            ctx.beginPath();
            ctx.rect(0, h * 0.5 - halfH, w, halfH * 2);
            ctx.clip();
            ctx.drawImage((p < 0.5 || !hasIn) ? outC : inC, 0, 0, w, h);
            ctx.restore();
        } else if (id >= 13 && id <= 24) {
            ctx.drawImage(outC, 0, 0, w, h);
            if (hasIn) {
                ctx.save();
                ctx.beginPath();
                const cx = w * 0.5, cy = h * 0.5, maxR = Math.hypot(cx, cy);
                if (id === 13) {
                    ctx.arc(cx, cy, maxR * p, 0, Math.PI * 2);
                } else if (id === 14) {
                    const d = (cx + cy) * p;
                    ctx.moveTo(cx, cy - d); ctx.lineTo(cx + d, cy); ctx.lineTo(cx, cy + d); ctx.lineTo(cx - d, cy); ctx.closePath();
                } else if (id === 15) {
                    ctx.rect(cx - (w * p) / 2, cy - (h * p) / 2, w * p, h * p);
                } else if (id === 16) {
                    const sh = h / 8;
                    for (let i = 0; i < 8; i++) ctx.rect(0, i * sh, w, sh * p);
                } else if (id === 17) {
                    const sw = w / 8;
                    for (let i = 0; i < 8; i++) ctx.rect(i * sw, 0, sw * p, h);
                } else if (id === 18) {
                    const dg = (w + h) * p;
                    ctx.moveTo(0, 0); ctx.lineTo(dg, 0); ctx.lineTo(0, dg); ctx.closePath();
                } else if (id === 19) {
                    ctx.rect(cx - (w * p) / 2, 0, w * p, h);
                } else if (id === 20) {
                    ctx.moveTo(cx, cy);
                    ctx.arc(cx, cy, maxR * 1.4, -Math.PI / 2, -Math.PI / 2 + p * Math.PI * 2);
                    ctx.closePath();
                } else if (id === 21) {
                    const cols = 6, rows = 8, cw = w / cols, ch = h / rows;
                    for (let r = 0; r < rows; r++) for (let c = 0; c < cols; c++) {
                        const th = ((c + r) / (cols + rows)) * 0.7;
                        const tp = Math.max(0, Math.min(1, (p - th) / 0.3));
                        if (tp > 0.01) ctx.rect(c * cw + cw * (1 - tp) / 2, r * ch + ch * (1 - tp) / 2, cw * tp, ch * tp);
                    }
                } else if (id === 22) {
                    ctx.arc(cx, cy, maxR * p * 1.05, 0, Math.PI * 2);
                    ctx.arc(cx - w * 0.16, cy - h * 0.1, maxR * p * 0.68, 0, Math.PI * 2);
                    ctx.arc(cx + w * 0.18, cy + h * 0.12, maxR * p * 0.72, 0, Math.PI * 2);
                } else if (id === 23) {
                    const strips = 7, sh = h / strips;
                    for (let i = 0; i < strips; i++) {
                        const sw = w * p * 1.15;
                        ctx.rect(i % 2 === 0 ? 0 : w - sw, i * sh, sw, sh + 1);
                    }
                } else {
                    const outerR = maxR * 1.55 * p, innerR = outerR * 0.45;
                    for (let i = 0; i < 10; i++) {
                        const r = i % 2 === 0 ? outerR : innerR;
                        const a = ((-90 + i * 36) * Math.PI) / 180;
                        const x = cx + r * Math.cos(a), y = cy + r * Math.sin(a);
                        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
                    }
                    ctx.closePath();
                }
                ctx.clip();
                ctx.drawImage(inC, 0, 0, w, h);
                ctx.restore();
            }
        } else {
            const m = smooth(0.25, 0.75, p);
            const jitter = (id === 25 || id === 28 || id === 29) ? Math.sin(p * 42) * 0.025 * midSpike : 0;
            const slide = (id === 27) ? p * 0.85 : 0;
            const rot = (id === 34) ? p * 130 * midSpike : ((id === 36) ? midSpike * 40 : 0);
            const z = (id === 28 || id === 35 || id === 33) ? 1 + midSpike * 0.22 : 1;
            drawCentered(outC, z, jitter - slide, 0, rot, 1 - m);
            if (hasIn) drawCentered(inC, z, -jitter + (id === 27 ? (1 - p) * 0.85 : 0), 0, -rot * 0.5, m);
            if (id === 30 || id === 31) {
                ctx.fillStyle = id === 30 ? ('rgba(255,155,60,' + (midSpike * 0.65) + ')') : ('rgba(255,110,30,' + (midSpike * 0.72) + ')');
                ctx.fillRect(0, 0, w, h);
            }
        }
        ctx.restore();
    })()
    """
)
