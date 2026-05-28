package com.example.wsdemo.router;

import com.example.wsdemo.common.RouteResponse;
import com.example.wsdemo.common.Sharding;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RouteController {

    private static final Logger log = LoggerFactory.getLogger(RouteController.class);

    private final int serverCount;
    private final String baseHost;
    private final int basePort;

    public RouteController(
            @Value("${wsdemo.servers.count}") int serverCount,
            @Value("${wsdemo.servers.base-host}") String baseHost,
            @Value("${wsdemo.servers.base-port}") int basePort) {
        this.serverCount = serverCount;
        this.baseHost = baseHost;
        this.basePort = basePort;
    }

    @GetMapping("/route")
    public ResponseEntity<RouteResponse> route(@RequestParam(required = false) String userId) {
        if (userId == null || userId.isBlank()) {
            log.warn("ROUTE rejected: missing or blank userId");
            return ResponseEntity.badRequest().build();
        }
        int idx = Sharding.serverIndex(userId, serverCount);
        String serverId = "server" + (idx + 1);
        String serverUrl = "ws://" + baseHost + ":" + (basePort + idx) + "/ws?userId=" + userId;
        log.info("ROUTE userId={} -> {} ({})", userId, serverId, serverUrl);
        return ResponseEntity.ok(new RouteResponse(userId, serverId, serverUrl));
    }
}
