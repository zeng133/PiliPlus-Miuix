#include <jni.h>

#include <mpv/client.h>

#include "jni_utils.h"
#include "log.h"
#include "globals.h"
#include <string>

static int updateSurfaceWid(MPVInstance* mpv_instance, int64_t wid) {
    const std::string value = std::to_string(wid);
    const int result = mpv_set_option_string(mpv_instance->mpv, "wid", value.c_str());
    if (result < 0) {
        ALOGE("mpv_set_option_string(wid=%s) failed: %s", value.c_str(), mpv_error_string(result));
    }
    return result;
}

extern "C" {
    jni_func(void, nativeAttachSurface, jlong instance, jobject surface);
    jni_func(void, nativeDetachSurface, jlong instance);
    jni_func(void, nativeRefreshSurface, jlong instance);
}

jni_func(void, nativeAttachSurface, jlong instance, jobject surface) {
    auto mpv_instance = reinterpret_cast<MPVInstance*>(instance);

    mpv_instance->surface = env->NewGlobalRef(surface);
    if (!mpv_instance->surface) {
        die(env, "invalid surface provided");
        return;
    }

    const int64_t wid = reinterpret_cast<intptr_t>(mpv_instance->surface);
    updateSurfaceWid(mpv_instance, wid);
}

jni_func(void, nativeDetachSurface, jlong instance) {
    auto mpv_instance = reinterpret_cast<MPVInstance*>(instance);
    updateSurfaceWid(mpv_instance, 0);

    env->DeleteGlobalRef(mpv_instance->surface);
    mpv_instance->surface = nullptr;
}

jni_func(void, nativeRefreshSurface, jlong instance) {
    auto mpv_instance = reinterpret_cast<MPVInstance*>(instance);
    if (!mpv_instance->mpv || !mpv_instance->surface) {
        ALOGE("Cannot refresh Surface window: MPV or Surface is unavailable");
        return;
    }
    const int64_t wid = reinterpret_cast<intptr_t>(mpv_instance->surface);
    updateSurfaceWid(mpv_instance, wid);
}
