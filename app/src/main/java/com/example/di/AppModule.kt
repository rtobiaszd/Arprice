package com.example.di

import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.location.GoogleMapsStoreMatcher
import com.example.data.location.LocationProvider
import com.example.data.location.StorePlaceMatcher
import com.example.data.preferences.GuardrailsPreferences
import com.example.data.repository.PriceTrackerRepository
import com.example.domain.nfce.NfceParser
import com.example.domain.slm.DeterministicHybridLabelParser
import com.example.domain.slm.HybridSlmLabelParser
import com.example.domain.slm.LocalLabelParser
import com.example.domain.slm.LocalLlmInferenceAdapter
import com.example.domain.slm.NoOpLocalLlmAdapter
import com.example.ui.nfce.NfceViewModel
import com.example.ui.radar.RadarViewModel
import com.example.ui.rules.RulesViewModel
import com.example.ui.scanner.ScannerViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            AppDatabase::class.java,
            "precos_ao_vivo.db"
        )
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()
    }

    single { get<AppDatabase>().storeDao() }
    single { get<AppDatabase>().productDao() }
    single { get<AppDatabase>().priceRecordDao() }

    single { GuardrailsPreferences(androidContext()) }
    single { LocationProvider(androidContext()) }
    single<StorePlaceMatcher> { GoogleMapsStoreMatcher() }
    single { NfceParser() }

    single<LocalLlmInferenceAdapter> { NoOpLocalLlmAdapter() }
    single { DeterministicHybridLabelParser() }
    single<LocalLabelParser> { HybridSlmLabelParser(get(), get()) }

    single {
        PriceTrackerRepository(
            context = androidContext(),
            storeDao = get(),
            productDao = get(),
            priceRecordDao = get(),
            preferences = get(),
            locationProvider = get(),
            storePlaceMatcher = get()
        )
    }

    viewModel { ScannerViewModel(get(), get()) }
    viewModel { RadarViewModel(get()) }
    viewModel { NfceViewModel(get(), get()) }
    viewModel { RulesViewModel(get(), get()) }
}
