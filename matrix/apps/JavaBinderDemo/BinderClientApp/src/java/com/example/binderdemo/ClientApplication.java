package com.example.binderdemo;

import android.app.Application;
import android.content.Intent;
import android.util.Log;

public class ClientApplication extends Application {
    private static final String TAG = "BinderClient";

    @Override
    public void onCreate() {
        super.onCreate();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            Log.e(TAG, "Uncaught exception, restarting app", throwable);
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            System.exit(1);
        });
    }
}
