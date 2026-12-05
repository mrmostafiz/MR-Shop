package com.example

import android.app.Application
import com.example.data.database.MrShopDatabase
import com.example.data.repository.ShopRepository
import com.example.sync.SyncManager
import com.example.sync.drive.DriveBackupManager
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper

class MrShopApplication : Application() {
    val database: MrShopDatabase by lazy { MrShopDatabase.getInstance(this) }
    val preferences: SecurePreferences by lazy { SecurePreferences(this) }
    val syncManager: SyncManager by lazy {
        SyncManager(this) {
            database.syncQueueDao().countUnsyncedTotal() > 0 ||
                (preferences.getSnapshot().let { it.firebaseUid.isNotBlank() && it.firebaseLastSyncTime == 0L })
        }
    }
    val driveBackupManager: DriveBackupManager by lazy { DriveBackupManager(this) }
    val firebaseSyncRepository: FirebaseSyncRepository by lazy { FirebaseSyncRepository(this) }
    val repository: ShopRepository by lazy {
        ShopRepository(
            context = this,
            db = database,
            prefs = preferences,
            syncManager = syncManager,
            driveBackupManager = driveBackupManager,
            firebaseSync = firebaseSyncRepository
        )
    }

    override fun onCreate() {
        super.onCreate()
        ShopNotificationHelper.ensureChannel(this)
    }
}
