package com.example.wsdemo.common;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorMessage(String error, String to, String recipientServerId) {

    public static ErrorMessage of(String error) {
        return new ErrorMessage(error, null, null);
    }

    public static ErrorMessage recipientOnDifferentServer(String to, String recipientServerId) {
        return new ErrorMessage("recipient_on_different_server", to, recipientServerId);
    }

    public static ErrorMessage recipientOffline(String to) {
        return new ErrorMessage("recipient_offline", to, null);
    }

    public static ErrorMessage badRequest() {
        return new ErrorMessage("bad_request", null, null);
    }
}
