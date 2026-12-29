package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskPoint

/**
 * Shared OpenGL ES 2.0 SDF mask uniforms, custom-polygon packing, and fragment shader
 * evaluation shared by [AndroidProVideoGlEffect] and [com.vakedit.core.mediaengine.preview.AndroidEglPreviewRenderer].
 */
internal object AndroidMaskGlsl {

    fun aspectScaleFor(widthPx: Int, heightPx: Int): FloatArray {
        val w = widthPx.coerceAtLeast(1).toFloat()
        val h = heightPx.coerceAtLeast(1).toFloat()
        val aspect = (w / h).coerceIn(0.2f, 5.0f)
        val ax = if (aspect >= 1f) aspect else 1f
        val ay = if (aspect >= 1f) 1f else 1f / aspect
        return floatArrayOf(ax, ay)
    }

    /**
     * Packs up to 16 normalized [MaskPoint]s into 8 `vec4` uniforms (`uCustomPack0..7`)
     * so every GLES 2.0 driver resolves uniform names without array-indexing issues.
     */
    fun packCustomPoints(points: List<MaskPoint>): Array<FloatArray> {
        val packs = Array(8) { FloatArray(4) }
        val limit = points.size.coerceAtMost(LayerMask.MAX_CUSTOM_POINTS)
        for (i in 0 until limit) {
            val packIdx = i / 2
            val offset = (i % 2) * 2
            packs[packIdx][offset] = points[i].xNorm
            packs[packIdx][offset + 1] = points[i].yNorm
        }
        return packs
    }

    const val UNIFORMS_GLSL: String = """
        uniform int uMaskShape;
        uniform float uMaskFeather;
        uniform float uMaskScale;
        uniform vec2 uMaskScaleXY;
        uniform vec2 uMaskRot;
        uniform vec2 uMaskPos;
        uniform float uMaskCornerRadius;
        uniform vec2 uAspectScale;
        uniform int uMaskInvert;
        uniform int uCustomCount;
        uniform vec4 uCustomPack0;
        uniform vec4 uCustomPack1;
        uniform vec4 uCustomPack2;
        uniform vec4 uCustomPack3;
        uniform vec4 uCustomPack4;
        uniform vec4 uCustomPack5;
        uniform vec4 uCustomPack6;
        uniform vec4 uCustomPack7;
    """

    const val EVAL_MASK_GLSL: String = """
        vec2 getCustomMaskPt(int idx) {
            if (idx == 0) return uCustomPack0.xy;
            if (idx == 1) return uCustomPack0.zw;
            if (idx == 2) return uCustomPack1.xy;
            if (idx == 3) return uCustomPack1.zw;
            if (idx == 4) return uCustomPack2.xy;
            if (idx == 5) return uCustomPack2.zw;
            if (idx == 6) return uCustomPack3.xy;
            if (idx == 7) return uCustomPack3.zw;
            if (idx == 8) return uCustomPack4.xy;
            if (idx == 9) return uCustomPack4.zw;
            if (idx == 10) return uCustomPack5.xy;
            if (idx == 11) return uCustomPack5.zw;
            if (idx == 12) return uCustomPack6.xy;
            if (idx == 13) return uCustomPack6.zw;
            if (idx == 14) return uCustomPack7.xy;
            return uCustomPack7.zw;
        }

        float evalCustomPolygon(vec2 uv) {
            if (uCustomCount < 3) return -1.0;
            vec2 p = uv * uAspectScale;
            vec2 v0 = getCustomMaskPt(0) * uAspectScale;
            float d = dot(p - v0, p - v0);
            float s = 1.0;
            for (int i = 0; i < 16; i++) {
                if (i >= uCustomCount) break;
                int nextIdx = (i + 1 >= uCustomCount) ? 0 : (i + 1);
                vec2 a = getCustomMaskPt(i) * uAspectScale;
                vec2 b = getCustomMaskPt(nextIdx) * uAspectScale;
                vec2 e = b - a;
                vec2 w = p - a;
                float ee = max(dot(e, e), 0.000001);
                vec2 q = w - e * clamp(dot(w, e) / ee, 0.0, 1.0);
                d = min(d, dot(q, q));
                bvec3 cond = bvec3(p.y >= a.y, p.y < b.y, e.x * w.y > e.y * w.x);
                if (all(cond) || all(not(cond))) {
                    s *= -1.0;
                }
            }
            return s * sqrt(d);
        }

        float evalMask(vec2 uv) {
            if (uMaskShape == 0) return 1.0;
            float d = 0.0;
            if (uMaskShape == 6) {
                d = evalCustomPolygon(uv);
            } else {
                vec2 s = (uv - uMaskPos) * uAspectScale;
                vec2 r = vec2(
                    s.x * uMaskRot.x + s.y * uMaskRot.y,
                    -s.x * uMaskRot.y + s.y * uMaskRot.x
                );
                float sc = max(uMaskScale, 0.1);
                float sx = max(uMaskScaleXY.x, 0.1);
                float sy = max(uMaskScaleXY.y, 0.1);
                if (uMaskShape == 1) {
                    // Radial (Circle / Ellipse)
                    vec2 rad = vec2(0.35 * sc * sx, 0.35 * sc * sy);
                    float k0 = length(r / rad);
                    float k1 = length(r / (rad * rad));
                    d = (k1 > 0.00001) ? k0 * (k0 - 1.0) / k1 : -min(rad.x, rad.y);
                } else if (uMaskShape == 2) {
                    // Rounded Rectangle
                    float hx = 0.35 * sc * sx;
                    float hy = 0.25 * sc * sy;
                    float cr = clamp(uMaskCornerRadius, 0.0, 0.5) * min(hx, hy) * 2.0;
                    vec2 q = abs(r) - vec2(hx - cr, hy - cr);
                    d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
                } else if (uMaskShape == 3) {
                    // Linear
                    d = r.y;
                } else if (uMaskShape == 4) {
                    // Mirror
                    d = abs(r.y) - 0.22 * sc * sy;
                } else if (uMaskShape == 5) {
                    // 5-Point Star
                    vec2 p = vec2(r.x / sx, -r.y / sy) / sc;
                    float sr = 0.38;
                    float rf = 0.45;
                    vec2 k1 = vec2(0.80901699, -0.58778525);
                    vec2 k2 = vec2(-0.80901699, -0.58778525);
                    p.x = abs(p.x);
                    p -= 2.0 * max(dot(k1, p), 0.0) * k1;
                    p -= 2.0 * max(dot(k2, p), 0.0) * k2;
                    p.x = abs(p.x);
                    p.y -= sr;
                    vec2 ba = rf * vec2(-k1.y, k1.x) - vec2(0.0, 1.0);
                    float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, sr);
                    float sd = length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
                    d = sd * sc * min(sx, sy);
                } else if (uMaskShape == 7) {
                    // Heart
                    vec2 p = vec2(r.x / sx, -r.y / sy) / (sc * 0.55);
                    p.y += 0.5;
                    p.x = abs(p.x);
                    if (p.y + p.x > 1.0) {
                        vec2 hp = p - vec2(0.25, 0.75);
                        d = sqrt(dot(hp, hp)) - 0.35355339;
                    } else {
                        vec2 h1 = p - vec2(0.0, 1.0);
                        vec2 h2 = p - 0.5 * max(p.x + p.y, 0.0);
                        float d1 = dot(h1, h1);
                        float d2 = dot(h2, h2);
                        d = sqrt(min(d1, d2)) * sign(p.x - p.y);
                    }
                    d = d * 0.55 * sc * min(sx, sy);
                } else if (uMaskShape == 8) {
                    // Diamond
                    float hx = 0.35 * sc * sx;
                    float hy = 0.35 * sc * sy;
                    float gLen = length(vec2(1.0 / hx, 1.0 / hy));
                    d = (abs(r.x) / hx + abs(r.y) / hy - 1.0) / gLen;
                } else {
                    // Triangle (shaderId == 9)
                    vec2 p = vec2(r.x / sx, -r.y / sy) / sc;
                    float tr = 0.35;
                    float k = 1.7320508;
                    p.x = abs(p.x) - tr;
                    p.y = p.y + tr / k;
                    if (p.x + k * p.y > 0.0) {
                        p = vec2(p.x - k * p.y, -k * p.x - p.y) * 0.5;
                    }
                    p.x -= clamp(p.x, -2.0 * tr, 0.0);
                    d = (-length(p) * sign(p.y)) * sc * min(sx, sy);
                }
            }
            float f = max(uMaskFeather, 0.002);
            float m = 1.0 - smoothstep(-f, f, d);
            return (uMaskInvert == 1) ? (1.0 - m) : m;
        }
    """
}
