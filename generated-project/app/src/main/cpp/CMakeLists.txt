cmake_minimum_required(VERSION 3.22.1)

project("asi_runtime" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    asi_runtime
    SHARED
    asi_runtime_bridge.cpp
)

target_include_directories(
    asi_runtime
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

find_library(log-lib log)

target_link_libraries(
    asi_runtime
    ${log-lib}
)
