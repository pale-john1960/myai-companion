package com.myai.companion.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.Chat
import com.myai.companion.domain.ChatDirection
import com.myai.companion.domain.MemoryItem
import com.myai.companion.domain.Message
import com.myai.companion.domain.MessageRole
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.ModelSource
import com.myai.companion.domain.Persona
import kotlinx.coroutines.flow.Flow

/* Room rows mirror the domain entities. Lists/flags are stored as simple
 * delimited strings to keep the schema lean and export-friendly. */

private const val SEP = ""

@Entity(tableName = "models")
data class ModelRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val source: String,
    val localPath: String?,
    val baseUrl: String?,
    val remoteModelName: String?,
    val apiKey: String?,
    val contextSize: Int,
    val gpuLayers: String,
    val temperature: Double = 0.8,
    val topK: Int = 40,
    val topP: Double = 0.95,
    val caps: String,
    val createdAt: Long,
)

@Entity(tableName = "personas")
data class PersonaRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val tagline: String,
    val description: String,
    val traits: String,
    val tone: String,
    val systemPrompt: String,
    val scenarioId: String,
    val modelId: Long?,
    val avatarColor: Int,
    val avatarAsset: String?,
    val isFavorite: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "chats")
data class ChatRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaId: Long,
    val title: String,
    val directionOverride: String,
    val pinned: Boolean,
    val favorite: Boolean,
    val lastMessageAt: Long,
    val createdAt: Long,
)

@Entity(tableName = "messages")
data class MessageRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chatId: Long,
    val role: String,
    val text: String,
    val choices: String,
    val imagePlaceholder: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "memories")
data class MemoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaId: Long?,
    val text: String,
    val createdAt: Long,
)

fun AiModel.toRow() = ModelRow(
    id, name, source.name, localPath, baseUrl, remoteModelName, apiKey, contextSize, gpuLayers, temperature, topK, topP,
    listOf(
        capabilities.visionInput, capabilities.imageGeneration, capabilities.speechInput,
        capabilities.speechOutput, capabilities.fileUpload, capabilities.webAccess,
        capabilities.tools,
    ).joinToString(SEP) { it.toString() },
    createdAt,
)

fun ModelRow.toDomain() = AiModel(
    id, name, ModelSource.valueOf(source), localPath, baseUrl, remoteModelName, apiKey,
    contextSize, gpuLayers, temperature, topK, topP,
    caps.split(SEP).map { it.toBoolean() }.let { f ->
        ModelCapabilities(
            text = true,
            visionInput = f.getOrElse(0) { false },
            imageGeneration = f.getOrElse(1) { false },
            speechInput = f.getOrElse(2) { false },
            speechOutput = f.getOrElse(3) { false },
            fileUpload = f.getOrElse(4) { false },
            webAccess = f.getOrElse(5) { false },
            tools = f.getOrElse(6) { false },
        )
    },
    createdAt,
)

fun Persona.toRow() = PersonaRow(
    id, name, tagline, description, personalityTraits.joinToString(SEP), tone,
    systemPrompt, scenarioId, modelId, avatarColor, avatarAsset, isFavorite, createdAt,
)

fun PersonaRow.toDomain() = Persona(
    id, name, tagline, description,
    if (traits.isEmpty()) emptyList() else traits.split(SEP),
    tone, systemPrompt, scenarioId, modelId, avatarColor, avatarAsset, isFavorite, createdAt,
)

fun Chat.toRow() = ChatRow(
    id, personaId, title, directionOverride.name, pinned, favorite, lastMessageAt, createdAt,
)

fun ChatRow.toDomain() = Chat(
    id, personaId, title,
    runCatching { ChatDirection.valueOf(directionOverride) }.getOrDefault(ChatDirection.AUTO),
    pinned, favorite, lastMessageAt, createdAt,
)

fun Message.toRow() = MessageRow(
    id, chatId, role.name, text, choices.joinToString(SEP), imagePlaceholder, createdAt,
)

fun MessageRow.toDomain() = Message(
    id, chatId, MessageRole.valueOf(role), text,
    if (choices.isEmpty()) emptyList() else choices.split(SEP),
    imagePlaceholder, createdAt,
)

fun MemoryItem.toRow() = MemoryRow(id, personaId, text, createdAt)
fun MemoryRow.toDomain() = MemoryItem(id, personaId, text, createdAt)

@Dao
interface ModelDao {
    @Query("SELECT * FROM models ORDER BY createdAt")
    fun observeAll(): Flow<List<ModelRow>>

    @Query("SELECT * FROM models")
    suspend fun all(): List<ModelRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ModelRow): Long

    @Delete
    suspend fun delete(row: ModelRow)

    @Query("SELECT COUNT(*) FROM personas WHERE modelId = :modelId")
    suspend fun personaCountForModel(modelId: Long): Int
}

@Dao
interface PersonaDao {
    @Query("SELECT * FROM personas ORDER BY isFavorite DESC, name")
    fun observeAll(): Flow<List<PersonaRow>>

    @Query("SELECT * FROM personas WHERE id = :id")
    suspend fun byId(id: Long): PersonaRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: PersonaRow): Long

    @Delete
    suspend fun delete(row: PersonaRow)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY pinned DESC, lastMessageAt DESC")
    fun observeAll(): Flow<List<ChatRow>>

    @Query("SELECT * FROM chats WHERE personaId = :personaId ORDER BY lastMessageAt DESC LIMIT 1")
    suspend fun latestForPersona(personaId: Long): ChatRow?

    @Query("SELECT * FROM chats WHERE id = :id")
    suspend fun byId(id: Long): ChatRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ChatRow): Long

    @Update
    suspend fun update(row: ChatRow)

    @Delete
    suspend fun delete(row: ChatRow)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt, id")
    fun observeForChat(chatId: Long): Flow<List<MessageRow>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastForChat(chatId: Long): MessageRow?

    @Insert
    suspend fun insert(row: MessageRow): Long
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MemoryRow>>

    @Insert
    suspend fun insert(row: MemoryRow): Long

    @Delete
    suspend fun delete(row: MemoryRow)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()
}

@Database(
    entities = [ModelRow::class, PersonaRow::class, ChatRow::class, MessageRow::class, MemoryRow::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun models(): ModelDao
    abstract fun personas(): PersonaDao
    abstract fun chats(): ChatDao
    abstract fun messages(): MessageDao
    abstract fun memories(): MemoryDao
}
