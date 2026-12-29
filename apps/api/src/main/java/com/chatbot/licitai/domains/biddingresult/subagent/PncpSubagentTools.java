package com.chatbot.licitai.domains.biddingresult.subagent;

import com.chatbot.licitai.domains.biddingresult.BiddingOutcome;
import com.chatbot.licitai.domains.biddingresult.BiddingResultService;
import com.chatbot.licitai.domains.biddingresult.OutcomeStatus;
import com.chatbot.licitai.domains.biddingresult.pncp.AskedAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.AskedPurchase;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyFinder;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchaseSearch;
import com.chatbot.licitai.domains.chat.ChatRequestContext;
import com.chatbot.licitai.exceptions.InPersonBiddingsUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class PncpSubagentTools {

    private final PncpAgencyFinder pncpAgencyFinder;
    private final PncpPurchaseSearch pncpPurchaseSearch;
    private final BiddingResultService biddingResultService;
    private final PncpSubagentDescription pncpSubagentDescription;

    @Tool(description = "Procura órgãos no cadastro do PNCP por um trecho do nome. Só acha o trecho exato, com as mesmas palavras e na mesma ordem: "
            + "um trecho curto e característico acha mais do que o nome inteiro. Devolve nome, CNPJ, cidade e estado.")
    public String searchAgencies(
            @ToolParam(description = "Trecho do nome do órgão, por extenso e sem sigla") String name,
            @ToolParam(required = false, description = "Cidade do órgão, se o pedido informou") String city,
            @ToolParam(required = false, description = "Sigla do estado do órgão, se o pedido informou") String state,
            ToolContext toolContext) {
        ChatRequestContext.of(toolContext).showProgress("Procurando órgão no PNCP");

        AskedAgency asked = new AskedAgency(name, city, state);

        return consult(() -> pncpSubagentDescription.describe(asked, pncpAgencyFinder.find(asked)));
    }

    @Tool(description = "Procura os certames de um órgão pelo número, pelo processo ou pelo objeto. Se nenhum bater, mostra os que o órgão publicou no ano. "
            + "Devolve número, processo, unidade, situação, data, objeto, se há resultado e o número do PNCP.")
    public String searchBiddings(
            @ToolParam(description = "CNPJ do órgão, como veio de searchAgencies") String cnpj,
            @ToolParam(description = "Pregão, Pregão Eletrônico, Concorrência ou outra modalidade") String modality,
            @ToolParam(description = "Ano do certame, com quatro dígitos") int year,
            @ToolParam(required = false, description = "Número do certame, sem o ano, se o pedido informou") String number,
            @ToolParam(required = false, description = "Número do processo administrativo, se o pedido informou") String process,
            @ToolParam(required = false, description = "O que está sendo contratado, com as palavras do pedido, se ele informou") String object,
            @ToolParam(required = false, description = "Código UASG da unidade, se o pedido informou") String uasg,
            ToolContext toolContext) {
        ChatRequestContext.of(toolContext).showProgress("Procurando certame no PNCP");

        AskedPurchase asked = new AskedPurchase(cnpj, uasg, modality, number, process, object, year);

        return consult(() -> pncpSubagentDescription.describe(pncpPurchaseSearch.find(asked)));
    }

    @Tool(returnDirect = true, resultConverter = PlainTextConverter.class, description = "Entrega o certame, com os vencedores, itens e preços quando já publicados, e encerra o pedido.")
    public String deliverBidding(
            @ToolParam(description = "Número do PNCP por inteiro, como veio de searchBiddings ou do pedido") String pncpNumber,
            @ToolParam(required = false, description = "Aviso sobre a escolha, como a existência de um certame igual que foi anulado") String warning,
            ToolContext toolContext) {
        ChatRequestContext chatRequest = ChatRequestContext.of(toolContext);
        chatRequest.showProgress("Buscando vencedores e preços no PNCP");

        BiddingOutcome outcome = biddingResultService.outcomeOf(pncpNumber);

        if (outcome.isPublished()) {
            chatRequest.addPublished(outcome.bidding());
        }

        return pncpSubagentDescription.describe(pncpNumber, warning, outcome);
    }

    @Tool(returnDirect = true, resultConverter = PlainTextConverter.class, description = "Pede o que falta para achar o certame, ou avisa que ele não foi achado, e encerra o pedido.")
    public String askForInformation(@ToolParam(description = "O que foi achado até agora, as opções, se houver, e o que falta saber") String message) {
        return "O certame ainda não foi entregue: " + message;
    }

    private String consult(Supplier<String> consultation) {
        try {
            return consultation.get();
        } catch (InPersonBiddingsUnavailableException exception) {
            log.warn("PNCP did not list the in-person biddings", exception);

            return OutcomeStatus.IN_PERSON_UNAVAILABLE.getDescription();
        } catch (RestClientException exception) {
            log.warn("PNCP did not answer", exception);

            return OutcomeStatus.UNAVAILABLE.getDescription();
        }
    }

}
