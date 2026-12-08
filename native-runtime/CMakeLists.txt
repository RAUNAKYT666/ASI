
cmake_minimum_required(VERSION 3.22.1)

project(ASI_NativeRuntime LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    asi_core
    SHARED
    core/asi_core.cpp
)

target_compile_options(
    asi_core
    PRIVATE
    -Wall
    -Wextra
)

target_link_libraries(
    asi_core
    android
    log
)
