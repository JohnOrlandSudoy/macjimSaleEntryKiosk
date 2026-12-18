package com.macjim.saleskiosk.data.api.dto;

public final class LoginRequest {

    public String username;
    public String password;

    public LoginRequest() {
    }

    public LoginRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }
}