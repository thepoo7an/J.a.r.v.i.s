package com.jarvis.assistant.di

import android.content.Context
import androidx.room.Room
import com.jarvis.assistant.core.database.ActionLogDao
import com.jarvis.assistant.core.database.ContentAndPublishDao
import com.jarvis.assistant.core.database.ConversationDao
import com.jarvis.assistant.core.database.JarvisDatabase
import com.jarvis.assistant.core.database.MemoryDao
import com.jarvis.assistant.core.database.ReminderDao
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.data.RoomMemoryRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJarvisDatabase(@ApplicationContext context: Context): JarvisDatabase =
        Room.databaseBuilder(
            context,
            JarvisDatabase::class.java,
            JarvisDatabase.DATABASE_NAME,
        )
            .addMigrations(JarvisDatabase.MIGRATION_1_2, JarvisDatabase.MIGRATION_2_3)
            // No fallbackToDestructiveMigration() — explicit Migration(from, to) required on schema bumps.
            .build()

    @Provides
    fun provideReminderDao(db: JarvisDatabase): ReminderDao = db.reminderDao()

    @Provides
    fun provideMemoryDao(db: JarvisDatabase): MemoryDao = db.memoryDao()

    @Provides
    fun provideConversationDao(db: JarvisDatabase): ConversationDao = db.conversationDao()

    @Provides
    fun provideActionLogDao(db: JarvisDatabase): ActionLogDao = db.actionLogDao()

    @Provides
    fun provideContentAndPublishDao(db: JarvisDatabase): ContentAndPublishDao = db.contentAndPublishDao()

    @Provides
    @Singleton
    fun provideMemoryRepository(memoryDao: MemoryDao): MemoryRepository = RoomMemoryRepository(memoryDao)
}
