# Matrix 设备 Vendor 定制架构设计

## 1. 项目概述

Matrix 是一个基于 AOSP 16 (Android 16) 的虚拟设备项目，目标是模拟主流手机厂商（如小米、OPPO、三星）
在 AOSP 中定制设备的完整流程。项目基于 goldfish 模拟器架构，支持 arm64 和 x86_64 两种架构。

本文档记录 Matrix 设备从接口定义到 HAL 实现再到构建集成的完整架构设计，作为搭建时的蓝图。

---

## 2. 整体架构分层

```
┌─────────────────────────────────────────────────────────────┐
│                    System Apps (AOSP 自带)                    │
│  Settings / Launcher / Phone / Messages / Browser ...       │
├─────────────────────────────────────────────────────────────┤
│                  Framework Services                          │
│  VibratorService / LightsService / BatteryService /         │
│  SensorManagerService / ActivityManager ...                 │
├─────────────────────────────────────────────────────────────┤
│              Binder IPC (AIDL / HIDL)                        │
├─────────────────────────────────────────────────────────────┤
│           HAL Interface (AIDL 接口定义)                       │
│  hardware/interfaces/vibrator/aidl/IVibrator.aidl            │
│  hardware/interfaces/light/aidl/ILights.aidl                 │
│  hardware/interfaces/health/aidl/IHealth.aidl                │
│  hardware/interfaces/sensors/aidl/ISensors.aidl              │
├──────────┬──────────┬───────────┬───────────────────────────┤
│ Vibrator │  Lights  │  Health   │  Sensors                  │
│ HAL Impl │ HAL Impl │ HAL Impl  │ HAL Impl                  │
├──────────┴──────────┴───────────┴───────────────────────────┤
│              Linux Kernel (goldfish 模拟器内核)               │
│  /sys/class/leds/  /sys/class/power_supply/  /dev/input/    │
└─────────────────────────────────────────────────────────────┘

调用方向: App → Framework Service → Binder IPC → HAL Impl → sysfs/内核
```

各层职责：
- **AIDL 接口层**: 定义在 `hardware/interfaces/` 中，由 AOSP 提供，厂商不修改
- **HAL 实现层**: 厂商在 `vendor/<vendor>/hals/` 中实现接口，编译为独立可执行文件
- **设备配置层**: 在 `device/<vendor>/` 中定义产品、板级、分区、SELinux 策略等
- **厂商私有层**: 在 `vendor/<vendor>/proprietary/` 中放置闭源二进制、固件、配置

---

## 3. 目录结构设计

### 3.1 device/matrix/ (设备配置层，已搭建)

```
device/matrix/
├── AndroidProducts.mk              # 产品注册入口，声明可编译的产品和 lunch 组合
├── vendorsetup.sh                  # lunch 菜单 (AOSP 15+ 已迁移到 AndroidProducts.mk)
├── manifest.xml                    # ★ 新增: VINTF 设备清单，声明支持的所有 HAL
├── compatibility_matrix.xml        # ★ 新增: HAL 版本兼容性要求
├── sepolicy/                       # ★ 新增: SELinux 安全策略
│   ├── file_contexts               #   文件安全上下文映射
│   ├── property_contexts           #   系统属性安全上下文
│   ├── matrix.te                   #   Matrix 设备域定义
│   ├── hal_vibrator_matrix.te      #   Vibrator HAL 策略
│   ├── hal_lights_matrix.te        #   Lights HAL 策略
│   ├── hal_health_matrix.te        #   Health HAL 策略
│   └── hal_sensors_matrix.te       #   Sensors HAL 策略
├── board/
│   ├── BoardConfigCommon.mk        # 通用板级配置 (继承 goldfish)
│   ├── matrix_arm64/
│   │   ├── BoardConfig.mk           # arm64 架构、分区大小
│   │   ├── details.mk               # 内核、fstab、RIL 库路径
│   │   ├── fstab.matrix             # ★ 新增: 文件系统挂载表
│   │   └── init.matrix.rc           # ★ 新增: Matrix 设备 init 服务脚本
│   └── matrix_x86_64/
│       ├── BoardConfig.mk
│       └── details.mk
└── product/
    ├── matrix_arm64.mk              # arm64 产品定义 (需新增 inherit vendor)
    └── matrix_x86_64.mk
```

### 3.2 vendor/matrix/ (厂商私有层，待搭建)

```
vendor/matrix/
├── products/                        # 产品级私有配置
│   ├── matrix_arm64.mk              # 引入所有厂商组件、PRODUCT_PACKAGES
│   ├── matrix_x86_64.mk
│   └── overlay/                     # 资源 Overlay — 覆盖 AOSP 默认值
│       └── frameworks/
│           └── base/
│               └── core/
│                   └── res/
│                       └── res/
│                           └── values/
│                               └── config.xml
│
├── hals/                            # ★ HAL 实现 (核心)
│   ├── vibrator/                    # 震动马达 HAL
│   │   ├── Android.bp
│   │   ├── Vibrator.h               # 头文件
│   │   ├── Vibrator.cpp             # IVibrator 接口实现
│   │   ├── service.cpp              # 服务入口，注册到 ServiceManager
│   │   ├── android.hardware.vibrator-service.matrix.rc   # init rc 文件
│   │   └── vintf/
│   │       └── manifest_vibrator.xml
│   │
│   ├── lights/                      # 灯光/LED HAL
│   │   ├── Android.bp
│   │   ├── Lights.h
│   │   ├── Lights.cpp
│   │   ├── service.cpp
│   │   ├── android.hardware.lights-service.matrix.rc
│   │   └── vintf/
│   │       └── manifest_lights.xml
│   │
│   ├── health/                      # 电池/充电 HAL
│   │   ├── Android.bp
│   │   ├── Health.h
│   │   ├── Health.cpp
│   │   ├── service.cpp
│   │   ├── android.hardware.health-service.matrix.rc
│   │   └── vintf/
│   │       └── manifest_health.xml
│   │
│   └── sensors/                     # 传感器 HAL
│       ├── Android.bp
│       ├── Sensors.h
│       ├── Sensors.cpp
│       ├── service.cpp
│       ├── android.hardware.sensors-service.matrix.rc
│       └── vintf/
│           └── manifest_sensors.xml
│
├── proprietary/                     # 预编译私有组件
│   ├── Android.bp                   # 预编译库声明
│   ├── etc/
│   │   ├── init/
│   │   │   └── vendor.matrix.rc     # 厂商级 init 服务
│   │   ├── permissions/
│   │   │   └── privapp-permissions-matrix.xml  # 特权 App 白名单
│   │   └── vintf/
│   │       └── manifest_fragment.xml
│   ├── firmware/                    # 固件 (模拟器环境可留空)
│   ├── lib/                         # 32-bit 预编译 .so
│   └── lib64/                       # 64-bit 预编译 .so
│
└── apps/                            # 厂商预装应用 (可选)
    └── MatrixSettings/
        ├── Android.bp
        └── AndroidManifest.xml
```

---

## 4. HAL 实现详细设计

### 4.1 HAL 选型与学习路径

| HAL | 复杂度 | AIDL 接口 | 学习重点 | Framework 调用方 |
|-----|--------|-----------|----------|-----------------|
| Vibrator | ★☆☆ | `IVibrator` | AIDL HAL 基本模式：接口实现 + 服务注册 + sysfs 读写 | VibratorService |
| Lights | ★☆☆ | `ILights` | 多类型管理：backlight / notification / battery 多个灯 | LightsService |
| Health | ★★☆ | `IHealth` | 回调机制：电量变化时主动通知 Framework | BatteryService |
| Sensors | ★★★ | `ISensors` | 订阅模型：多传感器轮询、批处理、事件队列 | SensorManagerService |

### 4.2 HAL 通用实现模式

所有 Matrix HAL 都遵循相同的实现模式，由 4 类文件组成：

```
vendor/matrix/hals/<hal_name>/
├── <HalName>.h         # 1. 头文件: 继承 AIDL 生成的 BnXxx 基类
├── <HalName>.cpp       # 2. 实现文件: 实现接口方法，操作 sysfs 或返回 stub 数据
├── service.cpp         # 3. 服务入口: 创建实例，注册到 ServiceManager
├── Android.bp          # 4. 编译脚本: 声明 cc_binary，链接 AIDL 库
├── android.hardware.<hal>-service.matrix.rc  # 5. init rc: 定义 HAL 服务启动方式
└── vintf/
    └── manifest_<hal>.xml  # 6. VINTF 片段: 声明 HAL 接口名和实例名
```

### 4.3 Vibrator HAL (震动马达)

#### 4.3.1 AIDL 接口 (AOSP 提供，不修改)

文件: `hardware/interfaces/vibrator/aidl/android/hardware/vibrator/IVibrator.aidl`

核心方法:
- `on(int32_t timeoutMs)` — 开启震动，持续指定毫秒
- `off()` — 关闭震动
- `setAmplitude(float amplitude)` — 设置震动强度 (0.0 ~ 1.0)
- `perform(Effect effect, float strength)` — 执行预定义震动效果
- `getCapabilities()` — 查询 HAL 支持的能力

#### 4.3.2 Matrix 实现

**Vibrator.h** — 头文件:
```cpp
#pragma once
#include <aidl/android/hardware/vibrator/BnVibrator.h>

namespace aidl::android::hardware::vibrator {

class Vibrator : public BnVibrator {
public:
    Vibrator();
    ndk::ScopedAStatus on(int32_t timeoutMs) override;
    ndk::ScopedAStatus off() override;
    ndk::ScopedAStatus setAmplitude(float amplitude) override;
    ndk::ScopedAStatus perform(Effect effect, float strength,
                               const std::shared_ptr<IVibratorCallback>& callback,
                               int32_t* outTimeoutMs) override;
    ndk::ScopedAStatus getCapabilities(int32_t* outCapabilities) override;
};

} // namespace
```

**Vibrator.cpp** — 实现文件:
```cpp
#include "Vibrator.h"
#include <fstream>
#include <android-base/logging.h>

// goldfish 模拟器中 vibraror 对应的 sysfs 路径
static const char* kActivatePath   = "/sys/class/leds/vibrator/activate";
static const char* kDurationPath   = "/sys/class/leds/vibrator/duration";
static const char* kBrightnessPath = "/sys/class/leds/vibrator/brightness";

namespace aidl::android::hardware::vibrator {

Vibrator::Vibrator() {}

ndk::ScopedAStatus Vibrator::on(int32_t timeoutMs) {
    std::ofstream(kDurationPath) << timeoutMs;
    std::ofstream(kActivatePath) << 1;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Vibrator::off() {
    std::ofstream(kActivatePath) << 0;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Vibrator::setAmplitude(float amplitude) {
    int32_t val = static_cast<int32_t>(amplitude * 255);
    std::ofstream(kBrightnessPath) << val;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Vibrator::perform(Effect effect, float strength,
                                      const std::shared_ptr<IVibratorCallback>& callback,
                                      int32_t* outTimeoutMs) {
    // Stub: 使用固定时长 50ms 模拟所有效果
    *outTimeoutMs = 50;
    return on(*outTimeoutMs);
}

ndk::ScopedAStatus Vibrator::getCapabilities(int32_t* outCapabilities) {
    *outCapabilities = IVibrator::CAP_ON_TIMEOUT
                     | IVibrator::CAP_AMPLITUDE_CONTROL;
    return ndk::ScopedAStatus::ok();
}

} // namespace
```

**service.cpp** — 服务入口:
```cpp
#include <android-base/logging.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>
#include "Vibrator.h"

using aidl::android::hardware::vibrator::Vibrator;

int main() {
    LOG(INFO) << "Matrix Vibrator HAL service starting";

    ABinderProcess_setThreadPoolMaxThreadCount(0);
    auto vib = ndk::SharedRefBase::make<Vibrator>();

    // 注册到 ServiceManager: android.hardware.vibrator.IVibrator/default
    binder_exception_t ex = AServiceManager_addService(
        vib->asBinder().get(),
        "android.hardware.vibrator.IVibrator/default");
    if (ex != EX_NONE) {
        LOG(ERROR) << "Failed to register Vibrator HAL: " << ex;
        return 1;
    }

    LOG(INFO) << "Matrix Vibrator HAL service registered";
    ABinderProcess_joinThreadPool();
    return 0;
}
```

**Android.bp** — 编译脚本:
```bp
cc_binary {
    name: "android.hardware.vibrator-service.matrix",
    vendor: true,
    srcs: [
        "service.cpp",
        "Vibrator.cpp",
    ],
    shared_libs: [
        "libbase",
        "libbinder_ndk",
        "liblog",
        "libcutils",
    ],
    static_libs: [
        "android.hardware.vibrator-V2-ndk",    // AIDL 生成的桩库
    ],
    // 编译时自动安装 init rc 和 vintf 片段
    init_rc: ["android.hardware.vibrator-service.matrix.rc"],
    vintf_fragments: ["vintf/manifest_vibrator.xml"],
}
```

**android.hardware.vibrator-service.matrix.rc** — init 服务定义:
```rc
service vendor.vibrator-hal-2-0 /vendor/bin/hw/android.hardware.vibrator-service.matrix
    class hal
    user system
    group system
    shutdown critical
```

**vintf/manifest_vibrator.xml** — VINTF 声明:
```xml
<manifest version="1.0" type="device">
    <hal format="aidl">
        <name>android.hardware.vibrator</name>
        <fqname>IVibrator/default</fqname>
    </hal>
</manifest>
```

### 4.4 Lights HAL (灯光/LED)

#### 4.4.1 AIDL 接口 (AOSP 提供)

文件: `hardware/interfaces/light/aidl/android/hardware/light/ILights.aidl`

核心方法:
- `setLightState(int id, in LightState state)` — 设置指定灯的状态 (亮度、颜色、闪烁模式)
- `getLights()` — 获取设备支持的所有灯光类型列表

灯光类型 (LightType 枚举):
- `BACKLIGHT` — 屏幕背光
- `KEYBOARD` — 键盘背光
- `BUTTONS` — 按钮背光
- `BATTERY` — 电池指示灯
- `NOTIFICATIONS` — 通知灯
- `ATTENTION` — 提醒灯
- `BLUETOOTH` / `WIFI` — 连接指示灯

#### 4.4.2 Matrix 实现

**Lights.h** — 头文件:
```cpp
#pragma once
#include <aidl/android/hardware/light/BnLights.h>
#include <mutex>
#include <unordered_map>

namespace aidl::android::hardware::light {

class Lights : public BnLights {
public:
    Lights();
    ndk::ScopedAStatus setLightState(int id, const LightState& state) override;
    ndk::ScopedAStatus getLights(std::vector<HwLight>* outLights) override;

private:
    void writeBrightness(const std::string& path, int brightness);
    void writeColor(const std::string& path, int color);

    // 注册支持的灯光列表
    std::vector<HwLight> mLights;
    std::mutex mLock;
};

} // namespace
```

**Lights.cpp** — 实现文件:
```cpp
#include "Lights.h"
#include <fstream>
#include <android-base/logging.h>

namespace aidl::android::hardware::light {

Lights::Lights() {
    // 注册 Matrix 设备支持的灯光类型
    // 模拟器环境下，backlight 通过 goldfish fb0 控制，其余为 stub
    HwLight backlight;
    backlight.id = 0;
    backlight.type = LightType::BACKLIGHT;
    backlight.ordinal = 0;

    HwLight battery;
    battery.id = 1;
    battery.type = LightType::BATTERY;
    battery.ordinal = 0;

    HwLight notifications;
    notifications.id = 2;
    notifications.type = LightType::NOTIFICATIONS;
    notifications.ordinal = 0;

    mLights = {backlight, battery, notifications};
}

ndk::ScopedAStatus Lights::setLightState(int id, const LightState& state) {
    std::lock_guard<std::mutex> lock(mLock);

    switch (id) {
        case 0: { // BACKLIGHT
            // 写入 goldfish 虚拟背光
            int brightness = (state.color >> 16) & 0xFF;  // 取 red 通道作为亮度
            writeBrightness("/sys/class/backlight/goldfish_panel/brightness", brightness);
            break;
        }
        case 1: { // BATTERY — stub
            LOG(INFO) << "Battery light: color=0x" << std::hex << state.color;
            break;
        }
        case 2: { // NOTIFICATIONS — stub
            LOG(INFO) << "Notification light: color=0x" << std::hex << state.color;
            break;
        }
        default:
            return ndk::ScopedAStatus::fromExceptionCode(EX_UNSUPPORTED_OPERATION);
    }
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Lights::getLights(std::vector<HwLight>* outLights) {
    *outLights = mLights;
    return ndk::ScopedAStatus::ok();
}

void Lights::writeBrightness(const std::string& path, int brightness) {
    std::ofstream(path) << brightness;
}

void Lights::writeColor(const std::string& path, int color) {
    std::ofstream(path) << color;
}

} // namespace
```

**service.cpp** — 服务入口:
```cpp
#include <android-base/logging.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>
#include "Lights.h"

using aidl::android::hardware::light::Lights;

int main() {
    LOG(INFO) << "Matrix Lights HAL service starting";

    ABinderProcess_setThreadPoolMaxThreadCount(0);
    auto lights = ndk::SharedRefBase::make<Lights>();

    binder_exception_t ex = AServiceManager_addService(
        lights->asBinder().get(),
        "android.hardware.light.ILights/default");
    if (ex != EX_NONE) {
        LOG(ERROR) << "Failed to register Lights HAL: " << ex;
        return 1;
    }

    ABinderProcess_joinThreadPool();
    return 0;
}
```

**Android.bp**:
```bp
cc_binary {
    name: "android.hardware.lights-service.matrix",
    vendor: true,
    srcs: [
        "service.cpp",
        "Lights.cpp",
    ],
    shared_libs: [
        "libbase",
        "libbinder_ndk",
        "liblog",
    ],
    static_libs: [
        "android.hardware.light-V2-ndk",
    ],
    init_rc: ["android.hardware.lights-service.matrix.rc"],
    vintf_fragments: ["vintf/manifest_lights.xml"],
}
```

**android.hardware.lights-service.matrix.rc**:
```rc
service vendor.light-hal-2-0 /vendor/bin/hw/android.hardware.lights-service.matrix
    class hal
    user system
    group system
```

**vintf/manifest_lights.xml**:
```xml
<manifest version="1.0" type="device">
    <hal format="aidl">
        <name>android.hardware.light</name>
        <fqname>ILights/default</fqname>
    </hal>
</manifest>
```

### 4.5 Health HAL (电池/充电)

#### 4.5.1 AIDL 接口 (AOSP 提供)

文件: `hardware/interfaces/health/aidl/android/hardware/health/IHealth.aidl`

核心方法:
- `getHealthInfo(HealthInfo* out)` — 获取电池、充电器、磁盘等健康信息
- `registerCallback(const shared_ptr<IHealthInfoCallback>& callback)` — 注册电量变化回调
- `unregisterCallback(...)` — 注销回调

HealthInfo 结构体关键字段:
- `batteryLevel` — 电量百分比 (0~100)
- `batteryStatus` — 充电状态 (CHARGING / DISCHARGING / FULL / NOT_CHARGING)
- `batteryHealth` — 电池健康状态 (GOOD / OVERHEAT / DEAD ...)
- `chargerAcOnline` / `chargerUsbOnline` / `chargerWirelessOnline` — 充电器连接状态
- `diskStats` — 磁盘统计

#### 4.5.2 Matrix 实现

**Health.h** — 头文件:
```cpp
#pragma once
#include <aidl/android/hardware/health/BnHealth.h>
#include <aidl/android/hardware/health/IHealthInfoCallback.h>
#include <mutex>
#include <vector>

namespace aidl::android::hardware::health {

class Health : public BnHealth {
public:
    Health();
    ndk::ScopedAStatus getHealthInfo(HealthInfo* out) override;
    ndk::ScopedAStatus registerCallback(
            const std::shared_ptr<IHealthInfoCallback>& callback) override;
    ndk::ScopedAStatus unregisterCallback(
            const std::shared_ptr<IHealthInfoCallback>& callback) override;
    ndk::ScopedAStatus update() override;

private:
    void notifyCallbacks();
    HealthInfo mInfo;   // 缓存的健康信息
    std::vector<std::shared_ptr<IHealthInfoCallback>> mCallbacks;
    std::mutex mLock;
};

} // namespace
```

**Health.cpp** — 实现文件:
```cpp
#include "Health.h"
#include <android-base/logging.h>

namespace aidl::android::hardware::health {

Health::Health() {
    // 模拟器环境: 始终返回满电状态
    mInfo.setBatteryLevel(100);
    mInfo.setBatteryStatus(BatteryStatus::FULL);
    mInfo.setBatteryHealth(BatteryHealth::GOOD);
    mInfo.setChargerAcOnline(true);
}

ndk::ScopedAStatus Health::getHealthInfo(HealthInfo* out) {
    std::lock_guard<std::mutex> lock(mLock);
    *out = mInfo;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Health::registerCallback(
        const std::shared_ptr<IHealthInfoCallback>& callback) {
    std::lock_guard<std::mutex> lock(mLock);
    if (callback) {
        mCallbacks.push_back(callback);
        // 立即通知一次当前状态
        callback->healthInfoChanged(mInfo);
    }
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Health::unregisterCallback(
        const std::shared_ptr<IHealthInfoCallback>& callback) {
    std::lock_guard<std::mutex> lock(mLock);
    mCallbacks.erase(
        std::remove(mCallbacks.begin(), mCallbacks.end(), callback),
        mCallbacks.end());
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Health::update() {
    // 主动刷新，模拟器环境下无操作
    return ndk::ScopedAStatus::ok();
}

} // namespace
```

**service.cpp** — 服务入口:
```cpp
#include <android-base/logging.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>
#include "Health.h"

using aidl::android::hardware::health::Health;

int main() {
    LOG(INFO) << "Matrix Health HAL service starting";

    ABinderProcess_setThreadPoolMaxThreadCount(1);  // Health 需要线程处理回调
    auto health = ndk::SharedRefBase::make<Health>();

    binder_exception_t ex = AServiceManager_addService(
        health->asBinder().get(),
        "android.hardware.health.IHealth/default");
    if (ex != EX_NONE) {
        LOG(ERROR) << "Failed to register Health HAL: " << ex;
        return 1;
    }

    ABinderProcess_joinThreadPool();
    return 0;
}
```

**Android.bp**:
```bp
cc_binary {
    name: "android.hardware.health-service.matrix",
    vendor: true,
    srcs: [
        "service.cpp",
        "Health.cpp",
    ],
    shared_libs: [
        "libbase",
        "libbinder_ndk",
        "liblog",
    ],
    static_libs: [
        "android.hardware.health-V3-ndk",
    ],
    init_rc: ["android.hardware.health-service.matrix.rc"],
    vintf_fragments: ["vintf/manifest_health.xml"],
}
```

**android.hardware.health-service.matrix.rc**:
```rc
service vendor.health-hal-2-0 /vendor/bin/hw/android.hardware.health-service.matrix
    class hal
    user system
    group system
    capabilities BLOCK_SUSPEND
```

**vintf/manifest_health.xml**:
```xml
<manifest version="1.0" type="device">
    <hal format="aidl">
        <name>android.hardware.health</name>
        <fqname>IHealth/default</fqname>
    </hal>
</manifest>
```

### 4.6 Sensors HAL (传感器)

#### 4.6.1 AIDL 接口 (AOSP 提供)

文件: `hardware/interfaces/sensors/aidl/android/hardware/sensors/ISensors.aidl`

核心方法:
- `getSensorsList(std::vector<SensorInfo>*)` — 获取传感器列表
- `activate(int32_t sensorHandle, bool enabled)` — 激活/停用传感器
- `batch(int32_t sensorHandle, int64_t samplingPeriodNs, int64_t maxReportLatencyNs)` — 设置采样参数
- `flush(int32_t sensorHandle)` — 刷新 FIFO，发送 flush 完成事件
- `injectSensorData(const Event& event)` — 注入传感器数据 (测试用)

Event 结构体: 传感器数据通过 Event 传递，包含 sensorHandle、timestamp、以及不同类型的数据载荷
(加速度、陀螺仪、温度、步数等通过 union 存储)。

#### 4.6.2 Matrix 实现

**Sensors.h** — 头文件:
```cpp
#pragma once
#include <aidl/android/hardware/sensors/BnSensors.h>
#include <atomic>
#include <mutex>
#include <thread>
#include <vector>
#include <unordered_map>

namespace aidl::android::hardware::sensors {

class Sensors : public BnSensors {
public:
    Sensors();
    ~Sensors() override;
    ndk::ScopedAStatus getSensorsList(std::vector<SensorInfo>* out) override;
    ndk::ScopedAStatus activate(int32_t sensorHandle, bool enabled) override;
    ndk::ScopedAStatus batch(int32_t sensorHandle, int64_t samplingPeriodNs,
                              int64_t maxReportLatencyNs) override;
    ndk::ScopedAStatus flush(int32_t sensorHandle) override;
    ndk::ScopedAStatus injectSensorData(const Event& event) override;

private:
    void pollingLoop(int32_t sensorHandle);
    Event generateAccelEvent(int32_t handle);
    Event generateGyroEvent(int32_t handle);

    // 注册的传感器信息
    struct SensorState {
        SensorInfo info;
        std::atomic<bool> activated{false};
        int64_t samplingPeriodNs{0};
        std::thread pollThread;
    };
    std::unordered_map<int32_t, SensorState> mSensors;
    std::mutex mLock;
    std::atomic<bool> mRunning{true};
};

} // namespace
```

**Sensors.cpp** — 实现文件:
```cpp
#include "Sensors.h"
#include <android-base/logging.h>
#include <chrono>
#include <cmath>
#include <thread>

namespace aidl::android::hardware::sensors {

Sensors::Sensors() {
    // 注册 Matrix 设备支持的传感器
    // handle 0: 加速度计
    SensorInfo accel;
    accel.sensorHandle = 0;
    accel.name = "Matrix Accelerometer";
    accel.vendor = "Matrix";
    accel.type = SensorType::ACCELEROMETER;
    accel.typeAsString = "";
    accel.maxRange = 78.4532f;          // 8g
    accel.resolution = 0.005f;
    accel.power = 0.25f;
    accel.minDelayUs = 10000;           // 最快 100Hz
    accel.maxDelayUs = 1000000;         // 最慢 1Hz
    accel.fifoSize = 1024;
    mSensors[0].info = accel;

    // handle 1: 陀螺仪
    SensorInfo gyro;
    gyro.sensorHandle = 1;
    gyro.name = "Matrix Gyroscope";
    gyro.vendor = "Matrix";
    gyro.type = SensorType::GYROSCOPE;
    gyro.maxRange = 34.9066f;           // 2000 dps
    gyro.resolution = 0.001f;
    gyro.power = 0.5f;
    gyro.minDelayUs = 10000;
    gyro.maxDelayUs = 1000000;
    mSensors[1].info = gyro;
}

Sensors::~Sensors() {
    mRunning = false;
    for (auto& [handle, state] : mSensors) {
        if (state.pollThread.joinable()) {
            state.pollThread.join();
        }
    }
}

ndk::ScopedAStatus Sensors::getSensorsList(std::vector<SensorInfo>* out) {
    out->clear();
    for (auto& [handle, state] : mSensors) {
        out->push_back(state.info);
    }
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Sensors::activate(int32_t sensorHandle, bool enabled) {
    std::lock_guard<std::mutex> lock(mLock);
    auto it = mSensors.find(sensorHandle);
    if (it == mSensors.end()) {
        return ndk::ScopedAStatus::fromExceptionCode(EX_ILLEGAL_ARGUMENT);
    }

    it->second.activated = enabled;
    if (enabled && !it->second.pollThread.joinable()) {
        // 启动轮询线程，模拟传感器数据上报
        it->second.pollThread = std::thread(&Sensors::pollingLoop, this, sensorHandle);
    }
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Sensors::batch(int32_t sensorHandle, int64_t samplingPeriodNs,
                                    int64_t /*maxReportLatencyNs*/) {
    std::lock_guard<std::mutex> lock(mLock);
    auto it = mSensors.find(sensorHandle);
    if (it == mSensors.end()) {
        return ndk::ScopedAStatus::fromExceptionCode(EX_ILLEGAL_ARGUMENT);
    }
    it->second.samplingPeriodNs = samplingPeriodNs;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Sensors::flush(int32_t /*sensorHandle*/) {
    // Stub: 直接返回 ok，实际应发送 META_DATA_FLUSH_COMPLETE 事件
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus Sensors::injectSensorData(const Event& /*event*/) {
    return ndk::ScopedAStatus::fromExceptionCode(EX_UNSUPPORTED_OPERATION);
}

void Sensors::pollingLoop(int32_t sensorHandle) {
    auto& state = mSensors[sensorHandle];
    while (mRunning && state.activated) {
        int64_t periodNs = state.samplingPeriodNs > 0 ? state.samplingPeriodNs : 100000000LL;
        std::this_thread::sleep_for(std::chrono::nanoseconds(periodNs));

        if (!state.activated) break;

        Event event;
        if (sensorHandle == 0) {
            event = generateAccelEvent(sensorHandle);
        } else {
            event = generateGyroEvent(sensorHandle);
        }
        // 实际实现中，这里应通过 FMQ (Fast Message Queue) 推送给 Framework
        // stub 模式下仅日志输出
        LOG(DEBUG) << "Sensor " << sensorHandle << " event generated";
    }
}

Event Sensors::generateAccelEvent(int32_t handle) {
    Event event;
    event.sensorHandle = handle;
    event.timestamp = std::chrono::steady_clock::now().time_since_epoch().count();
    // 模拟器: 返回重力加速度静止值 (0, 0, 9.81)
    Event::EventPayload payload;
    payload.set<Event::EventPayload::acceleration>({{0.0f, 0.0f, 9.81f}});
    event.payload = payload;
    return event;
}

Event Sensors::generateGyroEvent(int32_t handle) {
    Event event;
    event.sensorHandle = handle;
    event.timestamp = std::chrono::steady_clock::now().time_since_epoch().count();
    Event::EventPayload payload;
    payload.set<Event::EventPayload::gyroscope>({{0.0f, 0.0f, 0.0f}});
    event.payload = payload;
    return event;
}

} // namespace
```

**service.cpp**:
```cpp
#include <android-base/logging.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>
#include "Sensors.h"

using aidl::android::hardware::sensors::Sensors;

int main() {
    LOG(INFO) << "Matrix Sensors HAL service starting";

    ABinderProcess_setThreadPoolMaxThreadCount(4);  // 传感器需要多线程
    auto sensors = ndk::SharedRefBase::make<Sensors>();

    binder_exception_t ex = AServiceManager_addService(
        sensors->asBinder().get(),
        "android.hardware.sensors.ISensors/default");
    if (ex != EX_NONE) {
        LOG(ERROR) << "Failed to register Sensors HAL: " << ex;
        return 1;
    }

    ABinderProcess_joinThreadPool();
    return 0;
}
```

**Android.bp**:
```bp
cc_binary {
    name: "android.hardware.sensors-service.matrix",
    vendor: true,
    srcs: [
        "service.cpp",
        "Sensors.cpp",
    ],
    shared_libs: [
        "libbase",
        "libbinder_ndk",
        "liblog",
        "libcutils",
    ],
    static_libs: [
        "android.hardware.sensors-V2-ndk",
    ],
    init_rc: ["android.hardware.sensors-service.matrix.rc"],
    vintf_fragments: ["vintf/manifest_sensors.xml"],
}
```

**android.hardware.sensors-service.matrix.rc**:
```rc
service vendor.sensors-hal-2-0 /vendor/bin/hw/android.hardware.sensors-service.matrix
    class hal
    user system
    group system
```

**vintf/manifest_sensors.xml**:
```xml
<manifest version="1.0" type="device">
    <hal format="aidl">
        <name>android.hardware.sensors</name>
        <fqname>ISensors/default</fqname>
    </hal>
</manifest>
```

---

## 5. 构建系统集成

### 5.1 构建链调用关系

```
$ source build/envsetup.sh
$ lunch matrix_arm64-trunk_staging-userdebug
$ make -j$(nproc)

构建系统解析链:
│
├─ build/make/core/   (AOSP 构建核心)
│   └─ 根据 lunch 选择解析产品定义
│
├─ device/matrix/AndroidProducts.mk                  ← 入口
│   └─ 声明 PRODUCT_MAKEFILES 和 COMMON_LUNCH_CHOICES
│
├─ device/matrix/product/matrix_arm64.mk             ← 产品定义
│   ├─ inherit: core_64_bit_only.mk                  (AOSP: 64-bit 支持)
│   ├─ inherit: device/matrix/board/matrix_arm64/details.mk  (内核、fstab)
│   ├─ inherit: device/generic/goldfish/product/phone.mk     (模拟器 phone 栈)
│   └─ inherit: vendor/matrix/products/matrix_arm64.mk  ★新增 (厂商组件)
│
├─ vendor/matrix/products/matrix_arm64.mk            ← 厂商组件聚合
│   ├─ PRODUCT_PACKAGES += android.hardware.vibrator-service.matrix
│   ├─ PRODUCT_PACKAGES += android.hardware.lights-service.matrix
│   ├─ PRODUCT_PACKAGES += android.hardware.health-service.matrix
│   ├─ PRODUCT_PACKAGES += android.hardware.sensors-service.matrix
│   ├─ PRODUCT_PACKAGES += MatrixOverlay              (资源 Overlay)
│   └─ PRODUCT_COPY_FILES += (配置文件复制)
│
└─ device/matrix/board/matrix_arm64/BoardConfig.mk   ← 板级配置
    ├─ TARGET_ARCH := arm64
    ├─ include device/matrix/board/BoardConfigCommon.mk
    └─ BOARD_VENDOR_SEPOLICY_DIRS += device/matrix/sepolicy  ★新增
```

### 5.2 vendor/matrix/products/matrix_arm64.mk 完整内容

```makefile
#
# Copyright (C) 2026 The Android Open Source Project
#
# Matrix vendor product configuration — 集成所有厂商私有组件
#

# HAL 服务
PRODUCT_PACKAGES += \
    android.hardware.vibrator-service.matrix \
    android.hardware.lights-service.matrix \
    android.hardware.health-service.matrix \
    android.hardware.sensors-service.matrix \

# 厂商特权权限
PRODUCT_COPY_FILES += \
    vendor/matrix/proprietary/etc/permissions/privapp-permissions-matrix.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/privapp-permissions-matrix.xml \

# 厂商 init 服务
PRODUCT_COPY_FILES += \
    vendor/matrix/proprietary/etc/init/vendor.matrix.rc:$(TARGET_COPY_OUT_VENDOR)/etc/init/vendor.matrix.rc \

# VINTF manifest
DEVICE_MANIFEST_FILE += device/matrix/manifest.xml

# 厂商属性
PRODUCT_VENDOR_PROPERTIES += \
    ro.matrix.version=1.0 \
    ro.matrix.device=matrix_arm64 \
```

### 5.3 device/matrix/product/matrix_arm64.mk 修改

在现有文件末尾新增一行 inherit:

```makefile
# ... 现有内容保持不变 ...

# ★ 新增: 继承厂商私有组件
$(call inherit-product-if-exists, vendor/matrix/products/matrix_arm64.mk)
```

使用 `inherit-product-if-exists` 而不是 `inherit-product`，这样即使 vendor 目录为空
(比如只拉取了 AOSP 开源部分)，构建也不会失败。

### 5.4 device/matrix/board/BoardConfigCommon.mk 修改

在现有内容末尾新增:

```makefile
# ... 现有内容保持不变 ...

# ★ 新增: SELinux 策略目录
BOARD_VENDOR_SEPOLICY_DIRS += device/matrix/sepolicy

# ★ 新增: VINTF 设备 manifest
DEVICE_MANIFEST_FILE += device/matrix/manifest.xml
```

---

## 6. VINTF (Vendor Interface) 框架

### 6.1 VINTF 框架概述

VINTF (Vendor Interface) 是 Android Project Treble 的核心机制，负责管理 Framework 和 Vendor
之间的 HAL 接口版本匹配。

```
┌────────────────────────────┐     ┌─────────────────────────────┐
│     Device Manifest        │     │  Framework Compatibility    │
│  (device/matrix/manifest)  │◄───►│  Matrix (AOSP 提供)         │
│                             │     │                             │
│  声明: 设备提供了哪些 HAL   │     │  声明: Framework 需要哪些 HAL│
│  及其版本、实例名           │     │  及其最低版本               │
└────────────────────────────┘     └─────────────────────────────┘
           匹配规则: 设备提供的版本 >= Framework 要求的最低版本
```

VINTF 检查发生在:
1. 编译时 — `assemble_vintf` 工具合并所有 manifest 片段并校验兼容性
2. 运行时 — `vintf` 命令检查设备 manifest 与 framework matrix 的兼容性

### 6.2 device/matrix/manifest.xml (设备 Manifest)

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest version="2.0" type="device"
          xmlns:xi="http://www.w3.org/2001/XInclude">

    <hal format="aidl">
        <name>android.hardware.vibrator</name>
        <fqname>IVibrator/default</fqname>
    </hal>

    <hal format="aidl">
        <name>android.hardware.light</name>
        <fqname>ILights/default</fqname>
    </hal>

    <hal format="aidl">
        <name>android.hardware.health</name>
        <fqname>IHealth/default</fqname>
    </hal>

    <hal format="aidl">
        <name>android.hardware.sensors</name>
        <fqname>ISensors/default</fqname>
    </hal>

</manifest>
```

说明:
- `format="aidl"` 表示 AIDL 接口 (新版)，旧版用 `format="hidl"`
- `<fqname>` = 完全限定名 = 接口名 + 实例名，格式为 `I<Interface>/<instance>`
- 编译时，每个 HAL 的 `vintf_fragments` 也会被合并进来，device manifest 声明的是全局入口

---

## 7. SELinux 安全策略

### 7.1 SELinux 在 HAL 中的作用

Android 所有 HAL 服务都运行在独立的 SELinux 域中，即使 HAL 代码有漏洞，
也无法越权访问其他进程或文件。每个 HAL 需要定义:

1. **域 (domain)** — HAL 进程的安全标签
2. **类型 (type)** — HAL 可访问的文件/资源的安全标签
3. **规则 (rules)** — 域可以做什么 (allow / neverallow)

### 7.2 file_contexts — 文件安全上下文

文件: `device/matrix/sepolicy/file_contexts`

```te
# HAL 服务可执行文件
/vendor/bin/hw/android\.hardware\.vibrator-service\.matrix   u:object_r:hal_vibrator_matrix_exec:s0
/vendor/bin/hw/android\.hardware\.lights-service\.matrix     u:object_r:hal_lights_matrix_exec:s0
/vendor/bin/hw/android\.hardware\.health-service\.matrix     u:object_r:hal_health_matrix_exec:s0
/vendor/bin/hw/android\.hardware\.sensors-service\.matrix    u:object_r:hal_sensors_matrix_exec:s0
```

### 7.3 property_contexts — 属性安全上下文

文件: `device/matrix/sepolicy/property_contexts`

```te
ro.matrix.    u:object_r:vendor_default_prop:s0
```

### 7.4 HAL 域定义

以 Vibrator HAL 为例 (`device/matrix/sepolicy/hal_vibrator_matrix.te`):

```te
# 定义 HAL 服务进程域
type hal_vibrator_matrix, domain;
type hal_vibrator_matrix_exec, exec_type, vendor_file_type, file_type;

# 从 init 域转换: 当 init 执行 hal_vibrator_matrix_exec 类型的文件时，
# 自动切换到 hal_vibrator_matrix 域
init_daemon_domain(hal_vibrator_matrix)

# 声明为 Vibrator HAL 的服务端
# 这样 hwservicemanager 才允许该域注册 IVibrator 服务
hal_server_domain(hal_vibrator_matrix, hal_vibrator)

# 允许读写 sysfs vibrator 节点
allow hal_vibrator_matrix sysfs_vibrator:dir r_dir_perms;
allow hal_vibrator_matrix sysfs_vibrator:file rw_file_perms;
```

Lights HAL (`device/matrix/sepolicy/hal_lights_matrix.te`):

```te
type hal_lights_matrix, domain;
type hal_lights_matrix_exec, exec_type, vendor_file_type, file_type;

init_daemon_domain(hal_lights_matrix)
hal_server_domain(hal_lights_matrix, hal_light)

# 背光控制
allow hal_lights_matrix sysfs_backlight:dir r_dir_perms;
allow hal_lights_matrix sysfs_backlight:file rw_file_perms;
```

Health HAL (`device/matrix/sepolicy/hal_health_matrix.te`):

```te
type hal_health_matrix, domain;
type hal_health_matrix_exec, exec_type, vendor_file_type, file_type;

init_daemon_domain(hal_health_matrix)
hal_server_domain(hal_health_matrix, hal_health)

# Health HAL 需要读取 sysfs power_supply 节点
allow hal_health_matrix sysfs_power:dir r_dir_perms;
allow hal_health_matrix sysfs_power:file r_file_perms;
```

Sensors HAL (`device/matrix/sepolicy/hal_sensors_matrix.te`):

```te
type hal_sensors_matrix, domain;
type hal_sensors_matrix_exec, exec_type, vendor_file_type, file_type;

init_daemon_domain(hal_sensors_matrix)
hal_server_domain(hal_sensors_matrix, hal_sensors)

# Sensors HAL 需要访问 /dev/input 设备节点
allow hal_sensors_matrix input_device:dir r_dir_perms;
allow hal_sensors_matrix input_device:chr_file r_file_perms;
```

---

## 8. Init 服务脚本

### 8.1 HAL 服务启动流程

Android 启动时，init 进程按照以下顺序启动服务:

```
init 进程
  ├─ 解析 /vendor/etc/init/*.rc          (HAL 服务 rc 文件)
  ├─ 解析 /system/etc/init/*.rc          (系统服务 rc 文件)
  │
  ├─ 启动 class core 的服务              (hwservicemanager, vold, ...)
  ├─ 启动 class hal 的服务               ★ Matrix HAL 服务在这里启动
  │   ├─ vendor.vibrator-hal-2-0
  │   ├─ vendor.light-hal-2-0
  │   ├─ vendor.health-hal-2-0
  │   └─ vendor.sensors-hal-2-0
  ├─ 启动 class early_hal 的服务         (某些 HAL 需要更早启动)
  └─ 启动 class main 的服务              (zygote, surfaceflinger, ...)
```

HAL 服务启动后，通过 `AServiceManager_addService()` 向 `servicemanager` 注册，
Framework 服务通过 `AServiceManager_getService()` 查找并连接。

### 8.2 vendor.matrix.rc — 厂商级 init 服务

文件: `vendor/matrix/proprietary/etc/init/vendor.matrix.rc`

```rc
on boot
    # 设置 Matrix 厂商属性
    setprop ro.matrix.version "1.0"
    setprop ro.matrix.device "matrix_arm64"

    # 创建 Matrix 厂商数据目录
    mkdir /data/vendor/matrix 0770 system system

on property:ro.matrix.version=*
    log Matrix vendor initialized: version=${ro.matrix.version}
```

---

## 9. 分区与文件系统

### 9.1 Android 分区布局

Matrix 设备使用动态分区 (Dynamic Partitions)，布局如下:

```
┌─────────────────────────────────────────┐
│              super 分区                  │
│  (BOARD_SUPER_PARTITION_SIZE)           │
│  ┌───────────────────────────────────┐  │
│  │  system     (system.img)          │  │
│  │  vendor     (vendor.img)  ← ★    │  │
│  │  product   (product.img)          │  │
│  │  system_ext (system_ext.img)      │  │
│  │  odm        (odm.img)             │  │
│  └───────────────────────────────────┘  │
├─────────────────────────────────────────┤
│  boot          (boot.img)               │
│  bootloader                             │
│  vbmeta        (验证启动元数据)          │
│  userdata      (用户数据)                │
│  cache         (缓存/OTA)               │
│  radio         (基带固件)                │
└─────────────────────────────────────────┘
```

### 9.2 vendor 分区内容 (Matrix HAL 安装后)

```
/vendor/
├── bin/hw/
│   ├── android.hardware.vibrator-service.matrix     ← Vibrator HAL 可执行文件
│   ├── android.hardware.lights-service.matrix       ← Lights HAL 可执行文件
│   ├── android.hardware.health-service.matrix       ← Health HAL 可执行文件
│   └── android.hardware.sensors-service.matrix      ← Sensors HAL 可执行文件
│
├── etc/
│   ├── init/
│   │   ├── android.hardware.vibrator-service.matrix.rc
│   │   ├── android.hardware.lights-service.matrix.rc
│   │   ├── android.hardware.health-service.matrix.rc
│   │   ├── android.hardware.sensors-service.matrix.rc
│   │   └── vendor.matrix.rc
│   ├── permissions/
│   │   └── privapp-permissions-matrix.xml
│   ├── vintf/
│   │   └── manifest.xml                            ← 合并后的 VINTF manifest
│   └── fstab.ranchu                                 ← 文件系统挂载表
│
├── lib64/                                           ← 64-bit HAL 共享库
└── firmware/                                        ← 固件 (模拟器无)
```

---

## 10. 搭建计划与步骤

### 阶段一: 目录骨架 (不涉及编译)

| 步骤 | 操作 | 文件 |
|------|------|------|
| 1.1 | 创建 vendor/matrix 目录结构 | `vendor/matrix/{products,hals,proprietary,apps}` |
| 1.2 | 创建 HAL 子目录 | `vendor/matrix/hals/{vibrator,lights,health,sensors}` |
| 1.3 | 创建 SELinux 目录 | `device/matrix/sepolicy/` |
| 1.4 | 创建 VINTF manifest | `device/matrix/manifest.xml` |

### 阶段二: Vibrator HAL (最简单的 HAL，跑通全链路)

| 步骤 | 操作 | 文件 |
|------|------|------|
| 2.1 | 编写 Vibrator HAL 实现 | `vendor/matrix/hals/vibrator/{*.cpp,*.h}` |
| 2.2 | 编写 Vibrator Android.bp | `vendor/matrix/hals/vibrator/Android.bp` |
| 2.3 | 编写 Vibrator init rc | `vendor/matrix/hals/vibrator/*.rc` |
| 2.4 | 编写 Vibrator VINTF 片段 | `vendor/matrix/hals/vibrator/vintf/*.xml` |
| 2.5 | 编写 Vibrator SELinux 策略 | `device/matrix/sepolicy/hal_vibrator_matrix.te` |
| 2.6 | 编写 vendor products makefile | `vendor/matrix/products/matrix_arm64.mk` |
| 2.7 | 修改 device product 引用 vendor | `device/matrix/product/matrix_arm64.mk` |
| 2.8 | **编译验证** | `make matrix_arm64 && emulator` |

### 阶段三: 逐个添加剩余 HAL

| 步骤 | 操作 | 文件 |
|------|------|------|
| 3.1 | 添加 Lights HAL | `vendor/matrix/hals/lights/` + sepolicy |
| 3.2 | 添加 Health HAL | `vendor/matrix/hals/health/` + sepolicy |
| 3.3 | 添加 Sensors HAL | `vendor/matrix/hals/sensors/` + sepolicy |
| 3.4 | 每添加一个 HAL 后编译验证 | |

### 阶段四: 完善厂商组件

| 步骤 | 操作 | 文件 |
|------|------|------|
| 4.1 | 添加 privapp 权限 | `vendor/matrix/proprietary/etc/permissions/` |
| 4.2 | 添加厂商 init 服务 | `vendor/matrix/proprietary/etc/init/` |
| 4.3 | 添加资源 Overlay | `vendor/matrix/products/overlay/` |
| 4.4 | 最终全量编译 + 模拟器验证 | |

---

## 11. 验证方法

### 编译验证

```bash
source build/envsetup.sh
lunch matrix_arm64-trunk_staging-userdebug
make -j$(nproc)
```

### 模拟器运行

```bash
emulator -verbose -show-kernel
```

### HAL 服务状态检查 (模拟器内)

```bash
# 检查 HAL 服务是否已注册
adb shell service check android.hardware.vibrator.IVibrator/default

# 检查 HAL 进程是否运行
adb shell ps -A | grep matrix

# 检查 VINTF 兼容性
adb shell dumpsys vintf

# 查看 HAL 日志
adb logcat -s android.hardware.vibrator-service.matrix:V
```

### SELinux 状态检查

```bash
# 查看 SELinux 模式 (应为 Enforcing)
adb shell getenforce

# 查看 HAL 域是否生效
adb shell ps -Z | grep hal_vibrator

# 查看 SELinux 审计日志 (如有拒绝)
adb shell dmesg | grep avc
adb logcat | grep avc
```
