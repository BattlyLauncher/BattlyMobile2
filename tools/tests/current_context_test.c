#include <assert.h>
#include <stddef.h>
#include <stdio.h>
#include "../../app_pojavlauncher/src/main/jni/ctxbridges/common.h"

basic_render_window_t *(*br_get_current)(void);
extern void *pojavGetCurrentContext(void);
static basic_render_window_t context;
static basic_render_window_t *current;
static basic_render_window_t *get_current(void) { return current; }

int main(void) {
    assert(pojavGetCurrentContext() == NULL);
    br_get_current = get_current;
    assert(pojavGetCurrentContext() == NULL);
    current = &context;
    assert(pojavGetCurrentContext() == &context);
    puts("PASS: SDL/no GLFW, no current context, and live GLFW context");
    return 0;
}
