package com.project.back_end.DTO;

import com.fasterxml.jackson.annotation.JsonAlias;

public class Login {

    // 1. The user's identifier: email for Doctor/Patient, username for Admin.
    //    @JsonAlias lets the request body send "identifier", "email" or "username".
    @JsonAlias({"email", "username"})
    private String identifier;

    // 2. The password entered by the user.
    private String password;

    // 3. No explicit constructor: Java's default constructor is used,
    //    which Spring/Jackson need to build this object from a @RequestBody.

    // 4. Getters and setters
    public String getIdentifier() {
        return identifier;
    }

    public void setIdentifier(String identifier) {
        this.identifier = identifier;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}