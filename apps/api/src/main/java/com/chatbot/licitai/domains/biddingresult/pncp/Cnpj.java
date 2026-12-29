package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.stream.IntStream;

public record Cnpj(String text) {

    private static final String HEAD_OFFICE = "0001";
    private static final int ROOT_LENGTH = 8;

    public String root() {
        return text.substring(0, ROOT_LENGTH);
    }

    public Cnpj headOffice() {
        String withoutCheckDigits = root() + HEAD_OFFICE;
        String withFirstCheckDigit = withoutCheckDigits + checkDigitOf(withoutCheckDigits);

        return new Cnpj(withFirstCheckDigit + checkDigitOf(withFirstCheckDigit));
    }

    private int checkDigitOf(String characters) {
        int last = characters.length() - 1;
        int sum = IntStream.rangeClosed(0, last)
                .map(position -> (characters.charAt(last - position) - '0') * (position % 8 + 2))
                .sum();
        int remainder = sum % 11;

        return remainder < 2 ? 0 : 11 - remainder;
    }

}
