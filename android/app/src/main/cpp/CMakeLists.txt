cmake_minimum_required(VERSION 3.22)
project(z230cl C CXX)

# libz230cl: JNI host backend (this dir) + HLE shim core (repo shim/).
# AOT-translated guest blocks will join this library once firmware
# decryption lands; the shim/bridges already cross to Android APIs.
set(SHIM_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../shim)

add_library(z230cl SHARED
    z230cl.cpp
    ${SHIM_DIR}/z230_shim.c
    ${SHIM_DIR}/z230_media_traps.c)

target_include_directories(z230cl PRIVATE ${SHIM_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../runtime)
target_compile_features(z230cl PRIVATE c_std_99 cxx_std_17)
target_compile_options(z230cl PRIVATE -Wall -Wextra)
target_link_libraries(z230cl log m)
