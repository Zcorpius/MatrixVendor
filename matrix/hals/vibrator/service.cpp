#include <android-base/logging.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>

#include "Vibrator.h"

using aidl::android::hardware::vibrator::Vibrator;

int main() {
    LOG(INFO) << "Matrix Vibrator HAL service starting";

    ABinderProcess_setThreadPoolMaxThreadCount(0);
    auto vib = ndk::SharedRefBase::make<Vibrator>();

    binder_status_t status = AServiceManager_addService(
            vib->asBinder().get(), "android.hardware.vibrator.IVibrator/default");
    if (status != STATUS_OK) {
        LOG(ERROR) << "Failed to register Vibrator HAL: " << status;
        return 1;
    }

    LOG(INFO) << "Matrix Vibrator HAL service registered";
    ABinderProcess_joinThreadPool();
    return 0;
}
