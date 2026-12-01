package ai.flox.chat.data

import ai.flox.chat.model.ChatAction
import ai.flox.chat.model.ChatMessage
import ai.flox.chat.model.SyncStatus
import ai.flox.conversation.model.Conversation
import ai.flox.network.NetworkResource
import ai.flox.network.openai.OpenAIService
import ai.flox.network.openai.models.OpenAIRequest
import ai.flox.state.Resource
import ai.flox.storage.chat.ChatDAO
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.util.Date
import javax.inject.Inject

class ChatRepository @Inject constructor(
    private val openAIService: OpenAIService,
    private val chatDAO: ChatDAO
) {

    fun getChatMessages(conversation: Conversation): Flow<ChatAction> {
        return flow {
            emit(
                ChatAction.LoadMessages(
                    Resource.Success(
                        chatDAO.getByConversation(conversation.id).map { it.toDomain(conversation) }
                    )
                )
            )
        }.flowOn(Dispatchers.IO).catch {
            emit(ChatAction.LoadMessages(Resource.Failure(Exception(it))))
        }
    }

    fun sendMessage(message: ChatMessage): Flow<ChatAction> {
        return flow {
            chatDAO.insertOrUpdate(message.toLocal(message.conversation))
            emit(
                ChatAction.CreateOrUpdateMessages(Resource.Success(message))
            )
            val response = openAIService.completions(OpenAIRequest.fromDomain(message.message))
            if (response is NetworkResource.Success) {
                response.data?.let {
                    chatDAO.insertOrUpdate(it.toDomain(Date(System.currentTimeMillis()), message.conversation).toLocal(message.conversation))
                    emit(
                        ChatAction.CreateOrUpdateMessages(
                            Resource.Success(
                                message.copy(
                                    messageState = SyncStatus.COMPLETED
                                )
                            )
                        )
                    )
                    emit(
                        ChatAction.CreateOrUpdateMessages(
                            Resource.Success(
                                it.toDomain(Date(System.currentTimeMillis()), message.conversation)
                                    .copy(messageState = SyncStatus.COMPLETED)
                            )
                        )
                    )
                }
            } else if (response is NetworkResource.Failure) {
                chatDAO.insertOrUpdate(
                    message.copy(messageState = SyncStatus.FAILED_PERMANENTLY)
                        .toLocal(message.conversation)
                )
                emit(
                    ChatAction.CreateOrUpdateMessages(
                        Resource.Failure(
                            error = response.error,
                            data = message.copy(messageState = SyncStatus.FAILED_PERMANENTLY)
                        )
                    )
                )
            }
        }.flowOn(Dispatchers.IO).catch {
            emit(
                ChatAction.CreateOrUpdateMessages(
                    Resource.Failure(
                        Exception(it),
                        message.copy(messageState = SyncStatus.FAILED_PERMANENTLY)
                    )
                )
            )
        }
    }

    suspend fun getFailedMessages(conversation: Conversation): List<ChatMessage> {
        return chatDAO.getFailed().map { it.toDomain(conversation) }
    }

    fun retryMessage(message: ChatMessage): Flow<ChatAction> {
        return flow {
            var attempt = 0
            while (attempt <= MAX_RETRIES) {
                try {
                    Log.d(TAG, "Retrying message ${message.id}: ${message.message} (attempt $attempt)")
                    val response =
                        openAIService.completions(OpenAIRequest.fromDomain(message.message))
                    if (response is NetworkResource.Success) {
                        response.data?.let {
                            val reply = it.toDomain(Date(System.currentTimeMillis()), message.conversation)
                                .copy(messageState = SyncStatus.COMPLETED)
                            chatDAO.insertOrUpdate(reply.toLocal(message.conversation))
                            emit(
                                ChatAction.CreateOrUpdateMessages(
                                    Resource.Success(message.copy(messageState = SyncStatus.COMPLETED))
                                )
                            )
                            emit(ChatAction.CreateOrUpdateMessages(Resource.Success(reply)))
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Retry failed for message ${message.id}", e)
                }
                attempt++
                delay(RETRY_DELAY_MS * attempt)
            }
        }.flowOn(Dispatchers.IO)
    }

    fun deleteMessage(message: ChatMessage): Flow<ChatAction> {
        return flow {
            emit(ChatAction.DeleteMessages(Resource.Success(message)))
            chatDAO.deleteMessage(message.id)
        }.flowOn(Dispatchers.IO)
    }

    companion object {
        private const val TAG = "ChatRepository"
        private const val MAX_RETRIES = 3
        private const val RETRY_DELAY_MS = 1000L
    }
}
