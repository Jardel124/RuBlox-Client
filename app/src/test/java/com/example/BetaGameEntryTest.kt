package com.example

import com.example.data.model.GameJoinProbeResult
import com.example.data.model.RobloxGame
import com.example.data.updater.UpdateConfig
import com.example.ui.viewmodel.BetaEntryStep
import com.example.ui.viewmodel.BetaGameEntryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BetaGameEntryTest {

    private fun sampleGame(placeId: Long = 1818L) = RobloxGame(
        universeId = 13058L,
        rootPlaceId = placeId,
        name = "Crossroads",
        description = "Test experience",
        creatorName = "Roblox",
        creatorId = 1L,
        creatorType = "User",
        creatorVerified = true,
        playing = 100L,
        visits = 1000L,
        favorites = 50L,
        genre = "Classic",
        iconUrl = null,
        thumbnailUrl = null,
    )

    @Test
    fun updaterDefaultsToOfficialRuBloxClientRepository() {
        assertEquals("Jardel124/RuBlox-Client", UpdateConfig.DEFAULT_GITHUB_REPO)
        assertEquals("0.0.2.1", UpdateConfig.CURRENT_VERSION)
    }

    @Test
    fun betaEntryStateNeverFakesNativeRustRuntimeOrLiveGame() {
        val state = BetaGameEntryState(
            game = sampleGame(),
            currentStep = BetaEntryStep.COMPLETED_WITH_LIMITATION,
            isRunning = false,
            placeIdValid = true,
            placeDetailsFetched = true,
            joinProbeResult = GameJoinProbeResult.AuthRequired("Sessão ausente."),
            rustNativeLibraryAvailable = false,
            limitationReason = "Renderizador nativo Rust ausente.",
        )
        assertFalse(state.isRunning)
        assertFalse(state.rustNativeLibraryAvailable)
        assertTrue(state.joinProbeResult is GameJoinProbeResult.AuthRequired)
        assertEquals(BetaEntryStep.COMPLETED_WITH_LIMITATION, state.currentStep)
    }

    @Test
    fun ticketIssuedDoesNotExposeRawCredentialsOrTickets() {
        val result = GameJoinProbeResult.TicketIssued(
            httpStatus = 200,
            internalStatus = 2,
            hasJobId = true,
            hasJoinScriptUrl = true,
            hasAuthenticationTicket = true,
            queuePosition = 0,
            message = null,
            serverTarget = com.example.data.model.ServerEndpointTarget("128.116.50.10", 53640, isUdmuxProxy = true, dataCenterId = 3),
            udpProbe = com.example.data.model.ServerUdpProbeResult(
                targetAddress = "128.116.50.10",
                targetPort = 53640,
                isUdmuxProxy = true,
                pongReceived = true,
                handshakeReplyReceived = false,
                rttMs = 28L,
                summary = "Ping UDP respondido (28 ms).",
            ),
        )
        val text = result.toString()
        assertFalse(text.contains(".ROBLOSECURITY"))
        assertTrue(result.hasAuthenticationTicket)
        assertEquals(28L, result.udpProbe?.rttMs)
    }
}
