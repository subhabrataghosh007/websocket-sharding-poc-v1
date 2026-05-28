package com.example.wsdemo.client;

import com.example.wsdemo.common.OutboundMessage;
import com.example.wsdemo.common.RouteResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

public class CliClient {

    public static void main(String[] args) throws Exception {
        Map<String, String> opts = parseArgs(args);
        String user = opts.get("user");
        if (user == null || user.isBlank()) {
            System.err.println("Usage: --user <id> [--router http://localhost:8080]");
            System.exit(1);
        }
        String routerUrl = opts.getOrDefault("router", "http://localhost:8080");

        RestTemplate rest = new RestTemplate();
        RouteResponse route = rest.getForObject(
                routerUrl + "/route?userId=" + user, RouteResponse.class);
        if (route == null) {
            System.err.println("Router returned no body");
            System.exit(2);
        }
        System.out.println("[router assigned " + route.serverId() + " -> " + route.serverUrl() + "]");

        StandardWebSocketClient wsClient = new StandardWebSocketClient();
        WebSocketSession session = wsClient.execute(
                new ClientWsHandler(), route.serverUrl()).get();
        System.out.println("[connected as " + user + "]");
        System.out.println("Type messages as: <recipientUserId> <text...>  (or 'quit')");
        System.out.print("> ");

        ObjectMapper mapper = new ObjectMapper();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in))) {
            String line;
            while ((line = in.readLine()) != null) {
                if ("quit".equalsIgnoreCase(line.trim())) break;
                int sp = line.indexOf(' ');
                if (sp <= 0) {
                    System.out.println("[bad input - use: <recipient> <message>]");
                    System.out.print("> ");
                    continue;
                }
                String to = line.substring(0, sp).trim();
                String body = line.substring(sp + 1);
                OutboundMessage out = new OutboundMessage(to, body);
                session.sendMessage(new TextMessage(mapper.writeValueAsString(out)));
                System.out.print("> ");
            }
        }
        session.close();
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> opts = new HashMap<>();
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].startsWith("--")) {
                opts.put(args[i].substring(2), args[i + 1]);
                i++;
            }
        }
        return opts;
    }
}
