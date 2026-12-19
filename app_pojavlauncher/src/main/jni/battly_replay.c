#include <jni.h>
#include <stdint.h>
#include <android/bitmap.h>
#ifdef __aarch64__
#include <arm_neon.h>
#endif

// The codec owns the three planes. Chroma may be planar or interleaved (in either order).
static uint8_t *plane(JNIEnv *env, jobject buffer, int stride, int step, int w, int h) {
    if (!buffer || (step != 1 && step != 2) || stride < (w - 1) * step + 1) return NULL;
    int64_t end = (int64_t)(h - 1) * stride + (w - 1) * step + 1;
    if ((*env)->GetDirectBufferCapacity(env, buffer) < end) return NULL;
    return (*env)->GetDirectBufferAddress(env, buffer);
}

#ifdef __aarch64__
static inline uint8x16_t luma(uint8x16x4_t p) {
    uint8x16_t r = vdupq_n_u8(66), g = vdupq_n_u8(129), b = vdupq_n_u8(25);
    uint16x8_t lo = vmull_u8(vget_low_u8(p.val[1]), vget_low_u8(g));
    uint16x8_t hi = vmull_high_u8(p.val[1], g);
    lo = vmlal_u8(lo, vget_low_u8(p.val[0]), vget_low_u8(r));
    hi = vmlal_high_u8(hi, p.val[0], r);
    lo = vmlal_u8(lo, vget_low_u8(p.val[2]), vget_low_u8(b));
    hi = vmlal_high_u8(hi, p.val[2], b);
    return vaddq_u8(vrshrn_high_n_u16(vrshrn_n_u16(lo, 8), hi, 8), vdupq_n_u8(16));
}

static inline int16x8_t average(uint8x16_t a, uint8x16_t b) {
    return vreinterpretq_s16_u16(vrshrq_n_u16(vpadalq_u8(vpaddlq_u8(a), b), 2));
}
#endif

// BT.601 limited range. One pass, directly from Android's reusable RGBA bitmap to AVC.
JNIEXPORT jboolean JNICALL
Java_net_kdt_pojavlaunch_replay_ReplayEncoder_convert(JNIEnv *env, jclass type, jobject bitmap,
        jobject ybuf, jint ys, jobject ubuf, jint us, jobject vbuf, jint vs, jint step) {
    (void)type;
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || !info.width || !info.height ||
        info.width > 4096 || info.height > 4096 || (info.width | info.height) & 1) return JNI_FALSE;
    int w = info.width, h = info.height;
    uint8_t *outY = plane(env, ybuf, ys, 1, w, h);
    uint8_t *outU = plane(env, ubuf, us, step, w / 2, h / 2);
    uint8_t *outV = plane(env, vbuf, vs, step, w / 2, h / 2);
    void *pixels = NULL;
    if (!outY || !outU || !outV || AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS)
        return JNI_FALSE;
#ifdef __aarch64__
    const int uv = step == 2 && us == vs && outU + 1 == outV;
    const int vu = step == 2 && us == vs && outV + 1 == outU;
    const int vectorWidth = step == 1 || uv || vu ? (w & ~15) : 0;
#endif
    for (int j = 0; j < h; j += 2) {
        const uint8_t *a = (const uint8_t *)pixels + (size_t)j * info.stride;
        const uint8_t *b = a + info.stride;
        uint8_t *y = outY + (size_t)j * ys;
        uint8_t *u = outU + (size_t)(j / 2) * us;
        uint8_t *v = outV + (size_t)(j / 2) * vs;
        int x = 0;
#ifdef __aarch64__
        for (; x < vectorWidth; x += 16) {
            uint8x16x4_t p = vld4q_u8(a + x * 4);
            uint8x16x4_t q = vld4q_u8(b + x * 4);
            vst1q_u8(y + x, luma(p));
            vst1q_u8(y + ys + x, luma(q));
            int16x8_t r = average(p.val[0], q.val[0]);
            int16x8_t g = average(p.val[1], q.val[1]);
            int16x8_t bl = average(p.val[2], q.val[2]);
            int16x8_t cb = vmlsq_n_s16(vmlsq_n_s16(vmulq_n_s16(bl, 112), r, 38), g, 74);
            int16x8_t cr = vmlsq_n_s16(vmlsq_n_s16(vmulq_n_s16(r, 112), g, 94), bl, 18);
            uint8x8_t uu = veor_u8(vreinterpret_u8_s8(vrshrn_n_s16(cb, 8)), vdup_n_u8(128));
            uint8x8_t vv = veor_u8(vreinterpret_u8_s8(vrshrn_n_s16(cr, 8)), vdup_n_u8(128));
            if (step == 1) {
                vst1_u8(u + x / 2, uu);
                vst1_u8(v + x / 2, vv);
            } else {
                uint8x8x2_t pair = {{ uv ? uu : vv, uv ? vv : uu }};
                vst2_u8((uv ? u : v) + x, pair);
            }
        }
#endif
        for (; x < w; x += 2) {
            int r = 0, g = 0, bl = 0;
            for (int i = 0; i < 2; ++i) {
                const uint8_t *p = (i ? b : a) + x * 4;
                for (int k = 0; k < 2; ++k, p += 4) {
                    r += p[0]; g += p[1]; bl += p[2];
                    y[i * ys + x + k] = 16 + ((66*p[0] + 129*p[1] + 25*p[2] + 128) >> 8);
                }
            }
            r = (r+2)/4; g = (g+2)/4; bl = (bl+2)/4;
            u[x/2 * step] = 128 + ((-38*r - 74*g + 112*bl + 128) >> 8);
            v[x/2 * step] = 128 + ((112*r - 94*g - 18*bl + 128) >> 8);
        }
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}
