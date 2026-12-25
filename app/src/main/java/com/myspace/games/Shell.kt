package com.myspace.games

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import kotlin.system.exitProcess

/** يشتغل داخل عملية Shizuku بصلاحية shell. */
class ShellService : IShell.Stub() {
    override fun run(command: String): String = try {
        val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        "${process.waitFor()}\n$output"
    } catch (e: Exception) {
        "1\n${e.message}"
    }

    override fun destroy() {
        exitProcess(0)
    }
}

object Shell {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var service: IShell? = null
    private var binding = false
    private val waiting = mutableListOf<(IShell?) -> Unit>()

    private val args = Shizuku.UserServiceArgs(
        ComponentName("com.myspace.games", ShellService::class.java.name)
    ).daemon(false).processNameSuffix("shell").version(2)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) IShell.Stub.asInterface(binder) else null
            flush()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    fun running(): Boolean = try {
        Shizuku.pingBinder()
    } catch (e: Exception) {
        false
    }

    fun ready(): Boolean = try {
        running() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Exception) {
        false
    }

    fun requestPermission() {
        if (running() && !ready()) Shizuku.requestPermission(1)
    }

    /** ينفذ الأمر بالخلفية ويرجع النتيجة على الواجهة. يستدعى من الخيط الرئيسي. */
    fun run(command: String, done: (ok: Boolean, out: String) -> Unit = { _, _ -> }) {
        withService { shell ->
            if (shell == null) {
                done(false, "Shizuku غير جاهز")
            } else {
                worker.execute {
                    val result = try {
                        shell.run(command)
                    } catch (e: Exception) {
                        "1\n${e.message}"
                    }
                    main.post {
                        done(result.substringBefore('\n') == "0", result.substringAfter('\n').trim())
                    }
                }
            }
        }
    }

    private fun withService(block: (IShell?) -> Unit) {
        val current = service
        if (current != null && current.asBinder().pingBinder()) return block(current)
        if (!ready()) return block(null)
        waiting.add(block)
        if (binding) return
        binding = true
        try {
            Shizuku.bindUserService(args, connection)
            main.postDelayed({ if (binding) flush() }, 6000)
        } catch (e: Exception) {
            flush()
        }
    }

    private fun flush() {
        binding = false
        val list = waiting.toList()
        waiting.clear()
        list.forEach { it(service) }
    }
}
