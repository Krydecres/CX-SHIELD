package com.cxshield.backend.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.privacy.PrivacyDtos.*;

@ExtendWith(MockitoExtension.class)
class PrivacyServiceTest {
    @Mock AccountRepository accounts;
    @Mock PrivacyRepository repository;
    PrivacyService service;
    UUID user=UUID.randomUUID(), business=UUID.randomUUID();

    @BeforeEach void setup(){ service=new PrivacyService(accounts,repository); }

    @Test void ownerCanSavePrivacyRetentionPolicy(){
        when(accounts.findActiveMemberships("token",user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(),business,"ACTIVE",new RoleRef("OWNER"),null)));
        var expected=new Policy(UUID.randomUUID(),"CUSTOMER_PROFILE","ANONYMIZE",365,true,null);
        when(repository.savePolicy(eq(business),any())).thenReturn(expected);
        assertThat(service.savePolicy("token",user,business,new UpsertPolicy("CUSTOMER_PROFILE","ANONYMIZE",365,true))).isEqualTo(expected);
    }

    @Test void ownerCanSaveSurveyResponseAnonymizationPolicy(){
        when(accounts.findActiveMemberships("token",user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(),business,"ACTIVE",new RoleRef("OWNER"),null)));
        var expected=new Policy(UUID.randomUUID(),"SURVEY_RESPONSE","ANONYMIZE",30,true,null);
        when(repository.savePolicy(eq(business),any())).thenReturn(expected);
        assertThat(service.savePolicy("token",user,business,new UpsertPolicy("SURVEY_RESPONSE","ANONYMIZE",30,true))).isEqualTo(expected);
    }

    @Test void staffCannotReadPrivacySettings(){
        when(accounts.findActiveMemberships("token",user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(),business,"ACTIVE",new RoleRef("STAFF"),null)));
        assertThatThrownBy(()->service.settings("token",user,business)).isInstanceOf(ApiException.class).hasMessageContaining("chủ doanh nghiệp");
        verifyNoInteractions(repository);
    }

    @Test void rejectsUnsafeRetentionPolicyValues(){
        when(accounts.findActiveMemberships("token",user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(),business,"ACTIVE",new RoleRef("OWNER"),null)));
        assertThatThrownBy(()->service.savePolicy("token",user,business,new UpsertPolicy("CUSTOMER_PROFILE","DELETE_SQL",1,true)))
                .isInstanceOf(ApiException.class).hasMessageContaining("thời hạn");
        verify(repository,never()).savePolicy(any(),any());
    }

    @Test void previewCountsCandidatesAndNeverExecutesRetention(){
        when(accounts.findActiveMemberships("token",user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(),business,"ACTIVE",new RoleRef("OWNER"),null)));
        when(repository.settings(business)).thenReturn(new Settings(false,true,false,null));
        when(repository.policies(business)).thenReturn(List.of(new Policy(UUID.randomUUID(),"CUSTOMER_PROFILE","ANONYMIZE",365,true,null)));
        when(repository.countEligible(business,"CUSTOMER_PROFILE",365)).thenReturn(7);
        var result=service.preview("token",user,business);
        assertThat(result.eligibleCount()).isEqualTo(7);
        assertThat(result.message()).contains("chưa thay đổi");
        verify(repository).settings(business);
        verify(repository).policies(business);
        verify(repository).countEligible(business,"CUSTOMER_PROFILE",365);
        verifyNoMoreInteractions(repository);
    }
}
