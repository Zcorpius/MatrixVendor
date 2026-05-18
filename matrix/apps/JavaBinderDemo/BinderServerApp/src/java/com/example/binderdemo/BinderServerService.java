package com.example.binderdemo;

import android.os.RemoteException;
import android.util.Log;

public class BinderServerService extends IMyService.Stub {
    private static final String TAG = "BinderServer";
    private int mValue = 42;

    @Override
    public int getValue() throws RemoteException {
        Log.i(TAG, "Server: getValue() -> " + mValue);
        return mValue;
    }

    @Override
    public void setValue(int value) throws RemoteException {
        Log.i(TAG, "Server: setValue(" + value + ")");
        mValue = value;
    }
}
