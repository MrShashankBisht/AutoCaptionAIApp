package com.vakedit.core.mediaengine.lut

/**
 * OpenGL ES 2.0 vertex and fragment shaders implementing all 36 [com.vakedit.core.domain.model.TransitionType]
 * transitions (`Base` 1..12, `Matte` 13..24, `Effect` 25..36) for both live dual-texture EGL preview
 * and Media3 Transformer export composition.
 */
internal object AndroidTransitionGlsl {

    const val COMPOSITE_VERTEX_SHADER: String = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = aTexCoord;
        }
    """

    const val MEDIA3_VERTEX_SHADER: String = """
        attribute vec4 aFramePosition;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aFramePosition;
            vTexCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
        }
    """

    /**
     * Evaluates all 36 transition shader IDs between `uOutgoingTex` (Clip A) and
     * `uIncomingTex` (Clip B), falling back cleanly to dip/reveal when `uHasIncoming == 0`.
     */
    const val COMPOSITE_FRAGMENT_SHADER: String = """
        precision highp float;
        uniform sampler2D uOutgoingTex;
        uniform sampler2D uIncomingTex;
        uniform int uTransId;
        uniform float uProgress;
        uniform int uHasIncoming;
        uniform int uFlipIncomingY;
        uniform vec2 uResolution;
        uniform float uTime;
        varying vec2 vTexCoord;

        const float PI = 3.14159265359;
        const float TWO_PI = 6.28318530718;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float fbmNoise(vec2 p) {
            float v = 0.0;
            v += 0.55 * valueNoise(p);
            v += 0.30 * valueNoise(p * 2.03 + vec2(1.7, 9.2));
            v += 0.15 * valueNoise(p * 4.07 + vec2(8.3, 2.8));
            return v;
        }

        vec4 sampleOut(vec2 uv) {
            if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                return vec4(0.0, 0.0, 0.0, 1.0);
            }
            return texture2D(uOutgoingTex, clamp(uv, 0.001, 0.999));
        }

        vec4 sampleIn(vec2 uv) {
            if (uHasIncoming == 0) {
                return vec4(0.0, 0.0, 0.0, 1.0);
            }
            if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                return vec4(0.0, 0.0, 0.0, 1.0);
            }
            vec2 mapped = (uFlipIncomingY == 1) ? vec2(uv.x, 1.0 - uv.y) : uv;
            return texture2D(uIncomingTex, clamp(mapped, 0.001, 0.999));
        }

        vec2 rotatePoint(vec2 p, float angle) {
            float c = cos(angle);
            float s = sin(angle);
            return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
        }

        float starSdf(vec2 p) {
            float sr = 0.5;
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
            return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
        }

        vec3 sampleBlurredOut(vec2 uv, vec2 stepVec) {
            vec3 acc = sampleOut(uv).rgb * 0.28;
            acc += sampleOut(uv + stepVec).rgb * 0.20;
            acc += sampleOut(uv - stepVec).rgb * 0.20;
            acc += sampleOut(uv + stepVec * 2.2).rgb * 0.16;
            acc += sampleOut(uv - stepVec * 2.2).rgb * 0.16;
            return acc;
        }

        vec3 sampleBlurredIn(vec2 uv, vec2 stepVec) {
            vec3 acc = sampleIn(uv).rgb * 0.28;
            acc += sampleIn(uv + stepVec).rgb * 0.20;
            acc += sampleIn(uv - stepVec).rgb * 0.20;
            acc += sampleIn(uv + stepVec * 2.2).rgb * 0.16;
            acc += sampleIn(uv - stepVec * 2.2).rgb * 0.16;
            return acc;
        }

        void main() {
            vec2 uv = vTexCoord;
            float p = clamp(uProgress, 0.0, 1.0);
            if (uTransId <= 0 || p <= 0.0005) {
                gl_FragColor = sampleOut(uv);
                return;
            }
            if (p >= 0.9995 && uHasIncoming == 1) {
                gl_FragColor = sampleIn(uv);
                return;
            }

            float aspect = uResolution.x / max(uResolution.y, 1.0);
            vec2 centered = (uv - 0.5) * vec2(aspect, 1.0);
            float maxRadius = length(vec2(aspect * 0.5, 0.5));
            float midSpike = sin(p * PI);

            vec4 outCol = sampleOut(uv);
            vec4 inCol = sampleIn(uv);
            vec3 color = mix(outCol.rgb, inCol.rgb, p);

            // ---------------- BASE (1..12) ----------------
            if (uTransId == 1) {
                // Black (dip through black)
                if (uHasIncoming == 0) {
                    color = outCol.rgb * (1.0 - p);
                } else if (p < 0.5) {
                    color = mix(outCol.rgb, vec3(0.0), p * 2.0);
                } else {
                    color = mix(vec3(0.0), inCol.rgb, (p - 0.5) * 2.0);
                }
            } else if (uTransId == 2) {
                // White (dip / flash through white)
                float flash = pow(midSpike, 0.75);
                vec3 baseMix = mix(outCol.rgb, inCol.rgb, step(0.5, p));
                color = mix(baseMix, vec3(1.0), flash);
            } else if (uTransId == 3) {
                // Zoom 1 (punch-in zoom forward)
                float scaleA = 1.0 + p * 0.9;
                float scaleB = mix(0.62, 1.0, p);
                vec2 uvA = (uv - 0.5) / scaleA + 0.5;
                vec2 uvB = (uv - 0.5) / scaleB + 0.5;
                color = mix(sampleOut(uvA).rgb, sampleIn(uvB).rgb, smoothstep(0.18, 0.82, p));
            } else if (uTransId == 4) {
                // Zoom 2 (tunnel zoom out)
                float scaleA = mix(1.0, 0.45, p);
                float scaleB = mix(1.85, 1.0, p);
                vec2 uvA = (uv - 0.5) / scaleA + 0.5;
                vec2 uvB = (uv - 0.5) / scaleB + 0.5;
                color = mix(sampleOut(uvA).rgb, sampleIn(uvB).rgb, smoothstep(0.2, 0.8, p));
            } else if (uTransId == 5) {
                // Dissolve 1 (soft organic diamond-luma dissolve)
                float n = fbmNoise(uv * vec2(aspect * 7.0, 7.0));
                float pattern = n * 0.42 + (1.0 - abs(uv.x - 0.5) - abs(uv.y - 0.5)) * 0.28 + 0.15;
                color = mix(outCol.rgb, inCol.rgb, smoothstep(pattern - 0.22, pattern + 0.22, p * 1.25 - 0.12));
            } else if (uTransId == 6) {
                // Dissolve 2 (optical crossfade)
                color = mix(outCol.rgb, inCol.rgb, p);
            } else if (uTransId == 7) {
                // Slide Left (Clip B slides in from right over darkening Clip A)
                vec2 uvA = uv + vec2(p * 0.25, 0.0);
                vec2 uvB = uv - vec2(1.0 - p, 0.0);
                if (uvB.x >= 0.0) {
                    color = sampleIn(uvB).rgb;
                } else {
                    color = sampleOut(uvA).rgb * (1.0 - p * 0.35);
                }
            } else if (uTransId == 8) {
                // Push (Clip B pushes Clip A rightward)
                vec2 uvB = uv + vec2(1.0 - p, 0.0);
                vec2 uvA = uv - vec2(p, 0.0);
                color = (uv.x < p) ? sampleIn(uvB).rgb : sampleOut(uvA).rgb;
            } else if (uTransId == 9) {
                // Wipe (feathered left-to-right wipe)
                float edge = smoothstep(p * 1.08 - 0.08, p * 1.08, uv.x);
                color = mix(inCol.rgb, outCol.rgb, edge);
            } else if (uTransId == 10) {
                // Blur (bidirectional Gaussian blur across cut)
                float b = midSpike * 0.018;
                vec3 aBlur = sampleBlurredOut(uv, vec2(b, b * 0.5));
                vec3 bBlur = sampleBlurredIn(uv, vec2(b, -b * 0.5));
                color = mix(aBlur, bBlur, smoothstep(0.15, 0.85, p));
            } else if (uTransId == 11) {
                // Rotate 1 (whip spin A out, B counter-spins in)
                float sA = 1.0 + p * 0.45;
                float sB = 1.45 - p * 0.45;
                vec2 rA = rotatePoint(centered, p * 1.65) / (vec2(aspect, 1.0) * sA) + 0.5;
                vec2 rB = rotatePoint(centered, (p - 1.0) * 1.65) / (vec2(aspect, 1.0) * sB) + 0.5;
                color = mix(sampleOut(rA).rgb, sampleIn(rB).rgb, smoothstep(0.22, 0.78, p));
            } else if (uTransId == 12) {
                // Blink (eyelid shutter close and open)
                float openH = abs(p - 0.5) * 2.0;
                float dy = abs(uv.y - 0.5) * 2.0;
                float visible = 1.0 - smoothstep(openH - 0.04, openH + 0.04, dy);
                vec3 baseRgb = (p < 0.5) ? outCol.rgb : inCol.rgb;
                color = baseRgb * visible;

            // ---------------- MATTE (13..24) ----------------
            } else if (uTransId == 13) {
                // Circle Iris
                float r = length(centered);
                float reveal = 1.0 - smoothstep(p * (maxRadius + 0.04) - 0.025, p * (maxRadius + 0.04) + 0.025, r);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 14) {
                // Diamond
                float maxD = (aspect * 0.5) + 0.5;
                float d = abs(centered.x) + abs(centered.y);
                float reveal = 1.0 - smoothstep(p * (maxD + 0.05) - 0.025, p * (maxD + 0.05) + 0.025, d);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 15) {
                // Box Split (expanding rectangle from center)
                float d = max(abs(uv.x - 0.5), abs(uv.y - 0.5)) * 2.0;
                float reveal = 1.0 - smoothstep(p * 1.04 - 0.02, p * 1.04 + 0.02, d);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 16) {
                // Blinds H (horizontal shutter slats)
                float slat = fract(uv.y * 8.0);
                float reveal = 1.0 - smoothstep(p * 1.06 - 0.03, p * 1.06 + 0.03, slat);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 17) {
                // Blinds V (vertical shutter slats)
                float slat = fract(uv.x * 8.0);
                float reveal = 1.0 - smoothstep(p * 1.06 - 0.03, p * 1.06 + 0.03, slat);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 18) {
                // Diagonal (45 degree wipe from top-left to bottom-right)
                float diag = (uv.x + (1.0 - uv.y)) * 0.5;
                float reveal = 1.0 - smoothstep(p * 1.08 - 0.04, p * 1.08 + 0.04, diag);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 19) {
                // Barn Door (vertical center opening outward)
                float d = abs(uv.x - 0.5) * 2.0;
                float reveal = 1.0 - smoothstep(p * 1.06 - 0.03, p * 1.06 + 0.03, d);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 20) {
                // Clock Sweep (360deg clockwise from 12 o'clock)
                vec2 v = uv - 0.5;
                float ang = atan(v.x, v.y + 0.00001);
                float normAng = fract(ang / TWO_PI);
                float reveal = 1.0 - smoothstep(p * 1.04 - 0.02, p * 1.04 + 0.02, normAng);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 21) {
                // Grid Mosaic (staggered 6x10 tiles)
                vec2 cell = floor(uv * vec2(6.0, 10.0));
                float rnd = hash21(cell) * 0.6 + ((cell.x / 6.0) + (1.0 - cell.y / 10.0)) * 0.2;
                float reveal = 1.0 - smoothstep(p * 1.08 - 0.05, p * 1.08 + 0.05, rnd);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 22) {
                // Ink Splash (organic noise bleed spread)
                float rad = length(centered) / maxRadius;
                float n = fbmNoise(centered * 5.5 + vec2(3.1, 1.4));
                float field = rad * 0.55 + n * 0.45;
                float reveal = 1.0 - smoothstep(p * 1.12 - 0.06, p * 1.12 + 0.06, field);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 23) {
                // Paint Brush (alternating horizontal brush strokes)
                float row = floor(uv.y * 7.0);
                float dir = mod(row, 2.0);
                float sweep = (dir < 0.5) ? uv.x : (1.0 - uv.x);
                float stagger = fract(row * 0.37) * 0.25;
                float streakNoise = valueNoise(vec2(uv.x * 10.0, uv.y * 42.0)) * 0.14;
                float val = sweep * 0.65 + stagger + streakNoise;
                float reveal = 1.0 - smoothstep(p * 1.12 - 0.04, p * 1.12 + 0.04, val);
                color = mix(outCol.rgb, inCol.rgb, reveal);
            } else if (uTransId == 24) {
                // Starburst (5-point star SDF expansion)
                float scale = max(p * maxRadius * 5.2, 0.001);
                float d = starSdf(vec2(centered.x, -centered.y) / scale);
                float reveal = 1.0 - smoothstep(-0.03, 0.03, d);
                color = mix(outCol.rgb, inCol.rgb, reveal);

            // ---------------- EFFECT (25..36) ----------------
            } else if (uTransId == 25) {
                // Glitch (digital tearing + RGB channel split)
                float slice = floor(uv.y * 28.0);
                float jitter = (hash21(vec2(slice, floor(p * 24.0))) - 0.5) * 0.14 * midSpike;
                float block = step(0.65 - midSpike * 0.35, hash21(vec2(floor(uv.x * 8.0), slice + floor(p * 16.0))));
                vec2 gUv = uv + vec2(jitter + block * 0.04 * midSpike, 0.0);
                float split = 0.018 * midSpike;
                vec3 aCol = vec3(
                    sampleOut(gUv + vec2(split, 0.0)).r,
                    sampleOut(gUv).g,
                    sampleOut(gUv - vec2(split, 0.0)).b
                );
                vec3 bCol = vec3(
                    sampleIn(gUv - vec2(split, 0.0)).r,
                    sampleIn(gUv).g,
                    sampleIn(gUv + vec2(split, 0.0)).b
                );
                color = mix(aCol, bCol, smoothstep(0.35, 0.65, p));
            } else if (uTransId == 26) {
                // RGB Split (chromatic surge)
                vec2 dir = normalize(uv - 0.5 + vec2(0.0001));
                float amp = 0.032 * midSpike;
                vec3 aRgb = vec3(
                    sampleOut(uv + dir * amp).r,
                    sampleOut(uv).g,
                    sampleOut(uv - dir * amp).b
                );
                vec3 bRgb = vec3(
                    sampleIn(uv - dir * amp).r,
                    sampleIn(uv).g,
                    sampleIn(uv + dir * amp).b
                );
                color = mix(aRgb, bRgb, smoothstep(0.2, 0.8, p));
            } else if (uTransId == 27) {
                // Whip Pan (high-velocity horizontal streak pan)
                float shiftA = p * 0.85;
                float shiftB = (p - 1.0) * 0.85;
                float streak = midSpike * 0.028;
                vec3 aPan = sampleBlurredOut(uv + vec2(shiftA, 0.0), vec2(streak, 0.0));
                vec3 bPan = sampleBlurredIn(uv + vec2(shiftB, 0.0), vec2(streak, 0.0));
                color = mix(aPan, bPan, smoothstep(0.25, 0.75, p));
            } else if (uTransId == 28) {
                // Shake 1 (punch impact zoom + XY tremor)
                float tremor = midSpike * 0.028;
                vec2 shakeOffset = vec2(sin(p * 42.0), cos(p * 37.0)) * tremor;
                float zoomPulse = 1.0 + midSpike * 0.22;
                vec2 sUv = (uv - 0.5) / zoomPulse + 0.5 + shakeOffset;
                color = mix(sampleOut(sUv).rgb, sampleIn(sUv).rgb, smoothstep(0.3, 0.7, p));
                color += vec3(midSpike * 0.12);
            } else if (uTransId == 29) {
                // Shake 2 (horizontal shear + bounce)
                float wave = sin(uv.y * 18.0 + p * 30.0) * 0.022 * midSpike;
                vec2 sUv = vec2(uv.x + wave, uv.y + sin(p * 24.0) * 0.025 * midSpike);
                color = mix(sampleOut(sUv).rgb, sampleIn(sUv).rgb, smoothstep(0.28, 0.72, p));
            } else if (uTransId == 30) {
                // Light Leak (warm amber/coral lens flare sweep)
                float sweep = smoothstep(0.45, 0.0, abs((uv.x * 0.8 + (1.0 - uv.y) * 0.2) - p));
                vec3 flareCol = vec3(1.0, 0.58, 0.22) * sweep * midSpike * 0.95
                              + vec3(1.0, 0.88, 0.6) * pow(midSpike, 1.5) * 0.35;
                color = clamp(mix(outCol.rgb, inCol.rgb, smoothstep(0.2, 0.8, p)) + flareCol, 0.0, 1.0);
            } else if (uTransId == 31) {
                // Film Burn (analog hot exposure edge burn)
                float burnMap = fbmNoise(uv * 5.0 + vec2(p * 2.0, 1.3));
                float edgeBand = smoothstep(0.0, 0.22, abs(burnMap - p));
                vec3 hotEdge = (1.0 - edgeBand) * midSpike * vec3(1.0, 0.45, 0.1);
                vec3 baseMix = mix(outCol.rgb, inCol.rgb, smoothstep(p - 0.12, p + 0.12, burnMap * 0.65 + p * 0.35));
                color = clamp(mix(baseMix, inCol.rgb, smoothstep(0.35, 0.85, p)) + hotEdge * 1.15, 0.0, 1.0);
            } else if (uTransId == 32) {
                // Pixelate (mosaic pixel step down & recovery)
                float cells = mix(max(uResolution.x, 240.0), 14.0, midSpike);
                vec2 grid = vec2(cells, cells / max(aspect, 0.5));
                vec2 pixUv = (floor(uv * grid) + 0.5) / grid;
                color = mix(sampleOut(pixUv).rgb, sampleIn(pixUv).rgb, smoothstep(0.3, 0.7, p));
            } else if (uTransId == 33) {
                // Ripple (concentric water shockwave)
                float dist = length(centered);
                vec2 radialDir = (dist > 0.0001) ? (centered / dist) : vec2(0.0);
                float ripple = sin(dist * 34.0 - p * 18.0) * 0.028 * midSpike;
                vec2 rUv = uv + radialDir * ripple;
                color = mix(sampleOut(rUv).rgb, sampleIn(rUv).rgb, smoothstep(0.25, 0.75, p));
            } else if (uTransId == 34) {
                // Swirl (vortex twist across cut)
                float dist = length(centered);
                float influence = smoothstep(0.75, 0.0, dist);
                float angleA = p * 5.0 * influence;
                float angleB = (p - 1.0) * 5.0 * influence;
                vec2 uvA = rotatePoint(centered, angleA) / vec2(aspect, 1.0) + 0.5;
                vec2 uvB = rotatePoint(centered, angleB) / vec2(aspect, 1.0) + 0.5;
                color = mix(sampleOut(uvA).rgb, sampleIn(uvB).rgb, smoothstep(0.25, 0.75, p));
            } else if (uTransId == 35) {
                // Zoom Blur (radial starburst blur toward center)
                vec2 dir = (uv - 0.5) * (0.045 * midSpike);
                vec3 aAcc = vec3(0.0);
                vec3 bAcc = vec3(0.0);
                for (int i = 0; i < 6; i++) {
                    float f = float(i) / 5.0;
                    vec2 su = uv - dir * f;
                    aAcc += sampleOut(su).rgb;
                    bAcc += sampleIn(su).rgb;
                }
                color = mix(aAcc / 6.0, bAcc / 6.0, smoothstep(0.25, 0.75, p));
            } else if (uTransId == 36) {
                // Prism / Kaleidoscope mirror fold
                float foldStrength = midSpike;
                vec2 k = centered;
                float r = length(k);
                float a = atan(k.y, k.x + 0.00001) + foldStrength * 1.4;
                float seg = TWO_PI / 6.0;
                float ma = abs(mod(a, seg) - seg * 0.5);
                vec2 prismOffset = vec2(cos(ma), sin(ma)) * r / vec2(aspect, 1.0) + 0.5;
                vec2 kUv = mix(uv, prismOffset, foldStrength * 0.75);
                float disp = foldStrength * 0.014;
                vec3 aK = vec3(
                    sampleOut(kUv + vec2(disp, 0.0)).r,
                    sampleOut(kUv).g,
                    sampleOut(kUv - vec2(disp, 0.0)).b
                );
                vec3 bK = vec3(
                    sampleIn(kUv - vec2(disp, 0.0)).r,
                    sampleIn(kUv).g,
                    sampleIn(kUv + vec2(disp, 0.0)).b
                );
                color = mix(aK, bK, smoothstep(0.28, 0.72, p));
            }

            gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
        }
    """
}
