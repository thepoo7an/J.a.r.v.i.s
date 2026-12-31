package com.jarvis.assistant.ui.assistant

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.platform.update.AppUpdateRepository
import com.jarvis.assistant.platform.update.ReleaseInfo
import com.jarvis.assistant.platform.update.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class UpdateMessageKind { UP_TO_DATE, ERROR }

data class UpdateBannerState(
    val visible: Boolean = false,
    val tag: String = "",
    val sizeBytes: Long = 0L,
    val downloading: Boolean = false,
    val progress: Float? = null,
    val messageKind: UpdateMessageKind? = null,
    val errorDetail: String? = null,
    val autoCheck: Boolean = true,
)

/**
 * In-app update checker against the project's PUBLIC GitHub Releases.
 * Anonymous, read-only GET; a failure is never reported as "up to date".
 * Download streams into cacheDir/updates; the system installer always asks.
 * Auto-check is throttled to one anonymous GET every 6 hours.
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val preferences: JarvisPreferences,
    private val updateRepository: AppUpdateRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _updateState = MutableStateFlow(UpdateBannerState())
    val updateState: StateFlow<UpdateBannerState> = _updateState.asStateFlow()
    private var pendingRelease: ReleaseInfo? = null

    init {
        viewModelScope.launch {
            val prefs = preferences.preferencesFlow.first()
            _updateState.update { it.copy(autoCheck = prefs.autoUpdateCheckEnabled) }
            val due = System.currentTimeMillis() - prefs.updateLastCheckMs >= AUTO_CHECK_INTERVAL_MS
            if (prefs.autoUpdateCheckEnabled && due) {
                // Anonymous read-only GET to GitHub Releases — see AppUpdateRepository.
                checkForUpdates(manual = false)
            }
        }
    }

    /**
     * Checks the PUBLIC GitHub Releases feed for a newer APK.
     * A network failure is NEVER surfaced as "up to date".
     */
    fun checkForUpdates(manual: Boolean = true) {
        if (_updateState.value.downloading) return
        viewModelScope.launch {
            preferences.setUpdateLastCheckMs(System.currentTimeMillis())
            val result = runCatching { updateRepository.checkLatest() }
                .getOrElse { UpdateCheckResult.Unavailable(it.message ?: "unknown error") }
            when (result) {
                is UpdateCheckResult.Available -> {
                    pendingRelease = result.release
                    val prefs = preferences.preferencesFlow.first()
                    val show = manual || prefs.updateDismissedTag != result.release.tag
                    _updateState.update {
                        it.copy(
                            visible = show,
                            tag = result.release.tag,
                            sizeBytes = result.release.apkSizeBytes,
                            messageKind = null,
                            errorDetail = null,
                        )
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    pendingRelease = null
                    _updateState.update {
                        it.copy(
                            visible = false,
                            messageKind = if (manual) UpdateMessageKind.UP_TO_DATE else null,
                            errorDetail = null,
                        )
                    }
                }
                is UpdateCheckResult.Unavailable -> {
                    pendingRelease = null
                    _updateState.update {
                        it.copy(
                            visible = false,
                            messageKind = if (manual) UpdateMessageKind.ERROR else null,
                            errorDetail = result.reason,
                        )
                    }
                }
            }
        }
    }

    /** Streams the pending release APK into cache and hands it to the system installer (never silent). */
    fun startUpdateDownload() {
        val info = pendingRelease ?: return
        if (_updateState.value.downloading) return
        viewModelScope.launch {
            _updateState.update { it.copy(downloading = true, progress = 0f, messageKind = null, errorDetail = null) }
            val result = runCatching {
                updateRepository.downloadUpdate(info) { progress ->
                    _updateState.update { it.copy(progress = progress) }
                }
            }
            result.fold(
                onSuccess = { file ->
                    _updateState.update { it.copy(downloading = false, progress = null) }
                    runCatching { appContext.startActivity(updateRepository.installIntent(file)) }
                },
                onFailure = { e ->
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            progress = null,
                            messageKind = UpdateMessageKind.ERROR,
                            errorDetail = e.message ?: "download failed",
                        )
                    }
                },
            )
        }
    }

    fun dismissUpdate() {
        val tag = _updateState.value.tag
        viewModelScope.launch {
            if (tag.isNotBlank()) preferences.setUpdateDismissedTag(tag)
            _updateState.update { it.copy(visible = false) }
        }
    }

    fun clearUpdateMessage() {
        _updateState.update { it.copy(messageKind = null, errorDetail = null) }
    }

    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoUpdateCheckEnabled(enabled)
            _updateState.update { it.copy(autoCheck = enabled) }
        }
    }

    private companion object {
        const val AUTO_CHECK_INTERVAL_MS: Long = 6L * 60 * 60 * 1000
    }
}
