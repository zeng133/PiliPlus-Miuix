cmake_minimum_required(VERSION 3.22.1)

project(piliplus_mpv_bridge LANGUAGES C CXX)

if(NOT DEFINED MPV_LIB_DIR)
    message(FATAL_ERROR "MPV_LIB_DIR must point to the downloaded media_kit arm64 native libraries")
endif()

add_library(mpv SHARED IMPORTED GLOBAL)
set_target_properties(mpv PROPERTIES
    IMPORTED_LOCATION "${MPV_LIB_DIR}/${ANDROID_ABI}/libmpv.so"
)

add_library(player SHARED
    main.cpp
    render.cpp
    log.cpp
    jni_utils.cpp
    property.cpp
    event.cpp
)

target_include_directories(player PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}/include"
)

target_compile_features(player PRIVATE cxx_std_17)
target_compile_options(player PRIVATE -fvisibility=hidden -ffunction-sections -fdata-sections)

target_link_options(player PRIVATE -Wl,--gc-sections)

find_library(log-lib log REQUIRED)

target_link_libraries(player PRIVATE mpv ${log-lib})
