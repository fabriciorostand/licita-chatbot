package com.chatbot.licitai.configs.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ai.pncp-subagent")
public record PncpSubagentProperties(

        int maxToolCalls

) {
}
