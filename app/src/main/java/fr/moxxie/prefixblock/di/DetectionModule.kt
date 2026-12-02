package fr.moxxie.prefixblock.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.moxxie.prefixblock.data.detection.ActiveSignals
import fr.moxxie.prefixblock.data.detection.DetectionRepository
import fr.moxxie.prefixblock.data.detection.RoomDetectionRepository
import fr.moxxie.prefixblock.data.detection.SignalRepository

/** Détection des campagnes (observation des appels inconnus). */
@Module
@InstallIn(SingletonComponent::class)
abstract class DetectionModule {

    @Binds
    abstract fun bindDetectionRepository(impl: RoomDetectionRepository): DetectionRepository

    @Binds
    abstract fun bindSignalRepository(impl: ActiveSignals): SignalRepository
}
