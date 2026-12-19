# Keep the Android/HotSpot integration outside the upstream SDL source tree.
ifeq ($(LOCAL_MODULE),SDL3)
LOCAL_SRC_FILES += ../sdl_android_device_bridge.c
LOCAL_SRC_FILES += ../sdl_surface_bridge.c
LOCAL_LDFLAGS += -Wl,--wrap=SDL_IsDeXMode -Wl,--wrap=SDL_IsChromebook
LOCAL_LDFLAGS += -Wl,--wrap=Android_MakeWindowCurrent
LOCAL_LDFLAGS += -Wl,--wrap=Android_JNI_PollInputDevices
LOCAL_LDFLAGS += -Wl,--wrap=Android_JNI_SuspendScreenSaver
LOCAL_LDFLAGS += -Wl,--wrap=Android_StopAudioHotplug
endif
include $(BATTLY_BUILD_SHARED_LIBRARY)
