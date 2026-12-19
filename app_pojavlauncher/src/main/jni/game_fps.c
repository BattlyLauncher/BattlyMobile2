#include <jni.h>
#include <stdatomic.h>
#include <stdint.h>
#include <time.h>

static atomic_int sampled_fps;
static atomic_uint_fast64_t sampled_at;

static uint64_t now_seconds(void) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (uint64_t)now.tv_sec;
}

static void publish_fps(JNIEnv *env, jclass type, jint fps) {
    if (fps < 0) return;
    atomic_store(&sampled_fps, fps);
    atomic_store(&sampled_at, now_seconds());
}

void register_game_fps(JNIEnv *env) {
    jclass bridge = (*env)->FindClass(env, "net/kdt/patch/GameFpsTransformer");
    if (bridge != NULL) {
        JNINativeMethod method = {"nativePublish", "(I)V", publish_fps};
        (*env)->RegisterNatives(env, bridge, &method, 1);
        (*env)->DeleteLocalRef(env, bridge);
    }
    // An older agent must not prevent Minecraft from starting.
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
}

JNIEXPORT jint JNICALL Java_net_kdt_pojavlaunch_utils_JREUtils_getGameFps(JNIEnv *env, jclass type) {
    uint64_t at = atomic_load(&sampled_at);
    if (at == 0 || now_seconds() - at > 3) return -1;
    return atomic_load(&sampled_fps);
}
