#include <assert.h>
#include <stdbool.h>

extern bool SDL_IsDeXMode(void);
extern bool SDL_IsChromebook(void);
extern void Android_JNI_PollInputDevices(void);
extern bool Android_JNI_SuspendScreenSaver(bool suspend);
extern void Android_StopAudioHotplug(void);

void verify_sdl_audio_stop(void) {
    Android_StopAudioHotplug();
}

bool verify_sdl_message(int command, int param) {
    assert(command == 5);
    return Android_JNI_SuspendScreenSaver(param == 1);
}

void verify_sdl_input_poll(void) {
    Android_JNI_PollInputDevices();
}

void verify_sdl_device_queries(bool dex, bool chromebook) {
    assert(SDL_IsDeXMode() == dex);
    assert(SDL_IsChromebook() == chromebook);
}
