package dev.rustbrowser.e2e

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.regex.Pattern

/**
 * Takes the pictures of the README, with real sites. Not part of the release tests: start the
 * workflow "Android" with `tests` = Showcase and `print_screenshots`.
 */
@RunWith(AndroidJUnit4::class)
class Showcase : FeatureTest() {
    private fun visit(address: String, words: String) {
        app.type(address)
        app.waitUntil("$address shows \"$words\"", 90_000) { words in app.pageTexts() }
        runCatching { app.loaded(45_000) }
        SystemClock.sleep(6_000)
    }

    private fun take(name: String) {
        SystemClock.sleep(2_000)
        app.screenshot("showcase-$name")
    }

    private fun addShortcut(name: String, address: String) {
        app.tap(By.res("add-shortcut"))
        app.fill(name)
        app.fill(address, 1)
        app.tap("Save")
        app.see(name)
    }

    @Test
    fun pictures() {
        visit("https://en.wikipedia.org/wiki/Lighthouse", "lighthouse")
        take("page")
        app.tap(By.desc("Menu"))
        app.see("New private tab")
        take("menu")
        app.back()
        app.menu("Reader mode")
        SystemClock.sleep(6_000)
        take("reader")

        app.menu("New tab")
        app.see(By.res("start-page"))
        visit("https://www.rust-lang.org/", "Rust")
        app.menu("New tab")
        app.see(By.res("start-page"))
        visit("https://developer.mozilla.org/en-US/docs/Web/HTML", "HTML")
        app.menu("New tab")
        app.see(By.res("start-page"))
        visit("https://www.w3schools.com/html/", "HTML")
        app.openShields()
        app.find(By.text("Blocked items"), 5_000)?.click()
        take("shields")
        app.back()

        app.tap(By.res("tabs-button"))
        app.see(By.text(Pattern.compile("Normal \\(\\d\\)")))
        // The two about HTML belong together.
        app.see(By.res("tab-2")).hold()
        app.tap("Add to group")
        app.see("New group")
        app.fill("Learn HTML")
        app.tap(By.desc("Violet"))
        app.tap("Create group")
        app.see("Learn HTML")
        repeat(3) {
            val tab = app.find(By.res("tab-3"), 2_000)?.visibleBounds ?: return@repeat
            val group = app.see("Learn HTML").parent?.visibleBounds ?: return@repeat
            app.device.drag(tab.centerX(), tab.centerY(), group.centerX(), group.centerY(), 40)
        }
        take("tabs")
        app.back()

        app.openSettings()
        take("settings")
        app.leaveSettings()
        app.goHome()
        app.see(By.res("start-page"))
        addShortcut("Wikipedia", "https://en.wikipedia.org/")
        addShortcut("Rust", "https://www.rust-lang.org/")
        addShortcut("MDN", "https://developer.mozilla.org/")
        take("start")
    }

    /** One file of every kind, from the website on the device. */
    @Test
    fun downloads() {
        val files = listOf(
            "Harbor at dawn.png" to "image/png", "Lighthouse film.webm" to "video/webm", "Tide table 2027.xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "Foghorn.mp3" to "audio/mpeg", "Sea charts.zip" to "application/zip",
        )
        files.forEachIndexed { index, (name, type) ->
            val content = when (type) {
                "image/png" -> harbor()
                "video/webm" -> asset("film.webm")
                else -> ByteArray(400_000 * (index + 1)) { (it % 251).toByte() }
            }
            site.on("/file$index") { Answer(content, type, headers = listOf("Content-Disposition: attachment; filename=\"$name\"")) }
        }
        site.page("/files", "Files", "#fff", "<h1>Files</h1>" + files.indices.joinToString("") { "<a class=big href='/file$it'>Get $it</a>" })
        open("/files", "Files")
        for (index in files.indices) {
            app.tapInPage("Get $index")
            if (index == 0) app.allowInAndroid()
            SystemClock.sleep(3_000)
            // A touch can be lost on a busy emulator.
            if (site.hits("/file$index") == 0) app.tapInPage("Get $index")
        }
        app.menu("Downloads")
        app.see("Today")
        take("downloads")
    }

    /** Big Buck Bunny, by the Blender Foundation, under CC BY 3.0. */
    @Test
    fun smallWindow() {
        app.type("https://upload.wikimedia.org/wikipedia/commons/transcoded/c/c0/Big_Buck_Bunny_4K.webm/Big_Buck_Bunny_4K.webm.480p.vp9.webm#t=62")
        SystemClock.sleep(10_000)
        // The engine waits for a touch before anything makes a sound, and the emulator can lose one.
        for (attempt in 1..5) {
            if (app.isPlayingSound()) break
            app.device.click(app.device.displayWidth / 2, app.device.displayHeight * 42 / 100)
            app.allowControls()
            SystemClock.sleep(5_000)
        }
        app.waitUntil("it plays") { app.isPlayingSound() }
        app.see(By.desc("Play in a small window"))
        SystemClock.sleep(4_000)
        take("video")
        app.tap(By.desc("Play in a small window"))
        SystemClock.sleep(4_000)
        take("small-window")
    }

    /** A picture to download, so that the list has one to show. */
    private fun harbor(): ByteArray {
        val picture = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val sky = LinearGradient(0f, 0f, 0f, 420f, Color.rgb(38, 44, 92), Color.rgb(255, 150, 90), Shader.TileMode.CLAMP)
        Canvas(picture).apply {
            drawPaint(Paint().apply { shader = sky })
            drawCircle(430f, 400f, 70f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 224, 160) })
            drawRect(0f, 420f, 640f, 640f, Paint().apply { color = Color.rgb(24, 40, 74) })
        }
        return ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
