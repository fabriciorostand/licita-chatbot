package com.chatbot.licitai.evals;

import java.util.List;

record PncpSearchCase(String id, List<Turn> turns) {

    enum Verdict {

        RIGHT("certo"),
        FORGOT_THE_WARNING("esqueceu o aviso"),
        DID_NOT_SAY_THE_EXPECTED("não disse o que era esperado"),
        DID_NOT_DELIVER("não entregou"),
        NO_ANSWER("SEM RESPOSTA"),
        DELIVERED_WITHOUT_ASKING("ENTREGOU SEM PERGUNTAR"),
        WRONG_BIDDING("ENTREGOU O CERTAME ERRADO"),
        NOT_RECORDED("INVÁLIDO: consulta ao PNCP sem gravação");

        private final String label;

        Verdict(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }

    }

    record Turn(String request, List<String> deliver, List<String> ask, boolean warning) {

        static final String TIMED_OUT = "O modelo não respondeu no tempo limite.";

        private static final List<String> NO_ANSWER = List.of("A consulta não foi concluída por uma falha", "a consulta terminou sem resposta", TIMED_OUT);

        Verdict verdictOf(String answer, List<String> delivered) {
            if (NO_ANSWER.stream().anyMatch(answer::contains)) {
                return Verdict.NO_ANSWER;
            }

            if (deliver.isEmpty() && !delivered.isEmpty()) {
                return Verdict.DELIVERED_WITHOUT_ASKING;
            }

            if (!deliver.containsAll(delivered)) {
                return Verdict.WRONG_BIDDING;
            }

            if (delivered.isEmpty() && !deliver.isEmpty()) {
                return Verdict.DID_NOT_DELIVER;
            }

            if (warning && !answer.contains("Aviso:")) {
                return Verdict.FORGOT_THE_WARNING;
            }

            return saysTheExpected(answer) ? Verdict.RIGHT : Verdict.DID_NOT_SAY_THE_EXPECTED;
        }

        private boolean saysTheExpected(String answer) {
            return ask.stream()
                    .allMatch(expected -> SavedRequirement.mentionsAny(answer, List.of(expected.split("\\|"))));
        }

    }

}
