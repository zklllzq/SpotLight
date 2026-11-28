#extension GL_OES_standard_derivatives : enable
precision mediump float;
varying vec2 vTextureCoord;
uniform vec2 uResolution;
uniform vec2 uCenter;
uniform float uRadius;
uniform float uPeak;
uniform float uAlpha;
uniform vec3 uGlowColor;
uniform float uCornerRadius;
// 组件在窗口中的矩形（xy=origin, zw=size），SDF 裁切光晕到组件背板形状
uniform vec4 uComponentRect;
// 运动拖尾：xy = 运动方向单位向量，z = 拖尾强度 0..1。
// 全 0 = 静止，拖尾项退化为普通欧氏距离，渲染与改造前逐位等价（v14713 §3 / D19）。
uniform vec3 uMotion;
// 按压期呼吸秒：指尖按住即使不移动也推进。0 = 与改造前逐位相同。
// 系数与 Kotlin [GlowBreath*] 逐个一致。
uniform float uBreath;
// 窗口空间覆盖率 AA，由 Kotlin 按背板局部宽度 × 窗口缩放写入，禁止写死 2.5
uniform float uShapeAa;
// 圆边只收 HDR 峰值、不收 alpha，避免宽带覆盖率把背板边抹糊
uniform float uShapePeakSoft;

// 圆角矩形 SDF（用于裁切到组件背板形状，等效 main 的 clip(shape)）
float roundedRectSDF(vec2 p, vec2 halfSize, float radius) {
    float r = clamp(radius, 0.0, min(halfSize.x, halfSize.y));
    vec2 d = abs(p) - halfSize + vec2(r);
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}

// 主包络：**单位峰值**（f(0)=1），t>=1 归零。窄核陡衰减，与 1.4.7.12 逐点相同。
// 系数与 Kotlin [glowPrimaryEnvelope] 逐个一致（GlowSoftness.kt），由
// InteractiveChromeGlowSoftnessRegressionTest 源码比对锁死；两条路径不得分叉。
float glowPrimaryEnvelope(float t) {
    if (t <= 0.0) return 1.0;
    if (t >= 1.0) return 0.0;
    float g = exp(-((t / 0.28) * (t / 0.28)) * 2.6);
    float tail = pow(1.0 - t, 4.5);
    return clamp(0.55 * g + 0.45 * tail, 0.0, 1.0);
}

float glowSecondaryEnvelope(float t) {
    return 0.28 * glowPrimaryEnvelope(t / 1.8);
}

float glowPolarPerturbation(float a) {
    float n = 0.5 * sin(3.0 * a + 0.7 + uBreath * 1.7)
            + 0.3 * sin(5.0 * a + 2.1 + uBreath * -2.3)
            + 0.2 * sin(8.0 * a + 4.3 + uBreath * 0.9);
    return 1.0 + 0.085 * n;
}

vec2 glowTrailWarp(vec2 d, vec2 dir, float stretch) {
    float dirLen = length(dir);
    if (dirLen <= 0.0001 || stretch <= 1.0001) return d;
    vec2 u = dir / dirLen;
    float along = dot(d, u);
    vec2 perp = d - u * along;
    float alongAdj = (along < 0.0) ? along / stretch : along;
    return u * alongAdj + perp;
}

// 多项式 smooth-min：k 宽度内平滑过渡，超出退化为 min。距离场里的 smooth-min 即 metaball 的 smooth union。
float glowSmoothMin(float a, float b, float k) {
    if (k <= 0.0001) return min(a, b);
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

const vec2 LOBE_DIR_0 = vec2(-0.2419, -0.9703);
const vec2 LOBE_DIR_1 = vec2(0.9511, 0.3090);
const vec2 LOBE_DIR_2 = vec2(-0.6428, 0.7660);

vec2 glowRotate(vec2 d, float cs, float sn) {
    return vec2(d.x * cs - d.y * sn, d.x * sn + d.y * cs);
}

float glowCoreFieldT(vec2 n) {
    float len = length(n);
    float ang = (len > 0.0001) ? atan(n.y, n.x) : 0.0;
    float perturbed = glowPolarPerturbation(ang);
    float spin = uBreath * 1.15;
    float cs = cos(spin);
    float sn = sin(spin);
    float off = 0.05 * (1.0 + 0.3 * sin(uBreath * 2.1));
    float signedD = len - 0.07;
    signedD = glowSmoothMin(signedD, length(n - off * glowRotate(LOBE_DIR_0, cs, sn)) - 0.07, 0.05);
    signedD = glowSmoothMin(signedD, length(n - off * glowRotate(LOBE_DIR_1, cs, sn)) - 0.07, 0.05);
    signedD = glowSmoothMin(signedD, length(n - off * glowRotate(LOBE_DIR_2, cs, sn)) - 0.07, 0.05);
    return signedD / ((1.0 - 0.07) * perturbed);
}

float glowCombinedEnvelope(float t) {
    float primary = glowPrimaryEnvelope(t);
    float secondary = glowSecondaryEnvelope(t);
    return clamp(primary + secondary * (1.0 - primary), 0.0, 1.0);
}

void main() {
    vec2 coord = vTextureCoord * uResolution;
    vec2 delta = coord - uCenter;

    float stretch = 1.0 + clamp(uMotion.z, 0.0, 1.0) * (1.6 - 1.0);
    vec2 warped = glowTrailWarp(delta, uMotion.xy, stretch);

    float t = glowCoreFieldT(warped / max(uRadius, 1.0));

    float primary = glowPrimaryEnvelope(t);
    float secondary = glowSecondaryEnvelope(t);
    float combined = clamp(primary + secondary * (1.0 - primary), 0.0, 1.0);
    float envelope = clamp(0.66 * combined, 0.0, 0.95);

    vec2 compOrigin = uComponentRect.xy;
    vec2 compSize = uComponentRect.zw;
    vec2 rectCenter = compOrigin + compSize * 0.5;
    float selfSdf = roundedRectSDF(coord - rectCenter, compSize * 0.5, uCornerRadius);
    // 只向内羽化：smoothstep(-aa, 0) 在组件外恒为 0，不会在组件外再画一圈圆角光边
    float aa = max(uShapeAa, 0.5);
#ifdef GL_OES_standard_derivatives
    aa = max(fwidth(selfSdf) * 1.5, max(uShapeAa, 0.5));
#endif
    // 与背板 AGSL 同一条覆盖率：1 - smoothstep(-aa, 0, sdf)。禁止再加额外弧线。
    float shapeMask = 1.0 - smoothstep(-aa, 0.0, selfSdf);
    float peakSoft = max(uShapePeakSoft, aa);
    float peakT = clamp((selfSdf + peakSoft) / peakSoft, 0.0, 1.0);
    float peakW = 1.0 - (peakT * peakT * peakT * (peakT * (peakT * 6.0 - 15.0) + 10.0));
    float peak = mix(1.0, uPeak, peakW);

    float a = clamp(envelope * shapeMask, 0.0, 1.0) * uAlpha;
    a = clamp(a, 0.0, 1.0);

    vec3 hdr = uGlowColor * (peak * a);
    gl_FragColor = vec4(hdr, a);
}
