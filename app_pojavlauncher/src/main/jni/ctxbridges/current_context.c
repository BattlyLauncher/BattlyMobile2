#include <stddef.h>
#include "common.h"

extern basic_render_window_t *(*br_get_current)(void);

__attribute__((used, visibility("default"))) void *pojavGetCurrentContext(void) {
    // SDL owns modern Minecraft's context. GLFW callers (for example Crash
    // Assistant's GPU probe) must see no GLFW context, not call a null backend.
    return br_get_current ? br_get_current() : NULL;
}
