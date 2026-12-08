package com.myworld.core.database

import android.content.Context
import androidx.room.Room
import com.myworld.core.database.dao.HomeCacheDao
import com.myworld.core.database.dao.MessageDao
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
    fun provideDatabase(@ApplicationContext context: Context): MyWorldDatabase {
        return Room.databaseBuilder(
            context,
            MyWorldDatabase::class.java,
            "myworld.db",
        )
            .addMigrations(
                MyWorldDatabase.MIGRATION_1_2,
                MyWorldDatabase.MIGRATION_2_3,
                MyWorldDatabase.MIGRATION_3_4,
                MyWorldDatabase.MIGRATION_4_5,
                MyWorldDatabase.MIGRATION_5_6,
            )
            .build()
    }

    @Provides
    fun provideMessageDao(db: MyWorldDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideHomeCacheDao(db: MyWorldDatabase): HomeCacheDao = db.homeCacheDao()
}
