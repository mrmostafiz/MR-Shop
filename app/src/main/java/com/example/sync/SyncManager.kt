package com.example.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.database.MrShopDatabase
import com.example.sync.workers.SyncWorker
import com.example.utils.SecurePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class SyncManager(
    context: Context,
    private val hasPendingWorkProvider: (suspend () -> Boolean)? = null
) {
    companion object {
        const val KEY_FORCE_PULL = "force_pull"
        private const val UNIQUE_IMMEDIATE_WORK = "mr_shop_immediate_sync"
        private const val UNIQUE_LEGACY_PERIODIC_WORK = "mr_shop_periodic_sync"

        fun shouldTriggerSyncOnConnectivity(
            wasOnline: Boolean,
            nowOnline: Boolean,
            hasPendingWork: Boolean
        ): Boolean = nowOnline && hasPendingWork && (!wasOnline || hasPendingWork)
    }

    private val appContext = context.applicationContext
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
            scheduleIfPendingWorkExists()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val previouslyOnline = _isOnline.value
            _isOnline.value = validated
            if (validated && !previouslyOnline) {
                scheduleIfPendingWorkExists()
            }
        }
    }

    init {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        }
        // Cancel legacy 15-min periodic background sync; all syncs are now strictly change-driven.
        cancelPeriodicSync()
    }

    private fun workManagerOrNull(): WorkManager? {
        return runCatching { WorkManager.getInstance(appContext) }.getOrNull()
    }

    private fun checkCurrentConnectivity(): Boolean {
        return runCatching {
            val cm = connectivityManager ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    private fun scheduleIfPendingWorkExists() {
        syncScope.launch {
            val hasPending = runCatching {
                hasPendingWorkProvider?.invoke() ?: defaultHasPendingWork()
            }.getOrDefault(false)
            if (hasPending) {
                scheduleImmediateSync(forcePull = false)
            }
        }
    }

    private suspend fun defaultHasPendingWork(): Boolean {
        val db = MrShopDatabase.getInstance(appContext)
        if (db.syncQueueDao().countUnsyncedTotal() > 0) return true
        val prefs = SecurePreferences(appContext).getSnapshot()
        return prefs.firebaseUid.isNotBlank() && prefs.firebaseLastSyncTime == 0L
    }

    fun scheduleImmediateSync(forcePull: Boolean = false) {
        val wm = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_FORCE_PULL to forcePull))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        wm.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelPeriodicSync() {
        workManagerOrNull()?.cancelUniqueWork(UNIQUE_LEGACY_PERIODIC_WORK)
    }
}

