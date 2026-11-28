# LightSpot 端侧推理与向量扩展：MNN-LLM、sqlite-vec。
# 先执行 scripts/setup-mnn-llm.sh 和 scripts/setup-third-party.sh 拉取依赖，再构建即可自动链接。
cmake_minimum_required(VERSION 3.14)
project(lightspot_mnn C CXX)

set(CMAKE_CXX_STANDARD 17)

# 自有 JNI 的加固：栈保护 + FORTIFY。arm64 加 PAC/BTI（hint 编码，没有该硬件的 CPU 上是空操作）。
# 不编 MTE 指令：无 MTE 的 CPU 执行标签指令会 SIGILL。堆标记走 Manifest android:memtagMode=async。
function(lightspot_harden_native target)
  target_compile_options(${target} PRIVATE
    -fstack-protector-strong
    -D_FORTIFY_SOURCE=2
    $<$<STREQUAL:${ANDROID_ABI},arm64-v8a>:-mbranch-protection=standard>
  )
endfunction()
# app/src/main/cpp -> 上四级为 LightSpot 项目根
set(LIGHTSPOT_ROOT ${CMAKE_CURRENT_LIST_DIR}/../../../..)
set(MNN_ROOT ${LIGHTSPOT_ROOT}/third_party/mnn)
set(MNN_LIBS_DIR ${LIGHTSPOT_ROOT}/third_party/mnn/libs/arm64-v8a)
set(SQLITE_VEC_ROOT ${LIGHTSPOT_ROOT}/third_party/sqlite-vec)
set(SQLITE_AMALGAMATION_ROOT ${LIGHTSPOT_ROOT}/third_party/sqlite-amalgamation)

# v14804 起不把 NPU runtime 拷进 jniLibs / APK。
# v14914 起 scripts/setup-mnn-llm.sh 编译 MNN 时也不再打开 Vulkan / QNN / NeuroPilot 后端。

# 是否构建 sqlite-vec 扩展 .so（需 sqlite-vec.h 与 sqlite3ext.h，由 setup-third-party.sh 准备）
set(USE_SQLITE_VEC OFF)
if(EXISTS "${SQLITE_VEC_ROOT}/sqlite-vec.c" AND EXISTS "${SQLITE_VEC_ROOT}/sqlite-vec.h" AND EXISTS "${SQLITE_AMALGAMATION_ROOT}/sqlite3ext.h")
  set(USE_SQLITE_VEC ON)
  message(STATUS "LightSpot: building sqlite-vec from ${SQLITE_VEC_ROOT}")
endif()

# MNN 库检测与导入
set(USE_MNN_LLM OFF)
if(EXISTS "${MNN_LIBS_DIR}")
  file(GLOB MNN_SOS "${MNN_LIBS_DIR}/*.so")
  if(MNN_SOS)
    set(USE_MNN_LLM ON)
    message(STATUS "LightSpot: MNN libraries found in ${MNN_LIBS_DIR}")
    
    # 预编译单体库（MNN_SEP_BUILD=OFF，由 scripts/setup-mnn-llm.sh 产出）
    set(MNN_SO "${MNN_LIBS_DIR}/libMNN.so")

    if(EXISTS "${MNN_SO}")
      message(STATUS "LightSpot: Using monolithic MNN lib: ${MNN_SO}")

      add_library(MNN SHARED IMPORTED)
      set_target_properties(MNN PROPERTIES IMPORTED_LOCATION "${MNN_SO}")

      if(EXISTS "${MNN_ROOT}/include")
        set_target_properties(MNN PROPERTIES INTERFACE_INCLUDE_DIRECTORIES "${MNN_ROOT}/include")
      endif()

      # 复制 MNN .so 到 jniLibs，确保 APK 打包与运行时依赖齐全
      set(JNILIBS_ABI "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
      file(MAKE_DIRECTORY "${JNILIBS_ABI}")
      set(OUT_PATH "${JNILIBS_ABI}/libMNN.so")
      add_custom_command(
        OUTPUT "${OUT_PATH}"
        COMMAND ${CMAKE_COMMAND} -E copy "${MNN_SO}" "${OUT_PATH}"
        COMMENT "Copying libMNN.so to jniLibs"
      )
      add_custom_target(copy_mnn_libs ALL DEPENDS "${OUT_PATH}")

      # TTS disabled — client does not use MNN TTS

      # 创建 JNI 库 lightspot_mnn_jni
      if(EXISTS "${CMAKE_CURRENT_LIST_DIR}/mnn_jni.cpp")
        add_library(lightspot_mnn_jni SHARED mnn_jni.cpp)
        target_include_directories(lightspot_mnn_jni PRIVATE
          ${CMAKE_CURRENT_SOURCE_DIR}
        )
        if(EXISTS "${MNN_ROOT}/include")
          target_include_directories(lightspot_mnn_jni PRIVATE "${MNN_ROOT}/include")
        endif()
        if(EXISTS "${MNN_ROOT}/transformers/llm/engine/include")
          target_include_directories(lightspot_mnn_jni PRIVATE "${MNN_ROOT}/transformers/llm/engine/include")
        endif()
        if(EXISTS "${MNN_ROOT}/transformers/llm/engine/src")
          target_include_directories(lightspot_mnn_jni PRIVATE "${MNN_ROOT}/transformers/llm/engine/src")
        endif()
        if(EXISTS "${MNN_ROOT}/source")
          target_include_directories(lightspot_mnn_jni PRIVATE "${MNN_ROOT}/source")
        endif()
        # 单体 libMNN.so 包含 core + Express + LLM + OpenCL
        target_link_libraries(lightspot_mnn_jni MNN android log)
        if(TARGET copy_mnn_libs)
          add_dependencies(lightspot_mnn_jni copy_mnn_libs)
        endif()
        message(STATUS "LightSpot: building lightspot_mnn_jni with MNN support (monolithic)")
      else()
        add_library(lightspot_mnn_jni SHARED mnn_jni_stub.cpp)
        target_include_directories(lightspot_mnn_jni PRIVATE ${CMAKE_SOURCE_DIR})
        message(STATUS "LightSpot: mnn_jni.cpp not found, using stub")
      endif()
    else()
      message(WARNING "LightSpot: libMNN.so not found in ${MNN_LIBS_DIR}")
      message(WARNING "LightSpot: Run 'bash scripts/setup-mnn-llm.sh' first")
      add_library(lightspot_mnn_jni SHARED mnn_jni_stub.cpp)
      target_include_directories(lightspot_mnn_jni PRIVATE ${CMAKE_SOURCE_DIR})
    endif()
  else()
    message(WARNING "LightSpot: No .so files found in ${MNN_LIBS_DIR}")
    add_library(lightspot_mnn_jni SHARED mnn_jni_stub.cpp)
    target_include_directories(lightspot_mnn_jni PRIVATE ${CMAKE_SOURCE_DIR})
  endif()
else()
  message(WARNING "LightSpot: MNN libraries directory not found: ${MNN_LIBS_DIR}")
  message(WARNING "LightSpot: Run 'bash scripts/setup-mnn-llm.sh' first")
  add_library(lightspot_mnn_jni SHARED mnn_jni_stub.cpp)
  target_include_directories(lightspot_mnn_jni PRIVATE ${CMAKE_SOURCE_DIR})
endif()

# AI 搜索连续 float top-k（不依赖 MNN / sqlite-vec）
add_library(lightspot_vecscan SHARED vector_scan.cpp)
target_compile_options(lightspot_vecscan PRIVATE -O3)
lightspot_harden_native(lightspot_vecscan)
target_link_libraries(lightspot_vecscan android log)

# sqlite-vec：编译为 loadable 扩展 .so，供 Kotlin SQLiteDatabase.loadExtension 使用
if(USE_SQLITE_VEC)
  add_library(sqlite_vec SHARED ${SQLITE_VEC_ROOT}/sqlite-vec.c)
  set_target_properties(sqlite_vec PROPERTIES
    OUTPUT_NAME "sqlite_vec"
    PREFIX "lib"
  )
  # loadable 扩展：不定义 SQLITE_CORE，使用 sqlite3ext.h，运行时由宿主 SQLite 提供 API
  target_include_directories(sqlite_vec PRIVATE ${SQLITE_VEC_ROOT} ${SQLITE_AMALGAMATION_ROOT})
  lightspot_harden_native(sqlite_vec)
endif()

if(TARGET lightspot_mnn_jni)
  lightspot_harden_native(lightspot_mnn_jni)
endif()
