package com.myworld.core.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.myworld.core.model.AppSessionState
import com.myworld.core.network.CalendarReminderPort
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.OutboxWorkTrigger
import com.myworld.core.network.SessionRepository
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class MessageOutboxWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val chatRepository: ChatRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val allSent = runCatching { chatRepository.flushAllPendingOutbox() }.getOrDefault(false)
        return if (allSent) Result.success() else Result.retry()
    }
}

@HiltWorker
class SyncMessagesWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val chatRepository: ChatRepository,
    private val sessionRepository: SessionRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (sessionRepository.state.value is AppSessionState.Loading) {
            sessionRepository.bootstrapSession()
        }
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return Result.success()
        val coupleId = inputData.getString(KEY_COUPLE_ID) ?: linked.couple.id
        if (coupleId != linked.couple.id) return Result.success()

        return runCatching {
            chatRepository.syncForward(coupleId = linked.couple.id, myUserId = linked.user.id)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        const val KEY_COUPLE_ID = "couple_id"
    }
}

@Singleton
class WorkManagerOutboxTrigger @Inject constructor(
    @ApplicationContext private val context: Context,
) : OutboxWorkTrigger {

    override fun scheduleOutboxFlush() {
        val request = OneTimeWorkRequestBuilder<MessageOutboxWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_OUTBOX_WORK,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun scheduleMessageSync(coupleId: String) {
        val request = OneTimeWorkRequestBuilder<SyncMessagesWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(workDataOf(SyncMessagesWorker.KEY_COUPLE_ID to coupleId))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private companion object {
        const val UNIQUE_OUTBOX_WORK = "myworld_outbox_flush"
        const val UNIQUE_SYNC_WORK = "myworld_message_sync"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationsBindingModule {
    @Binds
    @Singleton
    abstract fun bindOutboxWorkTrigger(impl: WorkManagerOutboxTrigger): OutboxWorkTrigger

    @Binds
    @Singleton
    abstract fun bindCalendarReminderPort(impl: WorkManagerCalendarReminderScheduler): CalendarReminderPort
}
