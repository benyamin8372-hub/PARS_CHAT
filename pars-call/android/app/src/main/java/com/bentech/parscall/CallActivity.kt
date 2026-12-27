package com.bentech.parscall

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.livekit.android.RoomOptions
import io.livekit.android.compose.local.RoomScope
import io.livekit.android.compose.state.rememberConnectionState
import io.livekit.android.compose.state.rememberTracks
import io.livekit.android.compose.types.TrackReference
import io.livekit.android.compose.ui.VideoTrackView
import io.livekit.android.room.participant.AudioTrackPublishDefaults
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoCodec
import io.livekit.android.room.track.VideoPreset169
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme
import kotlinx.coroutines.withTimeout

private const val PARS_CALL_VIDEO_MAX_BITRATE = 2_700_000
private const val PARS_CALL_VIDEO_MAX_FPS = 30

class CallActivity : ComponentActivity() {
    private var endingCall = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val serverUrl = intent.getStringExtra(EXTRA_SERVER_URL)
        val token = intent.getStringExtra(EXTRA_TOKEN)
        val roomName = intent.getStringExtra(EXTRA_ROOM_NAME)
        val authToken = intent.getStringExtra(EXTRA_AUTH_TOKEN)
        val invitationId = intent.getStringExtra(EXTRA_INVITATION_ID)
        if (
            serverUrl.isNullOrBlank() ||
            token.isNullOrBlank() ||
            roomName.isNullOrBlank() ||
            authToken.isNullOrBlank() ||
            invitationId.isNullOrBlank()
        ) {
            finish()
            return
        }

        try {
            CallForegroundService.start(
                context = this,
                serverUrl = serverUrl,
                token = token,
                roomName = roomName,
                authToken = authToken,
                invitationId = invitationId,
            )
        } catch (exception: Exception) {
            Log.e("ParsCall", "Foreground call service could not start; keeping the call screen open", exception)
            Toast.makeText(
                this,
                "سرویس پس‌زمینه شروع نشد؛ صفحه تماس باز می‌ماند. ${exception.message ?: ""}",
                Toast.LENGTH_LONG,
            ).show()
        }

        lifecycleScope.launch {
            while (true) {
                delay(30_000)
                if (isFinishing || isDestroyed) break
                runCatching { CallApi.heartbeat(authToken, invitationId) }
                    .onFailure { error ->
                        Log.w("ParsCall", "Call heartbeat failed; the lease may expire if connectivity stays unavailable.", error)
                    }
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    closeCall(authToken, invitationId)
                }
            },
        )

        setContent {
            ParsCallTheme {
                ActiveCallScreen(
                    serverUrl = serverUrl,
                    token = token,
                    roomName = roomName,
                    onLeave = { closeCall(authToken, invitationId) },
                    onError = { message ->
                        Log.e("ParsCall", "LiveKit call error: $message")
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    },
                )
            }
        }
    }

    private fun closeCall(authToken: String, invitationId: String) {
        if (endingCall) return
        endingCall = true
        runCatching { CallForegroundService.stop(this) }
            .onFailure { Log.w("ParsCall", "Could not stop the call notification service.", it) }
        lifecycleScope.launch {
            try {
                withTimeout(5_000) { CallApi.end(authToken, invitationId) }
            } catch (exception: Exception) {
                Log.w("ParsCall", "Server end-call request did not complete; stale-call cleanup will recover it.", exception)
            } finally {
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_SERVER_URL = "pars_call.server_url"
        const val EXTRA_TOKEN = "pars_call.token"
        const val EXTRA_ROOM_NAME = "pars_call.room_name"
        const val EXTRA_AUTH_TOKEN = "pars_call.auth_token"
        const val EXTRA_INVITATION_ID = "pars_call.invitation_id"
    }
}

@Composable
private fun ActiveCallScreen(
    serverUrl: String,
    token: String,
    roomName: String,
    onLeave: () -> Unit,
    onError: (String) -> Unit,
) {
    var microphoneEnabled by rememberSaveable { mutableStateOf(true) }
    var cameraEnabled by rememberSaveable { mutableStateOf(true) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var cameraPosition by remember { mutableStateOf(io.livekit.android.room.track.CameraPosition.FRONT) }

    val roomOptions = remember {
        RoomOptions(
            adaptiveStream = true,
            dynacast = true,
            audioTrackPublishDefaults = AudioTrackPublishDefaults(
                dtx = true,
                red = true,
            ),
            videoTrackCaptureDefaults = LocalVideoTrackOptions(
                captureParams = VideoPreset169.H1080.capture,
            ),
            videoTrackPublishDefaults = VideoTrackPublishDefaults(
                videoEncoding = VideoPreset169.H1080.encoding.copy(
                    maxBitrate = PARS_CALL_VIDEO_MAX_BITRATE,
                    maxFps = PARS_CALL_VIDEO_MAX_FPS,
                ),
                videoCodec = VideoCodec.H264.codecName,
                simulcast = true,
                simulcastLayers = listOf(VideoPreset169.H360, VideoPreset169.H720),
            ),
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ParsCallColors.bgBase,
    ) {
        RoomScope(
            url = serverUrl,
            token = token,
            audio = true,
            video = true,
            connect = true,
            roomOptions = roomOptions,
            onError = { _, exception ->
                val message = exception?.message ?: "خطا در اتصال به اتاق تماس"
                connectionError = message
                onError(message)
            },
        ) { room ->
            LaunchedEffect(microphoneEnabled) {
                room.localParticipant.setMicrophoneEnabled(microphoneEnabled)
            }
            LaunchedEffect(cameraEnabled) {
                room.localParticipant.setCameraEnabled(cameraEnabled)
            }

            val connectionState by rememberConnectionState()
            val connectionLabel = when (connectionState.name.uppercase()) {
                "CONNECTED" -> "تماس متصل است"
                "CONNECTING" -> "در حال اتصال به تماس…"
                "RECONNECTING" -> "ارتباط قطع شده؛ تلاش برای اتصال مجدد…"
                else -> "اتصال برقرار نشده است"
            }
            val connectionColor = if (connectionState.name.equals("CONNECTED", true)) {
                ParsCallColors.success
            } else {
                ParsCallColors.warning
            }

            LaunchedEffect(connectionState) {
                Log.i("ParsCall", "LiveKit connection state: ${connectionState.name}")
                if (connectionState.name.equals("CONNECTED", true)) connectionError = null
            }

            val trackReferences by rememberTracks(
                sources = listOf(Track.Source.CAMERA, Track.Source.SCREEN_SHARE),
                usePlaceholders = setOf(Track.Source.CAMERA),
                onlySubscribed = false,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ParsCallColors.bgBase)
                    .padding(14.dp),
            ) {
                Text(
                    text = "PARS CALL  •  $roomName",
                    color = ParsCallColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = connectionLabel,
                    color = connectionColor,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                connectionError?.let { message ->
                    Text(
                        text = "خطای اتصال: $message",
                        color = ParsCallColors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }

                if (trackReferences.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("در انتظار تصویر شرکت‌کنندگان…", color = ParsCallColors.textSecondary)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(trackReferences) { reference -> ParticipantVideoTile(reference) }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(
                        label = if (microphoneEnabled) "میکروفون روشن" else "میکروفون خاموش",
                        modifier = Modifier.weight(1f),
                        onClick = { microphoneEnabled = !microphoneEnabled },
                    )
                    ControlButton(
                        label = if (cameraEnabled) "دوربین روشن" else "دوربین خاموش",
                        modifier = Modifier.weight(1f),
                        onClick = { cameraEnabled = !cameraEnabled },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(
                        label = "تعویض دوربین",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val cameraTrack = room.localParticipant
                                .getTrackPublication(Track.Source.CAMERA)
                                ?.track as? LocalVideoTrack
                            if (cameraTrack != null) {
                                cameraPosition = cameraPosition.flippedForParsCall()
                                cameraTrack.switchCamera(position = cameraPosition)
                            }
                        },
                    )
                    Button(
                        onClick = onLeave,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = CircleShape,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB3261E),
                            contentColor = Color.White,
                        ),
                    ) { Text("قطع تماس") }
                }
            }
        }
    }
}

@Composable
private fun ParticipantVideoTile(reference: TrackReference) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(210.dp),
        shape = MaterialTheme.shapes.large,
        color = ParsCallColors.bgElevated,
    ) {
        VideoTrackView(trackReference = reference, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ControlButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.height(50.dp), shape = CircleShape) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun io.livekit.android.room.track.CameraPosition.flippedForParsCall() =
    if (this == io.livekit.android.room.track.CameraPosition.FRONT) {
        io.livekit.android.room.track.CameraPosition.BACK
    } else {
        io.livekit.android.room.track.CameraPosition.FRONT
    }
