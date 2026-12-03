package com.personal.terminal.adapter.db

import com.personal.terminal.domain.model.AuthKind
import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HostAddress
import com.personal.terminal.domain.model.HostAuth
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.IdentitySummary
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.Port
import com.personal.terminal.domain.model.TmuxSessionName
import com.personal.terminal.domain.model.TmuxStartup
import com.personal.terminal.domain.model.Username

/**
 * Room 엔티티 행과 도메인 모델 사이의 변환을 한곳에 모은다.
 */
internal object RoomMappers {

    fun HostRow.toDomain(): HostProfile? {
        val address = HostAddress.parse(hostname).getOrNull() ?: return null
        val user = Username.parse(username).getOrNull() ?: return null
        val portObj = Port.of(port).getOrDefault(Port.DEFAULT)
        val startup = when (tmuxMode) {
            "NONE" -> TmuxStartup.None
            "CUSTOM_COMMAND" -> startupCommand?.let { TmuxStartup.custom(it).getOrNull() } ?: TmuxStartup.None
            else -> TmuxStartup.AutoAttach(TmuxSessionName.fromRaw(tmuxSessionName))
        }
        return HostProfile(
            id = id,
            label = label,
            address = address,
            port = portObj,
            username = user,
            groupName = groupName,
            auth = identityId?.let { HostAuth.SavedIdentity(it) } ?: HostAuth.AskOnConnect,
            tmuxStartup = startup,
            tmuxPrefixOverride = tmuxPrefixOverride?.let { KeyChord.parse(it).getOrNull() },
            themeId = themeId,
            lastConnectedAt = lastConnectedAt,
        )
    }

    fun HostProfile.toRow(): HostRow {
        val (mode, sessionName, customCmd) = when (val s = tmuxStartup) {
            TmuxStartup.None -> Triple("NONE", TmuxSessionName.DEFAULT.value, null)
            is TmuxStartup.AutoAttach -> Triple("AUTO_ATTACH", s.sessionName.value, null)
            is TmuxStartup.CustomCommand -> Triple("CUSTOM_COMMAND", TmuxSessionName.DEFAULT.value, s.command)
        }
        return HostRow(
            id = id,
            label = label,
            hostname = address.value,
            port = port.value,
            username = username.value,
            groupName = groupName,
            identityId = (auth as? HostAuth.SavedIdentity)?.identityId,
            tmuxMode = mode,
            tmuxSessionName = sessionName,
            startupCommand = customCmd,
            tmuxPrefixOverride = tmuxPrefixOverride?.toSpec(),
            themeId = themeId,
            lastConnectedAt = lastConnectedAt,
        )
    }

    fun IdentityRow.toSummary(): IdentitySummary = IdentitySummary(
        id = id,
        label = label,
        kind = runCatching { AuthKind.valueOf(type) }.getOrDefault(AuthKind.SSH_KEY),
        keyAlgorithm = keyAlgorithm,
        publicKey = publicKey,
        fingerprint = fingerprint,
        createdAt = createdAt,
    )

    fun KnownHostRow.toDomain(): KnownHostRecord = KnownHostRecord(
        hostPortKey = hostPortKey,
        keyAlgorithm = keyAlgorithm,
        fingerprintSha256 = fingerprintSha256,
        publicKeyBase64 = publicKeyBase64,
        trustedAt = trustedAt,
    )

    fun KnownHostRecord.toRow(): KnownHostRow = KnownHostRow(
        hostPortKey = hostPortKey,
        keyAlgorithm = keyAlgorithm,
        fingerprintSha256 = fingerprintSha256,
        publicKeyBase64 = publicKeyBase64,
        trustedAt = trustedAt,
    )

    fun ExtraKeyRow.toDomain(): ExtraKeyButton? {
        val action: ExtraKeyAction = when (actionType) {
            "MODIFIER_CTRL" -> ExtraKeyAction.ModifierCtrl
            "MODIFIER_ALT" -> ExtraKeyAction.ModifierAlt
            "PREFIX_ONLY" -> ExtraKeyAction.TmuxPrefix
            "WINDOW_JUMP_PICKER" -> ExtraKeyAction.WindowJumpPicker
            "TMUX_MACRO" -> ExtraKeyAction.TmuxMacro(KeyChord.parse(payload).getOrNull() ?: return null)
            "RAW_KEY", "CHORD" -> ExtraKeyAction.Chord(KeyChord.parse(payload).getOrNull() ?: return null)
            "LITERAL_TEXT" -> ExtraKeyAction.LiteralText(payload)
            else -> return null
        }
        return ExtraKeyButton(
            id = id,
            label = label,
            action = action,
            orderIndex = orderIndex,
            enabled = enabled,
        )
    }

    fun ExtraKeyButton.toRow(): ExtraKeyRow {
        val (typeName, payload) = when (val a = action) {
            ExtraKeyAction.ModifierCtrl -> "MODIFIER_CTRL" to ""
            ExtraKeyAction.ModifierAlt -> "MODIFIER_ALT" to ""
            ExtraKeyAction.TmuxPrefix -> "PREFIX_ONLY" to ""
            ExtraKeyAction.WindowJumpPicker -> "WINDOW_JUMP_PICKER" to ""
            is ExtraKeyAction.TmuxMacro -> "TMUX_MACRO" to a.key.toSpec()
            is ExtraKeyAction.Chord -> "CHORD" to a.chord.toSpec()
            is ExtraKeyAction.LiteralText -> "LITERAL_TEXT" to a.text
        }
        return ExtraKeyRow(
            id = id,
            // Room 스키마의 barMode 컬럼을 유지하면서 현재 단축키 구성 버전(UNIFIED_V2)을 기록한다.
            barMode = CURRENT_BAR_MODE_MARKER,
            label = label,
            actionType = typeName,
            payload = payload,
            orderIndex = orderIndex,
            enabled = enabled,
        )
    }

    fun SnippetRow.toDomain(): CommandSnippet = CommandSnippet(
        id = id,
        label = label,
        command = command,
        tag = tag,
        appendNewline = appendNewline,
        updatedAt = updatedAt,
    )

    fun CommandSnippet.toRow(): SnippetRow = SnippetRow(
        id = id,
        label = label,
        command = command,
        tag = tag,
        appendNewline = appendNewline,
        updatedAt = updatedAt,
    )

    internal const val CURRENT_BAR_MODE_MARKER = "UNIFIED_V2"
    internal const val PREV_UNIFIED_MARKER = "UNIFIED"
}
