#include <assert.h>
#include <stdint.h>
#include <stdio.h>

#include "swizzle.h"
#include "unordered_map/int_hash.h"

es3_functions_t es3_functions;
thread_local context_t *current_context;
static GLenum expected_target;
static int parameter_queries;
static int parameter_writes;

GLenum get_textarget_query_param(GLenum target) {
    if (target == GL_TEXTURE_CUBE_MAP ||
        (target >= GL_TEXTURE_CUBE_MAP_POSITIVE_X && target <= GL_TEXTURE_CUBE_MAP_NEGATIVE_Z))
        return GL_TEXTURE_BINDING_CUBE_MAP;
    return target == GL_TEXTURE_2D ? GL_TEXTURE_BINDING_2D : 0;
}

static void get_integer(GLenum name, GLint *value) {
    assert(name == get_textarget_query_param(expected_target));
    *value = name == GL_TEXTURE_BINDING_CUBE_MAP ? 7 : 8;
}

static void get_parameter(GLenum target, GLenum name, GLint *value) {
    assert(target == expected_target);
    static const GLint rgba[] = {GL_RED, GL_GREEN, GL_BLUE, GL_ALPHA};
    assert(name >= GL_TEXTURE_SWIZZLE_R && name <= GL_TEXTURE_SWIZZLE_A);
    *value = rgba[name - GL_TEXTURE_SWIZZLE_R];
    parameter_queries++;
}

static void set_parameter(GLenum target, GLenum name, GLint value) {
    assert(target == expected_target);
    assert(name >= GL_TEXTURE_SWIZZLE_R && name <= GL_TEXTURE_SWIZZLE_A);
    assert(value == GL_RED || value == GL_GREEN || value == GL_BLUE || value == GL_ALPHA);
    parameter_writes++;
}

int main(void) {
    context_t context = {0};
    context.texture_swztrack_map = alloc_intmap_safe();
    assert(context.texture_swztrack_map);
    current_context = &context;
    es3_functions.glGetIntegerv = get_integer;
    es3_functions.glGetTexParameteriv = get_parameter;
    es3_functions.glTexParameteri = set_parameter;

    expected_target = GL_TEXTURE_CUBE_MAP;
    for (GLenum face = GL_TEXTURE_CUBE_MAP_POSITIVE_X; face <= GL_TEXTURE_CUBE_MAP_NEGATIVE_Z; face++) {
        GLenum format = GL_BGRA_EXT;
        GLenum type = GL_UNSIGNED_BYTE;
        swizzle_process_upload(face, &format, &type);
        assert(format == GL_RGBA && type == GL_UNSIGNED_BYTE);
    }
    // All six faces share one object and one set of parameters.
    assert(parameter_queries == 4 && parameter_writes == 4);
    GLenum red = GL_RED;
    swizzle_process_swizzle_param(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_SWIZZLE_R, &red);
    assert(parameter_queries == 4 && parameter_writes == 8);

    expected_target = GL_TEXTURE_2D;
    GLenum format = GL_RGBA;
    GLenum type = GL_UNSIGNED_BYTE;
    swizzle_process_upload(GL_TEXTURE_2D, &format, &type);
    assert(format == GL_RGBA && type == GL_UNSIGNED_BYTE);
    assert(parameter_queries == 8 && parameter_writes == 8);

    free(unordered_map_remove(context.texture_swztrack_map, (void *)(uintptr_t)7));
    free(unordered_map_remove(context.texture_swztrack_map, (void *)(uintptr_t)8));
    unordered_map_free(context.texture_swztrack_map);
    puts("LTW swizzle: cubemap and 2D targets passed");
    return 0;
}
