/*
 * V3 input bridge implementation.
 *
 * Status:
 * - Active development
 * - Works with some bugs:
 *  + Modded versions gives broken stuff..
 *
 * 
 * - Implements glfwSetCursorPos() to handle grab camera pos correctly.
 */
 
#include <assert.h>
#include <dlfcn.h>
#include <jni.h>
#include <libgen.h>
#include <malloc.h>
#include <stdlib.h>
#include <string.h>
#include <stdatomic.h>
#include <pthread.h>
#include <math.h>

#define TAG __FILE_NAME__
#include "log.h"
#include "utils.h"
#include "environ/environ.h"
#include "jvm_hooks/jvm_hooks.h"

#define EVENT_TYPE_CHAR 1000
#define EVENT_TYPE_CHAR_MODS 1001
#define EVENT_TYPE_CURSOR_ENTER 1002
#define EVENT_TYPE_KEY 1005
#define EVENT_TYPE_MOUSE_BUTTON 1006
#define EVENT_TYPE_SCROLL 1007
#define TEXT_INPUT_SHOW 2003
#define TEXT_INPUT_HIDE 2004

#define TRY_ATTACH_ENV(env_name, vm, error_message, then) JNIEnv* env_name;\
do {                                                                       \
    env_name = get_attached_env(vm);                                       \
    if(env_name == NULL) {                                                 \
        printf(error_message);                                             \
        then                                                               \
    }                                                                      \
} while(0)

static void registerFunctions(JNIEnv *env);
void register_game_fps(JNIEnv *env);
static void ensureRuntimeGlfwBridge(JNIEnv *env, jclass glfwClass);

JNIEXPORT jstring JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeListAndroidAudioInputs(
        JNIEnv *env, jclass clazz);
JNIEXPORT jint JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeOpenAndroidAudioInput(
        JNIEnv *env, jclass clazz, jint device_id, jint sample_rate, jint channels, jint buffer_size);
JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeStartAndroidAudioInput(
        JNIEnv *env, jclass clazz, jint handle);
JNIEXPORT jint JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeReadAndroidAudioInput(
        JNIEnv *env, jclass clazz, jint handle, jbyteArray target, jint offset, jint length);
JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeStopAndroidAudioInput(
        JNIEnv *env, jclass clazz, jint handle);
JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeCloseAndroidAudioInput(
        JNIEnv *env, jclass clazz, jint handle);

static const JNINativeMethod runtime_audio_fcns[] = {
        {"nativeListAndroidAudioInputs", "()Ljava/lang/String;", Java_org_lwjgl_glfw_CallbackBridge_nativeListAndroidAudioInputs},
        {"nativeOpenAndroidAudioInput", "(IIII)I", Java_org_lwjgl_glfw_CallbackBridge_nativeOpenAndroidAudioInput},
        {"nativeStartAndroidAudioInput", "(I)Z", Java_org_lwjgl_glfw_CallbackBridge_nativeStartAndroidAudioInput},
        {"nativeReadAndroidAudioInput", "(I[BII)I", Java_org_lwjgl_glfw_CallbackBridge_nativeReadAndroidAudioInput},
        {"nativeStopAndroidAudioInput", "(I)V", Java_org_lwjgl_glfw_CallbackBridge_nativeStopAndroidAudioInput},
        {"nativeCloseAndroidAudioInput", "(I)V", Java_org_lwjgl_glfw_CallbackBridge_nativeCloseAndroidAudioInput}
};

jint JNI_OnLoad(JavaVM* vm, __attribute__((unused)) void* reserved) {
    if (pojav_environ->dalvikJavaVMPtr == NULL) {
        LOGI("Saving DVM environ...");
        //Save dalvik global JavaVM pointer
        pojav_environ->dalvikJavaVMPtr = vm;
        JNIEnv *dvEnv;
        (*vm)->GetEnv(vm, (void**) &dvEnv, JNI_VERSION_1_4);
        pojav_environ->bridgeClazz = (*dvEnv)->NewGlobalRef(dvEnv,(*dvEnv) ->FindClass(dvEnv,"org/lwjgl/glfw/CallbackBridge"));
        pojav_environ->method_accessAndroidClipboard = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "accessAndroidClipboard", "(ILjava/lang/String;)Ljava/lang/String;");
        pojav_environ->method_onGrabStateChanged = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "onGrabStateChanged", "(Z)V");
        pojav_environ->method_onDirectInputEnable = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "onDirectInputEnable", "()V");
        pojav_environ->method_listAndroidAudioInputs = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "listAndroidAudioInputs", "()Ljava/lang/String;");
        pojav_environ->method_openAndroidAudioInput = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "openAndroidAudioInput", "(IIII)I");
        pojav_environ->method_startAndroidAudioInput = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "startAndroidAudioInput", "(I)Z");
        pojav_environ->method_readAndroidAudioInput = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "readAndroidAudioInput", "(II)[B");
        pojav_environ->method_stopAndroidAudioInput = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "stopAndroidAudioInput", "(I)V");
        pojav_environ->method_closeAndroidAudioInput = (*dvEnv)->GetStaticMethodID(dvEnv, pojav_environ->bridgeClazz, "closeAndroidAudioInput", "(I)V");
        pojav_environ->isUseStackQueueCall = JNI_FALSE;
    } else if (pojav_environ->dalvikJavaVMPtr != vm) {
        LOGI("Saving JVM environ...");
        pojav_environ->runtimeJavaVMPtr = vm;
        JNIEnv *vmEnv;
        (*vm)->GetEnv(vm, (void**) &vmEnv, JNI_VERSION_1_4);
        hookExec(vmEnv);
        installLwjglDlopenHook(vmEnv);
        installEMUIIteratorMititgation(vmEnv);
        register_game_fps(vmEnv);
        jclass runtimeBridge = (*vmEnv)->FindClass(vmEnv, "org/lwjgl/glfw/CallbackBridge");
        if (runtimeBridge != NULL) {
            (*vmEnv)->RegisterNatives(vmEnv, runtimeBridge, runtime_audio_fcns,
                                      sizeof(runtime_audio_fcns) / sizeof(runtime_audio_fcns[0]));
        } else {
            (*vmEnv)->ExceptionClear(vmEnv);
            LOGE("Unable to register Android audio bridge in the runtime JVM");
        }
    }

    if(pojav_environ->dalvikJavaVMPtr == vm) {
        //perform in all DVM instances, not only during first ever set up
        JNIEnv *env;
        (*vm)->GetEnv(vm, (void**) &env, JNI_VERSION_1_4);
        registerFunctions(env);
    }
    pojav_environ->isGrabbing = JNI_FALSE;
    
    return JNI_VERSION_1_4;
}

static void ensureRuntimeGlfwBridge(JNIEnv *env, jclass glfwClass) {
    if (env == NULL || glfwClass == NULL || pojav_environ->vmGlfwClass != NULL) {
        return;
    }
    pojav_environ->vmGlfwClass = (*env)->NewGlobalRef(env, glfwClass);
    pojav_environ->method_glftSetWindowAttrib = (*env)->GetStaticMethodID(env, pojav_environ->vmGlfwClass, "glfwSetWindowAttrib", "(JII)V");
    pojav_environ->method_internalWindowSizeChanged = (*env)->GetStaticMethodID(env, pojav_environ->vmGlfwClass, "internalWindowSizeChanged", "(J)V");
    pojav_environ->method_internalChangeMonitorSize = (*env)->GetStaticMethodID(env, pojav_environ->vmGlfwClass, "internalChangeMonitorSize", "(II)V");
    jfieldID field_keyDownBuffer = (*env)->GetStaticFieldID(env, pojav_environ->vmGlfwClass, "keyDownBuffer", "Ljava/nio/ByteBuffer;");
    jobject keyDownBufferJ = (*env)->GetStaticObjectField(env, pojav_environ->vmGlfwClass, field_keyDownBuffer);
    pojav_environ->keyDownBuffer = (*env)->GetDirectBufferAddress(env, keyDownBufferJ);
    jfieldID field_mouseDownBuffer = (*env)->GetStaticFieldID(env, pojav_environ->vmGlfwClass, "mouseDownBuffer", "Ljava/nio/ByteBuffer;");
    jobject mouseDownBufferJ = (*env)->GetStaticObjectField(env, pojav_environ->vmGlfwClass, field_mouseDownBuffer);
    pojav_environ->mouseDownBuffer = (*env)->GetDirectBufferAddress(env, mouseDownBufferJ);
}

#define ADD_CALLBACK_WWIN(NAME) \
JNIEXPORT jlong JNICALL Java_org_lwjgl_glfw_GLFW_nglfwSet##NAME##Callback(JNIEnv * env, jclass cls, jlong window, jlong callbackptr) { \
    ensureRuntimeGlfwBridge(env, cls); \
    void** oldCallback = (void**) &pojav_environ->GLFW_invoke_##NAME; \
    pojav_environ->GLFW_invoke_##NAME = (GLFW_invoke_##NAME##_func*) (uintptr_t) callbackptr; \
    return (jlong) (uintptr_t) *oldCallback; \
}

ADD_CALLBACK_WWIN(Char)
ADD_CALLBACK_WWIN(CharMods)
ADD_CALLBACK_WWIN(CursorEnter)
ADD_CALLBACK_WWIN(CursorPos)
ADD_CALLBACK_WWIN(Key)
ADD_CALLBACK_WWIN(MouseButton)
ADD_CALLBACK_WWIN(Scroll)

#undef ADD_CALLBACK_WWIN

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_nativeInitializeGLFWNativeBridge(__attribute__((unused)) JNIEnv* env,
                                                         jclass clazz) {
    // LWJGL 3.3.3/3.4.1 merged modules call this after System.loadLibrary("pojavexec").
    // Initialize here instead of JNI_OnLoad: JRE 25 can crash if JNI_OnLoad calls
    // FindClass("org/lwjgl/glfw/GLFW") while GLFW is already being initialized.
    ensureRuntimeGlfwBridge(env, clazz);
}

void updateMonitorSize(int width, int height) {
    if (pojav_environ->glfwThreadVmEnv == NULL
            || pojav_environ->vmGlfwClass == NULL
            || pojav_environ->method_internalChangeMonitorSize == NULL) {
        LOGE("Skipping monitor size update: GLFW JNI bridge is not initialized");
        return;
    }
    (*pojav_environ->glfwThreadVmEnv)->CallStaticVoidMethod(pojav_environ->glfwThreadVmEnv, pojav_environ->vmGlfwClass, pojav_environ->method_internalChangeMonitorSize, width, height);
}
void updateWindowSize(void* window) {
    if (pojav_environ->glfwThreadVmEnv == NULL
            || pojav_environ->vmGlfwClass == NULL
            || pojav_environ->method_internalWindowSizeChanged == NULL) {
        LOGE("Skipping window size update: GLFW JNI bridge is not initialized");
        return;
    }
    (*pojav_environ->glfwThreadVmEnv)->CallStaticVoidMethod(pojav_environ->glfwThreadVmEnv, pojav_environ->vmGlfwClass, pojav_environ->method_internalWindowSizeChanged, (jlong)window);
}

void pojavPumpEvents(void* window) {
    if(pojav_environ->shouldUpdateMouse) {
        pojav_environ->GLFW_invoke_CursorPos(window, floor(pojav_environ->cursorX),
                                             floor(pojav_environ->cursorY));
    }
    if(pojav_environ->shouldUpdateMonitorSize) {
        updateWindowSize(window);
    }

    size_t index = pojav_environ->outEventIndex;
    // A full ring wraps back to the same index. Consume only this pump's snapshot.
    for (size_t left = pojav_environ->inEventCount; left != 0; --left) {
        GLFWInputEvent event = pojav_environ->events[index];
        switch (event.type) {
            case EVENT_TYPE_CURSOR_ENTER:
                if (pojav_environ->GLFW_invoke_CursorEnter) pojav_environ->GLFW_invoke_CursorEnter(window, event.i1);
                break;
            case EVENT_TYPE_CHAR:
                if(pojav_environ->GLFW_invoke_Char) pojav_environ->GLFW_invoke_Char(window, event.i1);
                break;
            case EVENT_TYPE_CHAR_MODS:
                if(pojav_environ->GLFW_invoke_CharMods) pojav_environ->GLFW_invoke_CharMods(window, event.i1, event.i2);
                break;
            case EVENT_TYPE_KEY:
                if(pojav_environ->GLFW_invoke_Key) pojav_environ->GLFW_invoke_Key(window, event.i1, event.i2, event.i3, event.i4);
                break;
            case EVENT_TYPE_MOUSE_BUTTON:
                if(pojav_environ->GLFW_invoke_MouseButton) pojav_environ->GLFW_invoke_MouseButton(window, event.i1, event.i2, event.i3);
                break;
            case EVENT_TYPE_SCROLL: {
                int words[] = {event.i1, event.i2, event.i3, event.i4};
                double offsets[2];
                memcpy(offsets, words, sizeof(offsets));
                if(pojav_environ->GLFW_invoke_Scroll) pojav_environ->GLFW_invoke_Scroll(window, offsets[0], offsets[1]);
                break;
            }
        }

        index++;
        if (index >= EVENT_WINDOW_SIZE)
            index -= EVENT_WINDOW_SIZE;
    }

    // The out target index is updated by the rewinder
}

/** Prepare the library for sending out callbacks to all windows */
void pojavStartPumping() {
    size_t counter = atomic_load_explicit(&pojav_environ->eventCounter, memory_order_acquire);
    size_t index = pojav_environ->outEventIndex;

    unsigned targetIndex = index + counter;
    if (targetIndex >= EVENT_WINDOW_SIZE)
        targetIndex -= EVENT_WINDOW_SIZE;

    // Only accessed by one unique thread, no need for atomic store
    pojav_environ->inEventCount = counter;
    pojav_environ->outTargetIndex = targetIndex;

    //PumpEvents is called for every window, so this logic should be there in order to correctly distribute events to all windows.
    if((pojav_environ->cLastX != pojav_environ->cursorX || pojav_environ->cLastY != pojav_environ->cursorY) && pojav_environ->GLFW_invoke_CursorPos) {
        pojav_environ->cLastX = pojav_environ->cursorX;
        pojav_environ->cLastY = pojav_environ->cursorY;
        pojav_environ->shouldUpdateMouse = true;
    }
    if(pojav_environ->shouldUpdateMonitorSize) {
        // Perform a monitor size update here to avoid doing it on every single window
        updateMonitorSize(pojav_environ->savedWidth, pojav_environ->savedHeight);
        // Mark the monitor size as consumed (since GLFW was made aware of it)
        pojav_environ->monitorSizeConsumed = true;
    }
}

/** Prepare the library for the next round of new events */
void pojavStopPumping() {
    pojav_environ->outEventIndex = pojav_environ->outTargetIndex;

    // New events may have arrived while pumping, so remove only the difference before the start and end of execution
    atomic_fetch_sub_explicit(&pojav_environ->eventCounter, pojav_environ->inEventCount, memory_order_release);
    // Make sure the next frame won't send mouse or monitor updates if it's unnecessary
    pojav_environ->shouldUpdateMouse = false;
    // Only reset the update flag if the monitor size was consumed by pojavStartPumping. This
    // will delay the update to next frame if it had occured between pojavStartPumping and pojavStopPumping,
    // but it's better than not having it apply at all
    if(pojav_environ->shouldUpdateMonitorSize && pojav_environ->monitorSizeConsumed) {
        pojav_environ->shouldUpdateMonitorSize = false;
        pojav_environ->monitorSizeConsumed = false;
    }

}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPos(JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window, jobject xpos,
                                          jobject ypos) {
    *(double*)(*env)->GetDirectBufferAddress(env, xpos) = pojav_environ->cursorX;
    *(double*)(*env)->GetDirectBufferAddress(env, ypos) = pojav_environ->cursorY;
}

JNIEXPORT void JNICALL JavaCritical_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(__attribute__((unused)) jlong window, jint lengthx, jdouble* xpos, jint lengthy, jdouble* ypos) {
    *xpos = pojav_environ->cursorX;
    *ypos = pojav_environ->cursorY;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window,
                                            jdoubleArray xpos, jdoubleArray ypos) {
    (*env)->SetDoubleArrayRegion(env, xpos, 0,1, &pojav_environ->cursorX);
    (*env)->SetDoubleArrayRegion(env, ypos, 0,1, &pojav_environ->cursorY);
}

JNIEXPORT void JNICALL JavaCritical_org_lwjgl_glfw_GLFW_glfwSetCursorPos(__attribute__((unused)) jlong window, jdouble xpos,
                                                                         jdouble ypos) {
    pojav_environ->cLastX = pojav_environ->cursorX = xpos;
    pojav_environ->cLastY = pojav_environ->cursorY = ypos;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_glfwSetCursorPos(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window, jdouble xpos,
                                          jdouble ypos) {
    JavaCritical_org_lwjgl_glfw_GLFW_glfwSetCursorPos(window, xpos, ypos);
}



void sendData(int type, int i1, int i2, int i3, int i4) {
    // Different Android input sources may write concurrently. The game never
    // takes this lock and no JVM callback is made while the lock is held.
    static pthread_mutex_t writers = PTHREAD_MUTEX_INITIALIZER;
    pthread_mutex_lock(&writers);
    if (atomic_load_explicit(&pojav_environ->eventCounter, memory_order_acquire) >= EVENT_WINDOW_SIZE) {
        pthread_mutex_unlock(&writers);
        return;
    }
    GLFWInputEvent *event = &pojav_environ->events[pojav_environ->inEventIndex];
    event->type = type;
    event->i1 = i1;
    event->i2 = i2;
    event->i3 = i3;
    event->i4 = i4;

    if (++pojav_environ->inEventIndex >= EVENT_WINDOW_SIZE)
        pojav_environ->inEventIndex -= EVENT_WINDOW_SIZE;

    atomic_fetch_add_explicit(&pojav_environ->eventCounter, 1, memory_order_release);
    pthread_mutex_unlock(&writers);
}

void critical_set_stackqueue(jboolean use_input_stack_queue) {
    pojav_environ->isUseStackQueueCall = (int) use_input_stack_queue;
}

void noncritical_set_stackqueue(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, jboolean use_input_stack_queue) {
    critical_set_stackqueue(use_input_stack_queue);
}

JNIEXPORT jstring JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(JNIEnv* env, __attribute__((unused)) jclass clazz, jint action, jbyteArray copySrc) {
#ifdef DEBUG
    LOGD("Debug: Clipboard access is going on\n", pojav_environ->isUseStackQueueCall);
#endif

    JNIEnv *dalvikEnv;
    (*pojav_environ->dalvikJavaVMPtr)->AttachCurrentThread(pojav_environ->dalvikJavaVMPtr, &dalvikEnv, NULL);
    assert(dalvikEnv != NULL);
    assert(pojav_environ->bridgeClazz != NULL);

    LOGD("Clipboard: Converting string\n");
    char *copySrcC;
    jstring copyDst = NULL;
    if (copySrc) {
        copySrcC = (char *)((*env)->GetByteArrayElements(env, copySrc, NULL));
        copyDst = (*dalvikEnv)->NewStringUTF(dalvikEnv, copySrcC);
    }

    LOGD("Clipboard: Calling 2nd\n");
    jstring pasteDst = convertStringJVM(dalvikEnv, env, (jstring) (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, pojav_environ->bridgeClazz, pojav_environ->method_accessAndroidClipboard, action, copyDst));

    if (copySrc) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, copyDst);
        (*env)->ReleaseByteArrayElements(env, copySrc, (jbyte *)copySrcC, 0);
    }
    (*pojav_environ->dalvikJavaVMPtr)->DetachCurrentThread(pojav_environ->dalvikJavaVMPtr);
    return pasteDst;
}

JNIEXPORT jboolean JNICALL JavaCritical_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(jboolean inputReady) {
#ifdef DEBUG
    LOGD("Debug: Changing input state, isReady=%d, pojav_environ->isUseStackQueueCall=%d\n", inputReady, pojav_environ->isUseStackQueueCall);
#endif
    LOGI("Input ready: %i", inputReady);
    pojav_environ->isInputReady = inputReady;
    return pojav_environ->isUseStackQueueCall;
}

JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jboolean inputReady) {
    return JavaCritical_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(inputReady);
}

JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetGrabbing(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jboolean grabbing) {
    TRY_ATTACH_ENV(dvm_env, pojav_environ->dalvikJavaVMPtr, "nativeSetGrabbing failed!\n", return;);
    (*dvm_env)->CallStaticVoidMethod(dvm_env, pojav_environ->bridgeClazz, pojav_environ->method_onGrabStateChanged, grabbing);
    pojav_environ->isGrabbing = grabbing;
}

JNIEXPORT jboolean JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeEnableGamepadDirectInput(__attribute__((unused)) JNIEnv *env, __attribute__((unused))  jclass clazz) {
    TRY_ATTACH_ENV(dvm_env, pojav_environ->dalvikJavaVMPtr, "nativeEnableGamepadDirectInput failed!\n", return JNI_FALSE;);
    (*dvm_env)->CallStaticVoidMethod(dvm_env, pojav_environ->bridgeClazz, pojav_environ->method_onDirectInputEnable);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_org_lwjgl_glfw_GLFW_nativeSetAndroidTextInputActive(
        __attribute__((unused)) JNIEnv* env,
        __attribute__((unused)) jclass clazz,
        jboolean active) {
    JNIEnv *dalvikEnv;
    if ((*pojav_environ->dalvikJavaVMPtr)->AttachCurrentThread(
            pojav_environ->dalvikJavaVMPtr, &dalvikEnv, NULL) != JNI_OK
            || dalvikEnv == NULL) {
        return;
    }
    if (pojav_environ->bridgeClazz != NULL
            && pojav_environ->method_accessAndroidClipboard != NULL) {
        jobject result = (*dalvikEnv)->CallStaticObjectMethod(
                dalvikEnv,
                pojav_environ->bridgeClazz,
                pojav_environ->method_accessAndroidClipboard,
                active ? TEXT_INPUT_SHOW : TEXT_INPUT_HIDE,
                NULL);
        if (result != NULL) {
            (*dalvikEnv)->DeleteLocalRef(dalvikEnv, result);
        }
    }
    (*pojav_environ->dalvikJavaVMPtr)->DetachCurrentThread(pojav_environ->dalvikJavaVMPtr);
}

JNIEXPORT void JNICALL Java_net_kdt_patch_TextInputBridge_setAndroidTextInputActive(
        JNIEnv *env, jclass clazz, jboolean active) {
    Java_org_lwjgl_glfw_GLFW_nativeSetAndroidTextInputActive(env, clazz, active);
}

JNIEXPORT jstring JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeListAndroidAudioInputs(JNIEnv *env, jclass clazz) {
    JavaVM *vm = pojav_environ->dalvikJavaVMPtr;
    JNIEnv *dvm_env = NULL;
    if (vm == NULL) return NULL;
    jboolean attached = (*vm)->GetEnv(vm, (void **) &dvm_env, JNI_VERSION_1_4) == JNI_EDETACHED;
    if (attached && (*vm)->AttachCurrentThread(vm, &dvm_env, NULL) != JNI_OK) return NULL;
    if (dvm_env == NULL) return NULL;
    jobject value = (*dvm_env)->CallStaticObjectMethod(dvm_env, pojav_environ->bridgeClazz,
                                                        pojav_environ->method_listAndroidAudioInputs);
    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->ExceptionDescribe(dvm_env);
        (*dvm_env)->ExceptionClear(dvm_env);
        if (attached) (*vm)->DetachCurrentThread(vm);
        return NULL;
    }
    jstring result = value == NULL ? NULL : convertStringJVM(dvm_env, env, (jstring) value);
    if (value != NULL) (*dvm_env)->DeleteLocalRef(dvm_env, value);
    if (attached) (*vm)->DetachCurrentThread(vm);
    return result;
}

typedef struct { JavaVM *vm; JNIEnv *env; jboolean attached; } AudioEnv;

static AudioEnv acquire_audio_env(void) {
    AudioEnv scope = { .vm = pojav_environ->dalvikJavaVMPtr };
    if (scope.vm == NULL) return scope;
    jint status = (*scope.vm)->GetEnv(scope.vm, (void **) &scope.env, JNI_VERSION_1_4);
    if (status == JNI_EDETACHED) {
        scope.attached = (*scope.vm)->AttachCurrentThread(scope.vm, &scope.env, NULL) == JNI_OK;
        if (!scope.attached) scope.env = NULL;
    } else if (status != JNI_OK) scope.env = NULL;
    return scope;
}

// A JVM audio worker must not stay attached to ART after returning to Java.
static void release_audio_env(AudioEnv *scope) {
    if (scope->env != NULL && (*scope->env)->ExceptionCheck(scope->env)) {
        (*scope->env)->ExceptionDescribe(scope->env);
        (*scope->env)->ExceptionClear(scope->env);
    }
    if (scope->attached) (*scope->vm)->DetachCurrentThread(scope->vm);
}

JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeOpenAndroidAudioInput(JNIEnv *env, jclass clazz,
                                                               jint device_id, jint sample_rate,
                                                               jint channels, jint buffer_size) {
    AudioEnv scope __attribute__((cleanup(release_audio_env))) = acquire_audio_env();
    JNIEnv *dvm_env = scope.env;
    if (dvm_env == NULL) return -1;
    jint handle = (*dvm_env)->CallStaticIntMethod(dvm_env, pojav_environ->bridgeClazz,
                                                  pojav_environ->method_openAndroidAudioInput,
                                                  device_id, sample_rate, channels, buffer_size);
    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->ExceptionDescribe(dvm_env);
        (*dvm_env)->ExceptionClear(dvm_env);
        return -1;
    }
    return handle;
}

JNIEXPORT jboolean JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeStartAndroidAudioInput(JNIEnv *env, jclass clazz,
                                                                jint handle) {
    AudioEnv scope __attribute__((cleanup(release_audio_env))) = acquire_audio_env();
    JNIEnv *dvm_env = scope.env;
    if (dvm_env == NULL) return JNI_FALSE;
    return (*dvm_env)->CallStaticBooleanMethod(dvm_env, pojav_environ->bridgeClazz,
                                               pojav_environ->method_startAndroidAudioInput,
                                               handle);
}

JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeReadAndroidAudioInput(JNIEnv *env, jclass clazz,
                                                               jint handle, jbyteArray target,
                                                               jint offset, jint length) {
    if (target == NULL || offset < 0 || length <= 0) return 0;
    AudioEnv scope __attribute__((cleanup(release_audio_env))) = acquire_audio_env();
    JNIEnv *dvm_env = scope.env;
    if (dvm_env == NULL) return -1;
    jbyteArray source = (jbyteArray) (*dvm_env)->CallStaticObjectMethod(
            dvm_env, pojav_environ->bridgeClazz, pojav_environ->method_readAndroidAudioInput,
            handle, length);
    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->ExceptionDescribe(dvm_env);
        (*dvm_env)->ExceptionClear(dvm_env);
        return -1;
    }
    if (source == NULL) return 0;
    jsize read = (*dvm_env)->GetArrayLength(dvm_env, source);
    if (read > length) read = length;
    if (read > 0) {
        jbyte *bytes = (*dvm_env)->GetByteArrayElements(dvm_env, source, NULL);
        (*env)->SetByteArrayRegion(env, target, offset, read, bytes);
        (*dvm_env)->ReleaseByteArrayElements(dvm_env, source, bytes, JNI_ABORT);
    }
    (*dvm_env)->DeleteLocalRef(dvm_env, source);
    return read;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeStopAndroidAudioInput(JNIEnv *env, jclass clazz,
                                                               jint handle) {
    AudioEnv scope __attribute__((cleanup(release_audio_env))) = acquire_audio_env();
    JNIEnv *dvm_env = scope.env;
    if (dvm_env == NULL) return;
    (*dvm_env)->CallStaticVoidMethod(dvm_env, pojav_environ->bridgeClazz,
                                     pojav_environ->method_stopAndroidAudioInput, handle);
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeCloseAndroidAudioInput(JNIEnv *env, jclass clazz,
                                                                jint handle) {
    AudioEnv scope __attribute__((cleanup(release_audio_env))) = acquire_audio_env();
    JNIEnv *dvm_env = scope.env;
    if (dvm_env == NULL) return;
    (*dvm_env)->CallStaticVoidMethod(dvm_env, pojav_environ->bridgeClazz,
                                     pojav_environ->method_closeAndroidAudioInput, handle);
}

JNIEXPORT jfloat JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeGetAndroidDPI(__attribute__((unused)) JNIEnv *env,
                                                       __attribute__((unused)) jclass clazz) {
    // The launcher already feeds the actual framebuffer/window dimensions through
    // CallbackBridge. A neutral scale keeps the patched GLFW 3.4.1 bootstrap happy.
    return 1.0f;
}

jboolean critical_send_char(jchar codepoint) {
    if (pojav_environ->GLFW_invoke_Char && pojav_environ->isInputReady) {
        if (pojav_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_CHAR, codepoint, 0, 0, 0);
        } else {
            pojav_environ->GLFW_invoke_Char((void*) pojav_environ->showingWindow, (unsigned int) codepoint);
        }
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

jboolean noncritical_send_char(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jchar codepoint) {
    return critical_send_char(codepoint);
}

jboolean critical_send_char_mods(jchar codepoint, jint mods) {
    if (pojav_environ->GLFW_invoke_CharMods && pojav_environ->isInputReady) {
        if (pojav_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_CHAR_MODS, (int) codepoint, mods, 0, 0);
        } else {
            pojav_environ->GLFW_invoke_CharMods((void*) pojav_environ->showingWindow, codepoint, mods);
        }
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

jboolean noncritical_send_char_mods(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jchar codepoint, jint mods) {
    return critical_send_char_mods(codepoint, mods);
}
/*
JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSendCursorEnter(JNIEnv* env, jclass clazz, jint entered) {
    if (pojav_environ->GLFW_invoke_CursorEnter && pojav_environ->isInputReady) {
        pojav_environ->GLFW_invoke_CursorEnter(pojav_environ->showingWindow, entered);
    }
}
*/

void critical_send_cursor_pos(jfloat x, jfloat y) {
#ifdef DEBUG
    LOGD("Sending cursor position \n");
#endif
    if (pojav_environ->GLFW_invoke_CursorPos && pojav_environ->isInputReady) {
#ifdef DEBUG
        LOGD("pojav_environ->GLFW_invoke_CursorPos && pojav_environ->isInputReady \n");
#endif
        if (!pojav_environ->isCursorEntered) {
            if (pojav_environ->GLFW_invoke_CursorEnter) {
                pojav_environ->isCursorEntered = true;
                if (pojav_environ->isUseStackQueueCall) {
                    sendData(EVENT_TYPE_CURSOR_ENTER, 1, 0, 0, 0);
                } else {
                    pojav_environ->GLFW_invoke_CursorEnter((void*) pojav_environ->showingWindow, 1);
                }
            } else if (pojav_environ->isGrabbing) {
                // Some Minecraft versions does not use GLFWCursorEnterCallback
                // This is a smart check, as Minecraft will not in grab mode if already not.
                pojav_environ->isCursorEntered = true;
            }
        }

        if (!pojav_environ->isUseStackQueueCall) {
            pojav_environ->GLFW_invoke_CursorPos((void*) pojav_environ->showingWindow, (double) (x), (double) (y));
        } else {
            pojav_environ->cursorX = x;
            pojav_environ->cursorY = y;
        }
    }
}

void noncritical_send_cursor_pos(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz,  jfloat x, jfloat y) {
    critical_send_cursor_pos(x, y);
}
#define max(a,b) \
   ({ __typeof__ (a) _a = (a); \
       __typeof__ (b) _b = (b); \
     _a > _b ? _a : _b; })
void critical_send_key(jint key, jint scancode, jint action, jint mods) {
    if (pojav_environ->GLFW_invoke_Key && pojav_environ->isInputReady) {
        pojav_environ->keyDownBuffer[max(0, key-31)] = (jbyte) action;
        if (pojav_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_KEY, key, scancode, action, mods);
        } else {
            pojav_environ->GLFW_invoke_Key((void*) pojav_environ->showingWindow, key, scancode, action, mods);
        }
    }
}
void noncritical_send_key(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint key, jint scancode, jint action, jint mods) {
    critical_send_key(key, scancode, action, mods);
}

void critical_send_mouse_button(jint button, jint action, jint mods) {
    if (pojav_environ->GLFW_invoke_MouseButton && pojav_environ->isInputReady) {
        pojav_environ->mouseDownBuffer[max(0, button)] = (jbyte) action;
        if (pojav_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_MOUSE_BUTTON, button, action, mods, 0);
        } else {
            pojav_environ->GLFW_invoke_MouseButton((void*) pojav_environ->showingWindow, button, action, mods);
        }
    }
}

void noncritical_send_mouse_button(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint button, jint action, jint mods) {
    critical_send_mouse_button(button, action, mods);
}

void critical_send_screen_size(jint width, jint height) {
    pojav_environ->savedWidth = width;
    pojav_environ->savedHeight = height;
    // Even if there was call to pojavStartPumping that consumed the size, this call
    // might happen right after it (or right before pojavStopPumping)
    // So unmark the size as "consumed"
    pojav_environ->monitorSizeConsumed = false;
    pojav_environ->shouldUpdateMonitorSize = true;
    // Don't use the direct updates  for screen dimensions.
    // This is done to ensure that we have predictable conditions to correctly call
    // updateMonitorSize() and updateWindowSize() while on the render thread with an attached
    // JNIEnv.
}

void noncritical_send_screen_size(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint width, jint height) {
    critical_send_screen_size(width, height);
}

void critical_send_scroll(jdouble xoffset, jdouble yoffset) {
    if (pojav_environ->GLFW_invoke_Scroll && pojav_environ->isInputReady) {
        if (pojav_environ->isUseStackQueueCall) {
            // Preserve fractional scrolling without changing the shared event ABI.
            double offsets[] = {xoffset, yoffset};
            int words[4];
            _Static_assert(sizeof(words) == sizeof(offsets), "Unexpected scroll event size");
            memcpy(words, offsets, sizeof(words));
            sendData(EVENT_TYPE_SCROLL, words[0], words[1], words[2], words[3]);
        } else {
            pojav_environ->GLFW_invoke_Scroll((void*) pojav_environ->showingWindow, (double) xoffset, (double) yoffset);
        }
    }
}

void noncritical_send_scroll(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jdouble xoffset, jdouble yoffset) {
    critical_send_scroll(xoffset, yoffset);
}


JNIEXPORT void JNICALL Java_org_lwjgl_glfw_GLFW_nglfwSetShowingWindow(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jlong window) {
    pojav_environ->showingWindow = (jlong) window;
}

JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetWindowAttrib(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint attrib, jint value) {
    // Check for stack queue no longer necessary here as the JVM crash's origin is resolved
    if (!pojav_environ->showingWindow) {
        // If the window is not shown, there is nothing to do yet.
        return;
    }

    TRY_ATTACH_ENV(jvm_env, pojav_environ->runtimeJavaVMPtr, "nativeSetWindowAttrib failed", return;);

    (*jvm_env)->CallStaticVoidMethod(
            jvm_env, pojav_environ->vmGlfwClass,
            pojav_environ->method_glftSetWindowAttrib,
            (jlong) pojav_environ->showingWindow, attrib, value
    );

}
// Android's System.gc() targets ART, not the embedded Minecraft VM. Only
// request a concurrent cycle from the background game-health worker.
static bool collect_game_heap(JavaVM *vm) {
    if (!vm) return false;
    JNIEnv *env = NULL;
    jint status = (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6);
    bool attach = status == JNI_EDETACHED;
    if (attach) status = (*vm)->AttachCurrentThreadAsDaemon(vm, &env, NULL);
    if (status != JNI_OK || !env) return false;
    jclass system = (*env)->FindClass(env, "java/lang/System");
    jmethodID gc = system ? (*env)->GetStaticMethodID(env, system, "gc", "()V") : NULL;
    if (gc) (*env)->CallStaticVoidMethod(env, system, gc);
    bool ok = gc && !(*env)->ExceptionCheck(env);
    if (!ok) (*env)->ExceptionClear(env);
    if (system) (*env)->DeleteLocalRef(env, system);
    if (attach) (*vm)->DetachCurrentThread(vm);
    return ok;
}

JNIEXPORT jboolean JNICALL Java_net_kdt_pojavlaunch_utils_JREUtils_nativeTrimHiddenGame(
        JNIEnv *env, jclass clazz, jboolean collect, jboolean purge) {
    bool collected = collect && pojav_environ && collect_game_heap(pojav_environ->runtimeJavaVMPtr);
    if (purge) {
        // Keep the shared library loadable on devices predating mallopt.
        int (*trim)(int, int) = (int (*)(int, int))dlsym(RTLD_DEFAULT, "mallopt");
        if (trim) trim(M_PURGE, 0);
    }
    return collected;
}

const static JNINativeMethod critical_fcns[] = {
        {"nativeSetUseInputStackQueue", "(Z)V", critical_set_stackqueue},
        {"nativeSendChar", "(C)Z", critical_send_char},
        {"nativeSendCharMods", "(CI)Z", critical_send_char_mods},
        {"nativeSendKey", "(IIII)V", critical_send_key},
        {"nativeSendCursorPos", "(FF)V", critical_send_cursor_pos},
        {"nativeSendMouseButton", "(III)V", critical_send_mouse_button},
        {"nativeSendScroll", "(DD)V", critical_send_scroll},
        {"nativeSendScreenSize", "(II)V", critical_send_screen_size}
};

const static JNINativeMethod noncritical_fcns[] = {
        {"nativeSetUseInputStackQueue", "(Z)V", noncritical_set_stackqueue},
        {"nativeSendChar", "(C)Z", noncritical_send_char},
        {"nativeSendCharMods", "(CI)Z", noncritical_send_char_mods},
        {"nativeSendKey", "(IIII)V", noncritical_send_key},
        {"nativeSendCursorPos", "(FF)V", noncritical_send_cursor_pos},
        {"nativeSendMouseButton", "(III)V", noncritical_send_mouse_button},
        {"nativeSendScroll", "(DD)V", noncritical_send_scroll},
        {"nativeSendScreenSize", "(II)V", noncritical_send_screen_size}
};


static bool criticalNativeAvailable;

void dvm_testCriticalNative(void* arg0, void* arg1, void* arg2, void* arg3) {
    if(arg0 != 0 && arg2 == 0 && arg3 == 0) {
        criticalNativeAvailable = false;
    }else if (arg0 == 0 && arg1 == 0){
        criticalNativeAvailable = true;
    }else {
        criticalNativeAvailable = false; // just to be safe
    }
}

static bool tryCriticalNative(JNIEnv *env) {
    static const JNINativeMethod testJNIMethod[] = {
            { "testCriticalNative", "(II)V", dvm_testCriticalNative}
    };
    jclass criticalNativeTest = (*env)->FindClass(env, "net/kdt/pojavlaunch/CriticalNativeTest");
    if(criticalNativeTest == NULL) {
        LOGD("No CriticalNativeTest class found !");
        (*env)->ExceptionClear(env);
        return false;
    }
    jmethodID criticalNativeTestMethod = (*env)->GetStaticMethodID(env, criticalNativeTest, "invokeTest", "()V");
    (*env)->RegisterNatives(env, criticalNativeTest, testJNIMethod, 1);
    (*env)->CallStaticVoidMethod(env, criticalNativeTest, criticalNativeTestMethod);
    (*env)->UnregisterNatives(env, criticalNativeTest);
    return criticalNativeAvailable;
}

static void registerFunctions(JNIEnv *env) {
    bool use_critical_cc = tryCriticalNative(env);
    jclass bridge_class = (*env)->FindClass(env, "org/lwjgl/glfw/CallbackBridge");
    if(use_critical_cc) {
        LOGI("CriticalNative is available. Enjoy the 4.6x times faster input!");
    }else{
        LOGI("CriticalNative is not available. Upgrade, maybe?");
    }
    (*env)->RegisterNatives(env,
                            bridge_class,
                            use_critical_cc ? critical_fcns : noncritical_fcns,
                            sizeof(critical_fcns)/sizeof(critical_fcns[0]));
}

JNIEXPORT jlong JNICALL
Java_org_lwjgl_glfw_GLFW_internalGetGamepadDataPointer(JNIEnv *env, jclass clazz) {
    return (jlong) &pojav_environ->gamepadState;
}

JNIEXPORT jobject JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadButtonBuffer(JNIEnv *env, jclass clazz) {
    return (*env)->NewDirectByteBuffer(env, &pojav_environ->gamepadState.buttons, sizeof(pojav_environ->gamepadState.buttons));
}

JNIEXPORT jobject JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadAxisBuffer(JNIEnv *env, jclass clazz) {
    return (*env)->NewDirectByteBuffer(env, &pojav_environ->gamepadState.axes, sizeof(pojav_environ->gamepadState.axes));
}

// HACK: Legacy4J has faulty detection that hardwires us to GLFW unless we init SDL ourselves.
// This is a horribly made function that should really have more checks around it but meh.
#define SDL_MAIN_HANDLED
#include <SDL3/SDL.h>
#include <SDL3/SDL_main.h>

JNIEXPORT void JNICALL
Java_net_kdt_pojavlaunch_Tools_00024SDL_markMainReady(JNIEnv *env, jclass clazz) {
    // Battly enters the JVM directly instead of running SDLActivity.nativeRunMain().
    SDL_SetMainReady();
}

static inline void initSubsystem(void) {
    SDL_Init(SDL_INIT_GAMEPAD | SDL_INIT_JOYSTICK | SDL_INIT_EVENTS);
}
JNIEXPORT void JNICALL
Java_net_kdt_pojavlaunch_Tools_00024SDL_initializeControllerSubsystems(JNIEnv *env, jclass clazz){
    // Please ensure that you have already dlopen'ed SDL3 before calling this.
    initSubsystem();
}
