package com.example.joystickviewer;

// Callback the UserService (running via Shizuku, shell privilege) uses to push
// live touch samples back to the app process.
interface ITouchListener {
    // x, y are raw device coordinates (not yet scaled to screen pixels).
    // down: true on finger-down, false on finger-up. On move, down stays true.
    void onTouch(int x, int y, boolean down);

    // Reports the detected touchscreen device's raw coordinate ranges so the
    // app can scale raw x/y into screen pixels.
    void onDeviceInfo(String devicePath, int maxX, int maxY);

    // Reports a problem (device not found, getevent failed, etc.) as plain text.
    void onError(String message);
}
