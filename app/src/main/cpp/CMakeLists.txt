cmake_minimum_required(VERSION 3.22.1)
project(boom_audio LANGUAGES CXX)
if(ANDROID)
    find_package(oboe REQUIRED CONFIG)
    add_library(boom_audio SHARED
        JniBridge.cpp
        OboeAudioBackend.cpp
    )
    target_compile_features(boom_audio PRIVATE cxx_std_17)
    target_compile_options(boom_audio PRIVATE $<$<OR:$<CONFIG:Release>,$<CONFIG:RelWithDebInfo>>:-O2> -Wall -Wextra -Werror=return-type)
    target_link_libraries(boom_audio PRIVATE oboe::oboe android log)
    target_link_options(boom_audio PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
else()
    find_package(Threads REQUIRED)
    enable_testing()
    add_executable(audio_core_tests AudioCoreTests.cpp)
    target_compile_features(audio_core_tests PRIVATE cxx_std_17)
    target_link_libraries(audio_core_tests PRIVATE Threads::Threads)
    add_test(NAME audio_core_tests COMMAND audio_core_tests)

    option(BOOM_BUILD_DESKTOP_JNI "Build desktop boom_audio JNI library" OFF)
    if(BOOM_BUILD_DESKTOP_JNI)
        find_package(JNI REQUIRED)
        add_library(boom_audio SHARED
            JniBridge.cpp
            DesktopAudioBackend.cpp
        )
        target_compile_features(boom_audio PRIVATE cxx_std_17)
        target_include_directories(boom_audio PRIVATE ${JNI_INCLUDE_DIRS})
        if(WIN32)
            target_link_libraries(boom_audio PRIVATE Threads::Threads ${JNI_LIBRARIES} ole32)
        else()
            target_link_libraries(boom_audio PRIVATE Threads::Threads ${JNI_LIBRARIES})
        endif()
    endif()
endif()
