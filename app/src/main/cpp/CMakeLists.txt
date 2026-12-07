cmake_minimum_required(VERSION 3.22.1)
project(midiqwerty_uinput C)

add_library(midiqwerty_uinput SHARED uinput_bridge.c)

find_library(log-lib log)
target_link_libraries(midiqwerty_uinput ${log-lib})
