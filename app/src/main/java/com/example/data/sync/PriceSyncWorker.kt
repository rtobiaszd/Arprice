package com.example.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.dao.PriceRecordDao
import com.example.data.preferences.GuardrailsPreferences
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

class PriceSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val priceRecordDao: PriceRecordDao by inject()
    private val preferences: GuardrailsPreferences by inject()

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    override suspend fun doWork(): Result {
        val config = preferences.configFlow.first()
        if (!config.anonymousSyncEnabled) {
            return Result.success()
        }

        val pending = priceRecordDao.getPendingVerifiedRecords()
        if (pending.isEmpty()) {
            return Result.success()
        }

        val payload = CollaborativePricePayload(
            generatedAtEpochMs = System.currentTimeMillis(),
            records = pending.map { item ->
                AnonymousPricePoint(
                    productName = item.productName,
                    brand = item.brand,
                    standardUnit = item.standardUnit,
                    packageSize = item.packageSize,
                    priceBrl = item.price,
                    unitPriceBrl = item.unitPrice,
                    promoType = item.promoType,
                    storeGeohash = item.storeGeohash,
                    capturedAtEpochMs = item.timestamp,
                    source = item.source
                )
            }
        )

        val serialized = json.encodeToString(payload)
        preferences.saveLastSyncPayloadJson(serialized)
        priceRecordDao.markSynced(pending.map { it.recordId })
        return Result.success()
    }
}

object SyncQueueScheduler {
    private const val PERIODIC_WORK_NAME = "precos_ao_vivo_periodic_sync"
    private const val IMMEDIATE_WORK_NAME = "precos_ao_vivo_immediate_sync"

    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<PriceSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueImmediate(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<PriceSyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
