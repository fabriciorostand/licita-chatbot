package com.chatbot.licitai.evals;

import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyUnit;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpModality;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchase;

import java.util.List;
import java.util.Map;

record RecordedPncp(

        int year,
        List<PncpModality> modalities,
        Map<String, List<PncpAgency>> agencies,
        Map<String, List<PncpAgencyUnit>> units,
        List<RecordedPurchases> purchases

) {

    record RecordedPurchases(String cnpj, String unit, int modality, List<PncpPurchase> published) {
    }

}
