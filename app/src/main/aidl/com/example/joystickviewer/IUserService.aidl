package com.example.joystickviewer;

import com.example.joystickviewer.ITouchListener;

// Runs inside the Shizuku shell-privileged process. The app binds to this
// via Shizuku.bindUserService() and never needs root.
interface IUserService {
    // Required by Shizuku's UserService contract so it can tear itself down.
    void destroy() = 16777114;

    // Starts a background thread that runs `getevent -l` against the
    // auto-detected touchscreen device and streams parsed samples to listener.
    // Safe to call once per connection; calling again while already running
    // is a no-op.
    void startCapture(ITouchListener listener) = 1;

    // Stops the getevent process and background thread, if running.
    void stopCapture() = 2;
}
