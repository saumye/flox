package ai.flox.chat.data

import ai.flox.arch.Store
import ai.flox.chat.model.ChatAction
import ai.flox.conversation.model.Conversation
import ai.flox.state.Action
import ai.flox.state.State
import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Automatically retries failed messages once the device is back online.
 */
object MessageRetryManager {

    private const val MAX_AUTO_RETRIES = 3
    private const val POLL_INTERVAL_MS = 5000L

    private lateinit var context: Context
    private lateinit var store: Store<State, Action>

    private val retryCounts = HashMap<String, Int>()
    private var isRunning = false

    fun init(context: Context, store: Store<State, Action>) {
        this.context = context
        this.store = store
    }

    fun start(chatRepository: ChatRepository, conversation: Conversation) {
        if (isRunning) return
        isRunning = true
        GlobalScope.launch {
            while (true) {
                if (isOnline()) {
                    chatRepository.getFailedMessages(conversation).forEach { message ->
                        val count = retryCounts[message.id] ?: 0
                        if (count < MAX_AUTO_RETRIES) {
                            retryCounts[message.id] = count + 1
                            store.dispatch(ChatAction.RetryMessage(message))
                        }
                    }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun resetRetries(messageId: String) {
        retryCounts.remove(messageId)
    }

    private fun isOnline(): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return connectivityManager.activeNetworkInfo!!.isConnected
    }
}
