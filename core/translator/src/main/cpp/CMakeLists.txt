cmake_minimum_required(VERSION 3.22.1)
project(translator_jni C)

add_library(translator_jni SHARED translator_jni.c)
target_compile_options(translator_jni PRIVATE -Wall -Wextra -Werror)
target_link_options(translator_jni PRIVATE -Wl,-z,max-page-size=16384)
target_link_libraries(translator_jni dl)
