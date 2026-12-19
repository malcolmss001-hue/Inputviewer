package com.example.joystickviewer

import android.os.Process as AndroidProcess
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Runs with shell (adb) privilege, granted via Shizuku — no root needed.
 * Shizuku starts this in its own process (not the app's) and the app binds
 * to it with Shizuku.bindUserService(). Everything in this class only ever
 * reads input events; it never writes/injects anything.
 */
class UserService : IUserService.Stub() {

    @Volatile private var running = false
    private var captureThread: Thread? = null
    private var geteventProcess: java.lang.Process? = null

    // Required by Shizuku's contract: it calls this (via a reserved
    // transaction code) when the service should exit.
    override fun destroy() {
        stopCapture()
        AndroidProcess.killProcess(AndroidProcess.myPid())
    }

    override fun startCapture(listener: ITouchListener) {
        if (running) return
        running = true
        captureThread = Thread {
            try {
                runCapture(listener)
            } catch (t: Throwable) {
                try {
                    listener.onError("Capture crashed: ${t.message}")
                } catch (_: Exception) {}
            } finally {
                running = false
            }
        }
        captureThread?.isDaemon = true
        captureThread?.start()
    }

    override fun stopCapture() {
        running = false
        geteventProcess?.destroy()
        geteventProcess = null
        captureThread?.interrupt()
        captureThread = null
    }

    private fun runCapture(listener: ITouchListener) {
        val device = detectTouchDevice()
        if (device == null) {
            listener.onError(
                "Couldn't find a touchscreen input device via 'getevent -lp'. " +
                "Your kernel's event naming may differ — check Logcat for the raw listing."
            )
            return
        }
        listener.onDeviceInfo(device.path, device.maxX, device.maxY)

        val proc = ProcessBuilder("sh", "-c", "getevent -l ${device.path}")
            .redirectErrorStream(true)
            .start()
        geteventProcess = proc

        var curX = -1
        var curY = -1
        var down = false

        BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
            while (running) {
                val line = reader.readLine() ?: break
                // Typical `getevent -l` line formats:
                // /dev/input/event4: EV_ABS       ABS_MT_POSITION_X    000001a2
                // /dev/input/event4: EV_ABS       ABS_MT_POSITION_Y    000002b3
                // /dev/input/event4: EV_KEY       BTN_TOUCH            DOWN
                // /dev/input/event4: EV_KEY       BTN_TOUCH            UP
                // /dev/input/event4: EV_SYN       SYN_REPORT           00000000
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 3) continue
                val code = parts[parts.size - 2]
                val valueStr = parts[parts.size - 1]

                when (code) {
                    "ABS_MT_POSITION_X", "ABS_X" -> {
                        curX = hexOrNull(valueStr) ?: curX
                    }
                    "ABS_MT_POSITION_Y", "ABS_Y" -> {
                        curY = hexOrNull(valueStr) ?: curY
                    }
                    "BTN_TOUCH" -> {
                        down = valueStr.equals("DOWN", ignoreCase = true)
                        if (curX >= 0 && curY >= 0) {
                            try { listener.onTouch(curX, curY, down) } catch (_: Exception) {}
                        }
                    }
                    "SYN_REPORT" -> {
                        if (curX >= 0 && curY >= 0) {
                            try { listener.onTouch(curX, curY, down) } catch (_: Exception) {}
                        }
                    }
                }
            }
        }
    }

    private fun hexOrNull(s: String): Int? =
        try { Integer.parseInt(s, 16) } catch (_: Exception) { null }

    private data class DeviceInfo(val path: String, val maxX: Int, val maxY: Int)

    /**
     * Runs `getevent -lp` (list devices + their supported event codes/ranges)
     * and picks the first device that exposes ABS_MT_POSITION_X/Y — i.e. a
     * multitouch touchscreen. Falls back to ABS_X/ABS_Y for older panels.
     */
    private fun detectTouchDevice(): DeviceInfo? {
        val proc = ProcessBuilder("sh", "-c", "getevent -lp").redirectErrorStream(true).start()
        val output = proc.inputStream.bufferedReader().readText()
        proc.waitFor()

        // -lp output is grouped into blocks starting with "add device N: /dev/input/eventN"
        val blocks = output.split(Regex("(?=add device)"))
        for (block in blocks) {
            if (!block.contains("ABS_MT_POSITION_X") && !block.contains("ABS_X")) continue
            val pathMatch = Regex("(/dev/input/event\\d+)").find(block) ?: continue
            val path = pathMatch.groupValues[1]

            val xAxis = Regex("ABS_MT_POSITION_X[\\s\\S]*?max\\s+([0-9a-fA-Fx]+)").find(block)
                ?: Regex("ABS_X[\\s\\S]*?max\\s+([0-9a-fA-Fx]+)").find(block)
            val yAxis = Regex("ABS_MT_POSITION_Y[\\s\\S]*?max\\s+([0-9a-fA-Fx]+)").find(block)
                ?: Regex("ABS_Y[\\s\\S]*?max\\s+([0-9a-fA-Fx]+)").find(block)

            val maxX = xAxis?.groupValues?.get(1)?.let { parseMaybeHex(it) } ?: continue
            val maxY = yAxis?.groupValues?.get(1)?.let { parseMaybeHex(it) } ?: continue

            return DeviceInfo(path, maxX, maxY)
        }
        return null
    }

    private fun parseMaybeHex(s: String): Int? = try {
        if (s.startsWith("0x")) Integer.parseInt(s.substring(2), 16) else s.toInt()
    } catch (_: Exception) { null }
}
