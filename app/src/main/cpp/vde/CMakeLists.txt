cmake_minimum_required(VERSION 3.22.1)
project(VintageDrumEngine VERSION 0.6.0 LANGUAGES CXX)

option(VDE_BUILD_TESTS "Build VintageDrumEngine C++ test suite" ON)
option(VDE_BUILD_TOOLS "Build VintageDrumEngine offline renderer CLI" ON)
option(VDE_BUILD_BENCHMARKS "Build VintageDrumEngine CPU/memory benchmarks" ON)
option(VDE_ENABLE_UBSAN "Enable UndefinedBehaviorSanitizer on supported compilers" OFF)

add_library(vde_core INTERFACE)
target_compile_features(vde_core INTERFACE cxx_std_17)
target_include_directories(vde_core INTERFACE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
    ${CMAKE_CURRENT_SOURCE_DIR}/src
)

if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
    target_compile_options(vde_core INTERFACE
        -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion
        -fno-exceptions -fno-rtti
    )
    if(VDE_ENABLE_UBSAN)
        target_compile_options(vde_core INTERFACE -fsanitize=undefined -fno-omit-frame-pointer)
        target_link_options(vde_core INTERFACE -fsanitize=undefined)
    endif()
elseif(MSVC)
    target_compile_options(vde_core INTERFACE /W4 /GR-)
endif()

# Pass 3+ will add vde_engine compiled library, vde_render, vde_tests, and vde_bench targets.
if(EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/src/engine/VdeCApi.cpp")
    add_library(vde STATIC src/engine/VdeCApi.cpp)
    target_link_libraries(vde PUBLIC vde_core)
endif()

if(VDE_BUILD_TOOLS AND EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/tools/renderer/main.cpp")
    add_executable(vde_render tools/renderer/main.cpp)
    target_link_libraries(vde_render PRIVATE vde)
endif()

if(VDE_BUILD_TESTS AND EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/tests/vde_tests.cpp")
    enable_testing()
    add_executable(vde_tests tests/vde_tests.cpp)
    target_link_libraries(vde_tests PRIVATE vde)
    add_test(NAME vde_tests COMMAND vde_tests)
endif()

if(VDE_BUILD_BENCHMARKS AND EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/benchmarks/vde_bench.cpp")
    add_executable(vde_bench benchmarks/vde_bench.cpp)
    target_link_libraries(vde_bench PRIVATE vde)
endif()
