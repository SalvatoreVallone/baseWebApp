package com.basewebapp.web.rest.vm;

import jakarta.validation.constraints.NotBlank;

/**
 * View Model object for storing the user's key and password.
 */
public class KeyAndPasswordVM {

    // Senza chiave la ricerca troverebbe gli utenti che non hanno chiesto il reset.
    @NotBlank
    private String key;

    private String newPassword;

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
