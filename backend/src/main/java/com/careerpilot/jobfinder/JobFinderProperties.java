package com.careerpilot.jobfinder;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "careerpilot.jobfinder")
public class JobFinderProperties {

    private int cacheTtlMinutes = 180;
    private int sourceTimeoutMs = 6000;
    private int httpReadTimeoutMs = 15000;
    private int perBoardTimeoutMs = 18000;
    private int adapterTimeoutMs = 42000;
    private int overallRefreshTimeoutMs = 50000;
    private int maxConcurrency = 9;
    private int boardConcurrency = 6;
    private int arbeitnowMaxPages = 1;
    private int smartrecruitersIndiaMaxPages = 3;
    private boolean verifiedRegistryEnabled = true;
    private boolean greenhouseIncludeContent = true;
    private boolean himalayasEnabled = true;
    private int himalayasLimitPerQuery = 50;
    private boolean remotiveEnabled = true;
    private boolean jobicyEnabled = true;
    private boolean remoteokEnabled = true;
    private boolean arbeitnowEnabled = true;
    private List<String> greenhouseBoards = new ArrayList<>();
    private List<String> leverSites = new ArrayList<>();
    private List<String> ashbyBoards = new ArrayList<>();
    private List<String> smartrecruitersCompanies = new ArrayList<>();
    private Adzuna adzuna = new Adzuna();
    private Jooble jooble = new Jooble();

    public static class Jooble {
        private String apiKey = "";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public static class Adzuna {
        private String appId = "";
        private String appKey = "";

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getAppKey() {
            return appKey;
        }

        public void setAppKey(String appKey) {
            this.appKey = appKey;
        }

        public boolean isConfigured() {
            return appId != null && !appId.isBlank() && appKey != null && !appKey.isBlank();
        }
    }

    public int getCacheTtlMinutes() {
        return cacheTtlMinutes;
    }

    public void setCacheTtlMinutes(int cacheTtlMinutes) {
        this.cacheTtlMinutes = cacheTtlMinutes;
    }

    public int getSourceTimeoutMs() {
        return sourceTimeoutMs;
    }

    public void setSourceTimeoutMs(int sourceTimeoutMs) {
        this.sourceTimeoutMs = sourceTimeoutMs;
    }

    public boolean isRemotiveEnabled() {
        return remotiveEnabled;
    }

    public void setRemotiveEnabled(boolean remotiveEnabled) {
        this.remotiveEnabled = remotiveEnabled;
    }

    public boolean isJobicyEnabled() {
        return jobicyEnabled;
    }

    public void setJobicyEnabled(boolean jobicyEnabled) {
        this.jobicyEnabled = jobicyEnabled;
    }

    public boolean isRemoteokEnabled() {
        return remoteokEnabled;
    }

    public void setRemoteokEnabled(boolean remoteokEnabled) {
        this.remoteokEnabled = remoteokEnabled;
    }

    public boolean isArbeitnowEnabled() {
        return arbeitnowEnabled;
    }

    public void setArbeitnowEnabled(boolean arbeitnowEnabled) {
        this.arbeitnowEnabled = arbeitnowEnabled;
    }

    public List<String> getGreenhouseBoards() {
        return greenhouseBoards;
    }

    public void setGreenhouseBoards(List<String> greenhouseBoards) {
        this.greenhouseBoards = greenhouseBoards;
    }

    public List<String> getLeverSites() {
        return leverSites;
    }

    public void setLeverSites(List<String> leverSites) {
        this.leverSites = leverSites;
    }

    public int getMaxConcurrency() {
        return maxConcurrency;
    }

    public void setMaxConcurrency(int maxConcurrency) {
        this.maxConcurrency = maxConcurrency;
    }

    public int getArbeitnowMaxPages() {
        return arbeitnowMaxPages;
    }

    public void setArbeitnowMaxPages(int arbeitnowMaxPages) {
        this.arbeitnowMaxPages = arbeitnowMaxPages;
    }

    public List<String> getAshbyBoards() {
        return ashbyBoards;
    }

    public void setAshbyBoards(List<String> ashbyBoards) {
        this.ashbyBoards = ashbyBoards;
    }

    public List<String> getSmartrecruitersCompanies() {
        return smartrecruitersCompanies;
    }

    public void setSmartrecruitersCompanies(List<String> smartrecruitersCompanies) {
        this.smartrecruitersCompanies = smartrecruitersCompanies;
    }

    public Adzuna getAdzuna() {
        return adzuna;
    }

    public void setAdzuna(Adzuna adzuna) {
        this.adzuna = adzuna;
    }

    public int getHttpReadTimeoutMs() {
        return httpReadTimeoutMs;
    }

    public void setHttpReadTimeoutMs(int httpReadTimeoutMs) {
        this.httpReadTimeoutMs = httpReadTimeoutMs;
    }

    public int getPerBoardTimeoutMs() {
        return perBoardTimeoutMs;
    }

    public void setPerBoardTimeoutMs(int perBoardTimeoutMs) {
        this.perBoardTimeoutMs = perBoardTimeoutMs;
    }

    public int getAdapterTimeoutMs() {
        return adapterTimeoutMs;
    }

    public void setAdapterTimeoutMs(int adapterTimeoutMs) {
        this.adapterTimeoutMs = adapterTimeoutMs;
    }

    public int getOverallRefreshTimeoutMs() {
        return overallRefreshTimeoutMs;
    }

    public void setOverallRefreshTimeoutMs(int overallRefreshTimeoutMs) {
        this.overallRefreshTimeoutMs = overallRefreshTimeoutMs;
    }

    public int getBoardConcurrency() {
        return boardConcurrency;
    }

    public void setBoardConcurrency(int boardConcurrency) {
        this.boardConcurrency = boardConcurrency;
    }

    public int getSmartrecruitersIndiaMaxPages() {
        return smartrecruitersIndiaMaxPages;
    }

    public void setSmartrecruitersIndiaMaxPages(int smartrecruitersIndiaMaxPages) {
        this.smartrecruitersIndiaMaxPages = smartrecruitersIndiaMaxPages;
    }

    public boolean isVerifiedRegistryEnabled() {
        return verifiedRegistryEnabled;
    }

    public boolean isGreenhouseIncludeContent() {
        return greenhouseIncludeContent;
    }

    public void setGreenhouseIncludeContent(boolean greenhouseIncludeContent) {
        this.greenhouseIncludeContent = greenhouseIncludeContent;
    }

    public void setVerifiedRegistryEnabled(boolean verifiedRegistryEnabled) {
        this.verifiedRegistryEnabled = verifiedRegistryEnabled;
    }

    public boolean isHimalayasEnabled() {
        return himalayasEnabled;
    }

    public void setHimalayasEnabled(boolean himalayasEnabled) {
        this.himalayasEnabled = himalayasEnabled;
    }

    public int getHimalayasLimitPerQuery() {
        return himalayasLimitPerQuery;
    }

    public void setHimalayasLimitPerQuery(int himalayasLimitPerQuery) {
        this.himalayasLimitPerQuery = himalayasLimitPerQuery;
    }

    public Jooble getJooble() {
        return jooble;
    }

    public void setJooble(Jooble jooble) {
        this.jooble = jooble;
    }
}
