#!/bin/sh
set -eu
ulimit -c 0
cd "$(dirname "$0")/../.."
output_dir="$(mktemp -d)"
trap 'rm -f "$output_dir/current_context_test"; rmdir "$output_dir"' EXIT
${CC:-cc} -std=c11 -Wall -Wextra -Werror \
    app_pojavlauncher/src/main/jni/ctxbridges/current_context.c \
    tools/tests/current_context_test.c -o "$output_dir/current_context_test"
"$output_dir/current_context_test"
