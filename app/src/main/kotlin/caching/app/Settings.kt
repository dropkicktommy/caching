package caching.app

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Storyboard 4.4. Help with the dials is one choice, off unless someone asks for it. */
@Composable fun SettingsPage(me: Me, store: MeStore, back: () -> Unit, go: (String) -> Unit) = Page("Settings", back) { val ctx = LocalContext.current
    Card(gap = 6.dp) { Switch("Accessibility", "Extra help reading the dials", me.access) { on -> store.update { it.copy(access = on) } }
        if (me.access) { Switch("Words Under the Dials", "“Northeast, about 15 mi”", me.words) { on -> store.update { it.copy(words = on) } }
            Switch("Speak and Vibrate", "Which way, as you turn and move", me.speak) { on -> store.update { it.copy(speak = on) } }
            Switch("Plain Words", "Simple labels and no jokes", me.plain) { on -> store.update { it.copy(plain = on) } } } }
    Card { Switch("Climb and Distance Chart", "Recorded during a quest, and kept on this phone", me.trail) { on -> store.update { it.copy(trail = on) } } }
    Open("Privacy", "Your location and who sees what") { go("Privacy") }
    Open("About spotQuest", "How a quest works") { go("Welcome") }
    Card(gap = 4.dp) { Head("Same as Your Phone"); Soft("Text size and screen reader follow your phone’s own settings.") }
    Soft("Version ${BuildConfig.VERSION_NAME}. Town names from GeoNames, CC BY 4.0. Symbols from Google’s Material icons, Apache 2.0.", size = 15)
}

/** Storyboard 4.5. */
@Composable fun PrivacyPage(back: () -> Unit, go: (String) -> Unit) { val ctx = LocalContext.current; var sure by remember { mutableStateOf(false) }; var on by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { on = ctx.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; onPauseOrDispose {} }
    Page("Privacy", back, { if (sure) { Soft("This erases your profile, Spots, points and quests from this phone, and closes the app. It can’t be undone."); Btn("Keep Everything", { sure = false }); Btn("Erase It All", { ctx.getSystemService(ActivityManager::class.java).clearApplicationUserData() }, kind = Kind.LINE, edge = c.alert) } else Btn("Delete Everything", { sure = true }, kind = Kind.LINE) }) {
        Open("In Explore", "Almost nobody sees anything") { go("Explore Privacy") }
        Card(gap = 12.dp) { Head("In Race Now"); Line(Glyph.CHECK, "Everyone in the group", "Your nickname, which built-in quests you’ve found, and when you finish. Never where you are.") }
        Card(gap = 12.dp) { Head("In Teams"); Line(Glyph.CHECK, "Everyone on the team", "Your nickname, which quests you take together, and whether you found the Spot. Never where you are.") }
        Card(gap = 4.dp) { Head("Your Trail"); Soft("No map of where you went is ever saved. A chart of height, distance and time stays on this phone with each quest. Delete one from the finished quest, or turn them off in Settings. Your starting place is kept during a quest for Back to Start, then erased.") }
        Card(gap = 12.dp) { Head("Location: ${if (on) "While You Use the App" else "Off"}"); Btn("Change in Android", { ctx.launch(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }, kind = Kind.LINE, small = true) }
        Card(gap = 4.dp) { Head("QR Codes"); Soft("Codes are read by Google’s scanner on this phone. spotQuest never opens the camera itself. Google may collect usage data about its scanner.") }
        Card(gap = 4.dp) { Head("Funding"); Body("One person makes this. There are no servers to pay for, no ads, and nothing is sold.") }
    }
}

/** Storyboard 8.12. It comes up before the first time the app asks for location. */
@Composable fun ExplorePrivacy(back: () -> Unit, bottom: @Composable ColumnScope.() -> Unit = {}) = Page("Quest Privacy", back, bottom) {
    Card(gap = 14.dp) { Line(Glyph.CHECK, "Whoever sent it", "That you accepted, and that you found it. Never where you are."); Line(Glyph.LOCK, "spotQuest", "Nothing. Messages are locked, and nobody in between can read them.") }
    Card(gap = 4.dp) { Head("Your Location"); Body("It stays on this phone. The app reads it while a quest or a distance is on screen. During a quest it keeps reading with the screen off, and a notification shows while it does.") }
    Card(gap = 4.dp) { Head("Without Location"); Body("You can still look around the app. The dials need to know where you are.") }
}
