package ai.flox.storage.chat

import ai.flox.storage.BaseDAO
import ai.flox.storage.chat.model.ChatMessageEntity
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDAO : BaseDAO {
    @Query("SELECT * FROM chatmessage")
    suspend fun getAll(): List<ChatMessageEntity>

    @Query("SELECT * FROM chatmessage WHERE conversationId = :conversationId")
    suspend fun getByConversation(conversationId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chatmessage WHERE messageState = 2")
    suspend fun getFailed(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(vararg message: ChatMessageEntity)

    @Query("DELETE FROM chatmessage WHERE conversationId = :id")
    suspend fun deleteMessage(id: String)
}