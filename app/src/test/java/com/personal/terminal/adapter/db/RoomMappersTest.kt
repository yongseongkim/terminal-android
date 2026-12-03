package com.personal.terminal.adapter.db

import com.personal.terminal.adapter.db.RoomMappers.toDomain
import com.personal.terminal.adapter.db.RoomMappers.toRow
import com.personal.terminal.domain.input.TmuxInputEncoder
import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.HostAddress
import com.personal.terminal.domain.model.HostAuth
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.Port
import com.personal.terminal.domain.model.TmuxSessionName
import com.personal.terminal.domain.model.TmuxStartup
import com.personal.terminal.domain.model.Username
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RoomMappersTest {

    @Test
    fun hostProfileRoundTripsThroughRoomRowWithoutDataLoss() {
        val original = HostProfile(
            id = "host-1",
            label = "Dev Server",
            address = HostAddress("192.168.1.50"),
            port = Port(2222),
            username = Username("dev"),
            groupName = "Home",
            auth = HostAuth.SavedIdentity("id-ed25519"),
            tmuxStartup = TmuxStartup.AutoAttach(TmuxSessionName.fromRaw("work")),
            tmuxPrefixOverride = KeyChord.Ctrl("X"),
            themeId = "tokyo_night",
            lastConnectedAt = 123456L,
        )

        val restored = original.toRow().toDomain()
        assertEquals(original, restored)
    }

    @Test
    fun allDefaultExtraKeyButtonsRoundTripThroughRoomRows() {
        val defaults = TmuxInputEncoder.defaultExtraKeys()
        val restored = defaults.map { button ->
            val mapped = button.toRow().toDomain()
            assertNotNull("Failed to round-trip button ${button.id}", mapped)
            mapped!!
        }
        assertEquals(defaults, restored)
    }

    @Test
    fun commandSnippetsRoundTripThroughRoomRows() {
        val defaults = CommandSnippet.defaultSnippets()
        val restored = defaults.map { it.toRow().toDomain() }
        assertEquals(defaults, restored)
    }
}
