package com.lampa.nativeapp.tv.remote

import android.os.Build
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.remote.LanPlayPayload
import com.lampa.nativeapp.data.remote.LanRemoteStatus
import com.lampa.nativeapp.data.remote.PrismLanHandler
import com.lampa.nativeapp.data.remote.PrismLanServer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class TvRemoteCommand(
    val action: String,
    val value: Long
)

object TvRemoteBus {
    private val _status = MutableStateFlow(LanRemoteStatus())
    val status: StateFlow<LanRemoteStatus> = _status.asStateFlow()

    private val _playRequests = MutableSharedFlow<LanPlayPayload>(extraBufferCapacity = 8)
    val playRequests: SharedFlow<LanPlayPayload> = _playRequests.asSharedFlow()

    private val _commands = MutableSharedFlow<TvRemoteCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<TvRemoteCommand> = _commands.asSharedFlow()

    private val _serverRunning = MutableStateFlow(false)
    val serverRunning: StateFlow<Boolean> = _serverRunning.asStateFlow()

    @Volatile
    private var server: PrismLanServer? = null

    fun updatePlaybackStatus(snapshot: LanRemoteStatus) {
        _status.value = snapshot
    }

    fun clearPlaybackStatus() {
        _status.value = LanRemoteStatus()
    }

    @Synchronized
    fun ensureStarted(container: AppContainer) {
        if (server?.isRunning == true) {
            _serverRunning.value = true
            return
        }
        val modelName = Build.MODEL?.takeIf { it.isNotBlank() }?.let { "Prism TV ($it)" } ?: "Prism TV"
        val srv = PrismLanServer(
            deviceName = modelName,
            handler = object : PrismLanHandler {
                override fun getStatus(): LanRemoteStatus = _status.value

                override fun onPlay(payload: LanPlayPayload) {
                    _playRequests.tryEmit(payload)
                }

                override fun onRemoteCommand(action: String, value: Long) {
                    _commands.tryEmit(TvRemoteCommand(action = action, value = value))
                }

                override suspend fun onSyncExport(): String =
                    container.repository.exportBackupJson(includeSettings = false)

                override suspend fun onSyncImport(backupJson: String): Triple<Int, Int, Int> =
                    container.repository.importBackupJson(backupJson, importSettings = false).getOrThrow()
            },
            json = container.json
        )
        runCatching { srv.start() }.onSuccess {
            server = srv
            _serverRunning.value = srv.isRunning
        }.onFailure {
            _serverRunning.value = false
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.stop() }
        server = null
        _serverRunning.value = false
    }
}
