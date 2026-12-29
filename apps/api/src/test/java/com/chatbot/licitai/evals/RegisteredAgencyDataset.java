package com.chatbot.licitai.evals;

import java.util.List;
import java.util.Map;

record RegisteredAgencyDataset(

        Map<String, List<String>> registeredNames,
        List<RegisteredAgencyCase> cases

) {

    record RegisteredAgencyCase(String agency, String city, List<String> expected) {

        boolean isRegistered() {
            return !expected.isEmpty();
        }

        boolean isRight(List<String> chosen) {
            return chosen.isEmpty() ? expected.isEmpty() : expected.containsAll(chosen);
        }

    }

}
