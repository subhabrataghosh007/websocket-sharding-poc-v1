package com.example.wsdemo.router;

import com.example.wsdemo.common.Sharding;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "wsdemo.servers.count=3",
    "wsdemo.servers.base-host=localhost",
    "wsdemo.servers.base-port=8081"
})
class RouteControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void returnsAssignedServerForUser() throws Exception {
        String userId = "alice";
        int expectedIdx = Sharding.serverIndex(userId, 3);
        String expectedServerId = "server" + (expectedIdx + 1);
        int expectedPort = 8081 + expectedIdx;
        String expectedUrl = "ws://localhost:" + expectedPort + "/ws?userId=" + userId;

        mockMvc.perform(get("/route").param("userId", userId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(userId))
            .andExpect(jsonPath("$.serverId").value(expectedServerId))
            .andExpect(jsonPath("$.serverUrl").value(expectedUrl));
    }

    @Test
    void missingUserIdReturns400() throws Exception {
        mockMvc.perform(get("/route"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void blankUserIdReturns400() throws Exception {
        mockMvc.perform(get("/route").param("userId", "  "))
            .andExpect(status().isBadRequest());
    }
}
