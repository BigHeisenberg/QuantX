package com.heisenberg.quant.broker;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Broker 工厂配置。
 *
 * broker.type = mock / qmt / joinquant
 * mock：模拟盘（默认）
 * qmt：miniQMT 实盘
 * joinquant：掘金量化实盘
 */
@Configuration
public class BrokerConfig {

    @Value("${broker.type:mock}")
    private String type;

    @Value("${broker.mock.initial-cash:1000000}")
    private double initialCash;

    @Value("${broker.qmt.python-path:python}")
    private String qmtPythonPath;

    @Value("${broker.qmt.script:broker_qmt_bridge.py}")
    private String qmtScriptPath;

    @Value("${broker.joinquant.python-path:python}")
    private String jmPythonPath;

    @Value("${broker.joinquant.script:broker_jm_bridge.py}")
    private String jmScriptPath;

    @Bean
    public Broker broker() {
        switch (type.toLowerCase()) {
            case "qmt": {
                QmtBroker qmt = new QmtBroker(qmtPythonPath, qmtScriptPath);
                qmt.connect();
                return qmt;
            }
            case "joinquant": {
                JoinQuantBroker jm = new JoinQuantBroker(jmPythonPath, jmScriptPath);
                jm.connect();
                return jm;
            }
            default:
                return new MockBroker(java.math.BigDecimal.valueOf(initialCash));
        }
    }
}
