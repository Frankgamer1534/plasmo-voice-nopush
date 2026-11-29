package su.plo.voice.server.command

import com.mojang.brigadier.arguments.StringArgumentType
import dev.apehum.mcdsl.command.literalCommand
import su.plo.slib.api.chat.component.McTextComponent
import su.plo.slib.api.command.brigadier.McBrigadierSource
import su.plo.slib.api.server.command.brigadier.McArgumentTypes
import su.plo.voice.server.canelosos.CanelososVoice

private fun parseOnOff(value: String): Boolean? =
    when (value.lowercase()) {
        "on", "true", "si", "sí", "1" -> true
        "off", "false", "no", "0" -> false
        else -> null
    }

/**
 * /vbroadcast <jugador> <on|off>
 * Todos los que estén en el servidor escuchan a ese jugador.
 */
fun voiceBroadcastCommand(canelosos: () -> CanelososVoice) =
    literalCommand<McBrigadierSource>("vbroadcast") {
        requires { it.source.hasPermission(Permission.BROADCAST) }

        val targets by argument("jugador", McArgumentTypes.players())
        val state by argument("on_off", StringArgumentType.word())

        executes {
            val enabled = parseOnOff(state) ?: run {
                source.sendFeedback(McTextComponent.literal("§cUso: /vbroadcast <jugador> <on|off>"))
                return@executes
            }

            val players = targets.resolve(this.source)
            if (players.isEmpty()) {
                source.sendFeedback(McTextComponent.translatable("pv.error.player_not_found"))
                return@executes
            }

            players.forEach { player ->
                canelosos().setBroadcasting(player.uuid, enabled)

                if (enabled) {
                    source.sendFeedback(McTextComponent.literal("§aAhora todo el servidor escucha a ${player.name}."))
                    player.sendMessage(McTextComponent.literal("§aAhora todo el servidor te escucha."))
                } else {
                    source.sendFeedback(McTextComponent.literal("§e${player.name} volvió a hablar solo por proximidad."))
                    player.sendMessage(McTextComponent.literal("§eYa no te escucha todo el servidor."))
                }
            }
        }
    }

/**
 * /vvc <on|off>
 * Activa o desactiva poder hablar en todo el servidor (los OP pueden hablar siempre).
 */
fun voiceChatToggleCommand(canelosos: () -> CanelososVoice) =
    literalCommand<McBrigadierSource>("vvc") {
        requires { it.source.hasPermission(Permission.VVC) }

        val state by argument("on_off", StringArgumentType.word())

        executes {
            val enabled = parseOnOff(state) ?: run {
                source.sendFeedback(McTextComponent.literal("§cUso: /vvc <on|off>"))
                return@executes
            }

            if (CanelososVoice.voiceChatEnabled == enabled) {
                source.sendFeedback(
                    McTextComponent.literal(
                        if (enabled) "§eEl chat de voz ya estaba activado." else "§eEl chat de voz ya estaba desactivado."
                    )
                )
                return@executes
            }

            canelosos().setVoiceChatEnabled(enabled)
        }
    }
