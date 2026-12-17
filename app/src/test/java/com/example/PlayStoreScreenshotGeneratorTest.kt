package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.RollServerConfig
import com.example.ui.screens.OwnerMainScreen
import com.example.ui.theme.KasirKuTheme
import com.example.ui.viewmodel.KasirViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayStoreScreenshotGeneratorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun generateAllPlayStoreScreenshots() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = KasirViewModel(app)
        runBlocking {
            vm.authViewModel.login(RollServerConfig.DEMO_EMAIL, RollServerConfig.DEMO_PASSWORD) {}
        }

        val cwd = File(".").canonicalFile
        val rootDir = if (cwd.name == "app") cwd.parentFile else cwd
        val outDir = File(rootDir, "playstore_assets").apply { mkdirs() }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            KasirKuTheme(darkTheme = false) {
                OwnerMainScreen(viewModel = vm, onLogout = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(800L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        composeRule.runOnUiThread {
            val view = composeRule.activity.window.decorView
            val w = if (view.width > 0) view.width else 1080
            val h = if (view.height > 0) view.height else 2220
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            view.draw(canvas)
            FileOutputStream(File(outDir, "test_probe.png")).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            println("Saved probe: ${bmp.width}x${bmp.height} to ${outDir.absolutePath}")
        }
    }
}
