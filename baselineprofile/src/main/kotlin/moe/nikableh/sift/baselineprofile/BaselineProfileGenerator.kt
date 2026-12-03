package moe.nikableh.sift.baselineprofile

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.MediaStore
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the app's Baseline Profile:
 * `./gradlew :app:generateBaselineProfile` with one emulator or phone on API 33+ attached, or
 * `ANDROID_SERIAL` set to pick one. It writes app/src/main/generated/baselineProfiles.
 *
 * The tests can pass with nothing written there: on Windows the plugin's adb pull failed once on a
 * path over 260 characters and once with no error. Then install both nonMinifiedRelease APKs, run
 * the class with `am instrument -e targetAppId moe.nikableh.sift` and pull the two files from
 * /sdcard/Android/media/moe.nikableh.sift.baselineprofile. The startup one is startup-prof.txt, and
 * baseline-prof.txt is both sorted and deduplicated.
 *
 * It seeds its own photos under Pictures/SiftProfile and sets Sift up through the first-run screens,
 * so it needs no prepared device. Selectors cover both the tiles Home and the older Details Home.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val app = InstrumentationRegistry.getArguments().getString("targetAppId")
        ?: error("targetAppId instrumentation argument is missing")
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun prepare() {
        seedPhotos()
        device.executeShellCommand("pm grant $app android.permission.READ_MEDIA_IMAGES")
        device.executeShellCommand("pm grant $app android.permission.READ_MEDIA_VIDEO")
        // Without it Home asks for Media management before anything else
        device.executeShellCommand("appops set $app MANAGE_MEDIA allow")
        device.executeShellCommand("am start -W -n $app/.MainActivity")
        firstRun()
        device.executeShellCommand("am force-stop $app")
    }

    @Test
    fun startup() = rule.collect(app, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        waitForHome()
    }

    @Test
    fun journeys() = rule.collect(app) {
        pressHome()
        startActivityAndWait()
        waitForHome()
        albums()
        order()
        destinations()
        sort()
    }

    private fun MacrobenchmarkScope.albums() {
        // On the tiles Home the albums tile opens the picker and the hero opens the albums sheet. The older Home
        // expands Details in place
        if (click(By.text(Pattern.compile("Add or remove|\\d+ sorted")))) {
            back()
            if (click(By.text(Pattern.compile("items? to sort|Nothing left to sort|Nothing to sort here")))) back()
        } else if (click(By.text("Details"))) {
            device.waitForIdle()
            click(By.text("Details"))
        }
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.order() {
        if (click(By.text(Pattern.compile("Newest first|Oldest first|By name")))) back()
    }

    private fun MacrobenchmarkScope.destinations() {
        if (!click(By.text(Pattern.compile("Add, arrange, rename|Sorting into .*")))) return
        device.wait(Until.hasObject(By.text("Destinations")), WAIT)
        back()
    }

    private fun MacrobenchmarkScope.sort() {
        check(click(By.text(Pattern.compile("Start sorting|Continue sorting")))) { "No sort button on Home" }
        check(device.wait(Until.hasObject(PHOTO), WAIT)) { "The sort screen showed no photo" }
        // Forth and back, so the position stays the same from one run to the next
        repeat(3) { swipe(left = true) }
        repeat(3) { swipe(left = false) }
        back()
    }

    private fun MacrobenchmarkScope.swipe(left: Boolean) {
        val w = device.displayWidth
        val y = device.displayHeight / 2
        val (from, to) = if (left) w * 85 / 100 to w * 15 / 100 else w * 15 / 100 to w * 85 / 100
        device.swipe(from, y, to, y, 12)
        device.waitForIdle()
        Thread.sleep(400)
    }

    private fun MacrobenchmarkScope.back() {
        device.pressBack()
        device.waitForIdle()
        waitForHome()
    }

    private fun waitForHome() {
        check(device.wait(Until.hasObject(By.text(Pattern.compile("Start sorting|Continue sorting"))), WAIT)) {
            "Home did not show a sort button"
        }
    }

    private fun click(selector: BySelector): Boolean {
        val target = device.wait(Until.findObject(selector), SHORT_WAIT) ?: return false
        target.click()
        device.waitForIdle()
        Thread.sleep(600)
        return true
    }

    /** Walks the album picker and Destinations once, on a fresh install. */
    private fun firstRun() {
        device.wait(Until.hasObject(By.pkg(app).depth(0)), WAIT)
        if (device.wait(Until.hasObject(By.text("Pick your albums")), SHORT_WAIT)) {
            click(By.text("Add albums"))
            pick(SOURCE)
            add()
        }
        if (device.wait(Until.hasObject(By.text("Set up destinations")), SHORT_WAIT)) {
            click(By.text("Set up destinations"))
            addDestination()
            DESTINATIONS.forEach(::pick)
            add()
            device.pressBack()
        }
        waitForHome()
    }

    /** Scrolls the album picker to [album] and selects it. */
    private fun pick(album: String) {
        val list = device.wait(Until.findObject(By.scrollable(true)), WAIT) ?: error("No album list")
        var row = device.findObject(By.text(album))
        for (direction in listOf(Direction.DOWN, Direction.UP)) {
            if (row != null) break
            row = list.scrollUntil(direction, Until.findObject(By.text(album)))
        }
        checkNotNull(row) { "Album $album is not in the picker" }.click()
        device.waitForIdle()
        Thread.sleep(400)
    }

    /** The Add destination button exposes no text to accessibility, so it is found by place. */
    private fun addDestination() {
        check(device.wait(Until.hasObject(By.text("Destinations")), WAIT))
        device.waitForIdle()
        val fab = device.findObjects(By.clickable(true)).firstOrNull {
            val bounds = it.visibleBounds
            bounds.top > device.displayHeight * 3 / 4 && bounds.centerX() > device.displayWidth / 2
        }
        checkNotNull(fab) { "No Add destination button" }.click()
        check(device.wait(Until.hasObject(By.text("Add destinations")), WAIT)) { "The destination picker did not open" }
    }

    /** Reads "Add 1 album" in the album picker and "Add 2" in the destination one. */
    private fun add() {
        check(click(By.text(Pattern.compile("Add \\d+.*")))) { "No Add button in the picker" }
    }

    /** Puts a few photos in Pictures/SiftProfile, one album to sort and two to sort into. */
    private fun seedPhotos() {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val counts = mapOf(SOURCE to 10) + DESTINATIONS.associateWith { 1 }
        counts.forEach { (album, count) ->
            val path = "${android.os.Environment.DIRECTORY_PICTURES}/SiftProfile/$album/"
            val have = resolver.query(
                images, arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.RELATIVE_PATH} = ?", arrayOf(path), null,
            )?.use { it.count } ?: 0
            for (i in have until count) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "photo_$i.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, path)
                }
                val uri = resolver.insert(images, values) ?: error("Could not add a photo to $path")
                resolver.openOutputStream(uri)!!.use { photo(i).compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
        }
    }

    private fun photo(i: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.HSVToColor(floatArrayOf(i * 36f, 0.45f, 0.85f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(600f, 800f, 200f + i * 20f, paint)
        return bitmap
    }

    private companion object {
        // Names no other album on a test device is likely to have
        const val SOURCE = "Profile inbox"
        val DESTINATIONS = listOf("Profile keep", "Profile later")
        val PHOTO: BySelector = By.desc(Pattern.compile("Photo \\d+ of \\d+.*"))
        const val WAIT = 10_000L
        const val SHORT_WAIT = 2_500L
    }
}
