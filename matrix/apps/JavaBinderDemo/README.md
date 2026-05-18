# Java Binder Demo

与 [NativeBinderDemo](../NativeBinderDemo/) 对照学习，用 Java/AIDL + `ServiceManager.addService/getService` 实现相同的 getValue/setValue Binder IPC。

与 Native Demo 的服务注册/发现方式完全一致：直接与全局 ServiceManager 通信，不经过 AMS。

## 文件结构

```text
JavaBinderDemo/
├── BinderServerApp/
│   ├── AndroidManifest.xml
│   ├── src/aidl/com/example/binderdemo/IMyService.aidl
│   └── src/java/com/example/binderdemo/
│       ├── ServerActivity.java          # Activity 入口，调用 ServiceManager.addService()
│       └── BinderServerService.java     # Binder 实现，extends IMyService.Stub
├── BinderClientApp/
│   ├── AndroidManifest.xml
│   ├── src/aidl/com/example/binderdemo/IMyService.aidl
│   └── src/java/com/example/binderdemo/
│       └── MainActivity.java            # 调用 ServiceManager.getService() + Stub.asInterface()
├── aidl_generated/                      # AIDL 编译生成的代码（仅供参考，不参与编译）
│   └── com/example/binderdemo/IMyService.java
├── Android.bp
└── README.md
```

## Native vs Java 对照表

### 接口定义

| Native (C++) | Java (AIDL) |
|---|---|
| `IMyService.h` 手动编写 | `IMyService.aidl` 自动生成代码 |
| `DECLARE_META_INTERFACE(MyService)` | AIDL 编译器自动处理 |
| `IMPLEMENT_META_INTERFACE(MyService, "demo.IMyService")` | AIDL 编译器自动处理 |

```cpp
// IMyService.h — 手动定义
class IMyService : public IInterface {
public:
    virtual int32_t getValue() = 0;
    virtual void setValue(int32_t value) = 0;
    enum { GET_VALUE = IBinder::FIRST_CALL_TRANSACTION, SET_VALUE = ... };
};
```

```aidl
// IMyService.aidl — AIDL 定义
interface IMyService {
    int getValue();         // -> AIDL 自动生成 TRANSACTION_getValue
    void setValue(int value); // -> AIDL 自动生成 TRANSACTION_setValue
}
```

### 客户端代理（Bp）

| Native (C++) | Java (AIDL 自动生成) |
|---|---|
| `BpMyService` 手动编写 | `IMyService.Stub.Proxy` 自动生成 |
| `remote()->transact(code, data, &reply)` | `mRemote.transact(code, _data, _reply, 0)` |

```cpp
// BpMyService — 手动编写
int32_t getValue() override {
    Parcel data, reply;
    data.writeInterfaceToken(getInterfaceDescriptor());
    remote()->transact(GET_VALUE, data, &reply);
    return reply.readInt32();
}
```

```java
// Stub.Proxy — AIDL 自动生成
@Override public int getValue() throws RemoteException {
    Parcel _data = Parcel.obtain(asBinder());
    Parcel _reply = Parcel.obtain();
    _data.writeInterfaceToken(DESCRIPTOR);
    mRemote.transact(TRANSACTION_getValue, _data, _reply, 0);
    _reply.readException();
    return _reply.readInt();
}
```

### 服务端 Stub（Bn）

| Native (C++) | Java (AIDL 自动生成) |
|---|---|
| `BnMyService` 手动编写 | `IMyService.Stub` 自动生成 |
| `onTransact()` 手动 switch(code) | `onTransact()` 自动生成 switch |
| 手动 `readInt32()` / `writeInt32()` | 自动生成参数读写 |

```cpp
// BnMyService — 手动编写
status_t onTransact(uint32_t code, const Parcel& data, Parcel* reply, uint32_t flags) override {
    switch (code) {
        case GET_VALUE:
            CHECK_INTERFACE(IMyService, data, reply);
            reply->writeInt32(getValue());
            return OK;
    }
}
```

```java
// Stub.onTransact — AIDL 自动生成
@Override public boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
    switch (code) {
        case TRANSACTION_getValue:
            data.enforceInterface(DESCRIPTOR);
            int _result = this.getValue();
            reply.writeNoException();
            reply.writeInt(_result);
            return true;
    }
}
```

### 业务实现

| Native (C++) | Java |
|---|---|
| `MyService extends BnMyService` | `BinderServerService extends IMyService.Stub` |

```cpp
// Native — 继承 Bn（手动编写的 Stub）
class MyService : public BnMyService {
    int32_t getValue() override { return mValue; }
    void setValue(int32_t value) override { mValue = value; }
private:
    int32_t mValue = 42;
};
```

```java
// Java — 继承 Stub（AIDL 自动生成的 Stub）
public class BinderServerService extends IMyService.Stub {
    public int getValue() { return mValue; }
    public void setValue(int value) { mValue = value; }
    private int mValue = 42;
}
```

### 服务注册与发现

Native Demo 和 Java Demo 现在使用完全相同的方式：直接与 ServiceManager 通信。

| | Native (C++) | Java |
|---|---|---|
| 注册 | `defaultServiceManager()->addService("matrix.service", binder)` | `ServiceManager.addService("demo.service", binder)` |
| 发现 | `defaultServiceManager()->waitForService("matrix.service")` | `ServiceManager.getService("demo.service")` |
| 转换 | `interface_cast<IMyService>(binder)` | `IMyService.Stub.asInterface(binder)` |

```cpp
// Native — 服务端注册
defaultServiceManager()->addService(String16("matrix.service"), new MyService());

// Native — 客户端获取
sp<IBinder> binder = defaultServiceManager()->waitForService(String16("matrix.service"));
sp<IMyService> service = interface_cast<IMyService>(binder);
```

```java
// Java — 服务端注册
ServiceManager.addService("demo.service", new BinderServerService());

// Java — 客户端获取
IBinder binder = ServiceManager.getService("demo.service");
IMyService service = IMyService.Stub.asInterface(binder);
```

### IPC 调用流程对比

**Native Demo getValue() 路径：**

```text
Client 进程                               Binder 驱动              Server 进程
BpMyService::getValue()
  data.writeInterfaceToken("demo.IMyService")
  remote()->transact(GET_VALUE)
    |
  BpBinder::transact()
    |
  IPCThreadState::transact()
    | writeTransactionData(BC_TRANSACTION)
  ioctl ──────────────────────────────> Binder 驱动 --> BR_TRANSACTION
                                                                BnMyService::onTransact(GET_VALUE)
                                                                  CHECK_INTERFACE("demo.IMyService")
                                                                  getValue() -> return 42
                                                                  reply->writeInt32(42)
                                                                BC_REPLY --> Binder 驱动
  BR_REPLY <------------------------------------------ Binder 驱动 <-----|
  reply.readInt32() -> 42
```

**Java Demo getValue() 路径：**

```text
Client 进程                               Binder 驱动              Server 进程
Stub.Proxy.getValue()
  _data.writeInterfaceToken(DESCRIPTOR)
  mRemote.transact(TRANSACTION_getValue)
    |
  BinderProxy.transactNative()
    | JNI
  BpBinder::transact()
    |
  IPCThreadState::transact()
    | writeTransactionData(BC_TRANSACTION)
  ioctl ──────────────────────────────> Binder 驱动 --> BR_TRANSACTION
                                                                Stub.onTransact(TRANSACTION_getValue)
                                                                  data.enforceInterface(DESCRIPTOR)
                                                                  this.getValue() -> return 42
                                                                  reply.writeInt(42)
                                                                BC_REPLY --> Binder 驱动
  BR_REPLY <------------------------------------------ Binder 驱动 <-----|
  JNI 返回
  _reply.readInt() -> 42
```

**对比结论：底层 IPC 路径完全一致**，区别只在语言层面的封装：
- Native：手动编写 Bp/Bn，直接调用 C++ API
- Java：AIDL 自动生成 Bp/Bn，通过 JNI 调用底层 C++ API

## 编译与运行

### 编译

```bash
# 在 AOSP 源码树根目录
make BinderServerApp BinderClientApp
```

### 安装

```bash
# 方式 1：adb install（推荐，AOSP 模拟器上可用）
adb install out/target/product/generic_x86_64/system/app/BinderServerApp/BinderServerApp.apk
adb install out/target/product/generic_x86_64/system/app/BinderClientApp/BinderClientApp.apk

# 方式 2：推送到系统分区（install 不生效时使用）
adb remount
adb push out/target/product/generic_x86_64/system/app/BinderServerApp/BinderServerApp.apk /system/app/BinderServerApp/
adb push out/target/product/generic_x86_64/system/app/BinderClientApp/BinderClientApp.apk /system/app/BinderClientApp/
adb reboot
```

> [!NOTE]
> BinderServerApp 使用平台签名（`certificate: "platform"`）+ `sharedUserId="android.uid.system"`，以 system UID 运行。在 AOSP 模拟器上 `adb install` 即可生效。如果是第三方 ROM 或签名不一致的设备，需要推送到 `/system/app/` 并重启。

### 运行

1. 先打开 BinderServer（启动 Activity 触发 `ServiceManager.addService()`）
2. 再打开 BinderClient（`ServiceManager.getService()` 获取服务并调用）

### 查看日志

```bash
adb logcat | grep -iE "BinderServer|BinderClient"
```

预期输出：

```text
BinderServer: BinderServer: ServiceManager.addService("demo.service") done
BinderClient: getValue() = 42
BinderServer: Server: getValue() -> 42
BinderClient: setValue(100)
BinderServer: Server: setValue(100)
BinderClient: getValue() = 100
BinderServer: Server: getValue() -> 100
```

## 注意事项

### 1. `ServiceManager` 是 @hide API

`android.os.ServiceManager` 不在公开 SDK 中，普通 Android 应用无法直接调用。本项目使用 `platform_apis: true` 在 AOSP 源码树中编译，因此可以访问。如果用 Android Studio + Gradle 开发，需要通过反射调用。

### 2. addService 需要 system UID

ServiceManager 会拒绝普通 app UID 的 `addService` 请求，抛出异常：

```text
java.lang.SecurityException: App UIDs cannot add services.
```

这不是 SELinux 限制（`setenforce 0` 也无法绕过），而是 ServiceManager 进程自身的权限检查。只有 system UID 的进程才能注册服务。

本 Demo 的解决方案：

1. **AndroidManifest.xml** 添加 `android:sharedUserId="android.uid.system"` — 让 APK 以 system UID 运行
2. **Android.bp** 添加 `certificate: "platform"` — 用平台签名编译 APK

```xml
<!-- BinderServerApp/AndroidManifest.xml -->
<manifest ...
    android:sharedUserId="android.uid.system">
```

```bp
// Android.bp
android_app {
    name: "BinderServerApp",
    certificate: "platform",  // 平台签名
    ...
}
```

> [!NOTE]
> 客户端不需要特殊权限，`ServiceManager.getService()` 对所有进程开放。

### 3. SELinux 权限

即使以 system UID 运行，SELinux 策略仍可能阻止 app 域的 `addService` 操作。如果遇到 SELinux 拒绝：

```bash
# 临时关闭 SELinux（仅限调试）
adb shell setenforce 0
```

### 3. 服务名冲突

本 Demo 使用 `"demo.service"` 作为服务名。如果之前运行过其他 Demo（如 Native Demo 的 `"matrix.service"`），不会冲突。但如果重复注册同名服务会覆盖。

### 4. AIDL 生成的代码

AIDL 编译器在编译时自动将 `.aidl` 转为 `.java`（打包在 `aidl0.srcjar` 中），不会生成单独的 `.java` 文件到源码目录。本项目的 `aidl_generated/` 目录是手动解压出来的，仅供阅读参考，不参与编译。

### 5. 进程生命周期

服务注册在 ServiceManager 中，只要服务端进程存活，服务就一直可用。服务端进程被杀死后，ServiceManager 会自动清除该服务的注册信息。这和 Native Demo 的行为一致。

## 核心差异总结

| | Native Demo | Java Demo |
|---|---|---|
| 接口定义 | 手动写 `.h` 文件 | 写 `.aidl` 文件，编译器自动生成 |
| Bp（客户端代理） | 手动写 `BpMyService` | AIDL 自动生成 `Stub.Proxy` |
| Bn（服务端 Stub） | 手动写 `BnMyService` | AIDL 自动生成 `Stub` |
| 服务注册 | `defaultServiceManager()->addService()` | `ServiceManager.addService()` |
| 获取服务 | `getService()` / `waitForService()` | `ServiceManager.getService()` |
| 接口转换 | `interface_cast<IMyService>(binder)` | `IMyService.Stub.asInterface(binder)` |
| 跨进程通信 | `BpBinder` -> `ioctl` | `BinderProxy` -> JNI -> `BpBinder` -> `ioctl` |
| 底层机制 | Binder 驱动 (`/dev/binder`) | 相同 |
