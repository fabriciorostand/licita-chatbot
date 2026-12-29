package com.chatbot.licitai.domains.biddingresult.pncp;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PncpAgencyFinderTest {

    private static final PncpAgency PARANA = new PncpAgency("76460526000116", "MUNICIPIO DE PLANALTO");
    private static final PncpAgency BAHIA = new PncpAgency("13858907000138", "MUNICIPIO DE PLANALTO");
    private static final PncpAgency FUND = new PncpAgency("30536029000153", "FUNDO MUNICIPAL DE EDUCACAO DO MUNICIPIO DE PLANALTO");

    private final PncpApi pncpApi = mock(PncpApi.class);
    private final PncpAgencyFinder finder = new PncpAgencyFinder(pncpApi);

    @Test
    void separatesTheSameNameFromSimilarNames() {
        register("MUNICIPIO DE PLANALTO", FUND, PARANA, BAHIA);
        locate(PARANA, city("Planalto", "PR"));
        locate(BAHIA, city("Planalto", "BA"));
        locate(FUND, city("Planalto", "BA"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(PARANA, BAHIA);
        assertThat(found.similarName()).extracting(LocatedAgency::agency).containsExactly(FUND);
        assertThat(found.hasMore()).isFalse();
    }

    @Test
    void keepsOnlyTheAskedStateAndItsCities() {
        register("MUNICIPIO DE PLANALTO", PARANA, BAHIA);
        locate(PARANA, city("Planalto", "RS"), city("Planalto", "PR"));
        locate(BAHIA, city("Planalto", "BA"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, "PR"));

        assertThat(found.sameName()).containsExactly(new LocatedAgency(PARANA, List.of(city("Planalto", "PR")), true));
    }

    @Test
    void showsWhereTheNameExistsWhenItIsNotInTheAskedState() {
        register("MUNICIPIO DE PLANALTO", BAHIA);
        locate(BAHIA, city("Planalto", "BA"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, "MG"));

        assertThat(found.sameName()).containsExactly(new LocatedAgency(BAHIA, List.of(city("Planalto", "BA")), true));
    }

    @Test
    void findsByTheCityANameWrittenInAnotherOrder() {
        PncpAgency chamber = new PncpAgency("27538990000172", "VITORIA CAMARA MUNICIPAL");
        register("VITORIA", new PncpAgency("27142058000126", "MUNICIPIO DE VITORIA"), chamber);
        locate(chamber, city("Vitória", "ES"));

        FoundAgencies found = finder.find(new AskedAgency("Câmara Municipal de Vitória", "Vitória", null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(chamber);
        assertThat(found.similarName()).isEmpty();
    }

    @Test
    void showsTheHeadOfficeInsteadOfTheBranches() {
        register("MUNICIPIO DE PLANALTO", new PncpAgency("76460526000620", "MUNICIPIO DE PLANALTO"), PARANA);
        locate(PARANA, city("Planalto", "PR"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(PARANA);
    }

    @Test
    void locatesOnlyTheFirstAgenciesWhenThereAreTooMany() {
        IntStream.rangeClosed(1, 5).forEach(page -> when(pncpApi.agenciesNamed("ESCOLA", page)).thenReturn(IntStream.range(0, 10)
                .mapToObj(index -> new PncpAgency("%d%07d000100".formatted(page, index), "ESCOLA " + page + index))
                .toList()));
        locateEveryAgency(city("Planalto", "BA"));

        FoundAgencies found = finder.find(new AskedAgency("Escola", null, null));

        assertThat(found.similarName()).hasSize(40);
        assertThat(found.hasMore()).isTrue();
        verify(pncpApi, times(40)).unitsOf(anyString());
    }

    @Test
    void warnsThatTheListWasCutWhenThePortalHasMorePagesThanTheLimit() {
        when(pncpApi.agenciesNamed(eq("MUNICIPIO DE PLANALTO"), anyInt())).thenReturn(Collections.nCopies(10, PARANA));

        assertThat(finder.find(new AskedAgency("Município de Planalto", null, null)).hasMore()).isTrue();
    }

    @Test
    void hidesTheAgenciesWithoutUnits() {
        register("MUNICIPIO DE PLANALTO", PARANA, BAHIA);
        locate(PARANA);
        locate(BAHIA, city("Planalto", "BA"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(BAHIA);
    }

    @Test
    void showsTheHeadOfficeWhenOnlyAnEmptyBranchIsFound() {
        register("MUNICIPIO DE PLANALTO", new PncpAgency("76460526000620", "MUNICIPIO DE PLANALTO"));
        locate(PARANA, city("Planalto", "PR"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(PARANA);
    }

    @Test
    void keepsTheBranchThatHasUnits() {
        PncpAgency branch = new PncpAgency("76460526000620", "MUNICIPIO DE PLANALTO");
        register("MUNICIPIO DE PLANALTO", branch);
        locate(branch, city("Planalto", "PR"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, null));

        assertThat(found.sameName()).extracting(LocatedAgency::agency).containsExactly(branch);
        verify(pncpApi, never()).unitsOf(PARANA.cnpj());
    }

    @Test
    void showsTheAgencyWhenThePortalFailsToTellItsUnits() {
        register("MUNICIPIO DE PLANALTO", BAHIA);
        when(pncpApi.unitsOf(BAHIA.cnpj())).thenThrow(new ResourceAccessException("timeout"));

        FoundAgencies found = finder.find(new AskedAgency("Município de Planalto", null, "BA"));

        assertThat(found.sameName()).containsExactly(LocatedAgency.withUnknownUnits(BAHIA));
    }

    @Test
    void separatesAnAgencyWithoutUnitsFromAFailureOfThePortal() {
        when(pncpApi.unitsOf(PARANA.cnpj())).thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "", HttpHeaders.EMPTY, new byte[0], null));
        when(pncpApi.unitsOf(BAHIA.cnpj())).thenThrow(new ResourceAccessException("timeout"));

        assertThat(finder.locate(PARANA)).isEqualTo(LocatedAgency.withoutUnits(PARANA));
        assertThat(finder.locate(BAHIA)).isEqualTo(LocatedAgency.withUnknownUnits(BAHIA));
    }

    private void register(String name, PncpAgency... agencies) {
        when(pncpApi.agenciesNamed(name, 1)).thenReturn(List.of(agencies));
    }

    private void locate(PncpAgency agency, PncpCity... cities) {
        when(pncpApi.unitsOf(agency.cnpj())).thenReturn(List.of(cities)
                .stream()
                .map(city -> new PncpAgencyUnit("1", city))
                .toList());
    }

    private void locateEveryAgency(PncpCity city) {
        when(pncpApi.unitsOf(anyString())).thenReturn(List.of(new PncpAgencyUnit("1", city)));
    }

    private PncpCity city(String name, String state) {
        return new PncpCity(name, new PncpState(state));
    }

}
