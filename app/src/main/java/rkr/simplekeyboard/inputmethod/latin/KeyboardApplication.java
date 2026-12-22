package rkr.simplekeyboard.inputmethod.latin;

import android.app.Application;

public final class KeyboardApplication extends Application {
    @Override
    public void onCreate() {
        CrashLogger.install(this);
        super.onCreate();
    }
}
