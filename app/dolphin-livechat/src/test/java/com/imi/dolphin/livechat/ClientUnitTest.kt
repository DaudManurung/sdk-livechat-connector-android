package com.imi.dolphin.livechat

import com.imi.dolphin.livechat.client.HttpClient
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*
import org.mockito.kotlin.whenever

class ClientUnitTest {
    @Test
    fun `httpClient_ping should return expected response`() {
        // Arrange: Create a real instance of HttpClient with a dummy URL
        val httpClient = spy(HttpClient("https://venom.3dolphins.ai:9443/dolphin/apiv1/graph"))

        // Define expected response
        val expectedResponse = "{\"status\":\"ok\"}"

        // Act: Call the method
        val response = httpClient.get("/ping")

        // Print response
        println("API Response: $response.message")

        // Assert: Verify that the response matches expected output
        assertEquals(expectedResponse, response)

        // Verify that get("/ping") was actually called once
        verify(httpClient).get("/ping")
    }
}
