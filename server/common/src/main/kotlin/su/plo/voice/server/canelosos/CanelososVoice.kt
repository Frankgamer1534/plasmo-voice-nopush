package su.plo.voice.server.canelosos

import su.plo.slib.api.chat.component.McTextComponent
import su.plo.voice.api.event.EventSubscribe
import su.plo.voice.api.server.PlasmoVoiceServer
import su.plo.voice.api.server.audio.capture.ServerActivation
import su.plo.voice.api.server.audio.line.ServerSourceLine
import su.plo.voice.api.server.audio.source.ServerBroadcastSource
import su.plo.voice.api.server.event.audio.capture.PlayerServerActivationEndEvent
import su.plo.voice.api.server.event.audio.capture.PlayerServerActivationEvent
import su.plo.voice.api.server.event.connection.UdpClientDisconnectedEvent
import su.plo.voice.api.server.player.VoicePlayer
import su.plo.voice.api.server.player.VoiceServerPlayer
import su.plo.voice.proto.data.audio.capture.VoiceActivation
import su.plo.voice.server.command.Permission
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Predicate

/**
 * Canelosos Voice:
 * - /vbroadcast: el jugador marcado se escucha en todo el servidor, sin importar la distancia o el mundo.
 * - /vvc: activa o desactiva la voz para todos (los OP y los jugadores en broadcast pueden seguir hablando).
 */
class CanelososVoice(private val voiceServer: PlasmoVoiceServer) {

    private val sources: MutableMap<UUID, ServerBroadcastSource> = ConcurrentHashMap()
    private var sourceLine: ServerSourceLine? = null

    /**
     * Se llama al cargar o recargar la config, después de registrar la proximidad.
     */
    fun register() {
        sources.values.forEach { it.remove() }
        sources.clear()
        sourceLine?.let { voiceServer.sourceLineManager.unregister(it) }

        sourceLine = voiceServer.sourceLineManager.createBuilder(
            voiceServer,
            SOURCE_LINE_NAME,
            "pv.activation.canelosos_broadcast",
            "plasmovoice:textures/icons/speaker.png",
            2
        ).build()
    }

    fun setBroadcasting(playerId: UUID, enabled: Boolean) {
        if (enabled) {
            broadcasters.add(playerId)
        } else {
            broadcasters.remove(playerId)
            sources.remove(playerId)?.remove()
        }
    }

    fun setVoiceChatEnabled(enabled: Boolean) {
        voiceChatEnabled = enabled

        val message = if (enabled) {
            "§aEl chat de voz fue activado para todos."
        } else {
            "§cEl chat de voz fue desactivado. Solo los administradores pueden hablar."
        }

        voiceServer.playerManager.players.forEach {
            it.instance.sendMessage(McTextComponent.literal(message))
        }
    }

    @EventSubscribe
    fun onActivation(event: PlayerServerActivationEvent) {
        if (event.activation.id != VoiceActivation.PROXIMITY_ID) return
        val player = event.player as? VoiceServerPlayer ?: return
        if (player.instance.uuid !in broadcasters) return

        val source = getSource(player) ?: return
        source.sendAudioFrame(event.packet.data, event.packet.sequenceNumber)
        event.result = ServerActivation.Result.HANDLED
    }

    @EventSubscribe
    fun onActivationEnd(event: PlayerServerActivationEndEvent) {
        if (event.activation.id != VoiceActivation.PROXIMITY_ID) return
        val player = event.player as? VoiceServerPlayer ?: return
        if (player.instance.uuid !in broadcasters) return

        val source = getSource(player) ?: return
        source.sendAudioEnd(event.packet.sequenceNumber)
        event.result = ServerActivation.Result.HANDLED
    }

    @EventSubscribe
    fun onClientDisconnected(event: UdpClientDisconnectedEvent) {
        sources.remove(event.connection.player.instance.uuid)?.remove()
    }

    private fun getSource(player: VoiceServerPlayer): ServerBroadcastSource? {
        val line = sourceLine ?: return null
        val playerId = player.instance.uuid

        return sources.getOrPut(playerId) {
            line.createBroadcastSource(false).apply {
                sender = player
                setName(player.instance.name)
                // el que habla no se escucha a sí mismo
                addFilter(Predicate<VoicePlayer> { it.instance.uuid != playerId })
            }
        }
    }

    companion object {

        const val SOURCE_LINE_NAME = "canelosos_broadcast"

        @JvmStatic
        val broadcasters: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

        @JvmStatic
        @Volatile
        var voiceChatEnabled: Boolean = true
            private set

        /**
         * Si /vvc está apagado, solo pueden hablar los OP (pv.vvc.bypass) y los jugadores en broadcast.
         */
        @JvmStatic
        fun canSpeak(player: VoicePlayer): Boolean =
            voiceChatEnabled ||
                    player.instance.uuid in broadcasters ||
                    player.instance.hasPermission(Permission.VVC_BYPASS.key)
    }
}
