package com.myworld.core.network

import com.myworld.core.database.dao.HomeCacheDao
import com.myworld.core.database.entity.CachedGameSessionEntity
import com.myworld.core.model.GameMoveCommand
import com.myworld.core.model.GameSession
import com.myworld.core.model.GameType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameRepository @Inject constructor(
    private val api: MyWorldApiClient,
    private val homeCacheDao: HomeCacheDao,
    private val json: Json,
) {
    fun observeSessions(coupleId: String): Flow<List<GameSession>> {
        return homeCacheDao.observeGameSessions(coupleId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<GameSessionDto>(row.payloadJson).toDomain(json) }.getOrNull()
            }
        }
    }

    suspend fun refreshSessions(coupleId: String) {
        val list = api.listGameSessions(coupleId)
        val entities = list.map { it.toCacheEntity() }
        homeCacheDao.replaceGameSessions(coupleId, entities)
    }

    suspend fun refreshSession(coupleId: String, sessionId: String): GameSession {
        val fresh = api.getGameSession(coupleId, sessionId)
        homeCacheDao.upsertGameSession(fresh.toCacheEntity())
        return fresh.toDomain(json)
    }

    suspend fun createSession(coupleId: String, gameType: GameType): GameSession {
        val created = api.createGameSession(coupleId, gameType.name)
        homeCacheDao.upsertGameSession(created.toCacheEntity())
        return created.toDomain(json)
    }

    suspend fun submitMove(
        coupleId: String,
        session: GameSession,
        command: GameMoveCommand,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ): GameSession {
        val updated = api.submitGameMove(
            coupleId = coupleId,
            sessionId = session.id,
            request = SubmitGameMoveRequestDto(
                expectedStateVersion = session.stateVersion,
                moveIdempotencyKey = idempotencyKey,
                action = command.action,
                from = command.from,
                to = command.to,
                promotion = command.promotion,
                tokenIndex = command.tokenIndex,
            ),
        )
        homeCacheDao.upsertGameSession(updated.toCacheEntity())
        return updated.toDomain(json)
    }

    suspend fun forfeitSession(coupleId: String, sessionId: String): GameSession {
        val updated = api.forfeitGameSession(coupleId, sessionId)
        homeCacheDao.upsertGameSession(updated.toCacheEntity())
        return updated.toDomain(json)
    }

    suspend fun onRealtimeSessionUpdated(dto: GameSessionDto) {
        homeCacheDao.upsertGameSession(dto.toCacheEntity())
    }

    private fun GameSessionDto.toCacheEntity(): CachedGameSessionEntity {
        val updatedMs = runCatching { Instant.parse(updatedAt).toEpochMilli() }.getOrElse { System.currentTimeMillis() }
        return CachedGameSessionEntity(
            id = id,
            coupleId = coupleId,
            gameType = gameType,
            stateVersion = stateVersion,
            payloadJson = json.encodeToString(this),
            updatedAtEpochMs = updatedMs,
        )
    }
}
