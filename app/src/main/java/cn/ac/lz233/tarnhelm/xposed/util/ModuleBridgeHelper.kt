package cn.ac.lz233.tarnhelm.xposed.util

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import cn.ac.lz233.tarnhelm.util.LogUtil
import cn.ac.lz233.tarnhelm.xposed.Config
import cn.ac.lz233.tarnhelm.xposed.ModuleDataBridge
import cn.ac.lz233.tarnhelm.xposed.module.Android

@SuppressLint("StaticFieldLeak")
object ModuleBridgeHelper {

    @Volatile private var bridge: ModuleDataBridge? = null
    val isBridgeAvailable get() = bridge != null
    private var boundContext: Context? = null
    var mContext: Context? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            bridge = ModuleDataBridge.Stub.asInterface(binder)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            bridge = null
        }

        override fun onBindingDied(name: ComponentName) {
            unbindBridgeService()
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.BAKLAVA) Android.startModuleAppProcess()
            bindBridgeService()
        }

        override fun onNullBinding(name: ComponentName) {
            LogUtil.xpe("bridge service returned a null binder")
            unbindBridgeService()
        }
    }

    fun isBridgeActive(): Boolean = runCatching {
        bridge?.ping() != null
    }.getOrDefault(false)

    private fun bridgeIntent() = Intent().apply {
        component = ComponentName(Config.packageName, Config.bridgeServiceName)
        action = Config.bridgeAction
    }

    @Synchronized
    @SuppressLint("MissingPermission")
    fun bindBridgeService(context: Context? = mContext) {
        if (boundContext != null || context == null) return
        LogUtil.xp("bind bridge service")
        runCatching {
            boundContext = context
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.bindServiceAsUser(
                    bridgeIntent(),
                    serviceConnection,
                    Context.BIND_AUTO_CREATE,
                    android.os.Process.myUserHandle()
                )
            } else {
                context.bindService(bridgeIntent(), serviceConnection, Context.BIND_AUTO_CREATE)
            }
            if (!result) unbindBridgeService()
        }.onFailure {
            LogUtil.xpe(it)
            unbindBridgeService()
        }
    }

    @Synchronized
    fun unbindBridgeService(context: Context? = mContext) {
        bridge = null
        val bound = boundContext ?: return
        boundContext = null
        LogUtil.xp("unbind bridge service")
        runCatching { bound.unbindService(serviceConnection) }.onFailure { LogUtil.xpe(it) }
    }

    fun doTarnhelms(string: String): String {
        if (!isBridgeActive()) {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.BAKLAVA) Android.startModuleAppProcess()
            bindBridgeService()
        }
        try {
            bridge?.let { return it.doTarnhelms(string) }
        } catch (e: RemoteException) {
            LogUtil.xpe(e)
        }
        LogUtil.xpe("Bridge is not available")
        return string
    }
}
