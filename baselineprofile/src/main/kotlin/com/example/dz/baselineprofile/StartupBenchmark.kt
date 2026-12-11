package com.example.dz.baselineprofile

import android.os.SystemClock
import android.util.Log
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold start, as a returning reader sees it: from tapping the icon to Home with its books on it.
 *
 * Needs an account already signed in on the device; the benchmark never signs in itself. Run it
 * against the `benchmarkRelease` build, which is the release build signed with the debug key:
 *
 * ```
 * ./gradlew :androidApp:installBenchmarkRelease :baselineprofile:assembleBenchmarkRelease
 * adb install -r baselineprofile/build/outputs/apk/benchmarkRelease/baselineprofile-benchmarkRelease.apk
 * adb shell am instrument -w -r -e class com.example.dz.baselineprofile.StartupBenchmark \
 *     -e androidx.benchmark.suppressErrors EMULATOR \
 *     com.example.dz.baselineprofile/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * Installing by hand rather than through `connectedBenchmarkReleaseAndroidTest` keeps the app
 * installed afterwards, and with it the signed-in account; Gradle uninstalls the app after a run.
 *
 * Three numbers per run: `timeToInitialDisplayMs` (the first frame, which is the splash) from
 * [StartupTimingMetric]; then, logged under [TAG], the time until Home's tab bar is up (the splash
 * has gone) and the time until Home shows its first shelf (the catalogue has loaded).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** As after a sideload or a fresh Play install before the runtime has compiled anything. */
    @Test
    fun coldStartNotCompiled() = coldStart(CompilationMode.None(), "not compiled")

    /** As after a Play install, which applies the shipped baseline profile straight away. */
    @Test
    fun coldStartBaselineProfile() =
        coldStart(CompilationMode.Partial(BaselineProfileMode.Require), "baseline profile")

    private fun coldStart(mode: CompilationMode, label: String) {
        val toHome = mutableListOf<Long>()
        val toShelf = mutableListOf<Long>()
        rule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = mode,
            startupMode = StartupMode.COLD,
            iterations = ITERATIONS,
            setupBlock = { pressHome() },
        ) {
            val start = SystemClock.uptimeMillis()
            startActivityAndWait()
            check(device.wait(Until.hasObject(By.desc(HOME_TAB_DESC)), HOME_TIMEOUT_MILLIS)) {
                "Home never opened: is an account signed in?"
            }
            toHome += SystemClock.uptimeMillis() - start
            check(device.wait(Until.hasObject(By.text(HOME_READY_TEXT)), HOME_TIMEOUT_MILLIS)) {
                "Home never showed \"$HOME_READY_TEXT\""
            }
            toShelf += SystemClock.uptimeMillis() - start
        }
        logSummary("time to Home ($label)", toHome)
        logSummary("time to first shelf ($label)", toShelf)
    }
}

internal const val PACKAGE = "com.example.dz"
internal const val TAG = "DzBenchmark"
internal const val ITERATIONS = 10

/** The tab bar's Library tab, which only Home and the other tabs show: the splash has gone. */
internal const val HOME_TAB_DESC = "Library"

/** The first shelf on Home; it is there only once the catalogue has loaded. */
internal const val HOME_READY_TEXT = "Picked for you"

/** Long, because the catalogue behind Home's shelves can take tens of seconds to answer. */
internal const val HOME_TIMEOUT_MILLIS = 90_000L

internal fun logSummary(name: String, millis: List<Long>) {
    val sorted = millis.sorted()
    Log.i(
        TAG,
        "$name: runs=${sorted.size} min=${sorted.first()} median=${sorted[sorted.size / 2]} " +
            "max=${sorted.last()} all=$millis",
    )
}
