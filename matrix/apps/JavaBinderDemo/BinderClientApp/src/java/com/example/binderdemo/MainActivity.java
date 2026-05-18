package com.example.binderdemo;

import android.app.Activity;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String TAG = "BinderClient";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    

        IBinder binder = ServiceManager.getService("java.demo.service");
        if (binder == null) {
            Log.e(TAG, "getService failed: service not found");
            return;
        }

        IMyService service = IMyService.Stub.asInterface(binder);
        Log.i(TAG, "getService() ok, asInterface() ok");

        try {
            int value = service.getValue();
            Log.i(TAG, "getValue:" + value);

            service.setValue(100);
            Log.i(TAG, "setValue: 100");

            value = service.getValue();
            Log.i(TAG, "getValue: " + value);

        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException", e);
        }
    }
}
