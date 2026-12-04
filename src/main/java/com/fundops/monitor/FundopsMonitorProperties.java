package com.fundops.monitor;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 监控受控查询配置（凭据仅存服务端，不下发浏览器）
 */
@ConfigurationProperties(prefix = "fundops.monitor")
public class FundopsMonitorProperties {

    /** Prometheus 内部访问地址 */
    private String prometheusUrl = "http://localhost:9090";

    /** Prometheus 查询超时（秒） */
    private int prometheusTimeoutSec = 5;

    /** Alertmanager 内部访问地址 */
    private String alertmanagerUrl = "http://localhost:9093";

    /** Alertmanager 查询超时（秒） */
    private int alertmanagerTimeoutSec = 4;

    /** RabbitMQ Management HTTP API 连接信息 */
    private RabbitMgmt rabbitmqMgmt = new RabbitMgmt();

    public String getPrometheusUrl() {
        return prometheusUrl;
    }

    public void setPrometheusUrl(String prometheusUrl) {
        this.prometheusUrl = prometheusUrl;
    }

    public int getPrometheusTimeoutSec() {
        return prometheusTimeoutSec;
    }

    public void setPrometheusTimeoutSec(int prometheusTimeoutSec) {
        this.prometheusTimeoutSec = prometheusTimeoutSec;
    }

    public String getAlertmanagerUrl() {
        return alertmanagerUrl;
    }

    public void setAlertmanagerUrl(String alertmanagerUrl) {
        this.alertmanagerUrl = alertmanagerUrl;
    }

    public int getAlertmanagerTimeoutSec() {
        return alertmanagerTimeoutSec;
    }

    public void setAlertmanagerTimeoutSec(int alertmanagerTimeoutSec) {
        this.alertmanagerTimeoutSec = alertmanagerTimeoutSec;
    }

    public RabbitMgmt getRabbitmqMgmt() {
        return rabbitmqMgmt;
    }

    public void setRabbitmqMgmt(RabbitMgmt rabbitmqMgmt) {
        this.rabbitmqMgmt = rabbitmqMgmt;
    }

    public static class RabbitMgmt {
        private String url = "http://localhost:15672";
        private String username;
        private String password;
        private int timeoutSec = 4;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public int getTimeoutSec() {
            return timeoutSec;
        }

        public void setTimeoutSec(int timeoutSec) {
            this.timeoutSec = timeoutSec;
        }
    }
}
