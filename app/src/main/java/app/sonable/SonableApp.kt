package app.sonable

import android.app.Application
import app.sonable.player.ReaderController

class SonableApp : Application() {
    val controller: ReaderController by lazy { ReaderController(this) }

    override fun onCreate() {
        super.onCreate()
        // PDF library reads its font data from the APK's assets.
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
    }
}
