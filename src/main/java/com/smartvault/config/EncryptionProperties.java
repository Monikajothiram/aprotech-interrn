package com.smartvault.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartvault.encryption")
public class EncryptionProperties {

    private String masterKey = "";
    private String masterKeyVersion = "v1";
    private String previousMasterKeys = "";

    public String getMasterKey() {
        return masterKey;
    }

    public void setMasterKey(String masterKey) {
        this.masterKey = masterKey;
    }

    public String getMasterKeyVersion() {
        return masterKeyVersion;
    }

    public void setMasterKeyVersion(String masterKeyVersion) {
        this.masterKeyVersion = masterKeyVersion;
    }

    public String getPreviousMasterKeys() {
        return previousMasterKeys;
    }

    public void setPreviousMasterKeys(String previousMasterKeys) {
        this.previousMasterKeys = previousMasterKeys;
    }
}
