package com.example.binderdemo;

import android.app.Application;
import android.os.ServiceManager;
import android.util.Log;

public class ServerApplication extends Application {
    private static final String TAG = "BinderServer";

    @Override
    public void onCreate() {
        super.onCreate();
        BinderServerService service = new BinderServerService();
        ServiceManager.addService("java.demo.service", service);
        Log.i(TAG, "BinderServer: ServiceManager.addService(\"java.demo.service\") done");
    }
}
