package com.smartvault.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartvault.security")
public class SecurityProperties {

    private int loginMaxAttempts = 5;
    private int loginLockoutMinutes = 15;
    private boolean cookieSecure = false;
    private boolean openapiEnabled = false;

    public int getLoginMaxAttempts() {
        return loginMaxAttempts;
    }

    public void setLoginMaxAttempts(int loginMaxAttempts) {
        this.loginMaxAttempts = loginMaxAttempts;
    }

    public int getLoginLockoutMinutes() {
        return loginLockoutMinutes;
    }

    public void setLoginLockoutMinutes(int loginLockoutMinutes) {
        this.loginLockoutMinutes = loginLockoutMinutes;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public boolean isOpenapiEnabled() {
        return openapiEnabled;
    }

    public void setOpenapiEnabled(boolean openapiEnabled) {
        this.openapiEnabled = openapiEnabled;
    }
}
