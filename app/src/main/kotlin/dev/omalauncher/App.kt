package dev.omalauncher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.content.res.Configuration
import android.content.res.Resources
import dev.omalauncher.system.AppLanguage
import dev.omalauncher.widgets.lang.MeshKernels
import dev.omalauncher.widgets.render.NativeMeshKernel

class App : Application() {
    val runtime by lazy { Runtime(this) }

    override fun onCreate() {
        super.onCreate()
        // Widgets' meshes are built in C; its library loads when the first one is.
        MeshKernels.kernel = NativeMeshKernel
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        AppLanguage.load(this, base)
    }

    /** In the language picked in settings, if one is: what the app's context reads its text from. */
    override fun getResources(): Resources = AppLanguage.resources(baseContext, super.getResources())

    override fun startActivity(intent: Intent) = startActivity(intent, null)

    /** A live widget in another launcher opening something: through that launcher, see OutsideWidgets.launchFromLauncher. */
    override fun startActivity(
        intent: Intent,
        options: Bundle?,
    ) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
            dev.omalauncher.widgets.outside.OutsideWidgets.launchFromLauncher(this, intent, options)
        ) {
            return
        }
        super.startActivity(intent, options)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // Android has set the default Locale back to the phone's; the widgets' callbacks below read it.
        AppLanguage.applyDefault()
        super.onConfigurationChanged(newConfig)
    }
}
