package com.intuit.agent.config;

import com.intuit.agent.agent.MessageAnalyzerAgent;
import com.intuit.agent.agent.RouterAgent;
import com.intuit.agent.agent.StopCancelAgent;
import com.intuit.agent.agent.SummaryAgent;
import com.intuit.agent.tools.PatientTools;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

    @Bean
    public RouterAgent routerAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(RouterAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .build();
    }

    @Bean
    public MessageAnalyzerAgent messageAnalyzerAgent(ChatLanguageModel chatLanguageModel,
                                                      PatientTools patientTools) {
        return AiServices.builder(MessageAnalyzerAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .tools(patientTools)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public StopCancelAgent stopCancelAgent(ChatLanguageModel chatLanguageModel,
                                            PatientTools patientTools) {
        return AiServices.builder(StopCancelAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .tools(patientTools)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public SummaryAgent summaryAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(SummaryAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .build();
    }
}
