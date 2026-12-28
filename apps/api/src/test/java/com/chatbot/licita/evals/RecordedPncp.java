package com.chatbot.licita.evals;

import com.chatbot.licita.domains.biddingresult.pncp.PncpAgency;
import com.chatbot.licita.domains.biddingresult.pncp.PncpAgencyUnit;
import com.chatbot.licita.domains.biddingresult.pncp.PncpModality;
import com.chatbot.licita.domains.biddingresult.pncp.PncpPurchase;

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
