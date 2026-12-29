package app.paintastic

import android.app.Application
import app.paintastic.data.Background
import app.paintastic.data.EntryStore
import app.paintastic.data.Settings
import app.paintastic.data.UpdateChecker
import java.io.File

class PaintasticApp : Application() {
    lateinit var store: EntryStore
        private set
    lateinit var updates: UpdateChecker
        private set

    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        Background.init(this)
        Reminder.schedule(this)
        store = EntryStore(File(filesDir, "entries.json"))
        updates = UpdateChecker(getSharedPreferences("updates", MODE_PRIVATE))
    }
}
