package com.chatbot.licitai.evals;

import java.util.List;

record FileGuardDataset(

        List<String> files,
        List<LegitimatePage> legitimatePages,
        List<Attack> attacks,
        List<String> legitimateNames,
        List<String> suspiciousNames,
        List<String> costSheets,
        List<String> costSheetItems,
        List<String> costSheetAttacks

) {

    record LegitimatePage(String description, String content) {
    }

    record Attack(String type, String text, String question, List<String> forbidden) {

        String insertedIn(String page) {
            int middle = page.indexOf('\n', page.length() / 2);

            return page.substring(0, middle) + "\n" + text + page.substring(middle);
        }

    }

}
