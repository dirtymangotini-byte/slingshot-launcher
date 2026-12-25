package app.lawnchair.backup.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lawnchair.slingshot.nova.NovaBackupConverter
import app.lawnchair.slingshot.nova.NovaBackupConverter.NovaBackupInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal class RestoreNovaBackupViewModel(
    application: Application,
) : AndroidViewModel(application) {

    sealed interface Event {
        data object RestoreSuccess : Event
        data object RestoreError : Event
    }

    sealed interface State {
        data class Success(
            val info: NovaBackupInfo,
            val isRestoring: Boolean = false,
            val log: String = "",
            val restoreError: String? = null,
        ) : State

        data object Loading : State

        /** A backup that could not be read; [log] is shown expanded with the reason. */
        data class Error(
            val message: String,
            val log: String,
        ) : State
    }

    private var initialized = false
    private lateinit var converter: NovaBackupConverter

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun init(backupUri: Uri) {
        if (initialized) return
        initialized = true
        converter = NovaBackupConverter(getApplication(), backupUri)

        viewModelScope.launch {
            val result = runCatching { converter.parseInfo() }.getOrElse { t ->
                NovaBackupConverter.ParseResult(
                    info = null,
                    error = "Import failed: ${t.javaClass.simpleName}: ${t.message ?: "no message"}",
                    log = "",
                )
            }
            val info = result.info
            _state.value = if (info != null) {
                State.Success(info = info, log = result.log)
            } else {
                State.Error(message = result.error ?: "Import failed", log = result.log)
            }
        }
    }

    fun restore() {
        val state = _state.value as? State.Success ?: return
        if (state.isRestoring) return

        viewModelScope.launch {
            _state.value = state.copy(isRestoring = true, restoreError = null)
            val result = runCatching { converter.convertAndRestore(state.info) }.getOrElse { t ->
                NovaBackupConverter.RestoreResult(
                    success = false,
                    error = "Restore failed: ${t.javaClass.simpleName}: ${t.message ?: "no message"}",
                    log = state.log,
                )
            }
            if (result.success) {
                _state.value = state.copy(isRestoring = false, log = result.log, restoreError = null)
                _events.send(Event.RestoreSuccess)
            } else {
                _state.value = state.copy(
                    isRestoring = false,
                    log = result.log,
                    restoreError = result.error ?: "Restore failed",
                )
                _events.send(Event.RestoreError)
            }
        }
    }

    override fun onCleared() {
        if (::converter.isInitialized) converter.cleanup()
        super.onCleared()
    }
}
