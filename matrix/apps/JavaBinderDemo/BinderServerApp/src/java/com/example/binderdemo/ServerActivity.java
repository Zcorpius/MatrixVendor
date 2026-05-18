package com.example.binderdemo;

import android.app.Activity;
import android.os.Bundle;
import android.os.ServiceManager;
import android.util.Log;

public class ServerActivity extends Activity {
    private static final String TAG = "BinderServer";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BinderServerService service = new BinderServerService();
        ServiceManager.addService("java.demo.service", service);
        Log.i(TAG, "BinderServer: ServiceManager.addService(\"demo.service\") done");
    }
}
