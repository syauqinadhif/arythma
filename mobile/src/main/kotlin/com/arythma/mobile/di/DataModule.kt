package com.arythma.mobile.di

import android.content.Context
import androidx.room.Room
import com.arythma.mobile.data.RecordingRepository
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.inference.AnalysisPipeline
import com.arythma.mobile.transport.IncomingListener
import com.arythma.mobile.transport.IncomingStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ArythmaDatabase =
        Room.databaseBuilder(context, ArythmaDatabase::class.java, ArythmaDatabase.NAME).build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StoreModule {
    @Binds
    abstract fun incomingStore(repository: RecordingRepository): IncomingStore

    @Binds
    abstract fun incomingListener(pipeline: AnalysisPipeline): IncomingListener
}
