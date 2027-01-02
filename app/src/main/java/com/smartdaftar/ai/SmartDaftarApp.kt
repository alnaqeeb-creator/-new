package com.smartdaftar.ai

import android.app.Application
import com.smartdaftar.ai.data.db.SmartDaftarDatabase
import com.smartdaftar.ai.data.prefs.AppPreferences
import com.smartdaftar.ai.data.prefs.SecureStorage
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.notifications.ReminderManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmartDaftarApp : Application() {
    lateinit var database: SmartDaftarDatabase
        private set
    lateinit var repository: SmartDaftarRepository
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var secureStorage: SecureStorage
        private set

    override fun onCreate() {
        super.onCreate()
        database = SmartDaftarDatabase.getInstance(this)
        repository = SmartDaftarRepository(this, database)
        preferences = AppPreferences(this)
        secureStorage = SecureStorage(this)

        CoroutineScope(Dispatchers.IO).launch {
            repository.ensureSeeded()
        }
        ReminderManager.ensureChannels(this)
        ReminderManager.scheduleDailyWorker(this)
    }
}
